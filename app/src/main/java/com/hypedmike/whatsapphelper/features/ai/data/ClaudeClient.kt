package com.hypedmike.whatsapphelper.features.ai.data

import java.io.IOException
import java.io.InputStream
import java.util.Base64
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import org.json.JSONArray
import org.json.JSONObject

private const val CLAUDE_ADDRESS = "https://api.anthropic.com"
private const val API_VERSION = "2026-10-21"

// These include what the model thinks before it answers, so leave enough room.
private const val MAX_IMAGE_ANSWER_TOKENS = 4_000
private const val MAX_CHAT_ANSWER_TOKENS = 16_000

// What a model needs for askAboutImage.
private val IMAGE_CAPABILITIES = listOf("image_input", "structured_outputs", "effort")

// Parts of a JSON schema that Claude rejects.
private val UNSUPPORTED_LIMITS = listOf("minimum", "maximum")

/** Uses Anthropic's [Claude API](https://platform.claude.com/docs/en/api/overview). */
class ClaudeClient(
    private val settings: AiSettings.Claude,
    private val address: String = CLAUDE_ADDRESS
) : AiClient {

    override suspend fun imageModels(): List<String> = request("models?limit=1000") { input ->
        val models = input.readJson().getJSONArray("data")
        (0 until models.length()).map(models::getJSONObject)
            .filter { model ->
                // May be missing. Then the user has to know what the model can do.
                val capabilities = model.optJSONObject("capabilities") ?: return@filter true
                IMAGE_CAPABILITIES.all {
                    capabilities.optJSONObject(it)?.optBoolean("supported") == true
                }
            }
            .map { it.getString("id") }
    }

    override suspend fun askAboutImage(
        question: String,
        jpeg: ByteArray,
        answerSchema: JSONObject
    ): JSONObject {
        val source = JSONObject()
            .put("type", "base64")
            .put("media_type", "image/jpeg")
            .put("data", Base64.getEncoder().encodeToString(jpeg))
        val content = JSONArray()
            .put(JSONObject().put("type", "image").put("source", source))
            .put(JSONObject().put("type", "text").put("text", question))
        val format = JSONObject()
            .put("type", "json_schema")
            .put("schema", answerSchema.toClaudeSchema())
        val body = JSONObject()
            .put("model", settings.model)
            .put("max_tokens", MAX_IMAGE_ANSWER_TOKENS)
            .put("messages", JSONArray().put(message("user", content)))
            // A short answer about one image needs little thinking, which costs time and money.
            .put("output_config", JSONObject().put("effort", "low").put("format", format))
        return request("messages", body) { input ->
            val answer = input.readJson()
            val stopReason = answer.optString("stop_reason")
            checkNotRefused(stopReason)
            // Otherwise the answer may be cut off or not follow the schema.
            if (stopReason != "end_turn") {
                throw AiException(AiError.BAD_ANSWER, "Stopped: $stopReason")
            }
            val blocks = answer.getJSONArray("content")
            // Others hold what the model was thinking.
            val text = (0 until blocks.length()).map(blocks::getJSONObject)
                .filter { it.optString("type") == "text" }
                .joinToString("") { it.getString("text") }
            JSONObject(text)
        }
    }

    override fun chat(messages: List<ChatMessage>): Flow<String> = channelFlow {
        val history = JSONArray()
        for (message in messages) {
            history.put(message(if (message.isFromUser) "user" else "assistant", message.text))
        }
        val body = JSONObject()
            .put("model", settings.model)
            .put("max_tokens", MAX_CHAT_ANSWER_TOKENS)
            .put("messages", history)
            .put("stream", true)
        request("messages", body) { input ->
            // Lines starting with "data:" have an event, for example the next piece of the answer.
            input.bufferedReader().useLines { lines ->
                for (line in lines) {
                    if (!line.startsWith("data:")) continue
                    val event = JSONObject(line.removePrefix("data:"))
                    when (event.optString("type")) {
                        "content_block_delta" -> {
                            // Missing in pieces of what the model is thinking.
                            val text = event.getJSONObject("delta").optString("text")
                            if (text.isNotEmpty()) send(text)
                        }
                        "message_delta" ->
                            checkNotRefused(event.getJSONObject("delta").optString("stop_reason"))
                        "message_stop" -> return@request
                        "error" -> {
                            val type = event.getJSONObject("error").optString("type")
                            throw AiException(
                                if (type == "overloaded_error") {
                                    AiError.BUSY
                                } else {
                                    AiError.BAD_ANSWER
                                },
                                "The answer stopped: $type"
                            )
                        }
                    }
                }
            }
            throw IOException("The answer ended too early")
        }
    }

    /** [content] is a text or a list of blocks. */
    private fun message(role: String, content: Any): JSONObject =
        JSONObject().put("role", role).put("content", content)

    private fun checkNotRefused(stopReason: String) {
        if (stopReason == "refusal") throw AiException(AiError.REFUSED, "Claude refused")
    }

    private suspend fun <T> request(
        path: String,
        body: JSONObject? = null,
        read: suspend (InputStream) -> T
    ): T = exchange(
        url = "$address/v1/$path",
        body = body,
        headers = mapOf("x-api-key" to settings.apiKey, "anthropic-version" to API_VERSION),
        errorOf = { status, answer ->
            when {
                // Trying again only helps after the user has paid or raised the limit.
                status == 402 || "enforced_spend_limit_reached" in answer -> AiError.NO_CREDIT
                status == 401 || status == 403 -> AiError.ACCESS_DENIED
                status == 404 -> AiError.MODEL_NOT_FOUND
                status == 429 || status >= 500 -> AiError.BUSY
                else -> AiError.BAD_ANSWER
            }
        },
        read = read
    )
}

/** A copy without the limits Claude doesn't support, and with what it requires instead. */
private fun JSONObject.toClaudeSchema(): JSONObject {
    val schema = JSONObject(toString())
    UNSUPPORTED_LIMITS.forEach(schema::remove)
    if (schema.optString("type") == "object") schema.put("additionalProperties", false)
    schema.optJSONObject("properties")?.let { properties ->
        for (name in properties.keys().asSequence().toList()) {
            properties.put(name, properties.getJSONObject(name).toClaudeSchema())
        }
    }
    schema.optJSONObject("items")?.let { schema.put("items", it.toClaudeSchema()) }
    return schema
}
