package com.hypedmike.whatsapphelper.features.ai.data

import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

private const val CONNECT_TIMEOUT_MS = 10_000

// The first answer of a local AI takes long, because its model has to be loaded first.
private const val READ_TIMEOUT_MS = 300_000

/**
 * Sends [body], or only reads if it is null, and returns what [read] makes of the answer. If the
 * server reports an error, [errorOf] tells which one from its status and answer.
 * Cancelling closes the connection. Throws [AiException].
 */
internal suspend fun <T> exchange(
    url: String,
    body: JSONObject?,
    headers: Map<String, String> = emptyMap(),
    errorOf: (status: Int, answer: String) -> AiError,
    read: suspend (InputStream) -> T
): T = withContext(Dispatchers.IO) {
    val connection = URL(url).openConnection() as HttpURLConnection
    // Reading blocks. Closing the connection stops it, and the work of a local AI as well.
    val closer = launch(start = CoroutineStart.UNDISPATCHED) {
        try {
            awaitCancellation()
        } finally {
            connection.disconnect()
        }
    }
    try {
        headers.forEach(connection::setRequestProperty)
        connection.send(body)
        val status = connection.responseCode
        if (status != HttpURLConnection.HTTP_OK) {
            val answer = connection.errorStream?.use { it.readBytes().decodeToString() }.orEmpty()
            throw AiException(
                errorOf(status, answer),
                "The AI answered with HTTP $status: ${answer.take(500)}"
            )
        }
        connection.inputStream.use { read(it) }
    } catch (e: IOException) {
        currentCoroutineContext().ensureActive()
        throw AiException(AiError.UNREACHABLE, "No answer from the AI", e)
    } catch (e: JSONException) {
        throw AiException(AiError.BAD_ANSWER, "Unexpected answer from the AI", e)
    } finally {
        closer.cancel()
    }
}

private fun HttpURLConnection.send(body: JSONObject?) {
    connectTimeout = CONNECT_TIMEOUT_MS
    readTimeout = READ_TIMEOUT_MS
    if (body == null) return
    val bytes = body.toString().toByteArray()
    requestMethod = "POST"
    doOutput = true
    setRequestProperty("Content-Type", "application/json")
    setFixedLengthStreamingMode(bytes.size)
    outputStream.use { it.write(bytes) }
}

internal fun InputStream.readJson(): JSONObject = JSONObject(readBytes().decodeToString())
