package com.hypedmike.whatsapphelper.features.ai.data

import java.io.IOException
import java.io.InputStream
import java.util.Base64
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import org.json.JSONArray
import org.json.JSONObject

private const val GEMINI_ADDRESS = "https://generativelanguage.googleapis.com"

// Gemini models that make images or speech instead of answering with text.
private val OTHER_MODELS = listOf("-image", "-tts", "-audio", "-live", "-embedding")

private val REFUSALS = setOf(
    "SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII", "IMAGE_SAFETY",
    "IMAGE_PROHIBITED_CONTENT", "IMAGE_RECITATION"
)

/**
 * Uses Google's [Gemini API](https://ai.google.dev/api). How much a model thinks isn't set, because
 * each one supports different values and rejects the others.
 */
class GeminiClient(
    private val settings: AiSettings.Gemini,
    private val address: String = GEMINI_ADDRESS
) : AiClient {

    override suspend fun imageModels(): List<String> =
        request("models?pageSize=1000") { input ->
            val models = input.readJson().optJSONArray("models") ?: JSONArray()
            (0 until models.length()).map(models::getJSONObject)
                .filter { model ->
                    val methods = model.optJSONArray("supportedGenerationMethods") ?: JSONArray()
                    (0 until methods.length()).any { methods.optString(it) == "generateContent" }
                }
                .map { it.getString("name").removePrefix("models/") }
                // Gemini doesn't tell what a model can look at, but all of these can see images.
                .filter { name -> name.startsWith("gemini-") && OTHER_MODELS.none { it in name } }
        }

    override suspend fun askAboutImage(
        question: String,
        jpeg: ByteArray,
        answerSchema: JSONObject
    ): JSONObject {
        val image = JSONObject()
            .put("mimeType", "image/jpeg")
            .put("data", Base64.getEncoder().encodeToString(jpeg))
        val parts = JSONArray()
            .put(JSONObject().put("inlineData", image))
            .put(JSONObject().put("text", question))
        val body = JSONObject()
            .put("contents", JSONArray().put(content("user", parts)))
            .put("store", false)
            .put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("responseJsonSchema", answerSchema)
            )
        return request("${modelPath()}:generateContent", body) {
            JSONObject(it.readJson().readAnswer().text)
        }
    }

    override fun chat(messages: List<ChatMessage>): Flow<String> = channelFlow {
        val contents = JSONArray()
        for (message in messages) {
            val parts = JSONArray().put(JSONObject().put("text", message.text))
            contents.put(content(if (message.isFromUser) "user" else "model", parts))
        }
        val body = JSONObject().put("contents", contents).put("store", false)
        request("${modelPath()}:streamGenerateContent?alt=sse", body) { input ->
            // Lines starting with "data:" have the next piece of the answer.
            input.bufferedReader().useLines { lines ->
                for (line in lines) {
                    if (!line.startsWith("data:")) continue
                    val answer = JSONObject(line.removePrefix("data:")).readAnswer()
                    if (answer.text.isNotEmpty()) send(answer.text)
                    if (answer.isFinished) return@request
                }
            }
            throw IOException("The answer ended too early")
        }
    }

    private fun content(role: String, parts: JSONArray): JSONObject =
        JSONObject().put("role", role).put("parts", parts)

    private fun modelPath() = "models/${settings.model.removePrefix("models/")}"

    private class Answer(val text: String, val isFinished: Boolean)

    /** Throws if Gemini refused to answer. */
    private fun JSONObject.readAnswer(): Answer {
        val blockReason = optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
        if (blockReason.isNotEmpty()) throw AiException(AiError.REFUSED, "Blocked: $blockReason")

        // Missing in pieces that only have other information.
        val candidate = optJSONArray("candidates")?.optJSONObject(0) ?: return Answer("", false)
        val finishReason = candidate.optString("finishReason")
        if (finishReason in REFUSALS) {
            throw AiException(AiError.REFUSED, "Stopped: $finishReason")
        }
        val parts = candidate.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
        val text = (0 until parts.length()).map(parts::getJSONObject)
            .filterNot { it.optBoolean("thought") }
            .joinToString("") { it.optString("text") }
        return Answer(text, isFinished = finishReason.isNotEmpty())
    }

    private suspend fun <T> request(
        path: String,
        body: JSONObject? = null,
        read: suspend (InputStream) -> T
    ): T = exchange(
        url = "$address/v1beta/$path",
        body = body,
        // Not in the URL, which could end up in logs.
        headers = mapOf("x-goog-api-key" to settings.apiKey),
        errorOf = { status, answer ->
            when {
                // A wrong key is reported as a bad request.
                status == 401 || status == 403 || "API_KEY_INVALID" in answer ->
                    AiError.ACCESS_DENIED
                status == 404 -> AiError.MODEL_NOT_FOUND
                status == 429 || status == 503 -> AiError.BUSY
                else -> AiError.BAD_ANSWER
            }
        },
        read = read
    )
}
