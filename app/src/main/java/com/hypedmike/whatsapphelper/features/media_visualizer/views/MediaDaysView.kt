package com.hypedmike.whatsapphelper.features.media_visualizer.views

import androidx.compose.runtime.Composable
import com.hypedmike.whatsapphelper.features.media_visualizer.MediaState
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaType
import com.hypedmike.whatsapphelper.features.media_visualizer.data.SortOrder
import java.time.LocalDate

/** One folder per day, for a single type of media. */
@Composable
fun MediaDaysView(
    state: MediaState,
    type: MediaType,
    sortOrder: SortOrder,
    onToggleSortOrder: () -> Unit,
    onOpenDay: (LocalDate) -> Unit
) {
    MediaList(
        state = state,
        sortOrder = sortOrder,
        onToggleSortOrder = onToggleSortOrder,
        items = { it.days(type) },
        key = { it.date.toString() },
        scrollLabel = { it.date.toDisplayDate() }
    ) { day ->
        FolderRow(
            name = day.date.toDisplayDate(),
            fileCount = day.files.size,
            onClick = { onOpenDay(day.date) }
        )
    }
}
