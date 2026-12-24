package com.chessmind.ai.core.ai

enum class AiProvider(
    val id: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val keyHint: String,
) {
    GEMINI(
        id = "gemini",
        displayName = "Google Gemini",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultModel = "gemini-2.0-flash",
        keyHint = "AIza...",
    ),
    OPENAI_COMPATIBLE(
        id = "openai_compatible",
        displayName = "OpenAI-Compatible",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        keyHint = "sk-...",
    ),
    ANTHROPIC(
        id = "anthropic",
        displayName = "Anthropic Claude",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-3-5-sonnet-20241022",
        keyHint = "sk-ant-...",
    );

    companion object {
        fun fromId(id: String): AiProvider = entries.firstOrNull { it.id == id } ?: GEMINI
    }
}

data class AiConfig(
    val enabled: Boolean = false,
    val provider: AiProvider = AiProvider.GEMINI,
    val baseUrl: String = AiProvider.GEMINI.defaultBaseUrl,
    val model: String = AiProvider.GEMINI.defaultModel,
    val apiKey: String = "",
    val temperature: Float = 0.25f,
    val maxTokens: Int = 360,
) {
    val isConfigured: Boolean
        get() = enabled && apiKey.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank()
}

data class AiExplanationResult(
    val text: String,
    val provider: AiProvider,
    val model: String,
    val latencyMs: Long,
)
