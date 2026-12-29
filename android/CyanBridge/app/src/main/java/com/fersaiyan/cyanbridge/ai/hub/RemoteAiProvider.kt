package com.fersaiyan.cyanbridge.ai.hub

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Small REST adapters kept behind AiProvider. They do not know about BLE, glasses buttons,
 * camera sessions or audio routing.
 */
internal class RemoteAiProvider(
    override val id: AiProviderId,
    private val apiKey: String,
) : AiProvider {
    override suspend fun ask(request: AiRequest): AiResponse = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "먼저 선택한 AI 서비스의 API 키를 저장해 주세요." }
        when (id) {
            AiProviderId.GEMINI -> askGemini(request)
            AiProviderId.OPENAI -> askOpenAi(request)
            AiProviderId.ANTHROPIC -> askAnthropic(request)
        }
    }

    private fun askGemini(request: AiRequest): AiResponse {
        val contents = JSONArray()
        request.history.forEach { turn ->
            val role = if (turn.role == "assistant") "model" else "user"
            contents.put(JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", turn.text))))
        }
        val parts = JSONArray().put(JSONObject().put("text", request.prompt))
        request.imageBytes?.let { bytes ->
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", request.mimeType ?: "image/jpeg")
                        .put("data", Base64.encodeToString(bytes, Base64.NO_WRAP)),
                ),
            )
        }
        contents.put(JSONObject().put("role", "user").put("parts", parts))
        val body = JSONObject().put("contents", contents)
        if (request.systemPrompt.isNotBlank()) {
            body.put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", request.systemPrompt))),
            )
        }
        val key = URLEncoder.encode(apiKey, StandardCharsets.UTF_8.name())
        val response = post(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$key",
            body,
        )
        val text = response.getJSONArray("candidates")
            .getJSONObject(0).getJSONObject("content").getJSONArray("parts")
            .let { partsJson -> (0 until partsJson.length()).mapNotNull { partsJson.optJSONObject(it)?.optString("text") }.joinToString("\n") }
        return AiResponse(text = text, model = "gemini-2.5-flash")
    }

    private fun askOpenAi(request: AiRequest): AiResponse {
        val content = JSONArray()
            .put(JSONObject().put("type", "text").put("text", request.prompt))
        request.imageBytes?.let { bytes ->
            val mime = request.mimeType ?: "image/jpeg"
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            content.put(
                JSONObject().put("type", "image_url").put(
                    "image_url",
                    JSONObject().put("url", "data:$mime;base64,$encoded"),
                ),
            )
        }
        val messages = JSONArray()
        if (request.systemPrompt.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", request.systemPrompt))
        }
        request.history.forEach { turn ->
            messages.put(JSONObject().put("role", turn.role).put("content", turn.text))
        }
        messages.put(JSONObject().put("role", "user").put("content", content))
        val response = post(
            "https://api.openai.com/v1/chat/completions",
            JSONObject().put("model", "gpt-4o-mini").put("messages", messages),
            mapOf("Authorization" to "Bearer $apiKey"),
        )
        val text = response.getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").optString("content")
        return AiResponse(text = text, model = "gpt-4o-mini")
    }

    private fun askAnthropic(request: AiRequest): AiResponse {
        val content = JSONArray().put(JSONObject().put("type", "text").put("text", request.prompt))
        request.imageBytes?.let { bytes ->
            content.put(
                JSONObject().put("type", "image").put(
                    "source",
                    JSONObject()
                        .put("type", "base64")
                        .put("media_type", request.mimeType ?: "image/jpeg")
                        .put("data", Base64.encodeToString(bytes, Base64.NO_WRAP)),
                ),
            )
        }
        val messages = JSONArray()
        request.history.forEach { turn ->
            messages.put(JSONObject().put("role", turn.role).put("content", turn.text))
        }
        messages.put(JSONObject().put("role", "user").put("content", content))
        val response = post(
            "https://api.anthropic.com/v1/messages",
            JSONObject()
                .put("model", "claude-haiku-4-5-20251001")
                .put("max_tokens", 1024)
                .put("system", request.systemPrompt)
                .put("messages", messages),
            mapOf("x-api-key" to apiKey, "anthropic-version" to "2023-06-01"),
        )
        val blocks = response.getJSONArray("content")
        val text = (0 until blocks.length()).mapNotNull { blocks.optJSONObject(it) }
            .filter { it.optString("type") == "text" }
            .joinToString("\n") { it.optString("text") }
        return AiResponse(text = text, model = "claude-haiku-4-5-20251001")
    }

    private fun post(
        endpoint: String,
        body: JSONObject,
        headers: Map<String, String> = emptyMap(),
    ): JSONObject {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            headers.forEach { (name, value) -> setRequestProperty(name, value) }
        }
        try {
            connection.outputStream.use { output ->
                output.write(body.toString().toByteArray(StandardCharsets.UTF_8))
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val message = runCatching { JSONObject(raw).optJSONObject("error")?.optString("message") }.getOrNull()
                throw IllegalStateException(message?.takeIf { it.isNotBlank() } ?: "AI 요청 실패 (HTTP $status)")
            }
            return JSONObject(raw)
        } finally {
            connection.disconnect()
        }
    }
}
