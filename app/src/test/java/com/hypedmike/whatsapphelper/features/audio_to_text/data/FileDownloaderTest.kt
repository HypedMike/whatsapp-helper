package com.hypedmike.whatsapphelper.features.audio_to_text.data

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileDownloaderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val content = ByteArray(3_000_000) { (it * 31 / 7).toByte() }
    private val sha256 = MessageDigest.getInstance("SHA-256").digest(content).toHexString()
    private val ranges = mutableListOf<String?>()
    private var supportsRanges = true
    private var status = 200
    private lateinit var server: HttpServer

    private val target get() = File(folder.root, "models/model.onnx")
    private val part get() = File(folder.root, "models/model.onnx.part")

    @Before
    fun startServer() {
        server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/") { exchange ->
            val range = exchange.requestHeaders.getFirst("Range")
            ranges += range
            val from = range?.takeIf { supportsRanges }
                ?.removePrefix("bytes=")?.removeSuffix("-")?.toInt()
            val body = content.copyOfRange(from ?: 0, content.size)
            exchange.sendResponseHeaders(if (from != null) 206 else status, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
    }

    @After
    fun stopServer() = server.stop(0)

    private fun download(sha256: String = this.sha256): List<Long> = runBlocking {
        val progress = mutableListOf<Long>()
        val url = "http://${server.address.hostString}:${server.address.port}/model.onnx"
        downloadFile(url, target, content.size.toLong(), sha256) { progress += it }
        progress
    }

    private fun savePart(bytes: ByteArray) {
        part.parentFile!!.mkdirs()
        part.writeBytes(bytes)
    }

    @Test
    fun downloadsTheFile() {
        val progress = download()

        assertArrayEquals(content, target.readBytes())
        assertFalse(part.exists())
        assertEquals(2, progress.size)
        assertEquals(progress.sorted(), progress)
    }

    @Test
    fun continuesAnInterruptedDownload() {
        savePart(content.copyOf(1_000_000))

        val progress = download()

        assertEquals(listOf<String?>("bytes=1000000-"), ranges)
        assertArrayEquals(content, target.readBytes())
        assertEquals(true, progress.first() > 1_000_000)
    }

    @Test
    fun startsOver_whenTheServerCannotContinue() {
        supportsRanges = false
        savePart(content.copyOf(1_000_000))

        download()

        assertArrayEquals(content, target.readBytes())
    }

    @Test
    fun doesNotDownloadAgain_whenOnlyTheCheckWasMissing() {
        savePart(content)

        download()

        assertEquals(emptyList<String?>(), ranges)
        assertArrayEquals(content, target.readBytes())
    }

    @Test
    fun rejectsAnUnexpectedFile() {
        assertThrows(IOException::class.java) { download(sha256 = "0".repeat(64)) }

        assertFalse(target.exists())
        assertFalse(part.exists())
    }

    @Test
    fun keepsThePart_whenTheServerFails() {
        supportsRanges = false
        status = 503
        savePart(content.copyOf(1_000_000))

        assertThrows(IOException::class.java) { download() }

        assertFalse(target.exists())
        assertEquals(1_000_000L, part.length())
    }
}
