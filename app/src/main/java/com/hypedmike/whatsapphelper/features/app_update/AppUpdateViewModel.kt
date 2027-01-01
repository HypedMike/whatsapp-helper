package com.hypedmike.whatsapphelper.features.app_update

import android.app.Application
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hypedmike.whatsapphelper.features.app_update.data.AppRelease
import com.hypedmike.whatsapphelper.features.app_update.data.AppUpdater
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface UpdateState {
    /** There is no update, or the user doesn't want it now. */
    data object None : UpdateState
    data class Available(val release: AppRelease, val hasFailed: Boolean = false) : UpdateState

    /** [progress] goes from 0 to 1. */
    data class Downloading(val release: AppRelease, val progress: Float) : UpdateState
    data class Downloaded(val release: AppRelease, val apk: File) : UpdateState
}

/** Offers a newer version of the app, if there is one. */
class AppUpdateViewModel(application: Application) : AndroidViewModel(application) {
    private val updater = AppUpdater(application)
    private var check: Job? = null
    private var download: Job? = null
    private var checkedAt: Long? = null

    /** Not offered again until the app is restarted. */
    private var declinedVersion: String? = null

    var state by mutableStateOf<UpdateState>(UpdateState.None)
        private set

    /** Call this every time the app is opened. Does nothing if it was checked recently. */
    fun checkForUpdate() {
        if (state != UpdateState.None || check?.isActive == true) return
        val now = SystemClock.elapsedRealtime()
        if (checkedAt?.let { now - it < CHECK_INTERVAL_MS } == true) return

        check = viewModelScope.launch {
            try {
                val release = updater.findUpdate()
                checkedAt = now
                if (release != null && release.version != declinedVersion) {
                    state = UpdateState.Available(release)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // For example, the phone is offline. It is tried again when the app is reopened.
                Log.w(TAG, "Could not check for updates", e)
            }
        }
    }

    fun download() {
        val release = (state as? UpdateState.Available)?.release ?: return
        state = UpdateState.Downloading(release, 0f)
        val previous = download
        download = viewModelScope.launch {
            // Two downloads would write to the same file.
            previous?.join()
            state = try {
                val apk = updater.download(release) {
                    // Does nothing if the download was stopped meanwhile.
                    withContext(Dispatchers.Main.immediate) {
                        state = UpdateState.Downloading(release, it)
                    }
                }
                UpdateState.Downloaded(release, apk)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Could not download the update", e)
                UpdateState.Available(release, hasFailed = true)
            }
        }
    }

    /** Also stops the download. What was downloaded is kept, so it can be continued later. */
    fun decline() {
        declinedVersion = when (val state = state) {
            UpdateState.None -> return
            is UpdateState.Available -> state.release.version
            is UpdateState.Downloading -> state.release.version
            is UpdateState.Downloaded -> state.release.version
        }
        download?.cancel()
        state = UpdateState.None
    }

    fun installIntent(apk: File): Intent = updater.installIntent(apk)

    private companion object {
        const val TAG = "AppUpdate"

        /** GitHub limits how often it can be asked. */
        const val CHECK_INTERVAL_MS = 15 * 60_000L
    }
}
