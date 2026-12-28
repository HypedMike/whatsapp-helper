package com.hypedmike.whatsapphelper.features.messages_graveyard.data

import java.time.Duration
import java.time.Instant

/** What WhatsApp shows for a voice message, in the supported languages: "🎤 Voice message (0:12)". */
private val VOICE_MESSAGE_TEXT =
    Regex("""\P{L}*(?:voice message|messaggio vocale)\P{L}*""", RegexOption.IGNORE_CASE)

private val DURATION_TEXT = Regex("""(?:(\d+):)?(\d+):(\d{2})""")

/** How much earlier than its message a file can be, as the sender's clock may be ahead. */
private val MAX_EARLY = Duration.ofMinutes(1)

/** How long after its notification a voice message can still be downloaded by WhatsApp. */
private val MAX_LATE = Duration.ofMinutes(10)

/** WhatsApp only shows whole seconds. */
private const val DURATION_TOLERANCE_MS = 1500L

/** A saved message whose audio may have to be copied. */
data class VoiceMessage(
    val id: Long,
    val text: String,
    val sentAt: Instant,
    /** When its notification arrived. Much later than [sentAt] if the phone was offline. */
    val receivedAt: Instant
)

/** An audio file in WhatsApp's folder. */
data class VoiceFile(val documentId: String, val name: String, val lastModified: Instant)

fun isVoiceMessage(text: String): Boolean = VOICE_MESSAGE_TEXT.matches(text)

/** The duration in the text of a voice message, or null if it has none. */
fun voiceMessageDuration(text: String): Duration? {
    val (hours, minutes, seconds) = DURATION_TEXT.find(text)?.destructured ?: return null
    return Duration.ofHours(hours.toLongOrNull() ?: 0)
        .plusMinutes(minutes.toLong())
        .plusSeconds(seconds.toLong())
}

/**
 * Finds the file of [message] in [files], or null if it isn't there (yet).
 *
 * Neither the notification nor the file says which belongs to which. So this takes the first file
 * saved around the time the message arrived, as long as it has the right duration.
 */
fun findVoiceFile(
    message: VoiceMessage,
    files: List<VoiceFile>,
    durationOf: (VoiceFile) -> Duration?
): VoiceFile? {
    val earliest = message.sentAt - MAX_EARLY
    val latest = message.receivedAt + MAX_LATE
    val expected = voiceMessageDuration(message.text)
    return files
        .filter { it.lastModified in earliest..latest }
        // Files saved at the same time are numbered in order.
        .sortedWith(compareBy({ it.lastModified }, { it.name }))
        .firstOrNull { file ->
            if (expected == null) return@firstOrNull true
            val actual = durationOf(file) ?: return@firstOrNull false
            (actual - expected).abs().toMillis() <= DURATION_TOLERANCE_MS
        }
}
