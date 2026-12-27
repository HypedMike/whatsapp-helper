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
    /** Nothing to show: no audio was chosen, or the model is still being looked for. */
    data object None : TranscriptState

    /** The model must be downloaded first. [hasFailed] is true if that was tried already. */
    data class NeedsModel(val sizeBytes: Long, val hasFailed: Boolean) : TranscriptState

    /** [progress] goes from 0 to 1. */
    data class Downloading(val progress: Float) : TranscriptState

    /** While [isComplete] is false, [text] is what was transcribed so far. */
    data class Text(val text: String, val isComplete: Boolean) : TranscriptState
    data object Error : TranscriptState
}

/** Transcribes one audio file at a time: the last one passed to [transcribe]. */
class TranscriptViewModel(application: Application) : AndroidViewModel(application) {
    private val model = WhisperModel.SMALL
    private val modelStore = WhisperModelStore(application)
    private val transcriber = AudioTranscriber(application, modelStore, model)

    private var audioId: String? = null
    private var audio: Uri? = null
    private var transcription: Job? = null
    private var download: Job? = null

    /** Complete transcripts by audio id, so playing a file again shows its text at once. */
    private val transcripts = mutableMapOf<String, String>()

    var state by mutableStateOf<TranscriptState>(TranscriptState.None)
        private set

    /** Does nothing if [id] is the current audio already. */
    fun transcribe(id: String, audio: Uri) {
        if (id == audioId) return
        audioId = id
        this.audio = audio
        // Otherwise it starts when the download ends.
        if (download?.isActive != true) start()
    }

    fun retry() = start()

    fun downloadModel() {
        if (download?.isActive == true) return
        download = viewModelScope.launch {
            state = TranscriptState.Downloading(0f)
            try {
                modelStore.download(model).collect { state = TranscriptState.Downloading(it) }
                start()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Transcript", "Could not download the model", e)
                state = TranscriptState.NeedsModel(model.size, hasFailed = true)
            }
        }
    }

    private fun start() {
        transcription?.cancel()
        val id = audioId ?: return
        val audio = audio ?: return
        transcripts[id]?.let {
            state = TranscriptState.Text(it, isComplete = true)
            return
        }
        state = TranscriptState.None
        transcription = viewModelScope.launch {
            try {
                if (!modelStore.isDownloaded(model)) {
                    state = TranscriptState.NeedsModel(model.size, hasFailed = false)
                    return@launch
                }
                var text = ""
                state = TranscriptState.Text(text, isComplete = false)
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

    override fun onCleared() {
        // Outlives this ViewModel, because it waits for the current segment to finish.
        CoroutineScope(Dispatchers.Default).launch { transcriber.release() }
    }
}
