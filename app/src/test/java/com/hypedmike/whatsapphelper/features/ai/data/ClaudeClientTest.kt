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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ClaudeClientTest {
    private val schema = JSONObject(
        """{"type": "object", "properties": {"people": {"type": "integer", "minimum": 0,
            "maximum": 9}}, "required": ["people"]}"""
    )
    private var status = 200
    private var answer = ""
    private var uri = ""
    private var key: String? = null
    private var body = ""
    private lateinit var server: HttpServer
    private lateinit var client: ClaudeClient

    @Before
    fun startServer() {
        server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/") { exchange ->
            uri = exchange.requestURI.toString()
            key = exchange.requestHeaders.getFirst("x-api-key")
            body = exchange.requestBody.readBytes().decodeToString()
            val bytes = answer.toByteArray()
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        client = ClaudeClient(
            AiSettings.Claude("secret", "claude-haiku-5-5"),
            "http://${server.address.hostString}:${server.address.port}"
        )
    }

    @After
    fun stopServer() = server.stop(0)

    private fun ask(jpeg: ByteArray = byteArrayOf(1)): JSONObject = runBlocking {
        client.askAboutImage("What is it?", jpeg, schema)
    }

    private fun chat(vararg texts: String): List<String> = runBlocking {
        client.chat(texts.mapIndexed { i, text -> ChatMessage(i % 2 == 0, text) }).toList()
    }

    private fun errorOf(block: () -> Unit): AiError =
        assertThrows(AiException::class.java) { block() }.error

    private fun message(text: String, stopReason: String = "end_turn") =
        """{"content": [{"type": "thinking", "thinking": "", "signature": "x"},
            {"type": "text", "text": "$text"}], "stop_reason": "$stopReason"}"""

    private fun events(vararg events: String) =
        events.joinToString("") { "event: something\ndata: $it\n\n" }

    private fun delta(type: String, text: String) =
        """{"type": "content_block_delta", "delta": {"type": "${type}_delta", "$type": "$text"}}"""

    private fun end(stopReason: String) =
        """{"type": "message_delta", "delta": {"stop_reason": "$stopReason"}}"""

    @Test
    fun sendsTheImageAndReadsTheAnswer() {
        answer = message("""{\"people\": 2}""")
        val jpeg = ByteArray(1000) { it.toByte() }

        assertEquals(2, ask(jpeg).getInt("people"))

        assertEquals("/v1/messages", uri)
        assertEquals("secret", key)
        val sent = JSONObject(body)
        assertEquals("claude-haiku-5-5", sent.getString("model"))
        val content = sent.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        val source = content.getJSONObject(0).getJSONObject("source")
        assertEquals("image/jpeg", source.getString("media_type"))
        assertArrayEquals(jpeg, Base64.getDecoder().decode(source.getString("data")))
        assertEquals("What is it?", content.getJSONObject(1).getString("text"))
    }

    @Test
    fun sendsOnlyWhatClaudeSupportsInASchema() {
        answer = message("{}")
        ask()
        val sent = JSONObject(body).getJSONObject("output_config").getJSONObject("format")
        assertEquals("json_schema", sent.getString("type"))
        val sentSchema = sent.getJSONObject("schema")
        assertFalse(sentSchema.getBoolean("additionalProperties"))
        assertEquals("people", sentSchema.getJSONArray("required").getString(0))
        assertEquals(
            """{"type":"integer"}""",
            sentSchema.getJSONObject("properties").getJSONObject("people").toString()
        )
        // The caller's schema stays as it was.
        assertTrue("minimum" in schema.toString())
    }

    @Test
    fun chatsWithTheWholeConversation() {
        answer = events(
            """{"type": "message_start", "message": {}}""", """{"type": "ping"}""",
            delta("thinking", "Hmm"), delta("text", "Hel"), delta("text", "lo"),
            end("end_turn"), """{"type": "message_stop"}"""
        )

        assertEquals(listOf("Hel", "lo"), chat("Hi", "Yes?", "Say hello"))

        val sent = JSONObject(body)
        assertTrue(sent.getBoolean("stream"))
        val messages = sent.getJSONArray("messages")
        assertEquals(
            listOf("user" to "Hi", "assistant" to "Yes?", "user" to "Say hello"),
            (0 until messages.length()).map(messages::getJSONObject)
                .map { it.getString("role") to it.getString("content") }
        )
    }

    @Test
    fun listsOnlyModelsThatCanRateImages() {
        fun model(id: String, hasEffort: Boolean) = """{"id": "$id", "capabilities": {
            "image_input": {"supported": true}, "structured_outputs": {"supported": true},
            "effort": {"supported": $hasEffort}}}"""
        answer = """{"data": [${model("new", true)}, ${model("old", false)}, {"id": "unknown"}]}"""

        assertEquals(listOf("new", "unknown"), runBlocking { client.imageModels() })
        assertEquals("/v1/models?limit=1000", uri)
    }

    @Test
    fun reportsAnswersThatCannotBeUsed() {
        answer = message("", "refusal")
        assertEquals(AiError.REFUSED, errorOf { ask() })
        answer = events(end("refusal"), """{"type": "message_stop"}""")
        assertEquals(AiError.REFUSED, errorOf { chat("Hi") })
        for (reason in listOf("max_tokens", "schema_enforcement_failed")) {
            answer = message("""{\"people\": 2}""", reason)
            assertEquals(AiError.BAD_ANSWER, errorOf { ask() })
        }
        answer = events(delta("text", "Hel"))
        assertEquals(AiError.UNREACHABLE, errorOf { chat("Hi") })
        answer = events("""{"type": "error", "error": {"type": "overloaded_error"}}""")
        assertEquals(AiError.BUSY, errorOf { chat("Hi") })
    }

    @Test
    fun reportsErrors() {
        fun errorFor(status: Int, answer: String = ""): AiError {
            this.status = status
            this.answer = answer
            return errorOf { ask() }
        }
        assertEquals(AiError.ACCESS_DENIED, errorFor(401))
        assertEquals(AiError.NO_CREDIT, errorFor(402))
        assertEquals(AiError.MODEL_NOT_FOUND, errorFor(404))
        assertEquals(AiError.BUSY, errorFor(429))
        val spent = """{"error": {"details": {"error_code": "enforced_spend_limit_reached"}}}"""
        assertEquals(AiError.NO_CREDIT, errorFor(429, spent))
        assertEquals(AiError.BUSY, errorFor(529))
        assertEquals(AiError.BAD_ANSWER, errorFor(400))
    }

    @Test
    fun doesNotShowTheKeyInLogs() {
        assertFalse("secret" in AiSettings.Claude("secret", "claude-haiku-5-5").toString())
    }
}
