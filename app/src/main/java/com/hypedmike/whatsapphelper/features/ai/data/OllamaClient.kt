package com.hypedmike.whatsapphelper.features.ai.data

import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val CONNECT_TIMEOUT_MS = 10_000

// The first answer takes long, because Ollama has to load the model first.
private const val READ_TIMEOUT_MS = 300_000

// Enough for a short JSON answer. Stops models that would go on forever.
private const val MAX_ANSWER_TOKENS = 500

/** Uses an [Ollama](https://github.com/ollama/ollama/blob/main/docs/api.md) server. */
class OllamaClient(private val settings: AiSettings) : AiClient {

    override suspend fun imageModels(): List<String> = parsing {
        val models = JSONObject(request("/api/tags")).getJSONArray("models")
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
    ): JSONObject = parsing {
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
        val response = JSONObject(request("/api/chat", body))
        JSONObject(response.getJSONObject("message").getString("content"))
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
        parsing {
            exchange("/api/chat", body) { input ->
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
                        if (part.optBoolean("done")) return@exchange
                    }
                }
                throw IOException("The answer ended too early")
            }
        }
    }

    private inline fun <T> parsing(block: () -> T): T = try {
        block()
    } catch (e: JSONException) {
        throw AiException(AiError.BAD_ANSWER, "Unexpected answer from Ollama", e)
    }

    private suspend fun request(path: String, body: JSONObject? = null): String =
        exchange(path, body) { it.readBytes().decodeToString() }

    /**
     * Sends [body], or only reads if it is null, and returns what [read] makes of the answer.
     * Cancelling closes the connection.
     */
    private suspend fun <T> exchange(
        path: String,
        body: JSONObject?,
        read: suspend (InputStream) -> T
    ): T = withContext(Dispatchers.IO) {
        val connection = URL(settings.address + path).openConnection() as HttpURLConnection
        // Reading blocks. Closing the connection stops it, and Ollama's work as well.
        val closer = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                connection.disconnect()
            }
        }
        try {
            connection.send(body)
            connection.inputStream.use { read(it) }
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            throw AiException(AiError.UNREACHABLE, "No answer from Ollama", e)
        } finally {
            closer.cancel()
        }
    }

    /** Throws if the answer is an error. */
    private fun HttpURLConnection.send(body: JSONObject?) {
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = READ_TIMEOUT_MS
        if (body != null) {
            val bytes = body.toString().toByteArray()
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setFixedLengthStreamingMode(bytes.size)
            outputStream.use { it.write(bytes) }
        }
        val status = responseCode
        if (status == HttpURLConnection.HTTP_OK) return
        val details = errorStream?.use { it.readBytes().decodeToString() }.orEmpty().take(500)
        val error = if (status == HttpURLConnection.HTTP_NOT_FOUND && body != null) {
            AiError.MODEL_NOT_FOUND
        } else {
            AiError.BAD_ANSWER
        }
        throw AiException(error, "Ollama answered with HTTP $status: $details")
    }
}
