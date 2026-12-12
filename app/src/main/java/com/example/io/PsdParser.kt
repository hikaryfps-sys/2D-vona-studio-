package com.example.io

import android.graphics.Bitmap
import com.example.model.PuppetLayer
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Inflater
import kotlin.math.abs

data class PsdDocument(
    val width: Int,
    val height: Int,
    val layers: List<PuppetLayer>
)

/**
 * Pure-Kotlin Android PSD (Adobe Photoshop Document) parser.
 * Preserves layer transparency (alpha channel), exact canvas (x, y) coordinates,
 * layer names (including Unicode 'luni' blocks), visibility, opacity, and stacking order.
 *
 * Adapted for Android Bitmap / ByteBuffer without java.awt dependencies.
 */
object PsdParser {

    private data class ChannelMeta(
        val id: Int,
        val dataLength: Int
    )

    private data class RawLayerRecord(
        val top: Int,
        val left: Int,
        val bottom: Int,
        val right: Int,
        val channels: List<ChannelMeta>,
        val opacity: Float,
        val visible: Boolean,
        val name: String,
        val isFolderMarker: Boolean
    )

    fun parse(inputStream: InputStream): PsdDocument {
        val bytes = inputStream.readBytes()
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)

        // 1. Header (26 bytes)
        val sig = readFourCC(buf)
        require(sig == "8BPS") { "Fichier PSD invalide (signature $sig)" }
        val version = buf.short.toInt() and 0xFFFF
        require(version == 1) { "Format PSB (version $version) non supporté, utilisez un PSD standard." }
        skip(buf, 6) // reserved
        val headerChannels = buf.short.toInt() and 0xFFFF
        val canvasHeight = buf.int
        val canvasWidth = buf.int
        val depth = buf.short.toInt() and 0xFFFF
        val colorMode = buf.short.toInt() and 0xFFFF
        require(canvasWidth > 0 && canvasHeight > 0) { "Dimensions PSD invalides: ${canvasWidth}x${canvasHeight}" }
        require(depth == 8 || depth == 16) { "Profondeur $depth bits non supportée (8 ou 16 bits requis)." }
        require(colorMode == 3 || colorMode == 1) { "Mode couleur PSD $colorMode non supporté (utilisez RVB ou Niveaux de gris)." }

        // 2. Color Mode Data Section
        val colorModeLen = buf.int.toLong() and 0xFFFFFFFFL
        skip(buf, colorModeLen.toInt())

        // 3. Image Resources Section
        val imageResourcesLen = buf.int.toLong() and 0xFFFFFFFFL
        skip(buf, imageResourcesLen.toInt())

        // 4. Layer and Mask Information Section
        val layerMaskSectionLen = buf.int.toLong() and 0xFFFFFFFFL
        val layerMaskStart = buf.position()
        val parsedLayers = mutableListOf<PuppetLayer>()

