package com.hypedmike.whatsapphelper.features.ai.data

import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OllamaClientTest {
    private var status = 200
    private var answer = ""
    private var path = ""
    private var body = ""
    private val received = CountDownLatch(1)
    private val executor = Executors.newCachedThreadPool()
    private lateinit var server: HttpServer

    private val client by lazy {
        OllamaClient(
            AiSettings.Ollama("http://${server.address.hostString}:${server.address.port}", "gemma3")
        )
    }

    @Before
    fun startServer() {
        server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.executor = executor
        server.createContext("/") { exchange ->
            path = exchange.requestURI.path
            body = exchange.requestBody.readBytes().decodeToString()
            received.countDown()
            if (path == "/hang/api/chat") Thread.sleep(20_000)
            val bytes = answer.toByteArray()
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
    }

    @After
    fun stopServer() {
        server.stop(0)
        executor.shutdownNow()
    }

    private fun ask(jpeg: ByteArray = byteArrayOf(1, 2, 3)): JSONObject = runBlocking {
        client.askAboutImage("What is it?", jpeg, JSONObject().put("type", "object"))
    }

    private fun errorOf(block: () -> Unit): AiError =
        assertThrows(AiException::class.java) { block() }.error

    @Test
    fun sendsTheImageAndReadsTheAnswer() {
        answer = """{"message": {"role": "assistant", "content": "{\"people\": 2}"}, "done": true}"""
        val jpeg = ByteArray(1000) { it.toByte() }

        assertEquals(2, ask(jpeg).getInt("people"))

        assertEquals("/api/chat", path)
        val sent = JSONObject(body)
        assertEquals("gemma3", sent.getString("model"))
        assertEquals("object", sent.getJSONObject("format").getString("type"))
        assertFalse(sent.getBoolean("stream"))
        assertFalse(sent.getBoolean("think"))
        val message = sent.getJSONArray("messages").getJSONObject(0)
        assertEquals("What is it?", message.getString("content"))
        assertArrayEquals(
            jpeg, Base64.getDecoder().decode(message.getJSONArray("images").getString(0))
        )
    }

    @Test
    fun listsOnlyLocalModelsThatCanSee() {
        answer = """
            {"models": [
                {"name": "gemma3:4b", "capabilities": ["completion", "vision"]},
                {"name": "llama3", "capabilities": ["completion"]},
                {"name": "big:cloud", "remote_model": "big", "capabilities": ["vision"]},
                {"name": "llava"}
            ]}
        """
        // The last one is what older versions of Ollama answer.
        assertEquals(listOf("gemma3:4b", "llava"), runBlocking { client.imageModels() })
        assertEquals("/api/tags", path)
    }

    private fun chat(vararg texts: String): List<String> = runBlocking {
        client.chat(texts.mapIndexed { i, text -> ChatMessage(i % 2 == 0, text) }).toList()
    }

    private fun piece(text: String, done: Boolean = false) =
        """{"message": {"role": "assistant", "content": "$text"}, "done": $done}"""

    @Test
    fun chatsWithTheWholeConversation() {
        answer = listOf(piece("Hel"), piece("lo"), piece("", done = true)).joinToString("\n")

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
    fun reportsAChatAnswerThatFailsHalfway() {
        answer = piece("Hel") + "\n" + """{"error": "out of memory"}"""
        assertEquals(AiError.BAD_ANSWER, errorOf { chat("Hi") })
        answer = piece("Hel")
        assertEquals(AiError.UNREACHABLE, errorOf { chat("Hi") })
        status = 404
        assertEquals(AiError.MODEL_NOT_FOUND, errorOf { chat("Hi") })
    }

    @Test
    fun reportsAMissingModel() {
        status = 404
        answer = """{"error": "model 'gemma3' not found"}"""
        assertEquals(AiError.MODEL_NOT_FOUND, errorOf { ask() })
    }

    @Test
    fun reportsAnswersThatCannotBeUsed() {
        answer = """{"message": {"content": "It is a cat"}}"""
        assertEquals(AiError.BAD_ANSWER, errorOf { ask() })
        answer = "<html>"
        assertEquals(AiError.BAD_ANSWER, errorOf { ask() })
        status = 500
        assertEquals(AiError.BAD_ANSWER, errorOf { ask() })
    }

    @Test
    fun reportsWhenNothingAnswers() {
        val address = client // Knows the port before it is closed.
        server.stop(0)
        assertEquals(AiError.UNREACHABLE, errorOf { runBlocking { address.imageModels() } })
    }

    @Test
    fun stopsWaiting_whenCancelled() = runBlocking {
        val hanging = OllamaClient(
            AiSettings.Ollama("http://${server.address.hostString}:${server.address.port}/hang", "gemma3")
        )
        val job = launch(Dispatchers.Default) {
            hanging.askAboutImage("What is it?", byteArrayOf(1), JSONObject())
        }
        assertTrue(received.await(5, TimeUnit.SECONDS))

        withTimeout(5_000) { job.cancelAndJoin() }

        assertTrue(job.isCancelled)
    }
}
