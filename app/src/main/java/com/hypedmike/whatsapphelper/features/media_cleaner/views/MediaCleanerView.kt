package com.hypedmike.whatsapphelper.features.media_cleaner.views

import android.app.Activity
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.ai.views.messageRes
import com.hypedmike.whatsapphelper.features.ai.views.nameRes
import com.hypedmike.whatsapphelper.features.ai.views.withLocalNetworkAccess
import com.hypedmike.whatsapphelper.features.media_cleaner.MediaCleanerViewModel
import com.hypedmike.whatsapphelper.features.media_cleaner.ScanState
import com.hypedmike.whatsapphelper.features.media_cleaner.data.Photo
import com.hypedmike.whatsapphelper.features.media_cleaner.data.PhotoFilter
import com.hypedmike.whatsapphelper.features.media_visualizer.MediaVisualizerViewModel
import com.hypedmike.whatsapphelper.features.media_visualizer.views.rememberDirectoryChooser
import com.hypedmike.whatsapphelper.features.media_visualizer.views.toDisplayDate
import com.hypedmike.whatsapphelper.ui.components.AppButton
import kotlin.math.roundToInt

/** Rates the photos on the phone with AI, then deletes the ones the user doesn't need. */
@Composable
fun MediaCleanerView(
    viewModel: MediaCleanerViewModel,
    mediaVisualizer: MediaVisualizerViewModel,
    onOpenAiSettings: () -> Unit
) {
    val context = LocalContext.current
    var access by remember { mutableStateOf(context.photoAccess()) }

    fun update() {
        access = context.photoAccess()
        if (access != PhotoAccess.NONE) viewModel.refresh()
    }
    // Access and photos may change while the app is in the background.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { update() }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { update() }
    val requestAccess = { permissionLauncher.launch(photoPermissions) }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { viewModel.onDeleteRequestAnswered(isConfirmed = it.resultCode == Activity.RESULT_OK) }
    val deleteRequest = viewModel.deleteRequest
    LaunchedEffect(deleteRequest) {
        if (deleteRequest != null) {
            viewModel.onDeleteRequestShown()
            deleteLauncher.launch(IntentSenderRequest.Builder(deleteRequest).build())
        }
    }

    // The hidden photos are in the directory that is chosen in the media visualizer.
    val chooseDirectory = rememberDirectoryChooser(
        mediaVisualizer,
        onChosen = { viewModel.includeHidden(true) }
    )

    if (viewModel.scan is ScanState.Running) KeepScreenOn()

    if (access == PhotoAccess.NONE) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.media_cleaner_needs_access))
            AppButton(
                text = stringResource(R.string.media_cleaner_allow_access),
                onClick = requestAccess
            )
            Text(
                text = stringResource(R.string.media_cleaner_access_hint),
                style = MaterialTheme.typography.bodySmall
            )
        }
    } else {
        MediaCleanerContent(
            viewModel = viewModel,
            onOpenAiSettings = onOpenAiSettings,
            // Null when there is nothing more to allow.
            onAllowMore = requestAccess.takeIf { access == PhotoAccess.PARTIAL },
            onIncludeHidden = { isIncluded ->
                if (isIncluded && !viewModel.canIncludeHidden) {
                    chooseDirectory()
                } else {
                    viewModel.includeHidden(isIncluded)
                }
            }
        )
    }
}

