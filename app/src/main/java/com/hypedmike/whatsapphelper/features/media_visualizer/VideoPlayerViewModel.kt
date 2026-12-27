package com.hypedmike.whatsapphelper.features.media_visualizer

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/** Plays a video straight from the phone's storage, without copying it into the app. */
class VideoPlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val exoPlayer = ExoPlayer.Builder(application)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            /* handleAudioFocus = */ true
        )
        .setHandleAudioBecomingNoisy(true)
        .build()
    private var openedUri: Uri? = null

    val player: Player get() = exoPlayer
    var hasError by mutableStateOf(false)
        private set

    init {
        exoPlayer.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Log.w("VideoPlayer", "Could not play the video", error)
                hasError = true
            }
        })
    }

    /** Starts playing [uri], unless it is already open, for example after rotating the phone. */
    fun open(uri: Uri) {
        if (uri == openedUri) return
        openedUri = uri
        hasError = false
        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.prepare()
        exoPlayer.play()
    }

    fun pause() = exoPlayer.pause()

    override fun onCleared() {
        exoPlayer.release()
    }
}