        if (layerMaskSectionLen > 0) {
            val layerInfoLen = buf.int.toLong() and 0xFFFFFFFFL
            if (layerInfoLen > 0) {
                val rawLayerCount = buf.short.toInt()
                val layerCount = abs(rawLayerCount)
                val records = ArrayList<RawLayerRecord>(layerCount)

                for (i in 0 until layerCount) {
                    val top = buf.int
                    val left = buf.int
                    val bottom = buf.int
                    val right = buf.int
                    val numChannels = buf.short.toInt() and 0xFFFF
                    val channels = ArrayList<ChannelMeta>(numChannels)
                    for (c in 0 until numChannels) {
                        val channelId = buf.short.toInt() // signed (-1 = alpha, 0=R, 1=G, 2=B)
                        val dataLen = buf.int
                        channels.add(ChannelMeta(channelId, dataLen))
                    }
                    val blendSig = readFourCC(buf)
                    if (blendSig != "8BIM") {
                        throw IllegalArgumentException("Signature de fusion PSD invalide: $blendSig")
                    }
                    skip(buf, 4) // blend mode key
                    val opacityByte = buf.get().toInt() and 0xFF
                    skip(buf, 1) // clipping
                    val flags = buf.get().toInt() and 0xFF
                    skip(buf, 1) // filler
                    val visible = (flags and 0x02) == 0

                    val extraDataLen = buf.int
                    val extraEnd = buf.position() + extraDataLen

                    // Layer mask data
                    val maskLen = buf.int
                    skip(buf, maskLen)

                    // Blending ranges
                    val rangesLen = buf.int
                    skip(buf, rangesLen)

                    // Pascal layer name (padded to multiple of 4 bytes including length byte)
                    val nameLen = buf.get().toInt() and 0xFF
                    val nameBytes = ByteArray(nameLen)
                    buf.get(nameBytes)
                    var pascalName = String(nameBytes, Charsets.ISO_8859_1)
                    val totalPascal = 1 + nameLen
                    val pad = (4 - (totalPascal % 4)) % 4
                    skip(buf, pad)

                    var unicodeName: String? = null
                    var isFolderMarker = false

                    // Parse Additional Layer Information blocks for 'luni' and 'lsct'
                    while (buf.position() + 12 <= extraEnd) {
                        val addSig = readFourCC(buf)
                        if (addSig != "8BIM" && addSig != "8B64") break
                        val key = readFourCC(buf)
                        val blockLen = buf.int
                        val blockStart = buf.position()
                        if (blockLen < 0 || blockStart + blockLen > extraEnd) break

                        when (key) {
                            "luni" -> {
                                if (blockLen >= 4) {
                                    val charCount = buf.int
                                    if (charCount > 0 && blockStart + 4 + charCount * 2 <= extraEnd) {
                                        val chars = CharArray(charCount)
                                        for (k in 0 until charCount) {
                                            chars[k] = buf.short.toInt().toChar()
                                        }
                                        unicodeName = String(chars).trim('\u0000')
                                    }
                                }
                            }
                            "lsct", "lsdk" -> {
                                if (blockLen >= 4) {
                                    val dividerType = buf.int
                                    // 1 = open folder, 2 = closed folder, 3 = bounding section divider
                                    if (dividerType in 1..3) {
                                        isFolderMarker = true
                                    }
                                }
                            }
                        }

                        val paddedLen = if (blockLen % 2 != 0) blockLen + 1 else blockLen
                        val nextPos = (blockStart + paddedLen).coerceAtMost(extraEnd)
                        buf.position(nextPos)
                    }

                    buf.position(extraEnd)

                    val resolvedName = unicodeName?.takeIf { it.isNotBlank() }
                        ?: pascalName.ifBlank { "Calque ${i + 1}" }

                    records.add(
                        RawLayerRecord(
                            top = top,
                            left = left,
                            bottom = bottom,
                            right = right,
                            channels = channels,
                            opacity = (opacityByte / 255f).coerceIn(0f, 1f),
                            visible = visible,
                            name = resolvedName,
                            isFolderMarker = isFolderMarker
                        )
                    )
                }

                // Channel Image Data for each layer (PSD stores bottom-to-top)
                var zCounter = 0
                for (record in records) {
                    val w = record.right - record.left
                    val h = record.bottom - record.top

                    val channelPixels = HashMap<Int, ByteArray>()
                    for (ch in record.channels) {
                        val chDataStart = buf.position()
                        val chDataEnd = chDataStart + ch.dataLength
                        if (ch.dataLength < 2 || w <= 0 || h <= 0) {
                            buf.position(chDataEnd.coerceAtMost(bytes.size))
                            continue
                        }
                        val compression = buf.short.toInt() and 0xFFFF
                        val payloadLen = (ch.dataLength - 2).coerceAtLeast(0)
                        val decoded = decodeChannel(
                            buf = buf,
                            width = w,
                            height = h,
                            depth = depth,
                            compression = compression,
                            payloadLen = payloadLen
                        )
                        channelPixels[ch.id] = decoded
                        buf.position(chDataEnd.coerceAtMost(bytes.size))
                    }

                    if (!record.isFolderMarker && w > 0 && h > 0) {
                        val bitmap = buildLayerBitmap(
                            width = w,
                            height = h,
                            colorMode = colorMode,
                            channels = channelPixels
                        )
                        val lower = record.name.lowercase()
                        parsedLayers.add(
                            PuppetLayer(
                                name = record.name,
                                bitmap = bitmap,
                                x = record.left.toFloat(),
                                y = record.top.toFloat(),
                                pivotX = record.left + w / 2f,
                                pivotY = record.top + h / 2f,
                                zOrder = zCounter++,
                                visible = record.visible,
                                opacity = record.opacity,
                                isBackground = "fond" in lower || "background" in lower || "bg" == lower,
                                isHairOrAccessory = "cheveu" in lower || "hair" in lower || "mèche" in lower || "meche" in lower || "accessoire" in lower,
                                isHalo = "halo" in lower
                            )
                        )
                    }
                }
            }
            buf.position((layerMaskStart + layerMaskSectionLen.toInt()).coerceAtMost(bytes.size))
        }