/** The phone would stop the scan soon after its screen turns off. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
private fun MediaCleanerContent(
    viewModel: MediaCleanerViewModel,
    onOpenAiSettings: () -> Unit,
    onAllowMore: (() -> Unit)?,
    onIncludeHidden: (Boolean) -> Unit
) {
    var isChoosingDates by rememberSaveable { mutableStateOf(false) }
    var opened by remember { mutableStateOf<Photo?>(null) }
    // What was selected when the user pressed delete: a running scan may select more photos.
    var toDelete by remember { mutableStateOf<List<Photo>?>(null) }

    val matches = viewModel.matches
    val selected = viewModel.selected
    val chosenForRescan = viewModel.chosenForRescan.toSet()
    val rescan = withLocalNetworkAccess(viewModel.aiSettings?.provider) {
        viewModel.rescan(viewModel.chosenForRescan)
    }
    BackHandler(enabled = viewModel.isChoosingRescan, onBack = viewModel::stopChoosingRescan)
    Column(modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 110.dp),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            fullWidthItem {
                AiRow(viewModel, onClick = onOpenAiSettings)
            }
            fullWidthItem {
                DatesRow(viewModel, onClick = { isChoosingDates = true })
            }
            fullWidthItem {
                HiddenPhotosRow(viewModel, onChange = onIncludeHidden)
            }
            if (onAllowMore != null) {
                fullWidthItem {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text(stringResource(R.string.media_cleaner_partial_access))
                        TextButton(onClick = onAllowMore) {
                            Text(stringResource(R.string.media_cleaner_allow_more))
                        }
                    }
                }
            }
            fullWidthItem {
                ScanSection(viewModel, onSetUpAi = onOpenAiSettings)
            }
            if (viewModel.isChoosingRescan) {
                items(viewModel.scanned, key = Photo::id) { photo ->
                    PhotoTile(
                        photo = photo,
                        score = viewModel.scores[photo],
                        isSelected = photo in chosenForRescan,
                        selectLabel = stringResource(
                            R.string.media_cleaner_select_rescan, photo.name
                        ),
                        onToggle = { viewModel.toggleRescan(photo) },
                        onOpen = { opened = photo }
                    )
                }
                return@LazyVerticalGrid
            }
            if (viewModel.scanned.isNotEmpty()) {
                fullWidthItem {
                    FilterSection(
                        filter = viewModel.filter,
                        onChange = { viewModel.filter = it },
                        matchCount = matches.size
                    )
                }
            }
            items(matches, key = Photo::id) { photo ->
                PhotoTile(
                    photo = photo,
                    score = viewModel.scores[photo],
                    isSelected = photo !in viewModel.kept,
                    selectLabel = stringResource(R.string.media_cleaner_select, photo.name),
                    onToggle = { viewModel.toggle(photo) },
                    onOpen = { opened = photo }
                )
            }
        }
        if (viewModel.hasDeletingFailed) {
            ErrorText(
                text = stringResource(R.string.media_cleaner_delete_error),
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
        if (viewModel.isChoosingRescan) {
            AppButton(
                text = pluralStringResource(
                    R.plurals.media_cleaner_rescan, chosenForRescan.size, chosenForRescan.size
                ),
                onClick = rescan,
                modifier = Modifier.padding(16.dp),
                enabled = chosenForRescan.isNotEmpty()
            )
        } else if (selected.isNotEmpty()) {
            val size = Formatter.formatShortFileSize(
                LocalContext.current,
                selected.sumOf(Photo::size)
            )
            AppButton(
                text = pluralStringResource(
                    R.plurals.media_cleaner_delete, selected.size, selected.size, size
                ),
                onClick = { toDelete = selected },
                modifier = Modifier.padding(16.dp)
            )
        }
    }

    if (isChoosingDates) {
        DateRangeDialog(
            range = viewModel.dateRange,
            onChoose = {
                viewModel.dateRange = it
                isChoosingDates = false
            },
            onDismiss = { isChoosingDates = false }
        )
    }
    opened?.let { PhotoPreview(it, viewModel.scores[it], onDismiss = { opened = null }) }
    toDelete?.let { photos ->
        DeletePhotosDialog(
            count = photos.size,
            hiddenCount = photos.count(Photo::isHidden),
            onDelete = { permanently ->
                toDelete = null
                viewModel.delete(photos, permanently)
            },
            onDismiss = { toDelete = null }
        )
    }
}

private fun LazyGridScope.fullWidthItem(content: @Composable () -> Unit) =
    item(span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun AiRow(viewModel: MediaCleanerViewModel, onClick: () -> Unit) {
    val settings = viewModel.aiSettings
    ListItem(
        headlineContent = { Text(stringResource(R.string.ai_settings_title)) },
        supportingContent = {
            Text(
                if (settings == null) {
                    stringResource(R.string.ai_settings_none)
                } else {
                    "${stringResource(settings.provider.nameRes)} · ${settings.model}"
                }
            )
        },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
private fun DatesRow(viewModel: MediaCleanerViewModel, onClick: () -> Unit) {
    val range = viewModel.dateRange
    ListItem(
        headlineContent = { Text(stringResource(R.string.media_cleaner_dates)) },
        supportingContent = {
            Text(
                when {
                    range == null -> stringResource(R.string.media_cleaner_dates_all)
                    range.first == range.last -> range.first.toDisplayDate()
                    else -> "${range.first.toDisplayDate()} – ${range.last.toDisplayDate()}"
                }
            )
        },
        // The scan already has its photos, so changing the dates now would be confusing.
        modifier = Modifier.clickable(
            enabled = viewModel.scan !is ScanState.Running,
            onClick = onClick
        )
    )
}

@Composable
private fun HiddenPhotosRow(viewModel: MediaCleanerViewModel, onChange: (Boolean) -> Unit) {
    val isEnabled = viewModel.scan !is ScanState.Running
    ListItem(
        headlineContent = { Text(stringResource(R.string.media_cleaner_hidden)) },
        supportingContent = {
            if (viewModel.hasFindingHiddenFailed) {
                ErrorText(stringResource(R.string.media_error))
            } else {
                Text(
                    stringResource(
                        when {
                            viewModel.isFindingHidden -> R.string.media_cleaner_hidden_loading
                            viewModel.canIncludeHidden -> R.string.media_cleaner_hidden_description
                            else -> R.string.media_cleaner_hidden_needs_directory
                        }
                    )
                )
            }
        },
        trailingContent = {
            Switch(
                checked = viewModel.includesHidden,
                onCheckedChange = null,
                enabled = isEnabled
            )
        },
        modifier = Modifier.toggleable(
            value = viewModel.includesHidden,
            enabled = isEnabled,
            role = Role.Switch,
            onValueChange = onChange
        )
    )
}

@Composable
private fun ScanSection(viewModel: MediaCleanerViewModel, onSetUpAi: () -> Unit) {
    val startScan = withLocalNetworkAccess(viewModel.aiSettings?.provider, viewModel::startScan)
    val photos = viewModel.photos
    val unscanned = viewModel.unscanned.size
    val scanned = viewModel.scanned.size
    var isConfirmingRescan by rememberSaveable { mutableStateOf(false) }
    val rescanAll = withLocalNetworkAccess(viewModel.aiSettings?.provider) {
        viewModel.rescan(viewModel.scanned)
    }

    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (viewModel.hasLoadingFailed) {
            ErrorText(stringResource(R.string.media_cleaner_load_error))
        }
        if (photos == null) {
            if (!viewModel.hasLoadingFailed) Text(stringResource(R.string.media_cleaner_loading))
            return@Column
        }
        val scan = viewModel.scan
        if (scan is ScanState.Running) {
            ScanProgress(scan)
            AppButton(
                text = stringResource(R.string.media_cleaner_stop),
                onClick = viewModel::stopScan
            )
            return@Column
        }
        if (viewModel.isChoosingRescan) {
            Text(stringResource(R.string.media_cleaner_rescan_choosing))
            TextButton(onClick = viewModel::stopChoosingRescan) {
                Text(stringResource(R.string.cancel))
            }
            return@Column
        }
        if (scan is ScanState.Failed) {
            ErrorText(
                stringResource(scan.error?.messageRes ?: R.string.media_cleaner_scan_error)
            )
        }
        if (scan is ScanState.Idle && scan.skipped > 0) {
            Text(
                pluralStringResource(
                    R.plurals.media_cleaner_skipped, scan.skipped, scan.skipped
                )
            )
        }
        Text(
            when {
                photos.isEmpty() -> stringResource(R.string.media_cleaner_no_photos)
                unscanned == 0 -> stringResource(R.string.media_cleaner_all_scanned)
                else -> pluralStringResource(
                    R.plurals.media_cleaner_unscanned, photos.size, unscanned, photos.size
                )
            }
        )
        if (viewModel.aiSettings == null) {
            AppButton(text = stringResource(R.string.ai_settings_set_up), onClick = onSetUpAi)
        } else if (unscanned > 0) {
            AppButton(
                text = pluralStringResource(R.plurals.media_cleaner_scan, unscanned, unscanned),
                onClick = startScan
            )
        }
        if (viewModel.aiSettings != null && scanned > 0) {
            Column {
                TextButton(onClick = { isConfirmingRescan = true }) {
                    Text(stringResource(R.string.media_cleaner_rescan_all))
                }
                TextButton(onClick = viewModel::startChoosingRescan) {
                    Text(stringResource(R.string.media_cleaner_rescan_choose))
                }
            }
        }
    }

    if (isConfirmingRescan) {
        AlertDialog(
            onDismissRequest = { isConfirmingRescan = false },
            title = {
                Text(
                    pluralStringResource(R.plurals.media_cleaner_rescan_title, scanned, scanned)
                )
            },
            text = { Text(stringResource(R.string.media_cleaner_rescan_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        isConfirmingRescan = false
                        rescanAll()
                    }
                ) {
                    Text(stringResource(R.string.media_cleaner_rescan_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { isConfirmingRescan = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun ScanProgress(scan: ScanState.Running) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        scan.current?.let { Thumbnail(it, modifier = Modifier.size(72.dp)) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.media_cleaner_scanning, scan.done, scan.total))
            LinearProgressIndicator(
                progress = { scan.done.toFloat() / scan.total },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = stringResource(
                    when {
                        scan.isWaiting -> R.string.media_cleaner_waiting
                        scan.isRescan -> R.string.media_cleaner_keep_open_rescan
                        else -> R.string.media_cleaner_keep_open
                    }
                ),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun FilterSection(
    filter: PhotoFilter,
    onChange: (PhotoFilter) -> Unit,
    matchCount: Int
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        val memory = filter.coreMemory
        FilterSlider(
            label = stringResource(
                R.string.media_cleaner_filter_memory, memory.first, memory.last
            ),
            range = memory,
            max = 100,
            step = 5,
            onChange = { onChange(filter.copy(coreMemory = it)) }
        )
        val importance = filter.importance
        FilterSlider(
            label = stringResource(
                R.string.media_cleaner_filter_importance, importance.first, importance.last
            ),
            range = importance,
            max = 100,
            step = 5,
            onChange = { onChange(filter.copy(importance = it)) }
        )
        val people = filter.people
        FilterSlider(
            label = stringResource(
                if (people.last == PhotoFilter.MAX_PEOPLE) {
                    R.string.media_cleaner_filter_people_or_more
                } else {
                    R.string.media_cleaner_filter_people
                },
                people.first,
                people.last
            ),
            range = people,
            max = PhotoFilter.MAX_PEOPLE,
            step = 1,
            onChange = { onChange(filter.copy(people = it)) }
        )
        Text(
            text = pluralStringResource(R.plurals.media_cleaner_matches, matchCount, matchCount),
            modifier = Modifier.padding(vertical = 8.dp),
            style = MaterialTheme.typography.titleMedium
        )
    }
}

@Composable
private fun FilterSlider(
    label: String,
    range: IntRange,
    max: Int,
    step: Int,
    onChange: (IntRange) -> Unit
) {
    Text(text = label, style = MaterialTheme.typography.bodyMedium)
    RangeSlider(
        value = range.first.toFloat()..range.last.toFloat(),
        onValueChange = { onChange(it.start.roundToInt()..it.endInclusive.roundToInt()) },
        modifier = Modifier.semantics { contentDescription = label },
        valueRange = 0f..max.toFloat(),
        steps = max / step - 1
    )
}

@Composable
private fun ErrorText(text: String, modifier: Modifier = Modifier) {
    Text(text = text, modifier = modifier, color = MaterialTheme.colorScheme.error)
}
