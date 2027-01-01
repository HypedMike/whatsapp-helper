package com.hypedmike.whatsapphelper.features.media_visualizer.views

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.audio_to_text.SpeechModelsViewModel
import com.hypedmike.whatsapphelper.features.audio_to_text.views.SpeechModelSetting
import com.hypedmike.whatsapphelper.features.media_visualizer.MediaState
import com.hypedmike.whatsapphelper.features.media_visualizer.MediaVisualizerViewModel
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaType
import com.hypedmike.whatsapphelper.features.media_visualizer.data.toDisplayPath
import com.hypedmike.whatsapphelper.ui.components.AppButton
import com.hypedmike.whatsapphelper.ui.theme.WhatsappHelperTheme

@Composable
fun MediaVisualizerView(
    viewModel: MediaVisualizerViewModel,
    speechModels: SpeechModelsViewModel,
    onOpenType: (MediaType) -> Unit,
    modifier: Modifier = Modifier
) {
    MediaVisualizerContent(
        directoryPath = viewModel.directory?.toDisplayPath().orEmpty(),
        state = viewModel.state,
        onChooseDirectory = rememberDirectoryChooser(viewModel),
        onOpenType = onOpenType,
        speechModelSetting = { SpeechModelSetting(speechModels) },
        modifier = modifier
    )
}

/** Returns a function that lets the user pick another directory, and then calls [onChosen]. */
@Composable
fun rememberDirectoryChooser(
    viewModel: MediaVisualizerViewModel,
    onChosen: () -> Unit = {}
): () -> Unit {
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { picked ->
        // Null when the user backs out of the picker: keep the current directory.
        if (picked != null) {
            viewModel.chooseDirectory(picked)
            onChosen()
        }
    }
    return { picker.launch(viewModel.directory) }
}

@Composable
private fun MediaVisualizerContent(
    directoryPath: String,
    state: MediaState,
    onChooseDirectory: () -> Unit,
    onOpenType: (MediaType) -> Unit,
    speechModelSetting: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = directoryPath,
            onValueChange = {},
            modifier = Modifier.fillMaxWidth(),
            readOnly = true,
            label = { Text(stringResource(R.string.media_directory_label)) },
            placeholder = { Text(stringResource(R.string.media_directory_empty)) }
        )
        AppButton(
            text = stringResource(R.string.choose_directory),
            onClick = onChooseDirectory
        )
        if (state == MediaState.Error) MediaErrorMessage()
        if (directoryPath.isNotEmpty()) {
            // Counts are only known once all files were read.
            val library = (state as? MediaState.Loaded)?.takeIf { it.hasAllFiles }?.library
            Column {
                MediaType.entries.forEach { type ->
                    FolderRow(
                        name = stringResource(type.titleRes),
                        fileCount = library?.count(type),
                        onClick = { onOpenType(type) }
                    )
                }
            }
        }
        speechModelSetting()
    }
}

@Preview(showBackground = true)
@Composable
fun MediaVisualizerViewPreview() {
    WhatsappHelperTheme {
        MediaVisualizerContent(
            directoryPath = "/storage/emulated/0/DCIM",
            state = MediaState.NotLoaded,
            onChooseDirectory = {},
            onOpenType = {},
            speechModelSetting = {}
        )
    }
}
