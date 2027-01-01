package com.hypedmike.whatsapphelper.features.media_visualizer.data

import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * Finds the media files in a directory and all its subdirectories, starting where new files are
 * most likely. Remembers what it read, so scanning again only reads the folders that changed.
 */
class MediaScanner(
    private val directory: MediaDirectory,
    private val now: () -> Instant = Instant::now
) {
    private class Folder(val entry: DirectoryEntry, val isAudio: Boolean)

    private class Content(
        val lastModified: Long,
        val files: List<MediaFile>,
        val folders: List<DirectoryEntry>
    )

    /** By document id. A cancelled scan can still be reading a folder when the next one starts. */
    private val known = ConcurrentHashMap<String, Content>()

    /** Emits the files found so far after each folder. The last list is complete. */
    fun scan(): Flow<List<MediaFile>> = flow {
        val files = mutableListOf<MediaFile>()
        val order = readingOrder(now())
        val root = directory.entry(directory.rootId)
            ?: DirectoryEntry(directory.rootId, name = "", mimeType = null, lastModified = 0)
        val pending = mutableListOf(Folder(root, isAudio = root.name in AUDIO_FOLDERS))

        while (pending.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val folder = pending.minWith(order)
            pending -= folder

            val content = contentOf(folder.entry)
            files += content.files
            pending += content.folders.map {
                Folder(it, isAudio = folder.isAudio || it.name in AUDIO_FOLDERS)
            }
            // Now, because reading the next folder can take long.
            emit(files.toList())
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Recent audio first, then the most recently changed folders. A folder's date changes when a
     * file is added to it, but not when one is added to its subfolders.
     */
    private fun readingOrder(now: Instant): Comparator<Folder> {
        val recent = (now - RECENT).toEpochMilli()
        return compareByDescending<Folder> {
            it.isAudio && (it.entry.name in AUDIO_FOLDERS || it.entry.lastModified >= recent)
        }
            // Voice notes have a folder per week, which has to be found first.
            .thenByDescending { it.entry.name in AUDIO_FOLDERS }
            .thenByDescending { it.entry.lastModified }
            .thenByDescending { it.entry.name }
    }

    private fun contentOf(folder: DirectoryEntry): Content {
        val saved = known[folder.documentId]
        if (saved != null && saved.lastModified == folder.lastModified) {
            // The same files and subfolders are in it, but the subfolders may have changed.
            // Reading those one by one only pays off if there are few compared to the files.
            if (saved.folders.size * ENTRY_COST <= saved.files.size) {
                return Content(
                    saved.lastModified,
                    saved.files,
                    saved.folders.mapNotNull { directory.entry(it.documentId) }
                )
            }
        }

        val readAt = now()
        // Hidden entries hold thumbnails, caches and viewed statuses.
        val (folders, others) = directory.children(folder.documentId)
            .filterNot { it.name.startsWith(".") }
            .partition { it.isFolder }
        val files = others.mapNotNull { entry ->
            MediaType.of(entry.mimeType, entry.name)?.let { type ->
                MediaFile(
                    documentId = entry.documentId,
                    name = entry.name,
                    type = type,
                    lastModified = Instant.ofEpochMilli(entry.lastModified),
                    size = entry.size
                )
            }
        }
        val content = Content(folder.lastModified, files, folders)
        // If it changed just now, another change could leave it with the same date.
        val settled = (readAt - SETTLE_TIME).toEpochMilli()
        if (folder.lastModified in 1..settled) {
            known[folder.documentId] = content
        } else {
            known.remove(folder.documentId)
        }
        return content
    }

    private companion object {
        val AUDIO_FOLDERS = setOf("WhatsApp Voice Notes", "WhatsApp Audio")
        val RECENT: Duration = Duration.ofDays(7)
        val SETTLE_TIME: Duration = Duration.ofSeconds(2)

        /** Roughly how many files can be listed in the time it takes to read a single entry. */
        const val ENTRY_COST = 10
    }
}
