package com.hypedmike.whatsapphelper.features.ai.data

import kotlinx.coroutines.flow.Flow
import org.json.JSONObject

/** An AI to chat with and ask about images. Any feature can use it without knowing who provides it. */
interface AiClient {
    /** The names of the available models that can look at images. Throws [AiException]. */
    suspend fun imageModels(): List<String>

    /**
     * Asks [question] about [jpeg] and returns the answer, which should follow [answerSchema],
     * a JSON schema. The model may not respect it, so check the values. Throws [AiException].
     */
    suspend fun askAboutImage(
        question: String,
        jpeg: ByteArray,
        answerSchema: JSONObject
    ): JSONObject

    /**
     * Continues the conversation in [messages], oldest first. Emits the answer piece by piece as
     * it is written. Fails with an [AiException].
     */
    fun chat(messages: List<ChatMessage>): Flow<String>
}

data class ChatMessage(val isFromUser: Boolean, val text: String)

/** The client for the AI the user set up. */
fun createAiClient(settings: AiSettings): AiClient = when (settings) {
    is AiSettings.Ollama -> OllamaClient(settings)
    is AiSettings.Gemini -> GeminiClient(settings)
    is AiSettings.Claude -> ClaudeClient(settings)
}

enum class AiError {
    /** There was no answer at all. */
    UNREACHABLE,
    MODEL_NOT_FOUND,

    /** The API key is wrong or may not be used. */
    ACCESS_DENIED,

    /** The account has no money left, or reached the limit the user set for it. */
    NO_CREDIT,

    /** Too many questions, or too many users. The same question may work later. */
    BUSY,

    /** The AI doesn't want to answer this question. Others may work. */
    REFUSED,

    /** There was an answer, but it can't be used. The next question may still work. */
    BAD_ANSWER
}

class AiException(val error: AiError, message: String, cause: Throwable? = null) :
    Exception(message, cause)
