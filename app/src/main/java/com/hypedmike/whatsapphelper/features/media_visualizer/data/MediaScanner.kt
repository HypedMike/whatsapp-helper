package com.hypedmike.whatsapphelper.features.media_visualizer.data

import android.content.ContentResolver
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/** Finds the media files in a directory and all its subdirectories. */
class MediaScanner(private val contentResolver: ContentResolver) {

    /** Emits the files found so far a couple of times per second, then the complete list. */
    fun scan(directory: Uri): Flow<List<MediaFile>> = flow {
        val files = mutableListOf<MediaFile>()
        val pending = ArrayDeque(listOf(DocumentsContract.getTreeDocumentId(directory)))
        var lastEmit = SystemClock.elapsedRealtime()

        while (pending.isNotEmpty()) {
            val children =
                DocumentsContract.buildChildDocumentsUriUsingTree(directory, pending.removeFirst())
            val cursor = contentResolver.query(children, COLUMNS, null, null, null)
                ?: throw IOException("Could not read $children")

            cursor.use {
                while (it.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    val documentId = it.getString(0)
                    val name = it.getString(1).orEmpty()
                    val mimeType = it.getString(2)
                    // Hidden entries hold thumbnails, caches and viewed statuses.
                    if (name.startsWith(".")) continue

                    if (mimeType == Document.MIME_TYPE_DIR) {
                        pending.addLast(documentId)
                        continue
                    }
                    val type = MediaType.of(mimeType, name) ?: continue
                    files += MediaFile(
                        documentId = documentId,
                        name = name,
                        type = type,
                        // Android's folder access doesn't expose a creation time.
                        lastModified = Instant.ofEpochMilli(it.getLong(3))
                    )

                    if (SystemClock.elapsedRealtime() - lastEmit >= EMIT_INTERVAL_MS) {
                        emit(files.toList())
                        lastEmit = SystemClock.elapsedRealtime()
                    }
                }
            }
        }
        emit(files)
    }.flowOn(Dispatchers.IO)

    private companion object {
        const val EMIT_INTERVAL_MS = 500L
        val COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_LAST_MODIFIED
        )
    }
}
