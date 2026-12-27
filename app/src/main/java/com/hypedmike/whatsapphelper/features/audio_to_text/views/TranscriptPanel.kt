package com.hypedmike.whatsapphelper.features.audio_to_text.views

import android.content.ClipData
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.audio_to_text.TranscriptState
import com.hypedmike.whatsapphelper.ui.theme.WhatsappHelperTheme
import kotlinx.coroutines.launch

/** What is said in the current audio, with a button to copy it. */
@Composable
fun TranscriptPanel(state: TranscriptState, onDownloadModel: () -> Unit, onRetry: () -> Unit) {
    if (state == TranscriptState.None) return

    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (state) {
                TranscriptState.None -> Unit
                is TranscriptState.NeedsModel -> NeedsModel(state, onDownloadModel)
                is TranscriptState.Downloading -> {
                    Text(
                        stringResource(
                            R.string.transcript_downloading,
                            (state.progress * 100).toInt()
                        )
                    )
                    LinearProgressIndicator(
                        progress = { state.progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                is TranscriptState.Text -> Transcript(state)
                TranscriptState.Error -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.transcript_error),
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.try_again)) }
                }
            }
        }
    }
}

@Composable
private fun NeedsModel(state: TranscriptState.NeedsModel, onDownload: () -> Unit) {
    val size = Formatter.formatShortFileSize(LocalContext.current, state.sizeBytes)
    if (state.hasFailed) {
        Text(
            text = stringResource(R.string.transcript_download_error),
            color = MaterialTheme.colorScheme.error
        )
    } else {
        Text(stringResource(R.string.transcript_needs_model))
    }
    TextButton(onClick = onDownload) {
        Text(stringResource(R.string.transcript_download, size))
    }
}

@Composable
private fun Transcript(state: TranscriptState.Text) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val label = stringResource(R.string.transcript_title)

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = if (state.isComplete) label else stringResource(R.string.transcript_in_progress),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall
        )
        TextButton(
            // Android itself confirms that the text was copied.
            onClick = {
                val clip = ClipData.newPlainText(label, state.text)
                scope.launch { clipboard.setClipEntry(ClipEntry(clip)) }
            },
            enabled = state.text.isNotEmpty()
        ) {
            Text(stringResource(R.string.transcript_copy))
        }
    }
    if (!state.isComplete) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    if (state.text.isNotEmpty()) {
        Text(
            text = state.text,
            modifier = Modifier
                .heightIn(max = 200.dp)
                .verticalScroll(rememberScrollState())
        )
    } else if (state.isComplete) {
        Text(stringResource(R.string.transcript_empty))
    }
}

@Preview
@Composable
private fun TranscriptPanelPreview() {
    WhatsappHelperTheme {
        TranscriptPanel(
            state = TranscriptState.Text("Ciao, ci vediamo alle otto?", isComplete = false),
            onDownloadModel = {},
            onRetry = {}
        )
    }
}
