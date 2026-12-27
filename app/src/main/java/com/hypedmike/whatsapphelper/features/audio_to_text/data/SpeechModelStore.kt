package com.hypedmike.whatsapphelper.features.audio_to_text.data

import android.content.Context
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Downloads the models and keeps them in the app's private storage. */
class SpeechModelStore(context: Context) {
    // Not backed up: they are big and can be downloaded again. All types of models are here: the
    // name is from when there was only Whisper, and changing it would lose downloaded models.
    private val directory = File(context.applicationContext.noBackupFilesDir, "whisper")

    suspend fun isDownloaded(model: SpeechModel): Boolean = withContext(Dispatchers.IO) {
        model.files.all { fileOf(model, it).exists() }
    }

    /** Whether [model] takes up space, even if it was only downloaded partially. */
    suspend fun hasFiles(model: SpeechModel): Boolean = withContext(Dispatchers.IO) {
        !directoryOf(model).list().isNullOrEmpty()
    }

    /**
     * Downloads what is missing of [model], emitting how much of it is ready, from 0 to 1.
     * If it is interrupted, the next call continues from there.
     *
     * Needs the INTERNET permission. Fails with an [IOException].
     */
    fun download(model: SpeechModel): Flow<Float> = flow {
        withFilesOf(model) {
            var ready = 0L
            for (file in model.files) {
                val target = fileOf(model, file)
                if (!target.exists()) {
                    downloadFile("${model.source.baseUrl}/${file.name}", target, file.size, file.sha256) {
                        emit((ready + it).toFloat() / model.size)
                    }
                }
                ready += file.size
                emit(ready.toFloat() / model.size)
            }
        }
    }.flowOn(Dispatchers.IO)

    /** Frees the space used by [model]. A transcriber that has already loaded it keeps working. */
    suspend fun delete(model: SpeechModel) = withContext(Dispatchers.IO) {
        withFilesOf(model) {
            val directory = directoryOf(model)
            if (!directory.deleteRecursively()) throw IOException("Could not delete $directory")
        }
    }

    /**
     * Runs [block] while nothing else downloads, deletes or loads [model]. Loading a model whose
     * files are missing would close the app.
     */
    internal suspend fun <T> withFilesOf(model: SpeechModel, block: suspend () -> T): T =
        mutexes.getValue(model).withLock { block() }

    /** Where [file] is, or will be once it is downloaded. */
    internal fun fileOf(model: SpeechModel, file: ModelFile) = File(directoryOf(model), file.name)

    private fun directoryOf(model: SpeechModel) = File(directory, model.name.lowercase())

    private companion object {
        // Shared by all stores.
        val mutexes = SpeechModel.entries.associateWith { Mutex() }
    }
}
