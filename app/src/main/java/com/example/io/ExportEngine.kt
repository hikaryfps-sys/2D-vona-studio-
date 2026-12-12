package com.example.io

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaFormat
import android.util.Base64
import android.util.Log
import com.example.engine.RigEngine
import com.example.model.PuppetProject
import com.homesoft.encoder.Muxer
import com.homesoft.encoder.MuxerConfig
import com.homesoft.encoder.MuxingError
import com.homesoft.encoder.MuxingSuccess
import com.shakster.gifkt.GifEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.time.Duration.Companion.milliseconds

private const val TAG = "ExportEngine"

object ExportEngine {

    suspend fun exportCurrentFramePng(
        project: PuppetProject,
        frame: Int,
        transparentBackground: Boolean,
        outputStream: OutputStream
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = RigEngine.renderFrameToBitmap(
                project = project,
                frame = frame,
                transparentBackground = transparentBackground
            )
            try {
                val ok = bmp.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
                if (!ok) error("Échec de compression PNG")
                outputStream.flush()
            } finally {
                bmp.recycle()
            }
        }
    }

    suspend fun exportGif(
        context: Context,
        project: PuppetProject,
        outputStream: OutputStream,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "nanorig_export_${System.currentTimeMillis()}.gif")
        try {
            val maxSide = 512
            val scale = minOf(
                1f,
                maxSide.toFloat() / maxOf(project.canvasWidth, project.canvasHeight).coerceAtLeast(1)
            )
            val w = (project.canvasWidth * scale).toInt().coerceAtLeast(32)
            val h = (project.canvasHeight * scale).toInt().coerceAtLeast(32)

            // Sample at 30 FPS (step 2 from 60 FPS) so GIF frame delay (~33ms -> 3cs) plays smoothly
            val frameStep = if (project.fps >= 50) 2 else 1
            val frames = (0..project.totalFrames step frameStep).toList()
            val delayMs = ((1000f * frameStep) / project.fps.coerceAtLeast(1)).toLong().coerceAtLeast(20L)

            val okioPath = Path(tempFile.absolutePath)
            val sink = SystemFileSystem.sink(okioPath).buffered()
            val encoder = GifEncoder(sink)
            try {
                val argb = IntArray(w * h)
                frames.forEachIndexed { idx, frameNum ->
                    val bmp = RigEngine.renderFrameToBitmap(
                        project = project,
                        frame = frameNum,
                        targetWidth = w,
                        targetHeight = h,
                        transparentBackground = false
                    )
                    try {
                        bmp.getPixels(argb, 0, w, 0, 0, w, h)
                        encoder.writeFrame(
                            argb = argb,
                            width = w,
                            height = h,
                            duration = delayMs.milliseconds
                        )
                    } finally {
                        bmp.recycle()
                    }
                    onProgress((idx + 1).toFloat() / frames.size.coerceAtLeast(1))
                }
            } finally {
                encoder.close()
            }

            tempFile.inputStream().use { input ->
                input.copyTo(outputStream)
                outputStream.flush()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "GIF export failed", e)
            Result.failure(e)
        } finally {
            tempFile.delete()
        }
    }

    suspend fun exportMp4(
        context: Context,
        project: PuppetProject,
        outputStream: OutputStream,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "nanorig_export_${System.currentTimeMillis()}.mp4")
        val renderedBitmaps = mutableListOf<Bitmap>()
        try {
            val maxSide = 720
            val scale = minOf(
                1f,
                maxSide.toFloat() / maxOf(project.canvasWidth, project.canvasHeight).coerceAtLeast(1)
            )
            // H.264 requires even dimensions
            val w = (((project.canvasWidth * scale).toInt().coerceAtLeast(64)) / 2) * 2
            val h = (((project.canvasHeight * scale).toInt().coerceAtLeast(64)) / 2) * 2

            val frameStep = if (project.fps >= 50) 2 else 1
            val exportFps = (project.fps / frameStep).toFloat().coerceAtLeast(15f)
            val frames = (0..project.totalFrames step frameStep).toList()

            frames.forEachIndexed { idx, frameNum ->
                val bmp = RigEngine.renderFrameToBitmap(
                    project = project,
                    frame = frameNum,
                    targetWidth = w,
                    targetHeight = h,
                    transparentBackground = false
                )
                renderedBitmaps.add(bmp)
                onProgress(((idx + 1).toFloat() / frames.size.coerceAtLeast(1)) * 0.6f)
            }

            val config = MuxerConfig(
                file = tempFile,
                videoWidth = w,
                videoHeight = h,
                mimeType = MediaFormat.MIMETYPE_VIDEO_AVC,
                framesPerImage = 1,
                framesPerSecond = exportFps,
                bitrate = 2_500_000
            )
            val muxer = Muxer(context, config)
            when (val res = muxer.muxAsync(renderedBitmaps)) {
                is MuxingSuccess -> {
                    onProgress(0.95f)
                    res.file.inputStream().use { input ->
                        input.copyTo(outputStream)
                        outputStream.flush()
                    }
                    onProgress(1f)
                    Result.success(Unit)
                }
                is MuxingError -> {
                    Log.e(TAG, "MP4 muxing error: ${res.message}", res.exception)
                    Result.failure<Unit>(res.exception ?: IllegalStateException(res.message))
                }
                else -> Result.failure<Unit>(IllegalStateException("Résultat MP4 inattendu"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "MP4 export failed", e)
            Result.failure<Unit>(e)
        } finally {
            renderedBitmaps.forEach { it.recycle() }
            tempFile.delete()
        }
    }

    /**
     * Exports the rigged puppet + all visible layers + bone/physics animation as an animated SVG vector file.
     * Every layer embeds SMIL <animateTransform> trajectories evaluated from RigEngine across 0..totalFrames.
     */
    suspend fun exportAnimatedSvg(
        project: PuppetProject,
        outputStream: OutputStream
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val w = project.canvasWidth.coerceAtLeast(1)
            val h = project.canvasHeight.coerceAtLeast(1)
            val visibleLayers = project.layers.filter { it.visible }.sortedBy { it.zOrder }
            val step = if (project.totalFrames >= 60) 4 else 2
            val sampledFrames = (0..project.totalFrames step step).toMutableList().apply {
                if (lastOrNull() != project.totalFrames) add(project.totalFrames)
            }
            val durationSec = (project.totalFrames.toFloat() / project.fps.coerceAtLeast(1).toFloat())
                .coerceAtLeast(0.5f)
            val durStr = String.format(Locale.US, "%.2fs", durationSec)

            val poses = sampledFrames.map { f -> RigEngine.evaluatePose(project, f) }
            val keyTimesStr = sampledFrames.joinToString(";") { f ->
                String.format(Locale.US, "%.3f", f.toFloat() / project.totalFrames.coerceAtLeast(1).toFloat())
            }

            val sb = StringBuilder()
            sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            sb.appendLine(
                """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 $w $h" width="$w" height="$h">"""
            )
            sb.appendLine("""  <rect width="$w" height="$h" fill="#181B21"/>""")

            val matVals = FloatArray(9)
            visibleLayers.forEachIndexed { idx, layer ->
                val pngB64 = ByteArrayOutputStream().use { out ->
                    layer.bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                }
                val safeId = layer.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "layer_$idx" }

                val translates = ArrayList<String>(poses.size)
                val rotates = ArrayList<String>(poses.size)
                poses.forEach { pose ->
                    val state = pose.layerStates.find { it.layer.id == layer.id }
                    if (state != null) {
                        state.worldMatrix.getValues(matVals)
                        val angleDeg = atan2(matVals[3].toDouble(), matVals[0].toDouble()) * (180.0 / PI)
                        val wx = state.worldPivot.x
                        val wy = state.worldPivot.y
                        translates.add(String.format(Locale.US, "%.2f %.2f", wx, wy))
                        rotates.add(String.format(Locale.US, "%.2f", angleDeg))
                    } else {
                        translates.add(String.format(Locale.US, "%.2f %.2f", layer.pivotX, layer.pivotY))
                        rotates.add("0.00")
                    }
                }

                val imgX = String.format(Locale.US, "%.2f", layer.x - layer.pivotX)
                val imgY = String.format(Locale.US, "%.2f", layer.y - layer.pivotY)
                val opacityStr = String.format(Locale.US, "%.2f", layer.opacity)

                sb.appendLine("""  <g id="$safeId" opacity="$opacityStr">""")
                sb.appendLine(
                    """    <animateTransform attributeName="transform" type="translate" additive="replace" keyTimes="$keyTimesStr" values="${translates.joinToString(";")}" dur="$durStr" repeatCount="indefinite"/>"""
                )
                sb.appendLine("""    <g>""")
                sb.appendLine(
                    """      <animateTransform attributeName="transform" type="rotate" additive="replace" keyTimes="$keyTimesStr" values="${rotates.joinToString(";")}" dur="$durStr" repeatCount="indefinite"/>"""
                )
                sb.appendLine(
                    """      <image x="$imgX" y="$imgY" width="${layer.bitmap.width}" height="${layer.bitmap.height}" href="data:image/png;base64,$pngB64"/>"""
                )
                sb.appendLine("""    </g>""")
                sb.appendLine("""  </g>""")
            }

            sb.appendLine("""</svg>""")
            outputStream.write(sb.toString().toByteArray(Charsets.UTF_8))
            outputStream.flush()
        }
    }
}
