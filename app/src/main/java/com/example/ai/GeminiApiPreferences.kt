package com.example.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class GeminiModelOption(
    val id: String,
    val displayName: String,
    val description: String = "",
    val supportsImageOutput: Boolean = false,
    val isFromApi: Boolean = false
)

object GeminiApiPreferences {
    private const val PREFS_NAME = "nanorig_gemini_prefs"
    private const val KEY_API_KEY = "gemini_api_key"
    private const val KEY_SELECTED_MODEL = "gemini_selected_model"
    private const val KEY_CACHED_MODELS = "gemini_cached_models"

    const val DEFAULT_MODEL_ID = "gemini-nano-banana-2.1"

    val DEFAULT_MODELS: List<GeminiModelOption> = listOf(
        GeminiModelOption(
            id = "gemini-nano-banana-2.1",
            displayName = "Gemini Nano Banana 2.1",
            description = "Modèle par défaut (Firebase AI Logic & découpe de pièces)",
            supportsImageOutput = true,
            isFromApi = false
        ),
        GeminiModelOption(
            id = "gemini-2.5-flash-image",
            displayName = "Gemini 2.5 Flash Image",
            description = "Génération et édition d'images rapide via clé API Gemini",
            supportsImageOutput = true,
            isFromApi = false
        ),
        GeminiModelOption(
            id = "gemini-3-pro-image-preview",
            displayName = "Gemini 3 Pro Image Preview",
            description = "Édition d'images haute précision via clé API Gemini",
            supportsImageOutput = true,
            isFromApi = false
        ),
        GeminiModelOption(
            id = "gemini-2.0-flash-exp-image-generation",
            displayName = "Gemini 2.0 Flash Image Gen",
            description = "Génération multimodale d'images expérimentale",
            supportsImageOutput = true,
            isFromApi = false
        ),
        GeminiModelOption(
            id = "gemini-2.5-flash",
            displayName = "Gemini 2.5 Flash",
            description = "Modèle rapide polyvalent (texte / vision)",
            supportsImageOutput = false,
            isFromApi = false
        ),
        GeminiModelOption(
            id = "gemini-2.5-pro",
            displayName = "Gemini 2.5 Pro",
            description = "Modèle avancé (raisonnement / vision)",
            supportsImageOutput = false,
            isFromApi = false
        )
    )

    fun loadApiKey(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_API_KEY, "")
            .orEmpty()
            .trim()
    }

    fun saveApiKey(context: Context, apiKey: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_API_KEY, apiKey.trim())
            .apply()
    }

    fun loadSelectedModel(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SELECTED_MODEL, DEFAULT_MODEL_ID)
            .orEmpty()
            .ifBlank { DEFAULT_MODEL_ID }
    }

    fun saveSelectedModel(context: Context, modelId: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SELECTED_MODEL, modelId.trim().ifBlank { DEFAULT_MODEL_ID })
            .apply()
    }

    fun loadModels(context: Context): List<GeminiModelOption> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CACHED_MODELS, null)
            ?: return DEFAULT_MODELS
        return runCatching {
            val arr = JSONArray(raw)
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.optString("id")
                    if (id.isNotBlank()) {
                        add(
                            GeminiModelOption(
                                id = id,
                                displayName = obj.optString("displayName", id),
                                description = obj.optString("description", ""),
                                supportsImageOutput = obj.optBoolean("supportsImageOutput", false),
                                isFromApi = obj.optBoolean("isFromApi", true)
                            )
                        )
                    }
                }
            }
            if (list.isEmpty()) DEFAULT_MODELS else list
        }.getOrElse { DEFAULT_MODELS }
    }

    fun saveModels(context: Context, models: List<GeminiModelOption>) {
        val arr = JSONArray()
        models.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("displayName", m.displayName)
                    put("description", m.description)
                    put("supportsImageOutput", m.supportsImageOutput)
                    put("isFromApi", m.isFromApi)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CACHED_MODELS, arr.toString())
            .apply()
    }
}
