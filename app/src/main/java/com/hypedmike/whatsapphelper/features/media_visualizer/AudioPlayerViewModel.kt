package com.hypedmike.whatsapphelper.features.media_visualizer

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaFile
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Plays one audio file at a time. Playback ends when the screen that owns this is closed. */
class AudioPlayerViewModel(application: Application) : AndroidViewModel(application) {
    // Pauses for calls and other apps' audio, and when headphones are unplugged.
    private val player = ExoPlayer.Builder(application)
        .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ true)
        .setHandleAudioBecomingNoisy(true)
        .build()

    /** The selected file, or null until one is tapped. */
    var file by mutableStateOf<MediaFile?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var hasError by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set

    /** 0 until the file is opened. */
    var durationMs by mutableLongStateOf(0L)
        private set

    init {
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = updateState()

            override fun onPlayerError(error: PlaybackException) {
                Log.w("AudioPlayer", "Could not play the file", error)
            }
        })
        viewModelScope.launch {
            // The player reports events, but not the position moving forward.
            while (true) {
                if (isPlaying) positionMs = player.currentPosition
                delay(POSITION_INTERVAL_MS)
            }
        }
    }

    /** Plays [file] from the start, or pauses or resumes it if it is already selected. */
    fun select(file: MediaFile, uri: Uri) {
        if (file.documentId == this.file?.documentId) {
            togglePlayback()
            return
        }
        this.file = file
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.play()
    }

    fun togglePlayback() {
        if (isPlaying) {
            player.pause()
            return
        }
        when (player.playbackState) {
            Player.STATE_ENDED -> player.seekTo(0)
            Player.STATE_IDLE -> player.prepare() // Try again after an error.
        }
        player.play()
    }

    fun pause() = player.pause()

    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs)
    }

    private fun updateState() {
        val isActive = player.playbackState == Player.STATE_READY ||
            player.playbackState == Player.STATE_BUFFERING
        isPlaying = player.playWhenReady && isActive
        hasError = player.playerError != null
        positionMs = player.currentPosition
        durationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
    }

    override fun onCleared() {
        player.release()
    }

    private companion object {
        const val POSITION_INTERVAL_MS = 200L
    }
}
