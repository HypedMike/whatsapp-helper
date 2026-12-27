package com.hypedmike.whatsapphelper.features.audio_to_text.data

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/** Mono audio, with samples from -1 to 1. */
class AudioChunk(val samples: FloatArray, val sampleRate: Int)

/** Reads the audio formats that Android can play, including WhatsApp voice notes (.opus). */
class AudioDecoder(private val context: Context) {

    /** Emits the audio in small chunks, in order. Fails with an [IOException] if it can't be read. */
    fun decode(audio: Uri): Flow<AudioChunk> = flow {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, audio, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).mimeType.startsWith("audio/")
            } ?: throw IOException("There is no audio in $audio")
            extractor.selectTrack(track)

            val inputFormat = extractor.getTrackFormat(track)
            codec = MediaCodec.createDecoderByType(inputFormat.mimeType)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            var allRead = false
            var allDecoded = false
            while (!allDecoded) {
                currentCoroutineContext().ensureActive()
                if (!allRead) allRead = readInto(codec, extractor)

                val index = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                if (index < 0) continue
                val samples = codec.getOutputBuffer(index)!!
                samples.position(info.offset).limit(info.offset + info.size)
                val format = codec.getOutputFormat(index)
                val mono = samples.toMono(format)
                codec.releaseOutputBuffer(index, false)
                if (mono.isNotEmpty()) {
                    emit(AudioChunk(mono, format.getInteger(MediaFormat.KEY_SAMPLE_RATE)))
                }
                allDecoded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            }
        } catch (e: MediaCodec.CodecException) {
            throw IOException("Could not decode $audio", e)
        } finally {
            codec?.release()
            extractor.release()
        }
    }.flowOn(Dispatchers.IO)

    /** Gives the next part of the file to [codec]. Returns true once there is nothing left. */
    private fun readInto(codec: MediaCodec, extractor: MediaExtractor): Boolean {
        val index = codec.dequeueInputBuffer(TIMEOUT_US)
        if (index < 0) return false
        val size = extractor.readSampleData(codec.getInputBuffer(index)!!, 0)
        if (size < 0) {
            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            return true
        }
        codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
        extractor.advance()
        return false
    }

    /** Averages the channels. */
    private fun ByteBuffer.toMono(format: MediaFormat): FloatArray {
        val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        order(ByteOrder.nativeOrder())
        val encoding =
            format.getInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
        return when (encoding) {
            AudioFormat.ENCODING_PCM_16BIT -> {
                val pcm = asShortBuffer()
                FloatArray(pcm.remaining() / channels) {
                    var sum = 0f
                    repeat(channels) { sum += pcm.get() / 32768f }
                    sum / channels
                }
            }
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val pcm = asFloatBuffer()
                FloatArray(pcm.remaining() / channels) {
                    var sum = 0f
                    repeat(channels) { sum += pcm.get() }
                    sum / channels
                }
            }
            else -> throw IOException("Unsupported PCM encoding $encoding")
        }
    }

    private val MediaFormat.mimeType: String get() = getString(MediaFormat.KEY_MIME).orEmpty()

    private companion object {
        const val TIMEOUT_US = 10_000L
    }
}
