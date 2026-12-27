package com.hypedmike.whatsapphelper.features.audio_to_text.data

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** A piece of mono audio, with samples from -1 to 1, that begins at [start] in the file. */
class AudioSegment(val start: Duration, val samples: FloatArray, val sampleRate: Int) {
    val end: Duration get() = start + (samples.size.toDouble() / sampleRate).seconds
}

/**
 * Splits audio into pieces that fit in Whisper's 30 second window.
 *
 * Each cut is made at the quietest moment between 20 and 29 seconds, so words are rarely split.
 * Only the current piece is kept in memory, however long the audio is.
 */
class SilenceSplitter(private val sampleRate: Int) {
    private val frameSize = sampleRate / FRAMES_PER_SECOND
    private val minSize = MIN_SECONDS * sampleRate
    private val buffer = FloatArray(MAX_SECONDS * sampleRate)
    private var buffered = 0
    private var bufferStart = 0L

    /** Returns the pieces completed by adding [samples], usually none. */
    fun add(samples: FloatArray): List<AudioSegment> = buildList {
        var added = 0
        while (added < samples.size) {
            if (buffered == buffer.size) add(cut(quietestPosition()))
            val count = minOf(samples.size - added, buffer.size - buffered)
            samples.copyInto(buffer, buffered, added, added + count)
            buffered += count
            added += count
        }
    }

    /** Returns the rest of the audio, or null if there is none. */
    fun finish(): AudioSegment? = if (buffered > 0) cut(buffered) else null

    private fun cut(size: Int): AudioSegment {
        val start = (bufferStart.toDouble() / sampleRate).seconds
        val segment = AudioSegment(start, buffer.copyOf(size), sampleRate)
        buffer.copyInto(buffer, 0, size, buffered)
        buffered -= size
        bufferStart += size
        return segment
    }

    /** The middle of the quietest frame that is allowed to be cut. */
    private fun quietestPosition(): Int {
        val quietest = (minSize..buffer.size - frameSize step frameSize).minBy { frame ->
            var energy = 0.0
            for (i in frame until frame + frameSize) energy += buffer[i] * buffer[i]
            energy
        }
        return quietest + frameSize / 2
    }

    private companion object {
        const val MIN_SECONDS = 20
        const val MAX_SECONDS = 29
        const val FRAMES_PER_SECOND = 10
    }
}
