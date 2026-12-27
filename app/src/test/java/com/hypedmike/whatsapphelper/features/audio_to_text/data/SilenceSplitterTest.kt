package com.hypedmike.whatsapphelper.features.audio_to_text.data

import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SilenceSplitterTest {
    private val rate = 1000

    private fun split(audio: FloatArray, chunkSize: Int): List<AudioSegment> {
        val splitter = SilenceSplitter(rate)
        val complete = audio.toList().chunked(chunkSize).flatMap { splitter.add(it.toFloatArray()) }
        return complete + listOfNotNull(splitter.finish())
    }

    @Test
    fun keepsShortAudioWhole() {
        val segments = split(FloatArray(29 * rate) { 0.5f }, chunkSize = 960)

        assertEquals(1, segments.size)
        assertEquals(0.seconds, segments[0].start)
        assertEquals(29.seconds, segments[0].end)
    }

    @Test
    fun cutsAtTheQuietestMoment() {
        // Also quiet at 10 s, but cutting there would make the segment too short.
        val audio = FloatArray(40 * rate) { i ->
            if (i in 10_000 until 10_100 || i in 23_000 until 23_100) 0f else 0.5f
        }

        val segments = split(audio, chunkSize = 960)

        assertEquals(listOf(0.seconds, 23.05.seconds), segments.map { it.start })
        assertEquals(40.seconds, segments.last().end)
    }

    @Test
    fun losesNoAudio_whateverTheChunkSize() {
        val audio = FloatArray(100 * rate + 7) { i -> (i * 31 % 1000) / 1000f }

        for (chunkSize in listOf(1, 960, 70 * rate, audio.size)) {
            val segments = split(audio, chunkSize)
            val joined = segments.flatMap { it.samples.toList() }.toFloatArray()
            assertArrayEquals(audio, joined, 0f)
            assertTrue(segments.all { it.samples.size <= 29 * rate })
        }
    }

    @Test
    fun returnsNothingWithoutAudio() {
        assertNull(SilenceSplitter(rate).finish())
    }
}
