package com.hypedmike.whatsapphelper.features.media_visualizer.views

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.media_visualizer.MediaState
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaLibrary
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaType
import com.hypedmike.whatsapphelper.features.media_visualizer.data.SortOrder
import com.hypedmike.whatsapphelper.ui.components.FastScroller
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@get:StringRes
val MediaType.titleRes: Int
    get() = when (this) {
        MediaType.AUDIO -> R.string.media_audio
        MediaType.IMAGE -> R.string.media_images
        MediaType.VIDEO -> R.string.media_videos
    }

@get:DrawableRes
internal val MediaType.iconRes: Int
    get() = when (this) {
        MediaType.AUDIO -> R.drawable.ic_audio
        MediaType.IMAGE -> R.drawable.ic_image
        MediaType.VIDEO -> R.drawable.ic_video
    }

fun LocalDate.toDisplayDate(): String =
    format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))

internal fun Instant.toDisplayDateTime(): String =
    atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG, FormatStyle.SHORT))

internal fun Instant.toDisplayTime(): String =
    atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

@get:StringRes
internal val SortOrder.nameRes: Int
    get() = when (this) {
        SortOrder.LATEST_FIRST -> R.string.sort_latest_first
        SortOrder.OLDEST_FIRST -> R.string.sort_oldest_first
    }

/** [fileCount] is null while it isn't known yet. */
@Composable
internal fun FolderRow(name: String, fileCount: Int?, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(name) },
        supportingContent = fileCount?.let {
            { Text(pluralStringResource(R.plurals.file_count, it, it)) }
        },
        leadingContent = {
            Icon(
                painter = painterResource(R.drawable.ic_folder),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

/**
 * Lists the [items] found so far, with a progress bar on top until all files are read.
 * [items] must return the newest ones first. [scrollLabel] is shown while scrolling quickly.
 */
@Composable
internal fun <T> MediaList(
    state: MediaState,
    sortOrder: SortOrder,
    onToggleSortOrder: () -> Unit,
    items: (MediaLibrary) -> List<T>,
    key: (T) -> String,
    scrollLabel: (T) -> String,
    row: @Composable LazyItemScope.(T) -> Unit
) {
    if (state == MediaState.Error) {
        MediaErrorMessage()
        return
    }
    val loaded = state as? MediaState.Loaded
    val isLoading = loaded == null || loaded.isLoading
    val newestFirst = loaded?.library?.let(items).orEmpty()
    val found = when (sortOrder) {
        SortOrder.LATEST_FIRST -> newestFirst
        SortOrder.OLDEST_FIRST -> newestFirst.asReversed()
    }
    val listState = rememberLazyListState()

    Column(modifier = Modifier.fillMaxSize()) {
        if (isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        if (found.isEmpty()) {
            Text(
                text = stringResource(
                    if (isLoading) R.string.media_loading else R.string.media_no_files
                ),
                modifier = Modifier.padding(16.dp)
            )
        } else {
            SortButton(
                sortOrder = sortOrder,
                onClick = {
                    onToggleSortOrder()
                    listState.requestScrollToItem(0)
                },
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(end = 8.dp)
            )
        }

        // While loading, items are inserted above the current ones: stay at the top if already there.
        SideEffect {
            if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
                listState.requestScrollToItem(0)
            }
        }
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(modifier = Modifier.fillMaxSize(), state = listState) {
                items(found, key = key) { row(it) }
            }
            FastScroller(
                listState = listState,
                label = { index -> found.getOrNull(index)?.let(scrollLabel).orEmpty() },
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }
    }
}

/** Shows the current order. Tapping it switches to the other one. */
@Composable
private fun SortButton(sortOrder: SortOrder, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(onClick = onClick, modifier = modifier) {
        Icon(
            painter = painterResource(R.drawable.ic_sort),
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = stringResource(sortOrder.nameRes),
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

@Composable
internal fun MediaErrorMessage() {
    Text(
        text = stringResource(R.string.media_error),
        modifier = Modifier.padding(16.dp),
        color = MaterialTheme.colorScheme.error
    )
}
