package com.hypedmike.whatsapphelper.features.media_visualizer

import android.app.Application
import android.net.Uri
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
import com.hypedmike.whatsapphelper.features.media_visualizer.data.RecentMediaStore
import com.hypedmike.whatsapphelper.features.media_visualizer.data.SortOrder
import com.hypedmike.whatsapphelper.features.media_visualizer.data.SortOrderStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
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
    private val scanner = MediaScanner(application.contentResolver)
    private val sortOrderStore = SortOrderStore(application)
    private val recentStore = RecentMediaStore(application)
    private var scanJob: Job? = null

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
        state = MediaState.NotLoaded
        refresh()
    }

    fun uriOf(file: MediaFile): Uri? = uriOf(file.documentId)

    fun uriOf(documentId: String): Uri? =
        directory?.let { DocumentsContract.buildDocumentUriUsingTree(it, documentId) }

    /**
     * Reads the directory again to find new files, showing the already known ones meanwhile.
     * Does nothing if it is being read already.
     */
    fun refresh() {
        val directory = directory ?: return
        if (scanJob?.isActive == true) return

        scanJob = viewModelScope.launch {
            val previous = state as? MediaState.Loaded
            val hadAllFiles = previous?.hasAllFiles == true
            try {
                val known = previous?.library ?: loadRecent(directory)
                state = MediaState.Loaded(known, isLoading = true, hasAllFiles = hadAllFiles)

                var found = emptyList<MediaFile>()
                scanner.scan(directory)
                    .map { it to known.plus(it) }
                    .flowOn(Dispatchers.Default)
                    .collect { (files, library) ->
                        found = files
                        state = MediaState.Loaded(library, isLoading = true, hadAllFiles)
                    }

                // Only what was found this time, so files deleted from the phone disappear.
                val library = withContext(Dispatchers.Default) { MediaLibrary(found) }
                state = MediaState.Loaded(library, isLoading = false, hasAllFiles = true)
                recentStore.save(directory, library.recentFiles())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // For example, the directory was deleted or its SD card removed.
                Log.w("MediaVisualizer", "Could not read the directory", e)
                state = MediaState.Error
            }
        }
    }

    private suspend fun loadRecent(directory: Uri): MediaLibrary {
        val saved = MediaLibrary(recentStore.load(directory))
        // Some may have become older than 7 days since they were saved.
        return MediaLibrary(saved.recentFiles())
    }
}
