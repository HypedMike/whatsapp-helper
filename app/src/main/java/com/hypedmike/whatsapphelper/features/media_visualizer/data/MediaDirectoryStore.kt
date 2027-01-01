package com.hypedmike.whatsapphelper.features.media_visualizer.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.core.content.edit
import androidx.core.net.toUri

/** Remembers the directory the user picked, and the permission to read it, across restarts. */
class MediaDirectoryStore(context: Context) {
    private val contentResolver = context.applicationContext.contentResolver
    private val preferences =
        context.applicationContext.getSharedPreferences("media_visualizer", Context.MODE_PRIVATE)

    /** Returns the saved directory, or null if none was picked or access to it was lost. */
    fun load(): Uri? {
        val saved = preferences.getString(KEY_DIRECTORY_URI, null)?.toUri() ?: return null
        return saved.takeIf(::canRead)
    }

    /** Like [load], but null if files in the directory can't be deleted. */
    fun loadWritable(): Uri? = load()?.takeIf { directory ->
        contentResolver.persistedUriPermissions.any { it.uri == directory && it.isWritePermission }
    }

    fun save(directory: Uri) {
        val previous = load()
        // Without this, access to the directory ends when the app is closed.
        try {
            // Writing is only needed to delete hidden photos in the media cleaner.
            contentResolver.takePersistableUriPermission(directory, READ_WRITE_PERMISSION)
        } catch (_: SecurityException) {
            contentResolver.takePersistableUriPermission(directory, READ_PERMISSION)
        }
        preferences.edit { putString(KEY_DIRECTORY_URI, directory.toString()) }

        if (previous != null && previous != directory) {
            contentResolver.releasePersistableUriPermission(previous, READ_WRITE_PERMISSION)
        }
    }

    private fun canRead(directory: Uri): Boolean =
        contentResolver.persistedUriPermissions.any { it.uri == directory && it.isReadPermission }

    private companion object {
        const val KEY_DIRECTORY_URI = "directory_uri"
        const val READ_PERMISSION = Intent.FLAG_GRANT_READ_URI_PERMISSION
        const val READ_WRITE_PERMISSION =
            READ_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}

/** Readable path for display only. Use the Uri itself to access the files. */
fun Uri.toDisplayPath(): String {
    val documentId = DocumentsContract.getTreeDocumentId(this)
    if (authority != "com.android.externalstorage.documents") return documentId

    // Document ids look like "primary:DCIM/Camera", or "1A2B-3C4D:Photos" on an SD card.
    val volume = documentId.substringBefore(':')
    val relativePath = documentId.substringAfter(':', "")
    val root = if (volume == "primary") {
        Environment.getExternalStorageDirectory().path
    } else {
        "/storage/$volume"
    }
    return if (relativePath.isEmpty()) root else "$root/$relativePath"
}
