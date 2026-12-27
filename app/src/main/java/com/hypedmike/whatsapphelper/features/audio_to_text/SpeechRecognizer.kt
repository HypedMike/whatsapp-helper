package com.hypedmike.whatsapphelper.features.audio_to_text

import com.hypedmike.whatsapphelper.features.audio_to_text.data.AudioSegment
import com.hypedmike.whatsapphelper.features.audio_to_text.data.ModelFile
import com.hypedmike.whatsapphelper.features.audio_to_text.data.ModelSource
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig

/** A model loaded into memory. Not safe to use from two threads at once, or after [release]. */
internal interface SpeechRecognizer {
    /** Returns what is said in [segment], or an empty string. Blocks the current thread. */
    fun textOf(segment: AudioSegment): String

    fun release()

    companion object {
        /** All files must exist: otherwise the native code closes the app. */
        fun load(source: ModelSource, pathOf: (ModelFile) -> String): SpeechRecognizer =
            when (source) {
                is ModelSource.Kroko -> KrokoRecognizer(source, pathOf)
                is ModelSource.Whisper -> WhisperRecognizer(source, pathOf)
            }
    }
}

// More would also use the phone's slow cores, which hold back the fast ones.
private const val MAX_THREADS = 4

private val threadCount: Int
    get() = Runtime.getRuntime().availableProcessors().coerceIn(1, MAX_THREADS)

private class WhisperRecognizer(
    source: ModelSource.Whisper,
    pathOf: (ModelFile) -> String
) : SpeechRecognizer {
    private val recognizer = OfflineRecognizer(
        config = OfflineRecognizerConfig(
            modelConfig = OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = pathOf(source.encoder),
                    decoder = pathOf(source.decoder),
                    language = "", // Found out from the audio.
                    task = "transcribe"
                ),
                tokens = pathOf(source.tokens),
                modelType = "whisper",
                numThreads = threadCount
            )
        )
    )

    override fun textOf(segment: AudioSegment): String {
        val stream = recognizer.createStream()
        try {
            // Also converts the audio to the sample rate that the model expects.
            stream.acceptWaveform(segment.samples, segment.sampleRate)
            recognizer.decode(stream)
            return recognizer.getResult(stream).text.trim()
        } finally {
            stream.release()
        }
    }

    override fun release() = recognizer.release()
}

private class KrokoRecognizer(
    source: ModelSource.Kroko,
    pathOf: (ModelFile) -> String
) : SpeechRecognizer {
    private val recognizer = OnlineRecognizer(
        config = OnlineRecognizerConfig(
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = pathOf(source.encoder),
                    decoder = pathOf(source.decoder),
                    joiner = pathOf(source.joiner)
                ),
                tokens = pathOf(source.tokens),
                modelType = "zipformer2",
                numThreads = threadCount
            ),
            enableEndpoint = false
        )
    )

    override fun textOf(segment: AudioSegment): String {
        val stream = recognizer.createStream()
        try {
            stream.acceptWaveform(segment.samples, segment.sampleRate)
            // It is made for live audio, and needs to hear a bit more to write the last words.
            stream.acceptWaveform(FloatArray(segment.sampleRate), segment.sampleRate)
            stream.inputFinished()
            while (recognizer.isReady(stream)) recognizer.decode(stream)
            return recognizer.getResult(stream).text.trim()
        } finally {
            stream.release()
        }
    }

    override fun release() = recognizer.release()
}
