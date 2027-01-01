package com.hypedmike.whatsapphelper.features.media_cleaner

import android.app.Application
import android.app.PendingIntent
import android.util.Log
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hypedmike.whatsapphelper.features.ai.data.AiError
import com.hypedmike.whatsapphelper.features.ai.data.AiException
import com.hypedmike.whatsapphelper.features.ai.data.AiSettings
import com.hypedmike.whatsapphelper.features.ai.data.AiSettingsStore
import com.hypedmike.whatsapphelper.features.ai.data.createAiClient
import com.hypedmike.whatsapphelper.features.media_cleaner.data.DateRange
import com.hypedmike.whatsapphelper.features.media_cleaner.data.HiddenPhotos
import com.hypedmike.whatsapphelper.features.media_cleaner.data.Photo
import com.hypedmike.whatsapphelper.features.media_cleaner.data.PhotoFilter
import com.hypedmike.whatsapphelper.features.media_cleaner.data.PhotoLibrary
import com.hypedmike.whatsapphelper.features.media_cleaner.data.PhotoScore
import com.hypedmike.whatsapphelper.features.media_cleaner.data.PhotoScoreStore
import com.hypedmike.whatsapphelper.features.media_cleaner.data.PhotoScorer
import com.hypedmike.whatsapphelper.features.media_cleaner.data.ScanEvent
import com.hypedmike.whatsapphelper.features.media_cleaner.data.scanPhotos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

sealed interface ScanState {
    /** [skipped] is how many photos the last scan couldn't rate. */
    data class Idle(val skipped: Int = 0) : ScanState

    /**
     * [done] of [total] photos were handled, and [current] is with the AI now. [isWaiting] means
     * that the AI is busy, and will be asked again. [isRescan] means that the photos already had
     * a score.
     */
    data class Running(
        val done: Int,
        val total: Int,
        val skipped: Int,
        val current: Photo?,
        val isRescan: Boolean,
        val isWaiting: Boolean = false
    ) : ScanState
    data class Failed(val error: AiError?) : ScanState
}

/** Shared by all screens, so a scan continues when the media cleaner is closed. */
class MediaCleanerViewModel(application: Application) : AndroidViewModel(application) {
    private val library = PhotoLibrary(application.contentResolver)
    private val hiddenPhotos = HiddenPhotos(application)
    private val aiSettingsStore = AiSettingsStore.get(application)
    private val scoreStore = PhotoScoreStore(application)
    private var refreshJob: Job? = null
    private var scanJob: Job? = null

    /** Null until the user has set up the AI. */
    var aiSettings by mutableStateOf(aiSettingsStore.settings.value)
        private set

    /** Null until the photos are read. */
    private var allPhotos by mutableStateOf<List<Photo>?>(null)

    var hasLoadingFailed by mutableStateOf(false)
        private set

    /** Whether photos that are hidden from the gallery are included. */
    var includesHidden by mutableStateOf(hiddenPhotos.isIncluded)
        private set

    var isFindingHidden by mutableStateOf(false)
        private set

    var hasFindingHiddenFailed by mutableStateOf(false)
        private set

    /** If not, the user has to choose the media directory (again) before including them. */
    val canIncludeHidden: Boolean get() = hiddenPhotos.canDelete

    /** The last score of each scanned photo, whichever model gave it. */
    var scores by mutableStateOf<Map<Photo, PhotoScore>>(emptyMap())
        private set

    /** Null means all dates. */
    var dateRange by mutableStateOf<DateRange?>(null)

    var filter by mutableStateOf(PhotoFilter())

    /** Photos the user unticked. */
    var kept by mutableStateOf<Set<Photo>>(emptySet())
        private set

    var scan by mutableStateOf<ScanState>(ScanState.Idle())
        private set

    /** The photos in the chosen dates, newest first. Null until they are read. */
    val photos: List<Photo>? by derivedStateOf {
        val range = dateRange
        allPhotos?.filter { range == null || range.contains(it) }
    }

    /** Photos without a score never match, so they can't be deleted. */
    val matches: List<Photo> by derivedStateOf {
        photos.orEmpty().filter { photo -> scores[photo]?.let(filter::matches) == true }
    }

    val selected: List<Photo> by derivedStateOf { matches.filter { it !in kept } }

    val unscanned: List<Photo> by derivedStateOf { photos.orEmpty().filter { it !in scores } }

    val scanned: List<Photo> by derivedStateOf { photos.orEmpty().filter { it in scores } }

    /** Whether the user is choosing which photos to scan again. */
    var isChoosingRescan by mutableStateOf(false)
        private set

    private var rescanChoice by mutableStateOf<Set<Photo>>(emptySet())

    /** The photos the user chose to scan again. */
    val chosenForRescan: List<Photo> by derivedStateOf { scanned.filter { it in rescanChoice } }

    /** What Android should ask the user to confirm now. */
    var deleteRequest by mutableStateOf<PendingIntent?>(null)
        private set

    /** Photos the user chose to delete, but hasn't been asked to confirm yet. */
    private var deleteQueue = emptyList<List<Photo>>()
    private var isDeletingPermanently = false

    /** Deleted once Android has asked about all others, so the user can still cancel. */
    private var hiddenToDelete = emptyList<Photo>()

