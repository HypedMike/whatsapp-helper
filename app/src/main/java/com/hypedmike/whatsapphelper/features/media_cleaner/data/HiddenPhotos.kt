package com.hypedmike.whatsapphelper.features.media_cleaner.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.content.edit
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaDirectoryStore
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaFile
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaScanner
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaType
import com.hypedmike.whatsapphelper.features.media_visualizer.data.PickedDirectory
import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.withContext

// Thousands of small pictures that WhatsApp manages itself.
private const val STICKERS_FOLDER = "WhatsApp Stickers"

/** The photos in the user's media directory that are hidden from the gallery. */
class HiddenPhotos(context: Context) {
    private val contentResolver = context.applicationContext.contentResolver
    private val directoryStore = MediaDirectoryStore(context)
    private val preferences =
        context.applicationContext.getSharedPreferences("media_cleaner", Context.MODE_PRIVATE)

    /** Kept with its directory, because it remembers the folders that it read. */
    private var scanner: Pair<Uri, MediaScanner>? = null

    /** Whether the user wants them in the media cleaner, and it can still find and delete them. */
    var isIncluded: Boolean
        get() = preferences.getBoolean(KEY_INCLUDED, false) && canDelete
        set(value) = preferences.edit { putBoolean(KEY_INCLUDED, value) }

    /** Also false if the directory was picked when the app only asked for permission to read it. */
    val canDelete: Boolean get() = directoryStore.loadWritable() != null

    /** [visibleIds] are the document ids of the photos in the gallery, which are left out. */
    suspend fun load(visibleIds: Set<String>): List<Photo> {
        val directory = directoryStore.loadWritable() ?: return emptyList()
        val scanner = scanner?.takeIf { it.first == directory }?.second
            ?: MediaScanner(PickedDirectory(contentResolver, directory))
                .also { scanner = directory to it }
        val files = scanner.scan().last()
        return withContext(Dispatchers.Default) {
            findHiddenPhotos(files, visibleIds) {
                DocumentsContract.buildDocumentUriUsingTree(directory, it).toString()
            }
        }
    }

    /** Deletes them permanently, without asking. Returns the ones that are gone. */
    suspend fun delete(photos: List<Photo>): Set<Photo> = withContext(Dispatchers.IO) {
        photos.filterTo(mutableSetOf()) { photo ->
            currentCoroutineContext().ensureActive()
            try {
                DocumentsContract.deleteDocument(contentResolver, photo.uri)
            } catch (e: IOException) {
                Log.w(TAG, "Could not delete a photo", e)
                false
            } catch (e: RuntimeException) {
                // Storage providers report missing files and missing access in several ways.
                Log.w(TAG, "Could not delete a photo", e)
                false
            }
        }
    }

    private companion object {
        const val TAG = "HiddenPhotos"
        const val KEY_INCLUDED = "include_hidden"
    }
}

/** The photos in [files] that aren't in the gallery, whose document ids are [visibleIds]. */
internal fun findHiddenPhotos(
    files: List<MediaFile>,
    visibleIds: Set<String>,
    uriOf: (documentId: String) -> String
): List<Photo> = files
    .filter { it.type == MediaType.IMAGE }
    .filter { it.documentId.lowercase() !in visibleIds }
    .filter { STICKERS_FOLDER !in it.documentId.split('/') }
    .map {
        Photo(
            id = hiddenPhotoId(it.documentId),
            name = it.name,
            takenAt = it.lastModified,
            modifiedAt = it.lastModified,
            size = it.size,
            hiddenUri = uriOf(it.documentId)
        )
    }

/**
 * The document id that a photo in the gallery has in Android's folder access, in lower case because
 * file names are not case-sensitive. For example "primary:dcim/camera/a.jpg".
 */
internal fun documentIdOf(volume: String, folder: String, name: String): String {
    val root = if (volume == "external_primary") "primary" else volume
    return "$root:${folder.trim('/')}/$name".lowercase()
}

/** Always the same for a file, and negative, so it is never the id of a photo in the gallery. */
private fun hiddenPhotoId(documentId: String): Long {
    val digest = MessageDigest.getInstance("SHA-256").digest(documentId.toByteArray())
    return ByteBuffer.wrap(digest).long or Long.MIN_VALUE
}
