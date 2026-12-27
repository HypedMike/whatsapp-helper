package com.hypedmike.whatsapphelper.features.media_visualizer.views

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.media_visualizer.MediaState
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaType
import java.time.LocalDate

/** Shortcuts to the folders of the last 7 days. Shows nothing if there are none. */
@Composable
fun RecentMediaSection(state: MediaState, onOpenFolder: (MediaType, LocalDate) -> Unit) {
    val loaded = state as? MediaState.Loaded ?: return
    val today = LocalDate.now()
    val folders = remember(loaded.library, today) { loaded.library.recentFolders(today) }
    if (folders.isEmpty()) return

    Column {
        Text(
            text = stringResource(R.string.recent_media_title),
            style = MaterialTheme.typography.titleLarge
        )
        if (loaded.isLoading) {
            Text(
                text = stringResource(R.string.recent_media_checking),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        folders.forEach { (date, foldersOfDay) ->
            Text(
                text = when (date) {
                    today -> stringResource(R.string.today)
                    today.minusDays(1) -> stringResource(R.string.yesterday)
                    else -> date.toDisplayDate()
                },
                modifier = Modifier.padding(top = 16.dp),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            foldersOfDay.forEach { folder ->
                FolderRow(
                    name = stringResource(folder.type.titleRes),
                    fileCount = folder.fileCount,
                    onClick = { onOpenFolder(folder.type, date) }
                )
            }
        }
    }
}
