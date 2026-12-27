package com.hypedmike.whatsapphelper.features.media_visualizer.views

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.media_visualizer.AudioPlayerViewModel
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaFile
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaType
import com.hypedmike.whatsapphelper.ui.theme.WhatsappHelperTheme
import java.time.Instant

/** Controls for the selected audio file. Shows nothing until one is selected. */
@Composable
internal fun AudioPlayerBar(player: AudioPlayerViewModel) {
    val file = player.file ?: return
    AudioPlayerBarContent(
        file = file,
        isPlaying = player.isPlaying,
        hasError = player.hasError,
        positionMs = player.positionMs,
        durationMs = player.durationMs,
        onTogglePlayback = player::togglePlayback,
        onSeek = player::seekTo
    )
}

@Composable
private fun AudioPlayerBarContent(
    file: MediaFile,
    isPlaying: Boolean,
    hasError: Boolean,
    positionMs: Long,
    durationMs: Long,
    onTogglePlayback: () -> Unit,
    onSeek: (Long) -> Unit
) {
    // Where the thumb is while it is dragged. The audio only jumps there once it is released.
    var draggedMs by remember(file.documentId) { mutableStateOf<Float?>(null) }
    val shownMs = draggedMs ?: positionMs.toFloat()

    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 16.dp)
                ) {
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (hasError) {
                            stringResource(R.string.playback_error)
                        } else {
                            file.lastModified.toDisplayDateTime()
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (hasError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                FilledIconButton(onClick = onTogglePlayback) {
                    Icon(
                        painter = painterResource(
                            if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
                        ),
                        contentDescription = stringResource(
                            if (isPlaying) R.string.pause else R.string.play
                        )
                    )
                }
            }

            val positionLabel = stringResource(R.string.playback_position)
            Slider(
                value = shownMs.coerceIn(0f, durationMs.toFloat()),
                onValueChange = { draggedMs = it },
                onValueChangeFinished = {
                    draggedMs?.let { onSeek(it.toLong()) }
                    draggedMs = null
                },
                valueRange = 0f..durationMs.coerceAtLeast(1L).toFloat(),
                enabled = durationMs > 0,
                modifier = Modifier.semantics { contentDescription = positionLabel }
            )
            Row {
                Text(
                    text = DateUtils.formatElapsedTime(shownMs.toLong() / 1000),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium
                )
                Text(
                    text = DateUtils.formatElapsedTime(durationMs / 1000),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Preview
@Composable
private fun AudioPlayerBarPreview() {
    WhatsappHelperTheme {
        AudioPlayerBarContent(
            file = MediaFile("1", "PTT-20261220-WA0001.opus", MediaType.AUDIO, Instant.now()),
            isPlaying = true,
            hasError = false,
            positionMs = 12_000,
            durationMs = 45_000,
            onTogglePlayback = {},
            onSeek = {}
        )
    }
}
