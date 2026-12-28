package com.hypedmike.whatsapphelper.features.messages_graveyard.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaType
import java.io.IOException
import java.time.Instant

/** Finds WhatsApp's newest voice messages without reading all the other media, which is slow. */
class VoiceNotesFolder(private val contentResolver: ContentResolver) {
    private data class Entry(
        val documentId: String,
        val name: String,
        val mimeType: String?,
        val lastModified: Instant
    ) {
        val isFolder get() = mimeType == Document.MIME_TYPE_DIR
    }

    /** The last folder found, and the directory it was found in. */
    private var found: Pair<Uri, String>? = null

    /** The latest files in the voice notes folder in [directory]. Empty if it has no such folder. */
    fun newestFiles(directory: Uri): List<VoiceFile> {
        val folder = found?.takeIf { it.first == directory }?.second
            ?: find(directory)?.also { found = directory to it }
            ?: return emptyList()

        val entries = children(directory, folder)
        // One folder per week, named by year and week. Around midnight, both of the last two count.
        val weeks = entries.filter { it.isFolder }.sortedByDescending { it.name }.take(2)
        return (entries + weeks.flatMap { children(directory, it.documentId) })
            .filter { !it.isFolder && MediaType.of(it.mimeType, it.name) == MediaType.AUDIO }
            .map { VoiceFile(it.documentId, it.name, it.lastModified) }
    }

    /** Looks at the folders closest to [directory] first. */
    private fun find(directory: Uri): String? {
        val root = DocumentsContract.getTreeDocumentId(directory)
        if (root.substringAfterLast('/').substringAfterLast(':') == FOLDER_NAME) return root

        var level = listOf(root)
        repeat(MAX_DEPTH) {
            val folders = level.flatMap { children(directory, it) }.filter { it.isFolder }
            folders.firstOrNull { it.name == FOLDER_NAME }?.let { return it.documentId }
            level = folders.map { it.documentId }
        }
        return null
    }

    /** Leaves out hidden entries. */
    private fun children(directory: Uri, documentId: String): List<Entry> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(directory, documentId)
        val cursor = contentResolver.query(uri, COLUMNS, null, null, null)
            ?: throw IOException("Could not read $uri")
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    val name = it.getString(1).orEmpty()
                    if (name.startsWith(".")) continue
                    add(
                        Entry(
                            documentId = it.getString(0),
                            name = name,
                            mimeType = it.getString(2),
                            lastModified = Instant.ofEpochMilli(it.getLong(3))
                        )
                    )
                }
            }
        }
    }

    private companion object {
        const val FOLDER_NAME = "WhatsApp Voice Notes"

        /** Enough to find it from Android/media. */
        const val MAX_DEPTH = 4
        val COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_LAST_MODIFIED
        )
    }
}
