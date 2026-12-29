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

data class AiRequest(
    val prompt: String,
    val systemPrompt: String = "",
    val imageBytes: ByteArray? = null,
    val mimeType: String? = null,
)

data class AiResponse(
    val text: String,
    val model: String? = null,
)

interface AiProvider {
    val id: AiProviderId

    suspend fun ask(request: AiRequest): AiResponse
}
