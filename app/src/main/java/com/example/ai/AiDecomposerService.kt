package com.example.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PointF
import android.util.Base64
import android.util.Log
import com.example.io.ChromaKeyProcessor
import com.example.model.BoneRole
import com.example.model.DecomposeCandidate
import com.example.model.DecomposePartSpec
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "AiDecomposerService"
private const val IMAGE_GEN_TIMEOUT_MS = 60_000L
private const val PRIMARY_POSE_TIMEOUT_MS = 25_000L
private const val FALLBACK_POSE_TIMEOUT_MS = 35_000L
private const val MODELS_TIMEOUT_MS = 20_000L
private const val GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta"

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

sealed interface DecomposePartResult {
    data class Success(val candidate: DecomposeCandidate) : DecomposePartResult
    data class QuotaReached(val shortMessage: String) : DecomposePartResult
    data class Failure(val message: String) : DecomposePartResult
}

/**
 * Optional AI part decomposition & pose landmark auto-rigging using either:
 * - Built-in Firebase AI Logic (default when user API key is empty), or
 * - User-supplied Gemini API key & chosen Gemini model via direct REST API.
 * Only invoked after explicit user action/confirmation.
 * Never retries automatically on quota errors during image decomposition.
 */
class AiDecomposerService {

    private val jointPointSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "x" to Schema.integer(description = "Normalized horizontal coordinate 0..1000"),
                "y" to Schema.integer(description = "Normalized vertical coordinate 0..1000")
            )
        )
    }

    private val poseSkeletonSchema by lazy {
        Schema.obj(
            properties = BoneRole.entries.associate { role ->
                role.name.lowercase() to jointPointSchema
            }
        )
    }

    private fun createPoseModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = poseSkeletonSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryPoseModel by lazy {
        createPoseModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackPoseModel by lazy {
        createPoseModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    /**
     * Fetches the live list of available Gemini models from the user's Gemini API key.
     */
    suspend fun fetchAvailableModels(apiKey: String): Result<List<GeminiModelOption>> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Veuillez d'abord saisir une clé API Gemini."))
        }
        runCatching {
            val conn = (URL("$GEMINI_API_BASE/models?pageSize=100").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = MODELS_TIMEOUT_MS.toInt()
                readTimeout = MODELS_TIMEOUT_MS.toInt()
                setRequestProperty("x-goog-api-key", cleanKey)
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    .orEmpty()

                if (code !in 200..299) {
                    val errMsg = extractApiErrorMessage(body) ?: "Erreur API ($code)"
                    error(errMsg)
                }

                val root = JSONObject(body)
                val modelsArr = root.optJSONArray("models") ?: JSONArray()
                val parsed = mutableListOf<GeminiModelOption>()

                for (i in 0 until modelsArr.length()) {
                    val m = modelsArr.optJSONObject(i) ?: continue
                    val fullName = m.optString("name")
                    val id = fullName.removePrefix("models/").trim()
                    if (id.isBlank()) continue

                    val methodsArr = m.optJSONArray("supportedGenerationMethods") ?: JSONArray()
                    val methods = buildList {
                        for (j in 0 until methodsArr.length()) {
                            add(methodsArr.optString(j))
                        }
                    }
                    if ("generateContent" !in methods && "predict" !in methods) continue

                    val displayName = m.optString("displayName", id).ifBlank { id }
                    val description = m.optString("description", "")
                    val lower = "$id $displayName $description".lowercase()
                    val supportsImage = "image" in lower || "banana" in lower || "imagen" in lower

                    parsed.add(
                        GeminiModelOption(
                            id = id,
                            displayName = displayName,
                            description = description,
                            supportsImageOutput = supportsImage,
                            isFromApi = true
                        )
                    )
                }

                if (parsed.isEmpty()) {
                    error("Aucun modèle Gemini compatible trouvé pour cette clé API.")
                }

                // Sort image-capable models first, then Gemini models alphabetically/newest first
                parsed.sortedWith(
                    compareByDescending<GeminiModelOption> { it.supportsImageOutput }
                        .thenByDescending { "gemini" in it.id.lowercase() }
                        .thenBy { it.id }
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun generatePart(
        sourceImage: Bitmap,
        spec: DecomposePartSpec,
        modelName: String = GeminiApiPreferences.DEFAULT_MODEL_ID,
        customApiKey: String = ""
    ): DecomposePartResult {
        val effectiveModel = modelName.trim().ifBlank { GeminiApiPreferences.DEFAULT_MODEL_ID }
        val cleanKey = customApiKey.trim()

        return if (cleanKey.isNotBlank()) {
            generateBitmapWithApiKey(sourceImage, spec.partName, spec.buildPrompt(), spec.isBackground, effectiveModel, cleanKey)
                .toDecomposeResult(sourceImage, spec)
        } else {
            generateBitmapWithFirebase(sourceImage, spec.partName, spec.buildPrompt(), spec.isBackground, effectiveModel)
                .toDecomposeResult(sourceImage, spec)
        }
    }

    /**
     * Enhances / cleans ("recalque vectoriel") a single existing layer bitmap via AI
     * so lines, edges, and shading are crisp for vector/puppet animation.
     */
    suspend fun enhanceLayer(
        layerBitmap: Bitmap,
        partName: String,
        isBackground: Boolean,
        modelName: String = GeminiApiPreferences.DEFAULT_MODEL_ID,
        customApiKey: String = ""
    ): DecomposePartResult {
        val effectiveModel = modelName.trim().ifBlank { GeminiApiPreferences.DEFAULT_MODEL_ID }
        val cleanKey = customApiKey.trim()
        val promptText = if (isBackground) {
            "Recalque et améliore nettement ce décor ($partName) en style animation vectorielle propre : " +
                "traits nets et lisses, couleurs uniformes, aucun artefact de compression. " +
                "Même taille d'image, même position, même échelle, sans personnage et sans fond vert #00FF00."
        } else {
            "Recalque et améliore nettement uniquement cette pièce ($partName) en style animation vectorielle propre : " +
                "contours nets et lisses, aplats propres, aucun artefact, articulations arrondies, pointes fines. " +
                "Même taille d'image, même position, même échelle. Fond vert uni #00FF00, sans texte ni décor."
        }

        val rawResult = if (cleanKey.isNotBlank()) {
            generateBitmapWithApiKey(layerBitmap, partName, promptText, isBackground, effectiveModel, cleanKey)
        } else {
            generateBitmapWithFirebase(layerBitmap, partName, promptText, isBackground, effectiveModel)
        }
        return rawResult.toEnhanceResult(layerBitmap, isBackground)
    }

    /**
     * Detects normalized [0f..1f] anatomical joint positions on any character image/pose
     * via Gemini Vision structured JSON output (`gemini-4-hydrogen` -> `gemini-3.5-flash-lite`
     * failover under Firebase AI Logic, or user's custom Gemini API key).
     */
    suspend fun detectSkeletonJoints(
        sourceImage: Bitmap,
        selectedModelId: String = "",
        customApiKey: String = ""
    ): Result<Map<BoneRole, PointF>> {
        val cleanKey = customApiKey.trim()
        val inputForModel = scaleDownIfLarge(sourceImage, maxDim = 768)
        val promptText = """
            Analyze the 2D character in this image and locate the exact anatomical joint positions
            even if the character is off-center, tilted, cropped, or in an asymmetric pose.
            Return normalized coordinates in range 0..1000 (0 = left/top edge, 1000 = right/bottom edge)
            for every joint:
            - pelvis (hip center / waist)
            - chest (upper torso center)
            - neck (base of neck)
            - head (center of head/face)
            - halo_center (center of halo/crown above head if present, otherwise just above head top)
            - shoulder_l (character's screen-left shoulder)
            - elbow_l (screen-left elbow bend)
            - wrist_l (screen-left wrist/hand)
            - shoulder_r (character's screen-right shoulder)
            - elbow_r (screen-right elbow bend)
            - wrist_r (screen-right wrist/hand)
            - hip_l, knee_l (screen-left leg joints; estimate inside lower frame if cropped)
            - hip_r, knee_r (screen-right leg joints; estimate inside lower frame if cropped)
        """.trimIndent()

        return try {
            val jsonString = if (cleanKey.isNotBlank()) {
                val visionModel = if ("image" in selectedModelId.lowercase() || "banana" in selectedModelId.lowercase() || selectedModelId.isBlank()) {
                    "gemini-2.5-flash"
                } else {
                    selectedModelId.trim()
                }
                detectPoseJsonWithApiKey(inputForModel, promptText, visionModel, cleanKey)
            } else {
                runPoseWithFallback { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(
                        content {
                            image(inputForModel)
                            text(promptText)
                        }
                    ).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                        }
                    }
                    buffer.toString()
                }
            }
            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Réponse vide du modèle de détection de pose."))
            }
            val parsed = parseNormalizedJointsJson(jsonString)
            if (parsed.isEmpty()) {
                Result.failure(IllegalStateException("Aucun point d'articulation détecté dans la réponse JSON."))
            } else {
                Result.success(parsed)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Pose detection timed out after fallback", e)
            Result.failure(IllegalStateException("Délai dépassé lors de la détection de pose IA."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Pose detection failed", e)
            val msg = e.message.orEmpty().lowercase()
            val friendly = when {
                "app check" in msg || "appcheck" in msg ->
                    "App Check indisponible hors AI Studio. Ajoutez votre clé API dans « API Gemini »."
                "429" in msg || "quota" in msg ->
                    "Quota IA atteint pour la détection de pose."
                else -> e.localizedMessage ?: "Échec de la détection de pose IA."
            }
            Result.failure(IllegalStateException(friendly, e))
        } finally {
            if (inputForModel !== sourceImage) {
                inputForModel.recycle()
            }
        }
    }

    private fun isTransientPoseFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runPoseWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_POSE_TIMEOUT_MS) { block(primaryPoseModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary pose model timed out; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientPoseFailure(e)) throw e
            Log.w(TAG, "Primary pose model transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_POSE_TIMEOUT_MS) { block(fallbackPoseModel) }
    }

    private suspend fun detectPoseJsonWithApiKey(
        inputBitmap: Bitmap,
        promptText: String,
        modelName: String,
        apiKey: String
    ): String = withTimeout(PRIMARY_POSE_TIMEOUT_MS) {
        withContext(Dispatchers.IO) {
            val pngBytes = ByteArrayOutputStream().use { out ->
                inputBitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                out.toByteArray()
            }
            val encodedImage = Base64.encodeToString(pngBytes, Base64.NO_WRAP)

            val propertiesObj = JSONObject()
            for (role in BoneRole.entries) {
                propertiesObj.put(
                    role.name.lowercase(),
                    JSONObject().apply {
                        put("type", "OBJECT")
                        put(
                            "properties",
                            JSONObject()
                                .put("x", JSONObject().put("type", "INTEGER"))
                                .put("y", JSONObject().put("type", "INTEGER"))
                        )
                        put("required", JSONArray().put("x").put("y"))
                    }
                )
            }

            val payload = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().apply {
                            put(
                                "parts",
                                JSONArray()
                                    .put(
                                        JSONObject().put(
                                            "inline_data",
                                            JSONObject().apply {
                                                put("mime_type", "image/png")
                                                put("data", encodedImage)
                                            }
                                        )
                                    )
                                    .put(JSONObject().put("text", promptText))
                            )
                        }
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("responseMimeType", "application/json")
                        put(
                            "responseSchema",
                            JSONObject().apply {
                                put("type", "OBJECT")
                                put("properties", propertiesObj)
                            }
                        )
                    }
                )
            }

            val endpoint = "$GEMINI_API_BASE/models/$modelName:generateContent"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = PRIMARY_POSE_TIMEOUT_MS.toInt()
                readTimeout = PRIMARY_POSE_TIMEOUT_MS.toInt()
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("x-goog-api-key", apiKey)
            }
            try {
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    .orEmpty()
                if (code !in 200..299) {
                    val err = extractApiErrorMessage(body) ?: "Erreur API Gemini ($code)"
                    error(err)
                }
                val root = JSONObject(body)
                val parts = root.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                val textOut = StringBuilder()
                if (parts != null) {
                    for (i in 0 until parts.length()) {
                        val t = parts.optJSONObject(i)?.optString("text").orEmpty()
                        if (t.isNotBlank()) textOut.append(t)
                    }
                }
                textOut.toString()
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun parseNormalizedJointsJson(jsonString: String): Map<BoneRole, PointF> {
        val root = JSONObject(jsonString)
        val out = mutableMapOf<BoneRole, PointF>()
        for (role in BoneRole.entries) {
            val key = role.name.lowercase()
            val obj = root.optJSONObject(key) ?: continue
            val x = obj.optDouble("x", Double.NaN)
            val y = obj.optDouble("y", Double.NaN)
            if (!x.isNaN() && !y.isNaN()) {
                val nx = (if (x > 1.0) x / 1000.0 else x).toFloat().coerceIn(0.02f, 0.98f)
                val ny = (if (y > 1.0) y / 1000.0 else y).toFloat().coerceIn(0.02f, 0.98f)
                out[role] = PointF(nx, ny)
            }
        }
        return out
    }

    private sealed interface RawAiImageResult {
        data class Ok(val bitmap: Bitmap) : RawAiImageResult
        data class Quota(val msg: String) : RawAiImageResult
        data class Err(val msg: String) : RawAiImageResult
    }

    private fun RawAiImageResult.toDecomposeResult(sourceImage: Bitmap, spec: DecomposePartSpec): DecomposePartResult =
        when (this) {
            is RawAiImageResult.Ok -> finalizeCandidate(sourceImage, spec, bitmap)
            is RawAiImageResult.Quota -> DecomposePartResult.QuotaReached(msg)
            is RawAiImageResult.Err -> DecomposePartResult.Failure(msg)
        }

    private fun RawAiImageResult.toEnhanceResult(sourceImage: Bitmap, isBackground: Boolean): DecomposePartResult =
        when (this) {
            is RawAiImageResult.Ok -> {
                val matched = if (bitmap.width != sourceImage.width || bitmap.height != sourceImage.height) {
                    Bitmap.createScaledBitmap(bitmap, sourceImage.width, sourceImage.height, true)
                } else bitmap
                val processed = if (isBackground) {
                    ChromaKeyProcessor.ensureArgb8888(matched)
                } else {
                    ChromaKeyProcessor.removeGreenScreen(matched)
                }
                DecomposePartResult.Success(
                    DecomposeCandidate(
                        spec = DecomposePartSpec.ACCESSORIES,
                        rawBitmap = matched,
                        processedBitmap = processed
                    )
                )
            }
            is RawAiImageResult.Quota -> DecomposePartResult.QuotaReached(msg)
            is RawAiImageResult.Err -> DecomposePartResult.Failure(msg)
        }

    private suspend fun generateBitmapWithFirebase(
        sourceImage: Bitmap,
        partLabel: String,
        promptText: String,
        isBackground: Boolean,
        modelName: String
    ): RawAiImageResult {
        return try {
            val inputForModel = scaleDownIfLarge(sourceImage, maxDim = 1024)
            val config = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
            val model = Firebase.ai.generativeModel(
                modelName = modelName,
                generationConfig = config
            )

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
                ?: return RawAiImageResult.Err("Aucune image renvoyée pour « $partLabel ».")

            RawAiImageResult.Ok(rawImage)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Timeout while generating part $partLabel", e)
            RawAiImageResult.Err("Délai dépassé (60s) pour « $partLabel ».")
        } catch (e: QuotaExceededException) {
            Log.e(TAG, "Quota exceeded during part $partLabel", e)
            RawAiImageResult.Quota("Quota IA dépassé. Les pièces déjà générées sont conservées.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: ServerException) {
            Log.e(TAG, "ServerException during part $partLabel", e)
            val msg = e.message.orEmpty().lowercase()
            when {
                "429" in msg || "quota" in msg || "resource_exhausted" in msg || "resource exhausted" in msg ->
                    RawAiImageResult.Quota("Quota IA atteint. Les pièces déjà générées sont conservées.")
                "app check" in msg || "appcheck" in msg ->
                    RawAiImageResult.Err("App Check indisponible hors AI Studio. Ajoutez votre clé API dans « API Gemini ».")
                else ->
                    RawAiImageResult.Err(e.localizedMessage ?: "Erreur serveur IA pour « $partLabel ».")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during part $partLabel", e)
            val msg = e.message.orEmpty().lowercase()
            when {
                "429" in msg || "quota" in msg || "resource_exhausted" in msg ->
                    RawAiImageResult.Quota("Quota IA atteint. Les pièces déjà générées sont conservées.")
                "app check" in msg || "appcheck" in msg ->
                    RawAiImageResult.Err("App Check indisponible hors AI Studio. Ajoutez votre clé API dans « API Gemini ».")
                else ->
                    RawAiImageResult.Err(e.localizedMessage ?: "Échec IA pour « $partLabel ».")
            }
        }
    }

    private suspend fun generateBitmapWithApiKey(
        sourceImage: Bitmap,
        partLabel: String,
        promptText: String,
        isBackground: Boolean,
        modelName: String,
        apiKey: String
    ): RawAiImageResult {
        return try {
            val inputForModel = scaleDownIfLarge(sourceImage, maxDim = 1024)
            val pngBytes = ByteArrayOutputStream().use { out ->
                inputForModel.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.toByteArray()
            }
            val encodedImage = Base64.encodeToString(pngBytes, Base64.NO_WRAP)

            val payload = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().apply {
                            put(
                                "parts",
                                JSONArray()
                                    .put(
                                        JSONObject().put(
                                            "inline_data",
                                            JSONObject().apply {
                                                put("mime_type", "image/png")
                                                put("data", encodedImage)
                                            }
                                        )
                                    )
                                    .put(JSONObject().put("text", promptText))
                            )
                        }
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().put(
                        "responseModalities",
                        JSONArray().put("IMAGE").put("TEXT")
                    )
                )
            }

            val rawImage = withTimeout(IMAGE_GEN_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    val endpoint = "$GEMINI_API_BASE/models/$modelName:generateContent"
                    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        doOutput = true
                        connectTimeout = IMAGE_GEN_TIMEOUT_MS.toInt()
                        readTimeout = IMAGE_GEN_TIMEOUT_MS.toInt()
                        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                        setRequestProperty("x-goog-api-key", apiKey)
                    }
                    try {
                        conn.outputStream.use { os ->
                            os.write(payload.toString().toByteArray(Charsets.UTF_8))
                        }
                        val code = conn.responseCode
                        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                            ?.bufferedReader()
                            ?.use { it.readText() }
                            .orEmpty()

                        if (code == 429) {
                            throw QuotaApiException("Quota API Gemini atteint (429). Les pièces déjà générées sont conservées.")
                        }
                        if (code !in 200..299) {
                            val err = extractApiErrorMessage(body) ?: "Erreur API Gemini ($code)"
                            if ("quota" in err.lowercase() || "resource_exhausted" in err.lowercase()) {
                                throw QuotaApiException("Quota API Gemini atteint. Les pièces déjà générées sont conservées.")
                            }
                            throw IllegalStateException(err)
                        }

                        decodeImageFromGenerateContentResponse(body)
                            ?: throw IllegalStateException(
                                "Le modèle « $modelName » n'a renvoyé aucune image pour « $partLabel »."
                            )
                    } finally {
                        conn.disconnect()
                    }
                }
            }

            RawAiImageResult.Ok(rawImage)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Timeout while generating part $partLabel via API key", e)
            RawAiImageResult.Err("Délai dépassé (60s) pour « $partLabel ».")
        } catch (e: QuotaApiException) {
            RawAiImageResult.Quota(e.message ?: "Quota API atteint.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "API error during part $partLabel", e)
            RawAiImageResult.Err(e.localizedMessage ?: "Échec API Gemini pour « $partLabel ».")
        }
    }

    private fun finalizeCandidate(
        sourceImage: Bitmap,
        spec: DecomposePartSpec,
        rawImage: Bitmap
    ): DecomposePartResult.Success {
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
        return DecomposePartResult.Success(
            DecomposeCandidate(
                spec = spec,
                rawBitmap = matchedBitmap,
                processedBitmap = processed
            )
        )
    }

    private fun decodeImageFromGenerateContentResponse(jsonBody: String): Bitmap? {
        val root = JSONObject(jsonBody)
        val candidates = root.optJSONArray("candidates") ?: return null
        for (cIdx in 0 until candidates.length()) {
            val parts = candidates.optJSONObject(cIdx)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: continue
            for (pIdx in 0 until parts.length()) {
                val part = parts.optJSONObject(pIdx) ?: continue
                val inline = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data") ?: continue
                val dataB64 = inline.optString("data")
                if (dataB64.isNotBlank()) {
                    val bytes = Base64.decode(dataB64, Base64.DEFAULT)
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bmp != null) return bmp
                }
            }
        }
        return null
    }

    private fun extractApiErrorMessage(body: String): String? {
        if (body.isBlank()) return null
        return runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private class QuotaApiException(message: String) : Exception(message)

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
