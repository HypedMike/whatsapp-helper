package com.hypedmike.whatsapphelper.features.messages_graveyard.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaDirectoryStore
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant

/**
 * Copies voice messages from WhatsApp's folder into the app's private storage, because WhatsApp
 * removes the file of a deleted message. All functions block: don't call them on the main thread.
 */
class VoiceMessageSaver private constructor(context: Context) {
    private val contentResolver = context.contentResolver
    private val store = MessageStore.get(context)
    private val directoryStore = MediaDirectoryStore(context)
    private val voiceNotes = VoiceNotesFolder(contentResolver)

    /** Copies the voice messages that aren't saved yet and that WhatsApp has downloaded. */
    @Synchronized
    fun saveNew() {
        val now = Instant.now()
        val pending = store.voiceMessagesWithoutAudio(receivedAfter = now - MAX_AGE)
        if (pending.isEmpty()) return
        val directory = directoryStore.load() ?: return

        val used = store.usedAudioSources()
        val files = voiceNotes.newestFiles(directory)
            // The newest one may still be being written: it is picked up at the next attempt.
            .filter { it.documentId !in used && it.lastModified < now - MIN_FILE_AGE }
            .toMutableList()
        val durations = mutableMapOf<VoiceFile, Duration?>()

        for (message in pending) {
            val file = findVoiceFile(message, files) { candidate ->
                durations.getOrPut(candidate) { durationOf(directory.uriOf(candidate)) }
            } ?: continue
            files -= file
            try {
                val copy = copy(directory.uriOf(file), "${message.id}.opus")
                store.setAudio(message.id, copy, source = file.documentId)
            } catch (e: Exception) {
                // For example, it was deleted meanwhile. The others can still be saved.
                Log.w(TAG, "Could not save a voice message", e)
            }
        }
    }

    /** Deletes the audio saved more than a day ago, except that of deleted messages. */
    @Synchronized
    fun deleteOld() {
        store.forgetAudio(receivedBefore = Instant.now() - MAX_AGE)
        val kept = store.audioFileNames()
        // Also cleans up copies that were interrupted.
        store.audioFolder.listFiles().orEmpty()
            .filter { it.name !in kept }
            .forEach { if (!it.delete()) Log.w(TAG, "Could not delete an old voice message") }
    }

    private fun Uri.uriOf(file: VoiceFile): Uri =
        DocumentsContract.buildDocumentUriUsingTree(this, file.documentId)

    /** Returns the name of the copy. */
    private fun copy(source: Uri, name: String): String {
        store.audioFolder.mkdirs()
        val partial = File(store.audioFolder, "$name.part")
        val input = contentResolver.openInputStream(source)
            ?: throw IOException("Could not open $source")
        input.use { from -> partial.outputStream().use { from.copyTo(it) } }
        if (!partial.renameTo(File(store.audioFolder, name))) {
            throw IOException("Could not rename $partial")
        }
        return name
    }

    private fun durationOf(audio: Uri): Duration? {
        val retriever = MediaMetadataRetriever()
        return try {
            val file = contentResolver.openFileDescriptor(audio, "r") ?: return null
            file.use { retriever.setDataSource(it.fileDescriptor) }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.let(Duration::ofMillis)
        } catch (e: Exception) {
            Log.w(TAG, "Could not read the duration of a voice message", e)
            null
        } finally {
            retriever.release()
        }
    }

    companion object {
        private const val TAG = "VoiceMessages"
        private val MAX_AGE = Duration.ofDays(1)
        private val MIN_FILE_AGE = Duration.ofSeconds(1)

        @Volatile
        private var instance: VoiceMessageSaver? = null

        fun get(context: Context): VoiceMessageSaver = instance ?: synchronized(this) {
            instance ?: VoiceMessageSaver(context.applicationContext).also { instance = it }
        }
    }
}
