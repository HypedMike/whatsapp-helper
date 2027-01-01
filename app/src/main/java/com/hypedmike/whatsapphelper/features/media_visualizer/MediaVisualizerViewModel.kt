package com.hypedmike.whatsapphelper.features.media_visualizer

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaDirectoryStore
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaFile
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaLibrary
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaScanner
import com.hypedmike.whatsapphelper.features.media_visualizer.data.PickedDirectory
import com.hypedmike.whatsapphelper.features.media_visualizer.data.RecentMediaStore
import com.hypedmike.whatsapphelper.features.media_visualizer.data.SortOrder
import com.hypedmike.whatsapphelper.features.media_visualizer.data.SortOrderStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface MediaState {
    /** The directory hasn't been read yet. */
    data object NotLoaded : MediaState
    data object Error : MediaState

    /**
     * While [isLoading], [library] holds the files known so far.
     * [hasAllFiles] is true once the directory was read completely, even if it is being re-read.
     */
    data class Loaded(
        val library: MediaLibrary,
        val isLoading: Boolean,
        val hasAllFiles: Boolean
    ) : MediaState
}

/** Shared by the home and media visualizer screens, so they all show the same files. */
class MediaVisualizerViewModel(application: Application) : AndroidViewModel(application) {
    private val store = MediaDirectoryStore(application)
    private val sortOrderStore = SortOrderStore(application)
    private val recentStore = RecentMediaStore(application)
    private var scanJob: Job? = null
    private var isWatching = false

    /** Kept between scans, because it remembers what it read. */
    private var scanner: MediaScanner? = null

    var directory by mutableStateOf(store.load())
        private set
    var state by mutableStateOf<MediaState>(MediaState.NotLoaded)
        private set

    var sortOrder by mutableStateOf(sortOrderStore.load())
        private set

    fun toggleSortOrder() {
        sortOrder = when (sortOrder) {
            SortOrder.LATEST_FIRST -> SortOrder.OLDEST_FIRST
            SortOrder.OLDEST_FIRST -> SortOrder.LATEST_FIRST
        }
        sortOrderStore.save(sortOrder)
    }

    fun chooseDirectory(picked: Uri) {
        scanJob?.cancel()
        store.save(picked)
        directory = picked
        scanner = null
        state = MediaState.NotLoaded
        refresh()
    }

    fun uriOf(file: MediaFile): Uri? = uriOf(file.documentId)

    fun uriOf(documentId: String): Uri? =
        directory?.let { DocumentsContract.buildDocumentUriUsingTree(it, documentId) }

    /** Looks for new files now, and then every few seconds until [stopWatching]. */
    fun startWatching() {
        isWatching = true
        refresh()
    }

    /** A first scan that is still running goes on, so it is done when the user comes back. */
    fun stopWatching() {
        isWatching = false
    }

    /**
     * Reads the directory again to find new files, showing the already known ones meanwhile.
     * If it is being read already, this starts over to not miss files that arrived meanwhile.
     * The folders that were read and haven't changed are not read again.
     */
    private fun refresh() {
        val directory = directory ?: return
        val scanner = scanner
            ?: MediaScanner(PickedDirectory(getApplication<Application>().contentResolver, directory))
                .also { scanner = it }
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            try {
                val previous = state as? MediaState.Loaded
                val known = previous?.library ?: loadRecent(directory)
                val hadAllFiles = previous?.hasAllFiles == true
                state = MediaState.Loaded(known, isLoading = true, hasAllFiles = hadAllFiles)
                val library = scan(scanner, known) {
                    state = MediaState.Loaded(it, isLoading = true, hasAllFiles = hadAllFiles)
                }
                state = MediaState.Loaded(library, isLoading = false, hasAllFiles = true)
                recentStore.save(directory, library.recentFiles())
                watch(scanner, directory, library)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // For example, the directory was deleted or its SD card removed.
                Log.w(TAG, "Could not read the directory", e)
                state = MediaState.Error
            }
        }
    }

    /** Checks for changes without showing that it is loading, as long as the app is visible. */
    private suspend fun watch(scanner: MediaScanner, directory: Uri, current: MediaLibrary) {
        var known = current
        var pause = CHECK_INTERVAL_MS
        while (true) {
            delay(pause)
            if (!isWatching) return

            val startedAt = SystemClock.elapsedRealtime()
            try {
                val library = scan(scanner, known) {
                    state = MediaState.Loaded(it, isLoading = false, hasAllFiles = true)
                }
                if (library !== known) {
                    known = library
                    state = MediaState.Loaded(library, isLoading = false, hasAllFiles = true)
                    recentStore.save(directory, library.recentFiles())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // For example, a folder was deleted while it was read. The next check may work.
                Log.w(TAG, "Could not check for new files", e)
            }
            // Saves battery where checking is slow, such as in folders without a date.
            val duration = SystemClock.elapsedRealtime() - startedAt
            pause = maxOf(CHECK_INTERVAL_MS, duration * 4)
        }
    }

    /**
     * Calls [onNewFiles] with the [known] files and the new ones found so far.
     * Returns all files that exist now, or [known] itself if nothing changed.
     */
    private suspend fun scan(
        scanner: MediaScanner,
        known: MediaLibrary,
        onNewFiles: (MediaLibrary) -> Unit
    ): MediaLibrary {
        var found = emptyList<MediaFile>()
        scanner.scan()
            // Skips lists that are outdated by the time the previous one is shown.
            .conflate()
            .collect { files ->
                found = files
                val library = withContext(Dispatchers.Default) {
                    if (known.containsAll(files)) null else known.plus(files)
                }
                if (library != null) {
                    onNewFiles(library)
                    delay(UPDATE_INTERVAL_MS)
                }
            }
        // Only what was found this time, so files deleted from the phone disappear.
        return withContext(Dispatchers.Default) {
            val isUnchanged = found.size == known.allFiles.size && known.containsAll(found)
            if (isUnchanged) known else MediaLibrary(found)
        }
    }

    private suspend fun loadRecent(directory: Uri): MediaLibrary {
        val saved = MediaLibrary(recentStore.load(directory))
        // Some may have become older than 7 days since they were saved.
        return MediaLibrary(saved.recentFiles())
    }

    private companion object {
        const val TAG = "MediaVisualizer"

        /** How long to wait between checks for new files. */
        const val CHECK_INTERVAL_MS = 5_000L

        /** Grouping and showing the files is too much work to do for every folder. */
        const val UPDATE_INTERVAL_MS = 500L
    }
}