    var hasDeletingFailed by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            aiSettingsStore.settings.collect { onAiSettingsChanged(it) }
        }
    }

    private fun onAiSettingsChanged(settings: AiSettings?) {
        if (settings == aiSettings) return
        stopScan()
        aiSettings = settings
    }

    /** Reads the photos again. Call it only when the app may read them. */
    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            try {
                includesHidden = hiddenPhotos.isIncluded
                val visible = library.load()
                val knownHidden =
                    if (includesHidden) allPhotos.orEmpty().filter(Photo::isHidden) else emptyList()
                show(visible + knownHidden)
                hasLoadingFailed = false
                // Afterwards, because it can take long.
                findHidden(visible)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("MediaCleaner", "Could not read the photos", e)
                hasLoadingFailed = true
                isFindingHidden = false
            }
        }
    }

    private suspend fun show(photos: List<Photo>) {
        val known = scoreStore.load(photos)
        allPhotos = photos.sortedByDescending(Photo::takenAt)
        // A running scan may have added some meanwhile.
        scores = known + scores
    }

    private suspend fun findHidden(visible: List<Photo>) {
        hasFindingHiddenFailed = false
        isFindingHidden = includesHidden
        if (!includesHidden) return
        try {
            show(visible + hiddenPhotos.load(library.documentIds()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("MediaCleaner", "Could not find the hidden photos", e)
            hasFindingHiddenFailed = true
        }
        isFindingHidden = false
    }

    /** Includes photos that are hidden from the gallery, if [canIncludeHidden], or leaves them out. */
    fun includeHidden(isIncluded: Boolean) {
        hiddenPhotos.isIncluded = isIncluded
        refresh()
    }

    /** Rates the photos in the chosen dates that have no score yet. */
    fun startScan() = scan(unscanned, isRescan = false)

    /** Has the AI rate [photos] that already have a score. Until then, they keep the old one. */
    fun rescan(photos: List<Photo>) {
        stopChoosingRescan()
        scan(photos, isRescan = true)
    }

    fun startChoosingRescan() {
        rescanChoice = emptySet()
        isChoosingRescan = true
    }

    fun toggleRescan(photo: Photo) {
        rescanChoice = if (photo in rescanChoice) rescanChoice - photo else rescanChoice + photo
    }

    fun stopChoosingRescan() {
        isChoosingRescan = false
    }

    private fun scan(toScan: List<Photo>, isRescan: Boolean) {
        val settings = aiSettings ?: return
        if (scanJob?.isActive == true || toScan.isEmpty()) return

        val scorer = PhotoScorer(createAiClient(settings))
        var running = ScanState.Running(
            done = 0,
            total = toScan.size,
            skipped = 0,
            current = null,
            isRescan = isRescan
        )
        scan = running
        scanJob = viewModelScope.launch {
            try {
                scanPhotos(
                    photos = toScan,
                    parallel = aiSettingsStore.parallelRequests.value,
                    hashPhoto = library::hash,
                    recall = { photo, hash ->
                        if (isRescan) null else scoreStore.recall(photo, hash)
                    },
                    readPhoto = library::readForAi,
                    ratePhoto = scorer::score
                ).collect { event ->
                    running = when (event) {
                        is ScanEvent.Started -> running.copy(current = event.photo)
                        ScanEvent.Waiting -> running.copy(isWaiting = true)
                        is ScanEvent.Scored -> {
                            scoreStore.save(event.photo, event.hash, settings.model, event.score)
                            scores = scores + (event.photo to event.score)
                            running.copy(done = running.done + 1, isWaiting = false)
                        }
                        is ScanEvent.Recalled -> {
                            scores = scores + (event.photo to event.score)
                            running.copy(done = running.done + 1)
                        }
                        is ScanEvent.Skipped -> running.copy(
                            done = running.done + 1,
                            skipped = running.skipped + 1,
                            isWaiting = false
                        )
                    }
                    scan = running
                }
                scan = ScanState.Idle(skipped = running.skipped)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("MediaCleaner", "The scan stopped", e)
                scan = ScanState.Failed((e as? AiException)?.error)
            }
        }
    }

    /** The scores so far are kept, and the next scan continues from there. */
    fun stopScan() {
        scanJob?.cancel()
        scan = ScanState.Idle()
    }

    /** Selects a photo that matches the filters, or keeps it. */
    fun toggle(photo: Photo) {
        kept = if (photo in kept) kept - photo else kept + photo
    }

    /**
     * Has Android ask the user to confirm, several times if there are too many [photos]. It doesn't
     * ask about hidden ones. They can't be moved to the trash, so they are only deleted permanently.
     */
    fun delete(photos: List<Photo>, permanently: Boolean) {
        isDeletingPermanently = permanently
        val (hidden, visible) = photos.partition(Photo::isHidden)
        deleteQueue = visible.chunked(PhotoLibrary.MAX_PHOTOS_PER_REQUEST)
        hiddenToDelete = if (permanently) hidden else emptyList()
        hasDeletingFailed = false
        requestNextDeletion()
    }

    fun onDeleteRequestShown() {
        deleteRequest = null
    }

    fun onDeleteRequestAnswered(isConfirmed: Boolean) {
        if (isConfirmed) requestNextDeletion() else cancelDeletion()
        refresh()
    }

    private fun requestNextDeletion() {
        val next = deleteQueue.firstOrNull() ?: return deleteHidden()
        deleteQueue = deleteQueue.drop(1)
        viewModelScope.launch {
            try {
                deleteRequest = library.createDeleteRequest(next, isDeletingPermanently)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("MediaCleaner", "Could not delete the photos", e)
                cancelDeletion()
                hasDeletingFailed = true
            }
        }
    }

    private fun cancelDeletion() {
        deleteQueue = emptyList()
        hiddenToDelete = emptyList()
    }

    private fun deleteHidden() {
        val photos = hiddenToDelete
        hiddenToDelete = emptyList()
        if (photos.isEmpty()) return
        viewModelScope.launch {
            val deleted = hiddenPhotos.delete(photos)
            allPhotos = allPhotos?.filter { it !in deleted }
            if (deleted.size < photos.size) hasDeletingFailed = true
            refresh()
        }
    }
}
