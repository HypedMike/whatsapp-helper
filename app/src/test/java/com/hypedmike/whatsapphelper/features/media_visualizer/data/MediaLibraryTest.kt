package com.hypedmike.whatsapphelper.features.media_visualizer.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaLibraryTest {
    private val rome = ZoneId.of("Europe/Rome")

    private fun file(name: String, type: MediaType, time: String) =
        MediaFile(documentId = name, name = name, type = type, lastModified = Instant.parse(time))

    @Test
    fun groupsByTypeAndDay_newestFirst() {
        val library = MediaLibrary(
            listOf(
                file("morning.jpg", MediaType.IMAGE, "2026-03-01T08:00:00Z"),
                file("newest.jpg", MediaType.IMAGE, "2026-03-02T08:00:00Z"),
                file("evening.jpg", MediaType.IMAGE, "2026-03-01T18:00:00Z"),
                file("clip.mp4", MediaType.VIDEO, "2026-03-01T09:00:00Z")
            ),
            rome
        )

        val days = library.days(MediaType.IMAGE)
        assertEquals(
            listOf(LocalDate.of(2026, 3, 2), LocalDate.of(2026, 3, 1)),
            days.map { it.date }
        )
        assertEquals(listOf("evening.jpg", "morning.jpg"), days[1].files.map { it.name })
        assertEquals(1, library.count(MediaType.VIDEO))
        assertEquals(0, library.count(MediaType.AUDIO))
    }

    @Test
    fun usesTheLocalDay() {
        val library = MediaLibrary(
            listOf(file("late.jpg", MediaType.IMAGE, "2026-03-01T23:30:00Z")),
            rome
        )
        assertEquals(LocalDate.of(2026, 3, 2), library.days(MediaType.IMAGE).single().date)
    }

    @Test
    fun recentKeepsSevenDaysCountingToday() {
        val library = MediaLibrary(
            listOf(
                file("today.jpg", MediaType.IMAGE, "2026-03-10T08:00:00Z"),
                file("today.opus", MediaType.AUDIO, "2026-03-10T09:00:00Z"),
                file("sixDaysAgo.jpg", MediaType.IMAGE, "2026-03-04T08:00:00Z"),
                file("sevenDaysAgo.jpg", MediaType.IMAGE, "2026-03-03T08:00:00Z")
            ),
            rome
        )
        val today = LocalDate.of(2026, 3, 10)

        assertEquals(
            listOf("today.jpg", "today.opus", "sixDaysAgo.jpg"),
            library.recentFiles(today).map { it.name }
        )
        val folders = library.recentFolders(today)
        assertEquals(listOf(today, LocalDate.of(2026, 3, 4)), folders.keys.toList())
        assertEquals(
            listOf(MediaType.AUDIO, MediaType.IMAGE),
            folders.getValue(today).map { it.type }
        )
    }

    @Test
    fun plusDoesNotDuplicateKnownFiles() {
        val known = file("a.jpg", MediaType.IMAGE, "2026-03-10T08:00:00Z")
        val new = file("b.jpg", MediaType.IMAGE, "2026-03-10T09:00:00Z")
        assertEquals(2, MediaLibrary(listOf(known), rome).plus(listOf(known, new)).allFiles.size)
    }

    @Test
    fun containsAllNoticesNewAndChangedFiles() {
        val known = file("a.jpg", MediaType.IMAGE, "2026-03-10T08:00:00Z")
        val library = MediaLibrary(listOf(known), rome)
        assertEquals(true, library.containsAll(listOf(known.copy())))
        assertEquals(false, library.containsAll(listOf(known, known.copy(documentId = "b.jpg"))))
        assertEquals(
            false,
            library.containsAll(listOf(known.copy(lastModified = known.lastModified.plusSeconds(1))))
        )
    }

    @Test
    fun recognisesMediaTypes() {
        assertEquals(MediaType.IMAGE, MediaType.of("image/jpeg", "a.jpg"))
        assertEquals(MediaType.VIDEO, MediaType.of("video/mp4", "a.mp4"))
        assertEquals(MediaType.AUDIO, MediaType.of("audio/mpeg", "a.mp3"))
        assertEquals(MediaType.AUDIO, MediaType.of("application/octet-stream", "PTT.OPUS"))
        assertNull(MediaType.of("application/pdf", "a.pdf"))
    }
}
