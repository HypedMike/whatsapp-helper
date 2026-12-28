package com.hypedmike.whatsapphelper.features.messages_graveyard.views

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.media_visualizer.AudioPlayerViewModel
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaFile
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaType
import com.hypedmike.whatsapphelper.features.media_visualizer.views.AudioPlayerBar
import com.hypedmike.whatsapphelper.features.messages_graveyard.MessagesGraveyardViewModel
import com.hypedmike.whatsapphelper.features.messages_graveyard.data.SavedMessage
import com.hypedmike.whatsapphelper.ui.components.AppButton
import com.hypedmike.whatsapphelper.ui.theme.WhatsappHelperTheme
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun MessagesGraveyardView(
    modifier: Modifier = Modifier,
    viewModel: MessagesGraveyardViewModel = viewModel(),
    player: AudioPlayerViewModel = viewModel()
) {
    val context = LocalContext.current
    val openSettings = { context.startActivity(viewModel.accessSettingsIntent) }
    // Asks once each time the page is opened. After that, the button on the page remains.
    var askForAccess by rememberSaveable { mutableStateOf(true) }

    var onlyTombstones by rememberSaveable { mutableStateOf(true) }

    // Also runs when the user comes back from the settings.
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshAccess()
        onPauseOrDispose {}
    }

    val activity = LocalActivity.current
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        // Pause when leaving the app, but keep playing when the phone is rotated.
        if (activity?.isChangingConfigurations != true) player.pause()
    }

    MessagesGraveyardContent(
        hasAccess = viewModel.hasAccess,
        hasMediaDirectory = viewModel.hasMediaDirectory,
        messages = viewModel.messages,
        onlyTombstones = onlyTombstones,
        onOnlyTombstonesChange = { onlyTombstones = it },
        onOpenSettings = openSettings,
        selectedAudioId = player.file?.documentId,
        isPlaying = player.isPlaying,
        onPlay = { message, audio -> player.select(message.toMediaFile(audio), audio.toUri()) },
        playerBar = { AudioPlayerBar(player) },
        modifier = modifier
    )

    if (askForAccess && !viewModel.hasAccess) {
        AlertDialog(
            onDismissRequest = { askForAccess = false },
            title = { Text(stringResource(R.string.notification_access_title)) },
            text = { Text(stringResource(R.string.notification_access_message)) },
            confirmButton = {
                TextButton(onClick = { askForAccess = false; openSettings() }) {
                    Text(stringResource(R.string.notification_access_open_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = { askForAccess = false }) {
                    Text(stringResource(R.string.notification_access_not_now))
                }
            }
        )
    }
}

private fun SavedMessage.toMediaFile(audio: File) = MediaFile(
    documentId = audio.name,
    // In one-to-one chats the title already is the sender.
    name = if (sender.isEmpty() || sender == chatTitle) chatTitle else "$chatTitle: $sender",
    type = MediaType.AUDIO,
    lastModified = sentAt
)

/** [messages] is null until they are read. [selectedAudioId] is the name of its audio file. */
@Composable
private fun MessagesGraveyardContent(
    hasAccess: Boolean,
    hasMediaDirectory: Boolean,
    messages: List<SavedMessage>?,
    onlyTombstones: Boolean,
    onOnlyTombstonesChange: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    selectedAudioId: String?,
    isPlaying: Boolean,
    onPlay: (SavedMessage, File) -> Unit,
    playerBar: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val shown = remember(messages, onlyTombstones) {
        if (onlyTombstones) messages?.filter { it.isDeleted } else messages
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (!hasAccess) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(stringResource(R.string.notification_access_needed))
                AppButton(
                    text = stringResource(R.string.notification_access_open_settings),
                    onClick = onOpenSettings
                )
            }
        }
        if (!hasMediaDirectory) {
            Text(
                text = stringResource(R.string.messages_graveyard_needs_directory),
                modifier = Modifier.padding(16.dp)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = onlyTombstones,
                    role = Role.Switch,
                    onValueChange = onOnlyTombstonesChange
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.messages_graveyard_only_tombstones))
            Switch(checked = onlyTombstones, onCheckedChange = null)
        }
        if (hasAccess && shown?.isEmpty() == true) {
            Text(
                text = stringResource(
                    if (onlyTombstones) R.string.messages_graveyard_no_tombstones
                    else R.string.messages_graveyard_empty
                ),
                modifier = Modifier.padding(16.dp)
            )
        }
        LazyColumn(modifier = Modifier.weight(1f)) {
            items(shown.orEmpty()) { message ->
                val isSelected = message.audio != null && message.audio.name == selectedAudioId
                MessageRow(
                    message = message,
                    isSelected = isSelected,
                    isPlaying = isSelected && isPlaying,
                    onPlay = message.audio?.let { audio -> { onPlay(message, audio) } }
                )
            }
        }
        playerBar()
    }
}

/** [onPlay] also pauses. It is null if the message has no audio. */
@Composable
private fun MessageRow(
    message: SavedMessage,
    isSelected: Boolean,
    isPlaying: Boolean,
    onPlay: (() -> Unit)?
) {
    val timeFormat = remember {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withZone(ZoneId.systemDefault())
    }
    val sender = message.sender.ifEmpty { stringResource(R.string.messages_graveyard_you) }

    ListItem(
        overlineContent = { Text(timeFormat.format(message.sentAt)) },
        headlineContent = { Text(message.chatTitle) },
        supportingContent = {
            // In one-to-one chats the title already is the sender.
            Text(if (sender == message.chatTitle) message.text else "$sender: ${message.text}")
        },
        trailingContent = if (message.isDeleted) {
            {
                Text(
                    text = stringResource(R.string.messages_graveyard_deleted),
                    color = MaterialTheme.colorScheme.error
                )
            }
        } else {
            null
        },
        leadingContent = if (onPlay != null) {
            {
                Icon(
                    painter = painterResource(
                        if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
                    ),
                    contentDescription = stringResource(
                        if (isPlaying) R.string.pause else R.string.play
                    )
                )
            }
        } else {
            null
        },
        colors = if (isSelected) {
            ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        } else {
            ListItemDefaults.colors()
        },
        modifier = if (onPlay != null) Modifier.clickable(onClick = onPlay) else Modifier
    )
}

@Preview(showBackground = true)
@Composable
fun MessagesGraveyardViewPreview() {
    WhatsappHelperTheme {
        MessagesGraveyardContent(
            hasAccess = true,
            hasMediaDirectory = true,
            messages = listOf(
                SavedMessage("1", "Family", "Anna", "Dinner at 8?", Instant.now(), isDeleted = true),
                SavedMessage(
                    "3", "Luca", "Luca", "🎤 Voice message (0:12)", Instant.now(),
                    isDeleted = true, audio = File("3.opus")
                ),
                SavedMessage("2", "Marco", "Marco", "See you tomorrow", Instant.now())
            ),
            onlyTombstones = false,
            onOnlyTombstonesChange = {},
            onOpenSettings = {},
            selectedAudioId = null,
            isPlaying = false,
            onPlay = { _, _ -> },
            playerBar = {}
        )
    }
}
