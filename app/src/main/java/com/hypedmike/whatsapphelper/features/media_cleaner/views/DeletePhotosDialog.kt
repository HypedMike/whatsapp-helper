package com.hypedmike.whatsapphelper.features.media_cleaner.views

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.hypedmike.whatsapphelper.R

/**
 * Lets the user choose how to delete [count] photos. Android asks them to confirm afterwards, except
 * for the [hiddenCount] photos that are hidden from the gallery. Those can't be moved to the trash.
 */
@Composable
fun DeletePhotosDialog(
    count: Int,
    hiddenCount: Int,
    onDelete: (permanently: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val canTrash = hiddenCount < count
    var permanently by rememberSaveable { mutableStateOf(!canTrash) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pluralStringResource(R.plurals.media_cleaner_delete_title, count, count)) },
        text = {
            Column(modifier = Modifier.selectableGroup()) {
                if (canTrash) {
                    DeleteOption(
                        name = R.string.media_cleaner_trash,
                        description = R.string.media_cleaner_trash_description,
                        isSelected = !permanently,
                        onSelect = { permanently = false }
                    )
                }
                DeleteOption(
                    name = R.string.media_cleaner_delete_permanently,
                    description = R.string.media_cleaner_delete_permanently_description,
                    isSelected = permanently,
                    onSelect = { permanently = true }
                )
                if (hiddenCount > 0) {
                    Text(
                        text = if (canTrash) {
                            pluralStringResource(
                                R.plurals.media_cleaner_delete_some_hidden, hiddenCount, hiddenCount
                            )
                        } else {
                            stringResource(R.string.media_cleaner_delete_all_hidden)
                        },
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDelete(permanently) }) {
                Text(
                    text = stringResource(
                        if (permanently) R.string.delete else R.string.media_cleaner_trash
                    ),
                    color = if (permanently) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun DeleteOption(
    @StringRes name: Int,
    @StringRes description: Int,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = isSelected, onClick = null)
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(
                text = stringResource(name),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(text = stringResource(description), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
