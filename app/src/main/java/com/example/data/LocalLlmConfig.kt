package com.example.data

import android.content.Context

data class LocalLlmConfig(
    val enabled: Boolean = false,
    val baseUrl: String = "http://127.0.0.1:11434/v1",
    val modelName: String = "llama3.2:3b",
    val visionModelName: String = "",
    val apiKey: String = "",
    val includeKnowledgeContext: Boolean = true
) {
    fun isReadyForChat(): Boolean = enabled && baseUrl.isNotBlank() && modelName.isNotBlank()

    fun imageModelName(): String = visionModelName.trim().ifBlank { modelName.trim() }

    fun displayModelName(): String = modelName.trim().ifBlank { "default" }
}

data class LocalLlmPreset(
    val id: String,
    val label: String,
    val defaultUrl: String,
    val exampleModel: String
)

object LocalLlmPresets {
    val all: List<LocalLlmPreset> = listOf(
        LocalLlmPreset(
            id = "ollama",
            label = "Ollama",
            defaultUrl = "http://127.0.0.1:11434/v1",
            exampleModel = "llama3.2"
        ),
        LocalLlmPreset(
            id = "lm_studio",
            label = "LM Studio",
            defaultUrl = "http://192.168.1.100:1234/v1",
            exampleModel = "local-model"
        ),
        LocalLlmPreset(
            id = "llamacpp",
            label = "llama.cpp",
            defaultUrl = "http://192.168.1.100:8080/v1",
            exampleModel = "default"
        )
    )
}

data class LocalLlmTestResult(
    val ok: Boolean,
    val latencyMs: Long,
    val message: String,
    val discoveredModels: List<String> = emptyList(),
    val modelsReady: Boolean? = null
)

class LocalLlmStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): LocalLlmConfig = LocalLlmConfig(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        baseUrl = prefs.getString(KEY_BASE_URL, "http://127.0.0.1:11434/v1").orEmpty(),
        modelName = prefs.getString(KEY_MODEL_NAME, "llama3.2:3b").orEmpty(),
        visionModelName = prefs.getString(KEY_VISION_MODEL_NAME, "").orEmpty(),
        apiKey = prefs.getString(KEY_API_KEY, "").orEmpty(),
        includeKnowledgeContext = prefs.getBoolean(KEY_INCLUDE_KB, true)
    )

    fun save(config: LocalLlmConfig) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putString(KEY_BASE_URL, config.baseUrl.trim())
            .putString(KEY_MODEL_NAME, config.modelName.trim())
            .putString(KEY_VISION_MODEL_NAME, config.visionModelName.trim())
            .putString(KEY_API_KEY, config.apiKey.trim())
            .putBoolean(KEY_INCLUDE_KB, config.includeKnowledgeContext)
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val PREFS_NAME = "rigforge_local_llm"
        const val KEY_ENABLED = "enabled"
        const val KEY_BASE_URL = "base_url"
        const val KEY_MODEL_NAME = "model_name"
        const val KEY_VISION_MODEL_NAME = "vision_model_name"
        const val KEY_API_KEY = "api_key"
        const val KEY_INCLUDE_KB = "include_kb"
    }
}
