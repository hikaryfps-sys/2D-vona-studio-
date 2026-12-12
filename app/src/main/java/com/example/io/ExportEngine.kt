package com.example.io

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaFormat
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
import java.io.File
import java.io.OutputStream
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
}