        // Fallback: if PSD had no individual layers, decode merged Image Data section
        if (parsedLayers.isEmpty() && buf.remaining() >= 2) {
            val compression = buf.short.toInt() and 0xFFFF
            val compositeChannels = decodeMergedComposite(
                buf = buf,
                width = canvasWidth,
                height = canvasHeight,
                depth = depth,
                channelCount = headerChannels,
                compression = compression
            )
            if (compositeChannels.isNotEmpty()) {
                val map = HashMap<Int, ByteArray>()
                compositeChannels.forEachIndexed { idx, data ->
                    val chId = if (idx == 3) -1 else idx
                    map[chId] = data
                }
                val bmp = buildLayerBitmap(canvasWidth, canvasHeight, colorMode, map)
                parsedLayers.add(
                    PuppetLayer(
                        name = "Image fusionnée",
                        bitmap = bmp,
                        x = 0f,
                        y = 0f,
                        pivotX = canvasWidth / 2f,
                        pivotY = canvasHeight / 2f,
                        zOrder = 0,
                        visible = true
                    )
                )
            }
        }

        return PsdDocument(
            width = canvasWidth,
            height = canvasHeight,
            layers = parsedLayers
        )
    }

    private fun buildLayerBitmap(
        width: Int,
        height: Int,
        colorMode: Int,
        channels: Map<Int, ByteArray>
    ): Bitmap {
        val count = width * height
        val pixels = IntArray(count)
        val rBytes = channels[0]
        val gBytes = if (colorMode == 1) channels[0] else channels[1]
        val bBytes = if (colorMode == 1) channels[0] else channels[2]
        val aBytes = channels[-1]

        for (i in 0 until count) {
            val r = rBytes?.getOrNull(i)?.toInt()?.and(0xFF) ?: 0
            val g = gBytes?.getOrNull(i)?.toInt()?.and(0xFF) ?: 0
            val b = bBytes?.getOrNull(i)?.toInt()?.and(0xFF) ?: 0
            val a = aBytes?.getOrNull(i)?.toInt()?.and(0xFF) ?: 255
            pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }

        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun decodeChannel(
        buf: ByteBuffer,
        width: Int,
        height: Int,
        depth: Int,
        compression: Int,
        payloadLen: Int
    ): ByteArray {
        val bytesPerChannelSample = if (depth == 16) 2 else 1
        val rowBytes = width * bytesPerChannelSample
        val raw = when (compression) {
            0 -> {
                val needed = rowBytes * height
                val out = ByteArray(needed)
                val toRead = needed.coerceAtMost(buf.remaining()).coerceAtMost(payloadLen)
                buf.get(out, 0, toRead)
                out
            }
            1 -> {
                val rowLengths = IntArray(height)
                for (y in 0 until height) {
                    if (buf.remaining() < 2) break
                    rowLengths[y] = buf.short.toInt() and 0xFFFF
                }
                val out = ByteArray(rowBytes * height)
                for (y in 0 until height) {
                    val rowLen = rowLengths[y]
                    if (rowLen <= 0 || buf.remaining() < rowLen) break
                    val compressedRow = ByteArray(rowLen)
                    buf.get(compressedRow)
                    decodePackBitsRow(compressedRow, out, y * rowBytes, rowBytes)
                }
                out
            }
            2, 3 -> {
                val compressed = ByteArray(payloadLen.coerceAtMost(buf.remaining()))
                buf.get(compressed)
                val inflated = inflateBytes(compressed, rowBytes * height)
                if (compression == 3) {
                    applyHorizontalUnpredict(inflated, width, height, bytesPerChannelSample)
                }
                inflated
            }
            else -> ByteArray(rowBytes * height)
        }

        if (depth == 8) return raw
        val downsampled = ByteArray(width * height)
        for (i in downsampled.indices) {
            val idx = i * 2
            downsampled[i] = if (idx < raw.size) raw[idx] else 0
        }
        return downsampled
    }

    private fun decodeMergedComposite(
        buf: ByteBuffer,
        width: Int,
        height: Int,
        depth: Int,
        channelCount: Int,
        compression: Int
    ): List<ByteArray> {
        val bytesPerSample = if (depth == 16) 2 else 1
        val rowBytes = width * bytesPerSample
        val channels = ArrayList<ByteArray>(channelCount)

        if (compression == 1) {
            val totalRows = height * channelCount
            val rowLengths = IntArray(totalRows)
            for (i in 0 until totalRows) {
                if (buf.remaining() < 2) break
                rowLengths[i] = buf.short.toInt() and 0xFFFF
            }
            for (c in 0 until channelCount) {
                val chOut = ByteArray(rowBytes * height)
                for (y in 0 until height) {
                    val rowLen = rowLengths[c * height + y]
                    if (rowLen <= 0 || buf.remaining() < rowLen) break
                    val compressedRow = ByteArray(rowLen)
                    buf.get(compressedRow)
                    decodePackBitsRow(compressedRow, chOut, y * rowBytes, rowBytes)
                }
                channels.add(downsampleIf16(chOut, width * height, depth))
            }
        } else if (compression == 0) {
            for (c in 0 until channelCount) {
                val chOut = ByteArray(rowBytes * height)
                val toRead = chOut.size.coerceAtMost(buf.remaining())
                buf.get(chOut, 0, toRead)
                channels.add(downsampleIf16(chOut, width * height, depth))
            }
        }
        return channels
    }

    private fun downsampleIf16(raw: ByteArray, pixelCount: Int, depth: Int): ByteArray {
        if (depth == 8) return raw
        val out = ByteArray(pixelCount)
        for (i in 0 until pixelCount) {
            val idx = i * 2
            out[i] = if (idx < raw.size) raw[idx] else 0
        }
        return out
    }

    private fun decodePackBitsRow(src: ByteArray, dst: ByteArray, dstOffset: Int, expectedLen: Int) {
        var s = 0
        var d = 0
        while (s < src.size && d < expectedLen) {
            val n = src[s++].toInt() // signed byte -128..127
            when {
                n >= 0 -> {
                    val count = (n + 1).coerceAtMost(expectedLen - d).coerceAtMost(src.size - s)
                    System.arraycopy(src, s, dst, dstOffset + d, count)
                    s += n + 1
                    d += count
                }
                n != -128 -> {
                    if (s >= src.size) break
                    val value = src[s++]
                    val count = (-n + 1).coerceAtMost(expectedLen - d)
                    for (k in 0 until count) {
                        dst[dstOffset + d + k] = value
                    }
                    d += count
                }
            }
        }
    }

    private fun inflateBytes(input: ByteArray, expectedSize: Int): ByteArray {
        val inflater = Inflater()
        return try {
            inflater.setInput(input)
            val baos = ByteArrayOutputStream(expectedSize)
            val temp = ByteArray(4096)
            while (!inflater.finished()) {
                val count = inflater.inflate(temp)
                if (count == 0) {
                    if (inflater.needsInput()) break
                    if (inflater.needsDictionary()) break
                } else {
                    baos.write(temp, 0, count)
                }
            }
            val result = baos.toByteArray()
            if (result.size >= expectedSize) result else result.copyOf(expectedSize)
        } finally {
            inflater.end()
        }
    }

    private fun applyHorizontalUnpredict(data: ByteArray, width: Int, height: Int, bytesPerSample: Int) {
        if (bytesPerSample == 1) {
            for (y in 0 until height) {
                val rowStart = y * width
                for (x in 1 until width) {
                    val idx = rowStart + x
                    if (idx < data.size) {
                        data[idx] = ((data[idx].toInt() + data[idx - 1].toInt()) and 0xFF).toByte()
                    }
                }
            }
        } else {
            val rowBytes = width * 2
            for (y in 0 until height) {
                val rowStart = y * rowBytes
                for (x in 1 until width) {
                    val idx = rowStart + x * 2
                    if (idx + 1 < data.size) {
                        val prev = ((data[idx - 2].toInt() and 0xFF) shl 8) or (data[idx - 1].toInt() and 0xFF)
                        val cur = ((data[idx].toInt() and 0xFF) shl 8) or (data[idx + 1].toInt() and 0xFF)
                        val sum = (prev + cur) and 0xFFFF
                        data[idx] = (sum ushr 8).toByte()
                        data[idx + 1] = (sum and 0xFF).toByte()
                    }
                }
            }
        }
    }

    private fun readFourCC(buf: ByteBuffer): String {
        if (buf.remaining() < 4) throw EOFException("Fin inattendue du fichier PSD")
        val bytes = ByteArray(4)
        buf.get(bytes)
        return String(bytes, Charsets.US_ASCII)
    }

    private fun skip(buf: ByteBuffer, count: Int) {
        if (count <= 0) return
        val next = (buf.position() + count).coerceAtMost(buf.limit())
        buf.position(next)
    }
}
