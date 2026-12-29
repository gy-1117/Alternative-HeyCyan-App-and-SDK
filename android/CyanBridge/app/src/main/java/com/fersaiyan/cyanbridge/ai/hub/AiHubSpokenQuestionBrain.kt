package com.fersaiyan.cyanbridge.ai.hub

import android.content.Context
import com.fersaiyan.cyanbridge.shared.assistant.SpokenQuestionBrain
import com.fersaiyan.cyanbridge.shared.assistant.SpokenSessionTurn
import java.io.File

/**
 * Adapts the shared glasses voice flow to text-capable remote AI providers.
 * Speech is transcribed on-device; recordings never leave the phone.
 */
internal class AiHubSpokenQuestionBrain(
    context: Context,
    providerId: AiProviderId,
    apiKey: String?,
) : SpokenQuestionBrain {
    private val appContext = context.applicationContext
    private val provider: AiProvider = RemoteAiProvider(providerId, apiKey.orEmpty())
    private val turns = mutableListOf<AiChatTurn>()
    private val transcripts = mutableMapOf<String, String>()
    private var lastTranscript: String? = null

    override val name: String = "AI Hub / ${providerId.displayName}"
    override val keepsConversation: Boolean = true
    override val requiresTranscript: Boolean = true

    override fun onTranscriptCaptured(audioPath: String, transcript: String) {
        transcripts[audioPath] = transcript.trim()
        lastTranscript = transcript.trim()
    }

    override suspend fun decide(
        audioPath: String,
        images: List<String>,
        session: SpokenSessionTurn?,
        routeOnly: Boolean,
        onToken: (String) -> Unit,
    ): String {
        val transcript = transcripts.remove(audioPath)?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("음성을 문자로 변환하지 못했습니다. 다시 질문해 주세요.")
        val system = buildString {
            append(AiHubPreferences.systemPrompt(appContext))
            append("\n\n당신은 스마트 안경의 음성 비서입니다. 사용자의 질문에 맞는 경로 태그를 답변 맨 앞에 붙이세요.")
            append("\n- 일반 질문은 [answer] 다음에 바로 답변하세요.")
            append("\n- 현재 안경 카메라로 봐야만 답할 수 있는 질문은 [camera] 다음에 짧은 요청을 쓰세요.")
            append("\n- 최신 정보나 웹 검색이 꼭 필요한 질문은 [search] 다음에 검색어를 쓰세요.")
            append("\n- 불필요하게 사진이나 검색을 요청하지 마세요. 간결하고 자연스러운 한국어를 사용하세요.")
            if (routeOnly) append("\n이번 요청은 경로 태그만 빠르게 선택하세요.")
        }
        val response = provider.ask(
            AiRequest(
                prompt = transcript,
                systemPrompt = system,
                imageBytes = images.firstOrNull()?.let(::readImage),
                mimeType = "image/jpeg",
                history = turns.toList(),
            ),
        ).text.trim()
        val tagged = if (response.startsWith("[answer]", ignoreCase = true) ||
            response.startsWith("[camera]", ignoreCase = true) ||
            response.startsWith("[search]", ignoreCase = true)
        ) response else "[answer]\n$response"
        turns += AiChatTurn("user", transcript)
        turns += AiChatTurn("assistant", tagged)
        return tagged.also(onToken)
    }

    override fun stopGeneration() = Unit

    override suspend fun answerRecording(
        audioPath: String,
        images: List<String>,
        extraInstruction: String?,
        onToken: (String) -> Unit,
    ): String = answerInSession(
        text = extraInstruction.orEmpty().ifBlank { "앞선 질문에 답변해 주세요." },
        images = images,
        note = null,
        onToken = onToken,
    )

    override suspend fun answerInSession(
        text: String,
        images: List<String>,
        note: String?,
        onToken: (String) -> Unit,
    ): String {
        val prompt = buildString {
            if (text.isNotBlank()) append(text.trim())
            if (!note.isNullOrBlank()) {
                if (isNotEmpty()) append("\n")
                append(note.trim())
            }
            if (images.isNotEmpty()) {
                if (isNotEmpty()) append("\n")
                append("첨부된 안경 사진을 참고해 앞선 질문에 답변해 주세요.")
            }
            if (isEmpty()) append("앞선 대화의 맥락을 이어서 답변해 주세요.")
        }
        val response = provider.ask(
            AiRequest(
                prompt = prompt,
                systemPrompt = AiHubPreferences.systemPrompt(appContext),
                imageBytes = images.firstOrNull()?.let(::readImage),
                mimeType = "image/jpeg",
                history = turns.toList(),
            ),
        ).text.trim()
        turns += AiChatTurn("user", prompt)
        turns += AiChatTurn("assistant", response)
        onToken(response)
        return response
    }

    override fun sessionTokens(): Int? = null

    private fun readImage(path: String): ByteArray? =
        runCatching { File(path).takeIf { it.isFile }?.readBytes() }.getOrNull()
}
