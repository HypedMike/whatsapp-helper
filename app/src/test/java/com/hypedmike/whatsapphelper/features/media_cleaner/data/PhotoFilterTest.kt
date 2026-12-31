package com.hypedmike.whatsapphelper.features.media_cleaner.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoFilterTest {
    private fun score(coreMemory: Int = 0, importance: Int = 0, people: Int = 0) =
        PhotoScore(coreMemory, importance, people)

    @Test
    fun needsAllValuesToMatch() {
        val filter = PhotoFilter(coreMemory = 0..20, importance = 0..30, people = 0..1)

        assertTrue(filter.matches(score(coreMemory = 20, importance = 30, people = 1)))
        assertFalse(filter.matches(score(coreMemory = 21)))
        assertFalse(filter.matches(score(importance = 31)))
        assertFalse(filter.matches(score(people = 2)))
    }

    @Test
    fun theHighestNumberOfPeopleIncludesCrowds() {
        assertTrue(PhotoFilter(people = 5..10).matches(score(people = 50)))
        assertFalse(PhotoFilter(people = 5..9).matches(score(people = 50)))
    }

    @Test
    fun importantPhotosDoNotMatchByDefault() {
        assertFalse(PhotoFilter().matches(score(importance = 90)))
        assertFalse(PhotoFilter().matches(score(coreMemory = 90)))
    }

    @Test
    fun dateRangeIncludesBothDaysInTheTimeZoneOfThePhone() {
        val rome = ZoneId.of("Europe/Rome")
        val range = DateRange(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 2))
        fun isIncluded(takenAt: String) =
            range.contains(Photo(1, "", Instant.parse(takenAt), Instant.EPOCH, 0), rome)

        assertFalse(isIncluded("2026-06-30T21:59:59Z"))
        assertTrue(isIncluded("2026-06-30T22:00:00Z"))
        assertTrue(isIncluded("2026-07-02T21:59:59Z"))
        assertFalse(isIncluded("2026-07-02T22:00:00Z"))
    }

    @Test
    fun shrinksOnlyLargeImages() {
        assertEquals(1280 to 960, fitInto(4000, 3000, 1280))
        assertEquals(576 to 1280, fitInto(1080, 2400, 1280))
        assertEquals(800 to 600, fitInto(800, 600, 1280))
        assertEquals(1280 to 1, fitInto(20_000, 2, 1280))
    }

    @Test
    fun hashesTheWholeContent() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            "abc".byteInputStream().sha256()
        )
        val large = ByteArray(200_000)
        val changed = large.copyOf().also { it[199_999] = 1 }
        assertEquals(large.inputStream().sha256(), large.inputStream().sha256())
        assertNotEquals(large.inputStream().sha256(), changed.inputStream().sha256())
    }
}
