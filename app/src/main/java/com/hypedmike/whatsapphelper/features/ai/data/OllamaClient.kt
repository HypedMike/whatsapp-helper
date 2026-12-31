package com.hypedmike.whatsapphelper.features.ai.data

import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.util.Base64
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import org.json.JSONArray
import org.json.JSONObject

// Enough for a short JSON answer. Stops models that would go on forever.
private const val MAX_ANSWER_TOKENS = 500

/** Uses an [Ollama](https://github.com/ollama/ollama/blob/main/docs/api.md) server. */
class OllamaClient(private val settings: AiSettings.Ollama) : AiClient {

    override suspend fun imageModels(): List<String> = request("/api/tags") { input ->
        val models = input.readJson().getJSONArray("models")
        (0 until models.length()).map(models::getJSONObject)
            // These run on Ollama's cloud, so the images would leave the user's network.
            .filter { it.optString("remote_model").isEmpty() }
            .filter { model ->
                // Older versions don't tell what a model can do.
                val capabilities = model.optJSONArray("capabilities") ?: return@filter true
                (0 until capabilities.length()).any { capabilities.optString(it) == "vision" }
            }
            .map { it.getString("name") }
    }

    override suspend fun askAboutImage(
        question: String,
        jpeg: ByteArray,
        answerSchema: JSONObject
    ): JSONObject {
        val message = JSONObject()
            .put("role", "user")
            .put("content", question)
            .put("images", JSONArray().put(Base64.getEncoder().encodeToString(jpeg)))
        val body = JSONObject()
            .put("model", settings.model)
            .put("messages", JSONArray().put(message))
            .put("format", answerSchema)
            .put("stream", false)
            .put("think", false)
            .put(
                "options",
                JSONObject().put("temperature", 0).put("num_predict", MAX_ANSWER_TOKENS)
            )
        return request("/api/chat", body) {
            JSONObject(it.readJson().getJSONObject("message").getString("content"))
        }
    }

    override fun chat(messages: List<ChatMessage>): Flow<String> = channelFlow {
        val history = JSONArray()
        for (message in messages) {
            history.put(
                JSONObject()
                    .put("role", if (message.isFromUser) "user" else "assistant")
                    .put("content", message.text)
            )
        }
        val body = JSONObject()
            .put("model", settings.model)
            .put("messages", history)
            .put("stream", true)
            .put("think", false)
        request("/api/chat", body) { input ->
            // One JSON object per line, each with the next piece of the answer.
            input.bufferedReader().useLines { lines ->
                for (line in lines) {
                    if (line.isBlank()) continue
                    val part = JSONObject(line)
                    if (part.has("error")) {
                        throw AiException(AiError.BAD_ANSWER, part.getString("error"))
                    }
                    val text = part.getJSONObject("message").optString("content")
                    if (text.isNotEmpty()) send(text)
                    if (part.optBoolean("done")) return@request
                }
            }
            throw IOException("The answer ended too early")
        }
    }

    private suspend fun <T> request(
        path: String,
        body: JSONObject? = null,
        read: suspend (InputStream) -> T
    ): T = exchange(
        url = settings.address + path,
        body = body,
        errorOf = { status, _ ->
            when {
                status == HttpURLConnection.HTTP_NOT_FOUND && body != null ->
                    AiError.MODEL_NOT_FOUND
                status == HttpURLConnection.HTTP_UNAVAILABLE -> AiError.BUSY
                else -> AiError.BAD_ANSWER
            }
        },
        read = read
    )
}
