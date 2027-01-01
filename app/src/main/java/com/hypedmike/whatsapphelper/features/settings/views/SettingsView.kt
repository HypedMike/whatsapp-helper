package com.hypedmike.whatsapphelper.features.settings.views

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.ai.data.AiSettingsStore
import com.hypedmike.whatsapphelper.features.ai.views.AiSettingsForm
import com.hypedmike.whatsapphelper.features.ai.views.ParallelRequestsSetting
import com.hypedmike.whatsapphelper.features.audio_to_text.SpeechModelsViewModel
import com.hypedmike.whatsapphelper.features.audio_to_text.views.SpeechModelSetting
import com.hypedmike.whatsapphelper.features.media_visualizer.MediaVisualizerViewModel
import com.hypedmike.whatsapphelper.features.media_visualizer.data.toDisplayPath
import com.hypedmike.whatsapphelper.features.media_visualizer.views.nameRes
import com.hypedmike.whatsapphelper.features.media_visualizer.views.rememberDirectoryChooser
import com.hypedmike.whatsapphelper.features.messages_graveyard.MessagesGraveyardViewModel
import com.hypedmike.whatsapphelper.features.messages_graveyard.views.OnlyTombstonesSwitch

enum class SettingsTab(@get:StringRes val titleRes: Int) {
    /** For all features that use the AI. */
    AI(R.string.ai_settings_title),
    MESSAGES(R.string.settings_tab_messages),
    MEDIA(R.string.settings_tab_media)
}

/** The options of all features. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsView(
    initialTab: SettingsTab,
    mediaVisualizer: MediaVisualizerViewModel,
    speechModels: SpeechModelsViewModel
) {
    var selected by rememberSaveable { mutableStateOf(initialTab) }
    // Keeps what was typed in a tab while another one is open.
    val stateHolder = rememberSaveableStateHolder()

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selected.ordinal) {
            SettingsTab.entries.forEach { tab ->
                Tab(
                    selected = tab == selected,
                    onClick = { selected = tab },
                    text = { Text(stringResource(tab.titleRes)) }
                )
            }
        }
        stateHolder.SaveableStateProvider(selected.name) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
            ) {
                when (selected) {
                    SettingsTab.AI -> AiTab()
                    SettingsTab.MESSAGES -> MessagesTab()
                    SettingsTab.MEDIA -> MediaTab(mediaVisualizer, speechModels)
                }
            }
        }
    }
}

@Composable
private fun AiTab() {
    val context = LocalContext.current
    val store = remember(context) { AiSettingsStore.get(context) }
    val settings by store.settings.collectAsState()
    AiSettingsForm(
        current = settings,
        savedFor = store::load,
        onSave = store::save,
        modifier = Modifier.padding(16.dp)
    )
    val parallelRequests by store.parallelRequests.collectAsState()
    ParallelRequestsSetting(
        count = parallelRequests,
        onChange = store::saveParallelRequests,
        modifier = Modifier.padding(16.dp)
    )
}

@Composable
private fun MessagesTab(viewModel: MessagesGraveyardViewModel = viewModel()) {
    val context = LocalContext.current
    // Also runs when the user comes back from the system settings.
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshAccess()
        onPauseOrDispose {}
    }

    SettingRow(
        name = stringResource(R.string.settings_notification_access),
        value = stringResource(
            if (viewModel.hasAccess) {
                R.string.settings_notification_access_on
            } else {
                R.string.settings_notification_access_off
            }
        ),
        onClick = { context.startActivity(viewModel.accessSettingsIntent) }
    )
    OnlyTombstonesSwitch(viewModel.onlyTombstones, viewModel::showOnlyTombstones)
}

@Composable
private fun MediaTab(mediaVisualizer: MediaVisualizerViewModel, speechModels: SpeechModelsViewModel) {
    SettingRow(
        name = stringResource(R.string.media_directory_label),
        value = mediaVisualizer.directory?.toDisplayPath()
            ?: stringResource(R.string.media_directory_empty),
        onClick = rememberDirectoryChooser(mediaVisualizer)
    )
    SettingRow(
        name = stringResource(R.string.settings_sort_order),
        value = stringResource(mediaVisualizer.sortOrder.nameRes),
        onClick = mediaVisualizer::toggleSortOrder
    )
    SpeechModelSetting(speechModels)
}

@Composable
private fun SettingRow(name: String, value: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(name) },
        supportingContent = { Text(value) },
        modifier = Modifier.clickable(onClick = onClick)
    )
}
