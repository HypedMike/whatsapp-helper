package com.hypedmike.whatsapphelper.features.messages_graveyard.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class VoiceMessagesTest {
    private val start = Instant.parse("2026-12-28T10:00:00Z")

    private fun message(text: String, sent: Long = 0, received: Long = sent) =
        VoiceMessage(1, text, start.plusSeconds(sent), start.plusSeconds(received))

    private fun file(name: String, second: Long) = VoiceFile(name, name, start.plusSeconds(second))

    @Test
    fun recognizesVoiceMessages() {
        assertTrue(isVoiceMessage("🎤 Voice message (0:12)"))
        assertTrue(isVoiceMessage("🎤 Messaggio vocale (1:02:03)"))
        assertTrue(isVoiceMessage("Voice message"))
        assertFalse(isVoiceMessage("Voice message me later"))
        assertFalse(isVoiceMessage("Did you get my voice message?"))
    }

    @Test
    fun readsDuration() {
        assertEquals(Duration.ofSeconds(12), voiceMessageDuration("🎤 Voice message (0:12)"))
        assertEquals(Duration.ofSeconds(3723), voiceMessageDuration("Messaggio vocale (1:02:03)"))
        assertNull(voiceMessageDuration("🎤 Voice message"))
    }

    @Test
    fun takesFirstFileInTheRightTime() {
        val files = listOf(file("late", 700), file("second", 5), file("first", 2), file("old", -90))
        val found = findVoiceFile(message("Voice message"), files) { null }
        assertEquals("first", found?.name)
    }

    @Test
    fun skipsFilesWithAnotherDuration() {
        val files = listOf(file("other chat", 1), file("right", 3))
        val durations = mapOf("other chat" to 40_000L, "right" to 12_700L)
        val found = findVoiceFile(message("Voice message (0:12)"), files) {
            Duration.ofMillis(durations.getValue(it.name))
        }
        assertEquals("right", found?.name)
    }

    @Test
    fun findsNothing_ifNoFileFits() {
        val files = listOf(file("other chat", 1))
        assertNull(findVoiceFile(message("Voice message (0:12)"), files) { Duration.ofSeconds(40) })
        assertNull(findVoiceFile(message("Voice message (0:12)"), files) { null })
    }

    @Test
    fun findsFile_ifThePhoneWasOffline() {
        val files = listOf(file("downloaded later", 7205))
        val offline = message("Voice message", sent = 0, received = 7200)
        assertEquals("downloaded later", findVoiceFile(offline, files) { null }?.name)
    }
}
