package com.hypedmike.whatsapphelper.features.ai.data

import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.Base64
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

class GeminiClientTest {
    private var status = 200
    private var answer = ""
    private var uri = ""
    private var key: String? = null
    private var body = ""
    private lateinit var server: HttpServer
    private lateinit var client: GeminiClient

    @Before
    fun startServer() {
        server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/") { exchange ->
            uri = exchange.requestURI.toString()
            key = exchange.requestHeaders.getFirst("x-goog-api-key")
            body = exchange.requestBody.readBytes().decodeToString()
            val bytes = answer.toByteArray()
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        client = GeminiClient(
            AiSettings.Gemini("secret", "gemini-flash"),
            "http://${server.address.hostString}:${server.address.port}"
        )
    }

    @After
    fun stopServer() = server.stop(0)

    private fun ask(jpeg: ByteArray = byteArrayOf(1)): JSONObject = runBlocking {
        client.askAboutImage("What is it?", jpeg, JSONObject().put("type", "object"))
    }

    private fun chat(vararg texts: String): List<String> = runBlocking {
        client.chat(texts.mapIndexed { i, text -> ChatMessage(i % 2 == 0, text) }).toList()
    }

    private fun errorOf(block: () -> Unit): AiError =
        assertThrows(AiException::class.java) { block() }.error

    private fun piece(text: String, finishReason: String? = null): String {
        val finish = finishReason?.let { """, "finishReason": "$it"""" }.orEmpty()
        return """{"candidates": [{"content": {"role": "model", "parts": [""" +
            """{"text": "Hmm", "thought": true}, {"text": "$text"}]}$finish}]}"""
    }

    @Test
    fun sendsTheImageAndReadsTheAnswer() {
        answer = piece("""{\"people\": 2}""", "STOP")
        val jpeg = ByteArray(1000) { it.toByte() }

        assertEquals(2, ask(jpeg).getInt("people"))

        assertEquals("/v1beta/models/gemini-flash:generateContent", uri)
        assertEquals("secret", key)
        val sent = JSONObject(body)
        assertFalse(sent.getBoolean("store"))
        val config = sent.getJSONObject("generationConfig")
        assertEquals("application/json", config.getString("responseMimeType"))
        assertEquals("object", config.getJSONObject("responseJsonSchema").getString("type"))
        val parts = sent.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        val image = parts.getJSONObject(0).getJSONObject("inlineData")
        assertEquals("image/jpeg", image.getString("mimeType"))
        assertArrayEquals(jpeg, Base64.getDecoder().decode(image.getString("data")))
        assertEquals("What is it?", parts.getJSONObject(1).getString("text"))
    }

    @Test
    fun chatsWithTheWholeConversation() {
        answer = listOf(piece("Hel"), piece("lo"), piece("", "STOP"))
            .joinToString("") { "data: $it\r\n\r\n" }

        assertEquals(listOf("Hel", "lo"), chat("Hi", "Yes?", "Say hello"))

        assertEquals("/v1beta/models/gemini-flash:streamGenerateContent?alt=sse", uri)
        val contents = JSONObject(body).getJSONArray("contents")
        assertEquals(
            listOf("user" to "Hi", "model" to "Yes?", "user" to "Say hello"),
            (0 until contents.length()).map(contents::getJSONObject).map {
                it.getString("role") to
                    it.getJSONArray("parts").getJSONObject(0).getString("text")
            }
        )
    }

    @Test
    fun listsOnlyModelsThatAnswerQuestions() {
        fun model(name: String, method: String = "generateContent") =
            """{"name": "models/$name", "supportedGenerationMethods": ["$method"]}"""
        answer = """{"models": [${
            listOf(
                model("gemini-flash"), model("gemini-flash-image"), model("gemini-pro-tts"),
                model("gemini-embedding-1", "embedContent"), model("gemma-3")
            ).joinToString()
        }]}"""

        assertEquals(listOf("gemini-flash"), runBlocking { client.imageModels() })
        assertEquals("/v1beta/models?pageSize=1000", uri)
    }

    @Test
    fun reportsRefusals() {
        answer = """{"promptFeedback": {"blockReason": "SAFETY"}}"""
        assertEquals(AiError.REFUSED, errorOf { ask() })
        answer = """{"candidates": [{"finishReason": "SPII"}]}"""
        assertEquals(AiError.REFUSED, errorOf { ask() })
        answer = "data: $answer\n\n"
        assertEquals(AiError.REFUSED, errorOf { chat("Hi") })
    }

    @Test
    fun reportsAnAnswerThatEndsTooEarly() {
        answer = "data: ${piece("Hel")}\n\n"
        assertEquals(AiError.UNREACHABLE, errorOf { chat("Hi") })
        answer = piece("{", "MAX_TOKENS")
        assertEquals(AiError.BAD_ANSWER, errorOf { ask() })
        answer = "{}"
        assertEquals(AiError.BAD_ANSWER, errorOf { ask() })
    }

    @Test
    fun reportsErrors() {
        fun errorFor(status: Int, answer: String = ""): AiError {
            this.status = status
            this.answer = answer
            return errorOf { ask() }
        }
        // This is what Gemini really answers to a wrong key.
        val wrongKey = """{"error": {"code": 400, "details": [{"reason": "API_KEY_INVALID"}]}}"""
        assertEquals(AiError.ACCESS_DENIED, errorFor(400, wrongKey))
        assertEquals(AiError.ACCESS_DENIED, errorFor(403))
        assertEquals(AiError.MODEL_NOT_FOUND, errorFor(404))
        assertEquals(AiError.BUSY, errorFor(429))
        assertEquals(AiError.BUSY, errorFor(503))
        assertEquals(AiError.BAD_ANSWER, errorFor(400))
    }

    @Test
    fun doesNotShowTheKeyInLogs() {
        assertFalse("secret" in AiSettings.Gemini("secret", "gemini-flash").toString())
    }
}
