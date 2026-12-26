package com.example.autotasker

import android.content.Context

enum class AiProvider(val labelAr: String) {
    GEMINI("Google Gemini"),
    OPENAI_COMPATIBLE("OpenAI / Ollama / محلي")
}

data class AiConfig(
    val aiEnabled: Boolean = false,
    val provider: AiProvider = AiProvider.GEMINI,
    val apiKey: String = "",
    val modelName: String = DEFAULT_GEMINI_MODEL,
    val customBaseUrl: String = DEFAULT_OPENAI_BASE_URL,
    val defaultCountryCode: String = "962",
    val liveLocationMinutes: Int = 15
) {
    fun isAiReady(): Boolean {
        if (!aiEnabled) return false
        return when (provider) {
            AiProvider.GEMINI -> apiKey.isNotBlank() && modelName.isNotBlank()
            AiProvider.OPENAI_COMPATIBLE -> customBaseUrl.isNotBlank() && modelName.isNotBlank()
        }
    }

    companion object {
        const val DEFAULT_GEMINI_MODEL = "gemini-3.5-flash-lite"
        const val RECOMMENDED_SMART_MODEL = "gemini-3.8-flash"
        const val DEFAULT_OPENAI_BASE_URL = "https://api.openai.com/v1"
    }
}

object AiSettings {
    private const val PREFS = "autotasker_ai_prefs"
    private const val K_ENABLED = "ai_enabled"
    private const val K_PROVIDER = "ai_provider"
    private const val K_API_KEY = "ai_api_key"
    private const val K_MODEL = "ai_model"
    private const val K_BASE_URL = "ai_base_url"
    private const val K_COUNTRY = "default_country_code"
    private const val K_LIVE_MIN = "live_location_minutes"

    fun load(context: Context): AiConfig {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val providerName = p.getString(K_PROVIDER, AiProvider.GEMINI.name) ?: AiProvider.GEMINI.name
        val provider = runCatching { AiProvider.valueOf(providerName) }.getOrDefault(AiProvider.GEMINI)
        return AiConfig(
            aiEnabled = p.getBoolean(K_ENABLED, false),
            provider = provider,
            apiKey = p.getString(K_API_KEY, "") ?: "",
            modelName = p.getString(K_MODEL, AiConfig.DEFAULT_GEMINI_MODEL) ?: AiConfig.DEFAULT_GEMINI_MODEL,
            customBaseUrl = p.getString(K_BASE_URL, AiConfig.DEFAULT_OPENAI_BASE_URL)
                ?: AiConfig.DEFAULT_OPENAI_BASE_URL,
            defaultCountryCode = p.getString(K_COUNTRY, "962") ?: "962",
            liveLocationMinutes = p.getInt(K_LIVE_MIN, 15)
        )
    }

    fun save(context: Context, config: AiConfig) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(K_ENABLED, config.aiEnabled)
            .putString(K_PROVIDER, config.provider.name)
            .putString(K_API_KEY, config.apiKey.trim())
            .putString(K_MODEL, config.modelName.trim())
            .putString(K_BASE_URL, config.customBaseUrl.trim().trimEnd('/'))
            .putString(K_COUNTRY, config.defaultCountryCode.filter { it.isDigit() }.ifBlank { "962" })
            .putInt(K_LIVE_MIN, config.liveLocationMinutes)
            .apply()
    }
}
