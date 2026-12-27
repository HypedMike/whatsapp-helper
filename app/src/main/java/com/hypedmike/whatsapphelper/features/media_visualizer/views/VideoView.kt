package com.hypedmike.whatsapphelper.features.media_visualizer.views

import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.ui.PlayerView
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.media_visualizer.VideoPlayerViewModel

@Composable
fun VideoView(uri: Uri, viewModel: VideoPlayerViewModel = viewModel()) {
    LaunchedEffect(uri) { viewModel.open(uri) }

    val activity = LocalActivity.current
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        // Pause when leaving the app, but keep playing when the phone is rotated.
        if (activity?.isChangingConfigurations != true) viewModel.pause()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (viewModel.hasError) {
            Text(text = stringResource(R.string.video_error), color = Color.White)
        } else {
            AndroidView(
                factory = { context ->
                    PlayerView(context).apply {
                        player = viewModel.player
                        keepScreenOn = true
                    }
                },
                modifier = Modifier.fillMaxSize(),
                onRelease = { it.player = null }
            )
        }
    }
}
