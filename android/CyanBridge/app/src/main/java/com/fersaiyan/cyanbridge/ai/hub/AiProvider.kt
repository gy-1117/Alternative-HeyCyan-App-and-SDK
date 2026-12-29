package com.fersaiyan.cyanbridge.ai.hub

/**
 * Provider boundary for M02S AI Hub.
 *
 * BLE, camera capture and audio transport must remain outside this interface so changing
 * an AI vendor never requires changing the glasses connection implementation.
 */
enum class AiProviderId(val displayName: String) {
    GEMINI("Google Gemini"),
    OPENAI("OpenAI"),
    ANTHROPIC("Anthropic"),
}

/** One prior text turn in a provider-neutral conversation. */
data class AiChatTurn(
    val role: String,
    val text: String,
)

data class AiRequest(
    val prompt: String,
    val systemPrompt: String = "",
    val imageBytes: ByteArray? = null,
    val mimeType: String? = null,
    val history: List<AiChatTurn> = emptyList(),
)

data class AiResponse(
    val text: String,
    val model: String? = null,
)

interface AiProvider {
    val id: AiProviderId

    suspend fun ask(request: AiRequest): AiResponse
}


/** Preferences shared by the AI Hub screen and the glasses question pipeline. */
object AiHubPreferences {
    private const val PREFERENCES = "m02s_ai_hub"
    private const val KEY_PROVIDER = "selected_provider"
    private const val KEY_PROMPT = "system_prompt"
    private const val KEY_USE_FOR_GLASSES = "use_for_glasses_questions"
    private const val DEFAULT_PROMPT =
        "답변은 한국어로 간결하고 정확하게 해주세요. 보이는 사물이나 상황을 설명할 때 불확실한 내용은 추측이라고 밝혀주세요."

    fun useForGlassesQuestions(context: android.content.Context): Boolean =
        context.getSharedPreferences(PREFERENCES, android.content.Context.MODE_PRIVATE)
            .getBoolean(KEY_USE_FOR_GLASSES, false)

    fun selectedProvider(context: android.content.Context): AiProviderId {
        val value = context.getSharedPreferences(PREFERENCES, android.content.Context.MODE_PRIVATE)
            .getString(KEY_PROVIDER, AiProviderId.GEMINI.name)
        return runCatching { AiProviderId.valueOf(value ?: AiProviderId.GEMINI.name) }
            .getOrDefault(AiProviderId.GEMINI)
    }

    fun systemPrompt(context: android.content.Context): String =
        context.getSharedPreferences(PREFERENCES, android.content.Context.MODE_PRIVATE)
            .getString(KEY_PROMPT, DEFAULT_PROMPT) ?: DEFAULT_PROMPT
}
