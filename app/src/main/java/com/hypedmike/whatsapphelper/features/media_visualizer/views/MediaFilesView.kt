package com.hypedmike.whatsapphelper.features.media_visualizer.views

import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hypedmike.whatsapphelper.features.audio_to_text.SpeechModelsViewModel
import com.hypedmike.whatsapphelper.features.audio_to_text.TranscriptViewModel
import com.hypedmike.whatsapphelper.features.audio_to_text.views.TranscriptPanel
import com.hypedmike.whatsapphelper.features.media_visualizer.AudioPlayerViewModel
import com.hypedmike.whatsapphelper.features.media_visualizer.MediaState
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaFile
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaType
import com.hypedmike.whatsapphelper.features.media_visualizer.data.SortOrder
import java.time.LocalDate

/** The files of one type from one day. Audio plays here; [onOpenFile] gets images and videos. */
@Composable
fun MediaFilesView(
    state: MediaState,
    type: MediaType,
    date: LocalDate,
    sortOrder: SortOrder,
    onToggleSortOrder: () -> Unit,
    uriOf: (MediaFile) -> Uri?,
    speechModels: SpeechModelsViewModel,
    onOpenFile: (MediaFile) -> Unit
) {
    if (type == MediaType.AUDIO) {
        AudioFiles(state, date, sortOrder, onToggleSortOrder, uriOf, speechModels)
    } else {
        MediaFileList(
            state = state,
            type = type,
            date = date,
            sortOrder = sortOrder,
            onToggleSortOrder = onToggleSortOrder,
            onClick = onOpenFile
        )
    }
}

@Composable
private fun AudioFiles(
    state: MediaState,
    date: LocalDate,
    sortOrder: SortOrder,
    onToggleSortOrder: () -> Unit,
    uriOf: (MediaFile) -> Uri?,
    speechModels: SpeechModelsViewModel,
    player: AudioPlayerViewModel = viewModel(),
    transcript: TranscriptViewModel = viewModel()
) {
    val activity = LocalActivity.current
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        // Pause when leaving the app, but keep playing when the phone is rotated.
        if (activity?.isChangingConfigurations != true) player.pause()
    }
    LaunchedEffect(player.file?.documentId, speechModels.readyModel) {
        player.file?.let { file ->
            uriOf(file)?.let {
                transcript.transcribe(file.documentId, it, speechModels.readyModel)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f)) {
            MediaFileList(
                state = state,
                type = MediaType.AUDIO,
                date = date,
                sortOrder = sortOrder,
                onToggleSortOrder = onToggleSortOrder,
                selectedId = player.file?.documentId,
                onClick = { file -> uriOf(file)?.let { player.select(file, it) } }
            )
        }
        if (player.file != null) {
            TranscriptPanel(speechModels, transcript.state, onRetry = transcript::retry)
        }
        AudioPlayerBar(player)
    }
}

@Composable
private fun MediaFileList(
    state: MediaState,
    type: MediaType,
    date: LocalDate,
    sortOrder: SortOrder,
    onToggleSortOrder: () -> Unit,
    selectedId: String? = null,
    onClick: (MediaFile) -> Unit
) {
    MediaList(
        state = state,
        sortOrder = sortOrder,
        onToggleSortOrder = onToggleSortOrder,
        items = { it.files(type, date) },
        key = { it.documentId },
        scrollLabel = { it.lastModified.toDisplayTime() }
    ) { file ->
        ListItem(
            headlineContent = { Text(file.name) },
            supportingContent = { Text(file.lastModified.toDisplayDateTime()) },
            leadingContent = {
                Icon(painter = painterResource(type.iconRes), contentDescription = null)
            },
            colors = if (file.documentId == selectedId) {
                ListItemDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                )
            } else {
                ListItemDefaults.colors()
            },
            modifier = Modifier.clickable { onClick(file) }
        )
    }
}
