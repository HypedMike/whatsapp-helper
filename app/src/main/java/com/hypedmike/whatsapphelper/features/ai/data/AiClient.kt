package com.hypedmike.whatsapphelper.features.ai.data

import org.json.JSONObject

/** An AI that can be asked about images. Any feature can use it without knowing who provides it. */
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
}

/** The client for the AI the user set up. To support another provider, choose it here. */
fun createAiClient(settings: AiSettings): AiClient = OllamaClient(settings)

enum class AiError {
    /** There was no answer at all. */
    UNREACHABLE,
    MODEL_NOT_FOUND,

    /** There was an answer, but it can't be used. The next question may still work. */
    BAD_ANSWER
}

class AiException(val error: AiError, message: String, cause: Throwable? = null) :
    Exception(message, cause)
