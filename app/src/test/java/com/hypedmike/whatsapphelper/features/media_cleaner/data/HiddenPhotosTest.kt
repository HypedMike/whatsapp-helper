package com.hypedmike.whatsapphelper.features.media_cleaner.data

import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaFile
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaType
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HiddenPhotosTest {
    private val media = "primary:Android/media/com.whatsapp/WhatsApp/Media"

    private fun file(path: String, type: MediaType = MediaType.IMAGE) = MediaFile(
        "$media/$path", path.substringAfterLast('/'), type, Instant.EPOCH, size = 5
    )

    private fun find(vararg files: MediaFile, visible: Set<String> = emptySet()) =
        findHiddenPhotos(files.toList(), visible) { "content://$it" }

    @Test
    fun leavesOutPhotosThatAreInTheGallery() {
        val visible = documentIdOf(
            "external_primary", "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/", "A.jpg"
        )
        val found = find(
            file("WhatsApp Images/a.jpg"),
            file("WhatsApp Images/Sent/a.jpg"),
            visible = setOf(visible)
        )
        assertEquals(
            listOf("content://$media/WhatsApp Images/Sent/a.jpg"),
            found.map { it.hiddenUri }
        )
        assertEquals(5L, found.single().size)
    }

    @Test
    fun recognisesPhotosOnAnSdCard() {
        assertEquals("1a2b-3c4d:dcim/a.jpg", documentIdOf("1a2b-3c4d", "DCIM/", "a.jpg"))
    }

    @Test
    fun leavesOutStickersAndOtherMedia() {
        val found = find(
            file("WhatsApp Stickers/sticker.webp"),
            file("WhatsApp Video/clip.mp4", MediaType.VIDEO),
            file("WhatsApp Images/a.jpg")
        )
        assertEquals(listOf("a.jpg"), found.map { it.name })
    }

    @Test
    fun givesEachFileItsOwnLastingId() {
        val (first, second) = find(file("WhatsApp Images/a.jpg"), file("WhatsApp Images/b.jpg"))
        assertNotEquals(first.id, second.id)
        assertEquals(first.id, find(file("WhatsApp Images/a.jpg")).single().id)
        // The gallery only uses positive ones.
        assertTrue(first.id < 0 && second.id < 0)
    }
}
