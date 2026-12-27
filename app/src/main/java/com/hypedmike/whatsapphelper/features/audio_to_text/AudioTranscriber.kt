package com.hypedmike.whatsapphelper.features.audio_to_text

import android.content.Context
import android.net.Uri
import com.hypedmike.whatsapphelper.features.audio_to_text.data.AudioDecoder
import com.hypedmike.whatsapphelper.features.audio_to_text.data.AudioSegment
import com.hypedmike.whatsapphelper.features.audio_to_text.data.SilenceSplitter
import com.hypedmike.whatsapphelper.features.audio_to_text.data.SpeechModel
import com.hypedmike.whatsapphelper.features.audio_to_text.data.SpeechModelStore
import kotlin.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What was said between [start] and [end] of the audio. */
data class TranscribedSegment(val start: Duration, val end: Duration, val text: String)

/**
 * Writes down what is said in audio files. Runs on the phone: the audio is never uploaded.
 *
 * The model must have been downloaded with [SpeechModelStore] before. It is loaded on the first
 * transcription and takes hundreds of MB of memory until [release] is called.
 */
class AudioTranscriber(
    context: Context,
    private val modelStore: SpeechModelStore,
    private val model: SpeechModel
) {
    private val decoder = AudioDecoder(context.applicationContext)

    // Held while the recognizer is in use, because releasing it then would crash the app.
    private val mutex = Mutex()
    private var recognizer: SpeechRecognizer? = null

    /**
     * Emits the text of each piece of the audio (up to 29 seconds) as soon as it is ready.
     * Files are transcribed one at a time: a second call waits for the first to finish.
     *
     * Fails with an [java.io.IOException] if the file can't be read, and with an
     * [IllegalStateException] if the model isn't downloaded.
     */
    fun transcribe(audio: Uri): Flow<TranscribedSegment> = flow {
        mutex.withLock {
            val recognizer = recognizer ?: load().also { recognizer = it }
            var splitter: SilenceSplitter? = null

            suspend fun transcribe(segment: AudioSegment) {
                // The model can't be interrupted, so cancelling takes effect between segments.
                currentCoroutineContext().ensureActive()
                val text = recognizer.textOf(segment)
                if (text.isNotEmpty()) emit(TranscribedSegment(segment.start, segment.end, text))
            }

            decoder.decode(audio).collect { chunk ->
                val current = splitter ?: SilenceSplitter(chunk.sampleRate).also { splitter = it }
                current.add(chunk.samples).forEach { transcribe(it) }
            }
            splitter?.finish()?.let { transcribe(it) }
        }
    }.flowOn(Dispatchers.Default)

    /** Frees the memory used by the model, after the current transcription if there is one. */
    suspend fun release() = withContext(NonCancellable + Dispatchers.Default) {
        mutex.withLock {
            recognizer?.release()
            recognizer = null
        }
    }

    private suspend fun load(): SpeechRecognizer = modelStore.withFilesOf(model) {
        check(modelStore.isDownloaded(model)) { "The $model model is not downloaded" }
        SpeechRecognizer.load(model.source) { file -> modelStore.fileOf(model, file).path }
    }
}
