package com.hypedmike.whatsapphelper.features.media_visualizer.data

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import android.util.Log
import java.io.File
import java.io.FileNotFoundException
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Remembers the list of recent files, so it can be shown before the directory is read again.
 * Only names and dates are saved: the media files themselves are never copied or deleted.
 */
class RecentMediaStore(context: Context) {
    private val storage = AtomicFile(File(context.noBackupFilesDir, "recent_media.json"))

    /** Returns the saved files, or an empty list if none were saved for this [directory]. */
    suspend fun load(directory: Uri): List<MediaFile> = withContext(Dispatchers.IO) {
        try {
            val saved = JSONObject(storage.readFully().decodeToString())
            if (saved.getString("directory") != directory.toString()) return@withContext emptyList()
            val files = saved.getJSONArray("files")
            List(files.length()) { index ->
                val file = files.getJSONObject(index)
                MediaFile(
                    documentId = file.getString("id"),
                    name = file.getString("name"),
                    type = MediaType.valueOf(file.getString("type")),
                    lastModified = Instant.ofEpochMilli(file.getLong("lastModified")),
                    size = file.optLong("size")
                )
            }
        } catch (_: FileNotFoundException) {
            emptyList()
        } catch (e: Exception) {
            // Not worth failing for: the list is rebuilt when the directory is read.
            Log.w("RecentMediaStore", "Could not load the recent files", e)
            emptyList()
        }
    }

    /** Replaces the saved list with [files]. */
    suspend fun save(directory: Uri, files: List<MediaFile>) = withContext(Dispatchers.IO) {
        val saved = JSONObject()
            .put("directory", directory.toString())
            .put(
                "files",
                JSONArray(
                    files.map {
                        JSONObject()
                            .put("id", it.documentId)
                            .put("name", it.name)
                            .put("type", it.type.name)
                            .put("lastModified", it.lastModified.toEpochMilli())
                            .put("size", it.size)
                    }
                )
            )
        try {
            val stream = storage.startWrite()
            try {
                stream.write(saved.toString().toByteArray())
                storage.finishWrite(stream)
            } catch (e: Exception) {
                storage.failWrite(stream)
                throw e
            }
        } catch (e: Exception) {
            Log.w("RecentMediaStore", "Could not save the recent files", e)
        }
    }
}
