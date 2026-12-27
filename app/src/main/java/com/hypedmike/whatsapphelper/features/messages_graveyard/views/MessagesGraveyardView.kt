package com.hypedmike.whatsapphelper.features.messages_graveyard.views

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
import androidx.compose.material3.ListItem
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.messages_graveyard.MessagesGraveyardViewModel
import com.hypedmike.whatsapphelper.features.messages_graveyard.data.SavedMessage
import com.hypedmike.whatsapphelper.ui.components.AppButton
import com.hypedmike.whatsapphelper.ui.theme.WhatsappHelperTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun MessagesGraveyardView(
    modifier: Modifier = Modifier,
    viewModel: MessagesGraveyardViewModel = viewModel()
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

    MessagesGraveyardContent(
        hasAccess = viewModel.hasAccess,
        messages = viewModel.messages,
        onlyTombstones = onlyTombstones,
        onOnlyTombstonesChange = { onlyTombstones = it },
        onOpenSettings = openSettings,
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

/** [messages] is null until they are read. */
@Composable
private fun MessagesGraveyardContent(
    hasAccess: Boolean,
    messages: List<SavedMessage>?,
    onlyTombstones: Boolean,
    onOnlyTombstonesChange: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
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
        LazyColumn {
            items(shown.orEmpty()) { MessageRow(it) }
        }
    }
}

@Composable
private fun MessageRow(message: SavedMessage) {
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
        }
    )
}

@Preview(showBackground = true)
@Composable
fun MessagesGraveyardViewPreview() {
    WhatsappHelperTheme {
        MessagesGraveyardContent(
            hasAccess = true,
            messages = listOf(
                SavedMessage("1", "Family", "Anna", "Dinner at 8?", Instant.now(), isDeleted = true),
                SavedMessage("2", "Marco", "Marco", "See you tomorrow", Instant.now())
            ),
            onlyTombstones = false,
            onOnlyTombstonesChange = {},
            onOpenSettings = {}
        )
    }
}
