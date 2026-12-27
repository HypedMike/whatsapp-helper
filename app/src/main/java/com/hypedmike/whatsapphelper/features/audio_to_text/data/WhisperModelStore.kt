package com.hypedmike.whatsapphelper.features.audio_to_text.data

import android.content.Context
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Downloads the models and keeps them in the app's private storage. */
class WhisperModelStore(context: Context) {
    // Not backed up: they are big and can be downloaded again.
    private val directory = File(context.applicationContext.noBackupFilesDir, "whisper")

    suspend fun isDownloaded(model: WhisperModel): Boolean = withContext(Dispatchers.IO) {
        model.files.all { fileOf(model, it).exists() }
    }

    /**
     * Downloads what is missing of [model], emitting how much of it is ready, from 0 to 1.
     * If it is interrupted, the next call continues from there.
     *
     * Needs the INTERNET permission. Fails with an [java.io.IOException].
     */
    fun download(model: WhisperModel): Flow<Float> = flow {
        downloadMutex.withLock {
            var ready = 0L
            for (file in model.files) {
                val target = fileOf(model, file)
                if (!target.exists()) {
                    downloadFile("${model.baseUrl}/${file.name}", target, file.size, file.sha256) {
                        emit((ready + it).toFloat() / model.size)
                    }
                }
                ready += file.size
                emit(ready.toFloat() / model.size)
            }
        }
    }.flowOn(Dispatchers.IO)

    /** Frees the space used by [model]. Release the transcribers that use it first. */
    suspend fun delete(model: WhisperModel) {
        withContext(Dispatchers.IO) { directoryOf(model).deleteRecursively() }
    }

    /** Where [file] is, or will be once it is downloaded. */
    internal fun fileOf(model: WhisperModel, file: ModelFile) = File(directoryOf(model), file.name)

    private fun directoryOf(model: WhisperModel) = File(directory, model.name.lowercase())

    private companion object {
        // Shared by all stores: a cancelled download may still be writing when the next one starts.
        val downloadMutex = Mutex()
    }
}
