package com.hypedmike.whatsapphelper.features.media_cleaner.data

import com.hypedmike.whatsapphelper.features.ai.data.AiError
import com.hypedmike.whatsapphelper.features.ai.data.AiException
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PhotoScanTest {
    private val score = PhotoScore(coreMemory = 1, importance = 2, people = 3)
    private var waits = 0
    private val events = mutableListOf<ScanEvent>()

    private fun photo(id: Long) =
        Photo(id, "$id.jpg", Instant.ofEpochSecond(id), Instant.ofEpochSecond(id), size = 1)

    private fun error(error: AiError): Nothing = throw AiException(error, "")

    /** [rate] gets the id of the photo. */
    private fun scan(
        ids: LongRange,
        read: (Photo) -> Unit = {},
        rate: (Int) -> PhotoScore = { score }
    ) = runBlocking {
        scanPhotos(
            photos = ids.map(::photo),
            readPhoto = { read(it); byteArrayOf(it.id.toByte()) },
            ratePhoto = { rate(it.single().toInt()) },
            wait = { waits++ }
        ).collect { events += it }
    }

    private val scored get() = events.filterIsInstance<ScanEvent.Scored>().map { it.photo.id }
    private val skipped get() = events.filterIsInstance<ScanEvent.Skipped>().map { it.photo.id }

    @Test
    fun ratesEveryPhoto() {
        scan(1L..2L)
        assertEquals(
            listOf(
                ScanEvent.Started(photo(1)), ScanEvent.Scored(photo(1), score),
                ScanEvent.Started(photo(2)), ScanEvent.Scored(photo(2), score)
            ),
            events
        )
    }

    @Test
    fun skipsPhotosThatCannotBeReadOrRated() {
        scan(
            1L..6L,
            read = { if (it.id == 1L) throw IOException() },
            rate = { if (it == 3 || it == 4 || it == 6) error(AiError.BAD_ANSWER) else score }
        )
        assertEquals(listOf(2L, 5L), scored)
        assertEquals(listOf(1L, 3L, 4L, 6L), skipped)
    }

    @Test
    fun stops_whenNoAnswerCanBeUsed() {
        assertThrows(AiException::class.java) { scan(1L..9L, rate = { error(AiError.BAD_ANSWER) }) }
        assertEquals(listOf(1L, 2L), skipped)
    }

    @Test
    fun goesOn_whenTheAiRefusesPhotos() {
        scan(1L..5L, rate = { if (it < 5) error(AiError.REFUSED) else score })
        assertEquals(listOf(5L), scored)
        assertEquals(listOf(1L, 2L, 3L, 4L), skipped)
    }

    @Test
    fun triesAgain_whenTheAiIsBusy() {
        scan(1L..2L, rate = { if (it == 2 && waits < 3) error(AiError.BUSY) else score })
        assertEquals(listOf(1L, 2L), scored)
        assertEquals(3, events.count { it == ScanEvent.Waiting })
    }

    @Test
    fun stops_whenTheAiStaysBusy() {
        val e = assertThrows(AiException::class.java) {
            scan(1L..2L, rate = { error(AiError.BUSY) })
        }
        assertEquals(AiError.BUSY, e.error)
        assertEquals(4, waits)
        assertEquals(emptyList<Long>(), skipped)
    }

    @Test
    fun stopsAtOnce_whenTheAiCannotBeReached() {
        assertThrows(AiException::class.java) {
            scan(1L..9L, rate = { if (it == 2) error(AiError.UNREACHABLE) else score })
        }
        assertEquals(listOf(1L), scored)
        assertEquals(emptyList<Long>(), skipped)
    }
}
