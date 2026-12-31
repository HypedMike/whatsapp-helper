package com.hypedmike.whatsapphelper.features.media_visualizer.data

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaScannerTest {
    private var now = Instant.parse("2026-03-10T12:00:00Z")
    private val directory = FakeDirectory()
    private val scanner = MediaScanner(directory) { now }

    /** Document ids are paths. */
    private class FakeDirectory : MediaDirectory {
        override val rootId = "Media"
        val entries = linkedMapOf<String, DirectoryEntry>()
        val foldersRead = mutableListOf<String>()

        override fun children(folderId: String): List<DirectoryEntry> {
            foldersRead += folderId
            return entries.values.filter { it.documentId.substringBeforeLast('/', "") == folderId }
        }

        override fun entry(documentId: String) = entries[documentId]
    }

    private fun add(path: String, age: Duration, mimeType: String) {
        directory.entries[path] = DirectoryEntry(
            path, path.substringAfterLast('/'), mimeType, (now - age).toEpochMilli()
        )
    }

    private fun folder(path: String, age: Duration) =
        add(path, age, "vnd.android.document/directory")

    private fun image(path: String, age: Duration) = add(path, age, "image/jpeg")
    private fun audio(path: String, age: Duration) = add(path, age, "audio/ogg")

    private fun scan(): Set<String> = runBlocking {
        directory.foldersRead.clear()
        scanner.scan().last().map { it.name }.toSet()
    }

    private fun addWhatsappFolders() {
        folder("Media", Duration.ofDays(300))
        folder("Media/WhatsApp Video", Duration.ofDays(2))
        folder("Media/WhatsApp Images", Duration.ofMinutes(1))
        folder("Media/WhatsApp Voice Notes", Duration.ofDays(3))
        folder("Media/WhatsApp Voice Notes/202601", Duration.ofDays(60))
        folder("Media/WhatsApp Voice Notes/202611", Duration.ofMinutes(5))
        audio("Media/WhatsApp Voice Notes/202601/old.opus", Duration.ofDays(60))
        audio("Media/WhatsApp Voice Notes/202611/new.opus", Duration.ofMinutes(5))
        repeat(20) { image("Media/WhatsApp Images/$it.jpg", Duration.ofMinutes(1)) }
    }

    @Test
    fun readsRecentAudioFirst_thenTheLatestFolders() {
        addWhatsappFolders()
        scan()
        assertEquals(
            listOf(
                "Media",
                "Media/WhatsApp Voice Notes",
                "Media/WhatsApp Voice Notes/202611",
                "Media/WhatsApp Images",
                "Media/WhatsApp Video",
                "Media/WhatsApp Voice Notes/202601"
            ),
            directory.foldersRead
        )
    }

    @Test
    fun emitsNewAudioBeforeReadingOtherFolders() = runBlocking {
        addWhatsappFolders()
        val firstFound = scanner.scan().toList().first { it.isNotEmpty() }
        assertEquals(listOf("new.opus"), firstFound.map { it.name })
    }

    @Test
    fun onlyReadsChangedFoldersAgain() {
        addWhatsappFolders()
        val before = scan()

        now += Duration.ofMinutes(10)
        audio("Media/WhatsApp Voice Notes/202611/newer.opus", Duration.ZERO)
        folder("Media/WhatsApp Voice Notes/202611", Duration.ZERO)

        assertEquals(before + "newer.opus", scan())
        assertEquals(
            listOf(
                "Media",
                "Media/WhatsApp Voice Notes",
                "Media/WhatsApp Voice Notes/202611"
            ),
            directory.foldersRead
        )
    }

    @Test
    fun findsChangesInSubfoldersOfUnchangedFolders() {
        addWhatsappFolders()
        folder("Media/WhatsApp Images/Sent", Duration.ofDays(1))
        val before = scan()

        now += Duration.ofMinutes(10)
        image("Media/WhatsApp Images/Sent/sent.jpg", Duration.ZERO)
        folder("Media/WhatsApp Images/Sent", Duration.ZERO)

        assertEquals(before + "sent.jpg", scan())
        assertEquals(false, "Media/WhatsApp Images" in directory.foldersRead)
    }

    @Test
    fun forgetsDeletedFiles() {
        addWhatsappFolders()
        val before = scan()

        now += Duration.ofMinutes(10)
        directory.entries.remove("Media/WhatsApp Voice Notes/202611/new.opus")
        folder("Media/WhatsApp Voice Notes/202611", Duration.ZERO)

        assertEquals(before - "new.opus", scan())
    }

    @Test
    fun readsFoldersAgainThatHadJustChangedOrHaveNoDate() {
        folder("Media", Duration.ofDays(1))
        folder("Media/Just changed", Duration.ofSeconds(1))
        add("Media/No date", Duration.between(Instant.EPOCH, now), "vnd.android.document/directory")
        scan()

        image("Media/Just changed/a.jpg", Duration.ZERO)
        image("Media/No date/b.jpg", Duration.ZERO)
        assertEquals(setOf("a.jpg", "b.jpg"), scan())
    }

    @Test
    fun skipsHiddenEntries() {
        folder("Media", Duration.ofDays(1))
        folder("Media/.Statuses", Duration.ofDays(1))
        image("Media/.Statuses/status.jpg", Duration.ofDays(1))
        image("Media/.thumbnail.jpg", Duration.ofDays(1))
        assertEquals(emptySet<String>(), scan())
    }
}
