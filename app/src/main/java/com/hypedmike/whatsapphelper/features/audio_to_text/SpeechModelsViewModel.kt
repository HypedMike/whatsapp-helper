package com.hypedmike.whatsapphelper.features.audio_to_text

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hypedmike.whatsapphelper.features.audio_to_text.data.ModelChoice
import com.hypedmike.whatsapphelper.features.audio_to_text.data.ModelChoiceStore
import com.hypedmike.whatsapphelper.features.audio_to_text.data.WhisperModel
import com.hypedmike.whatsapphelper.features.audio_to_text.data.WhisperModelStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch

sealed interface ModelStatus {
    /** [hasFiles] is true if part of it was downloaded, and [hasFailed] if the last try failed. */
    data class NotDownloaded(val hasFiles: Boolean, val hasFailed: Boolean = false) : ModelStatus

    /** [progress] goes from 0 to 1. */
    data class Downloading(val progress: Float) : ModelStatus
    data object Downloaded : ModelStatus
}

/** The model the user chose. Shared by all screens, so downloads continue when one is closed. */
class SpeechModelsViewModel(application: Application) : AndroidViewModel(application) {
    private val store = WhisperModelStore(application)
    private val choiceStore = ModelChoiceStore(application)
    private var download: Job? = null

    var choice by mutableStateOf(choiceStore.load())
        private set

    private val statuses = mutableStateMapOf<WhisperModel, ModelStatus>()

    /** The chosen model, once it can be used. */
    val readyModel: WhisperModel?
        get() = (choice as? ModelChoice.Use)?.model
            ?.takeIf { statuses[it] == ModelStatus.Downloaded }

    init {
        viewModelScope.launch {
            for (model in WhisperModel.entries) {
                val status = readStatus(model)
                // A download may have been started meanwhile.
                if (model !in statuses) statuses[model] = status
            }
        }
    }

    /** Null until it is known. */
    fun statusOf(model: WhisperModel): ModelStatus? = statuses[model]

    /** Uses [model] from now on, downloading it if needed. Stops the download of any other. */
    fun use(model: WhisperModel) {
        saveChoice(ModelChoice.Use(model))
        if (statuses[model] is ModelStatus.Downloading) return
        val previous = download
        download = viewModelScope.launch {
            previous?.cancelAndJoin()
            download(model)
        }
    }

    /** Stops turning audio into text. The downloaded models are kept until they are deleted. */
    fun turnOff() {
        download?.cancel()
        saveChoice(ModelChoice.Off)
    }

    /** Also turns the feature off if [model] is the chosen one. */
    fun delete(model: WhisperModel) {
        if (choice == ModelChoice.Use(model)) turnOff()
        viewModelScope.launch {
            try {
                store.delete(model)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w("SpeechModels", "Could not delete the model", e)
            }
            statuses[model] = readStatus(model)
        }
    }

    private suspend fun download(model: WhisperModel) {
        if (store.isDownloaded(model)) {
            statuses[model] = ModelStatus.Downloaded
            return
        }
        var hasFailed = false
        statuses[model] = ModelStatus.Downloading(0f)
        try {
            store.download(model).collect { statuses[model] = ModelStatus.Downloading(it) }
            statuses[model] = ModelStatus.Downloaded
        } catch (e: Exception) {
            if (e !is CancellationException) {
                Log.w("SpeechModels", "Could not download the model", e)
                hasFailed = true
            }
            statuses[model] = ModelStatus.NotDownloaded(hasFiles = true, hasFailed = hasFailed)
            if (e is CancellationException) throw e
        }
    }

    private suspend fun readStatus(model: WhisperModel): ModelStatus =
        if (store.isDownloaded(model)) {
            ModelStatus.Downloaded
        } else {
            ModelStatus.NotDownloaded(hasFiles = store.hasFiles(model))
        }

    private fun saveChoice(choice: ModelChoice) {
        this.choice = choice
        choiceStore.save(choice)
    }
}
