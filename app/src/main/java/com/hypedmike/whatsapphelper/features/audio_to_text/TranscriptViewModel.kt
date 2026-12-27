package com.hypedmike.whatsapphelper.features.audio_to_text

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hypedmike.whatsapphelper.features.audio_to_text.data.WhisperModel
import com.hypedmike.whatsapphelper.features.audio_to_text.data.WhisperModelStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

sealed interface TranscriptState {
    /** While [isComplete] is false, [text] is what was transcribed so far. */
    data class Text(val text: String, val isComplete: Boolean) : TranscriptState
    data object Error : TranscriptState
}

/** Transcribes one audio file at a time: the last one passed to [transcribe]. */
class TranscriptViewModel(application: Application) : AndroidViewModel(application) {
    private val modelStore = WhisperModelStore(application)

    private var model: WhisperModel? = null
    private var transcriber: AudioTranscriber? = null
    private var audioId: String? = null
    private var audio: Uri? = null
    private var job: Job? = null

    /** Complete transcripts by audio id, so playing a file again shows its text at once. */
    private val transcripts = mutableMapOf<String, String>()

    /** Null when nothing is being transcribed. */
    var state by mutableStateOf<TranscriptState?>(null)
        private set

    /**
     * Uses [model], which must have been downloaded. If it is null, stops and frees the memory.
     * Does nothing if neither the audio nor the model changed.
     */
    fun transcribe(id: String, audio: Uri, model: WhisperModel?) {
        if (id == audioId && model == this.model) return
        audioId = id
        this.audio = audio
        if (model != this.model) {
            job?.cancel()
            releaseTranscriber()
            transcripts.clear()
            this.model = model
            transcriber = model?.let { AudioTranscriber(getApplication(), modelStore, it) }
        }
        start()
    }

    fun retry() = start()

    private fun start() {
        job?.cancel()
        state = null
        val id = audioId ?: return
        val audio = audio ?: return
        val transcriber = transcriber ?: return
        transcripts[id]?.let {
            state = TranscriptState.Text(it, isComplete = true)
            return
        }
        var text = ""
        state = TranscriptState.Text(text, isComplete = false)
        job = viewModelScope.launch {
            try {
                transcriber.transcribe(audio).collect { segment ->
                    text = if (text.isEmpty()) segment.text else "$text ${segment.text}"
                    state = TranscriptState.Text(text, isComplete = false)
                }
                transcripts[id] = text
                state = TranscriptState.Text(text, isComplete = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Transcript", "Could not transcribe the audio", e)
                state = TranscriptState.Error
            }
        }
    }

    private fun releaseTranscriber() {
        val released = transcriber ?: return
        transcriber = null
        // Outlives this ViewModel, because it waits for the current segment to finish.
        CoroutineScope(Dispatchers.Default).launch { released.release() }
    }

    override fun onCleared() = releaseTranscriber()
}
