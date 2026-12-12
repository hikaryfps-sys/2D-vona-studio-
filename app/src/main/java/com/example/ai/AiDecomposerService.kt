package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.io.ChromaKeyProcessor
import com.example.model.DecomposeCandidate
import com.example.model.DecomposePartSpec
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

private const val TAG = "AiDecomposerService"
private const val IMAGE_GEN_TIMEOUT_MS = 60_000L

sealed interface DecomposePartResult {
    data class Success(val candidate: DecomposeCandidate) : DecomposePartResult
    data class QuotaReached(val shortMessage: String) : DecomposePartResult
    data class Failure(val message: String) : DecomposePartResult
}

/**
 * Optional AI part decomposition using Firebase AI Logic (gemini-nano-banana-2.1).
 * Only invoked after explicit user confirmation of request count.
 * Never retries automatically on quota errors.
 */
class AiDecomposerService {

    private val model: GenerativeModel by lazy {
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
        }
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = config
        )
    }

    suspend fun generatePart(
        sourceImage: Bitmap,
        spec: DecomposePartSpec
    ): DecomposePartResult {
        return try {
            val promptText = spec.buildPrompt()
            // Keep inline input image under reasonable bounds (~1024px max side) for fast upload
            val inputForModel = scaleDownIfLarge(sourceImage, maxDim = 1024)

            val response = withTimeout(IMAGE_GEN_TIMEOUT_MS) {
                model.generateContent(
                    content {
                        image(inputForModel)
                        text(promptText)
                    }
                )
            }

            val rawImage = response.candidates
                .firstOrNull()
                ?.content
                ?.parts
                ?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
                ?: return DecomposePartResult.Failure(
                    "Aucune image renvoyée pour « ${spec.partName} »."
                )

            // Match exact original canvas dimensions without cropping
            val matchedBitmap = if (rawImage.width != sourceImage.width || rawImage.height != sourceImage.height) {
                Bitmap.createScaledBitmap(rawImage, sourceImage.width, sourceImage.height, true)
            } else {
                rawImage
            }

            val processed = if (spec.isBackground) {
                ChromaKeyProcessor.ensureArgb8888(matchedBitmap)
            } else {
                ChromaKeyProcessor.removeGreenScreen(matchedBitmap)
            }

            DecomposePartResult.Success(
                DecomposeCandidate(
                    spec = spec,
                    rawBitmap = matchedBitmap,
                    processedBitmap = processed
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Timeout while generating part ${spec.partName}", e)
            DecomposePartResult.Failure("Délai dépassé (60s) pour « ${spec.partName} ».")
        } catch (e: QuotaExceededException) {
            Log.e(TAG, "Quota exceeded during part ${spec.partName}", e)
            DecomposePartResult.QuotaReached("Quota IA dépassé. Les pièces déjà générées sont conservées.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: ServerException) {
            Log.e(TAG, "ServerException during part ${spec.partName}", e)
            val msg = e.message.orEmpty().lowercase()
            if ("429" in msg || "quota" in msg || "resource_exhausted" in msg || "resource exhausted" in msg) {
                DecomposePartResult.QuotaReached("Quota IA atteint. Les pièces déjà générées sont conservées.")
            } else {
                DecomposePartResult.Failure(e.localizedMessage ?: "Erreur serveur IA pour « ${spec.partName} ».")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during part ${spec.partName}", e)
            val msg = e.message.orEmpty().lowercase()
            if ("429" in msg || "quota" in msg || "resource_exhausted" in msg) {
                DecomposePartResult.QuotaReached("Quota IA atteint. Les pièces déjà générées sont conservées.")
            } else {
                DecomposePartResult.Failure(e.localizedMessage ?: "Échec IA pour « ${spec.partName} ».")
            }
        }
    }

    /**
     * Checks if a chroma-keyed bitmap is effectively empty (absent part).
     */
    fun isEffectivelyEmpty(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return true
        val stepX = (w / 24).coerceAtLeast(1)
        val stepY = (h / 24).coerceAtLeast(1)
        var totalSampled = 0
        var opaqueCount = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                totalSampled++
                val alpha = (bitmap.getPixel(x, y) ushr 24) and 0xFF
                if (alpha > 24) opaqueCount++
                x += stepX
            }
            y += stepY
        }
        return totalSampled > 0 && opaqueCount < (totalSampled * 0.003f)
    }

    private fun scaleDownIfLarge(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = maxOf(w, h)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true
        )
    }
}
