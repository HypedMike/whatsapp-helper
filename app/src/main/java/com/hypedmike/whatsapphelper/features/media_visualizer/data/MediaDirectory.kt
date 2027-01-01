package com.hypedmike.whatsapphelper.features.media_visualizer.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.IOException

/** A file or folder. [lastModified] is in milliseconds, and 0 if it isn't known. */
data class DirectoryEntry(
    val documentId: String,
    val name: String,
    val mimeType: String?,
    val lastModified: Long,
    val size: Long = 0
) {
    val isFolder get() = mimeType == Document.MIME_TYPE_DIR
}

/** Reads folders one at a time. All functions block: don't call them on the main thread. */
interface MediaDirectory {
    val rootId: String

    /** Returns what is directly in a folder. Slow if that is a lot. */
    fun children(folderId: String): List<DirectoryEntry>

    /** Reads a single file or folder, or returns null if it doesn't exist. */
    fun entry(documentId: String): DirectoryEntry?
}

/** The directory the user picked. */
class PickedDirectory(
    private val contentResolver: ContentResolver,
    private val directory: Uri
) : MediaDirectory {
    override val rootId: String = DocumentsContract.getTreeDocumentId(directory)

    override fun children(folderId: String): List<DirectoryEntry> =
        query(DocumentsContract.buildChildDocumentsUriUsingTree(directory, folderId))

    override fun entry(documentId: String): DirectoryEntry? = try {
        query(DocumentsContract.buildDocumentUriUsingTree(directory, documentId)).firstOrNull()
    } catch (_: Exception) {
        // Which exception a missing document causes depends on the storage provider.
        null
    }

    private fun query(uri: Uri): List<DirectoryEntry> {
        val cursor = contentResolver.query(uri, COLUMNS, null, null, null)
            ?: throw IOException("Could not read $uri")
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    add(
                        DirectoryEntry(
                            documentId = it.getString(0),
                            name = it.getString(1).orEmpty(),
                            mimeType = it.getString(2),
                            // Android's folder access doesn't expose a creation time.
                            lastModified = it.getLong(3),
                            size = it.getLong(4)
                        )
                    )
                }
            }
        }
    }

    private companion object {
        val COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_SIZE
        )
    }
}
