package com.hypedmike.whatsapphelper.features.audio_to_text.views

import android.content.ClipData
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.audio_to_text.ModelStatus
import com.hypedmike.whatsapphelper.features.audio_to_text.SpeechModelsViewModel
import com.hypedmike.whatsapphelper.features.audio_to_text.TranscriptState
import com.hypedmike.whatsapphelper.features.audio_to_text.data.ModelChoice
import com.hypedmike.whatsapphelper.features.audio_to_text.data.WhisperModel
import com.hypedmike.whatsapphelper.ui.theme.WhatsappHelperTheme
import kotlinx.coroutines.launch

/**
 * What is said in the current audio, with a button to copy it. Asks for a model if none was chosen,
 * and shows nothing if the user turned this off.
 */
@Composable
fun TranscriptPanel(
    models: SpeechModelsViewModel,
    transcript: TranscriptState?,
    onRetry: () -> Unit
) {
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    if (isChoosing) SpeechModelDialog(models, onDismiss = { isChoosing = false })

    when (val choice = models.choice) {
        ModelChoice.Off -> Unit
        ModelChoice.Undecided -> Panel {
            Text(stringResource(R.string.transcript_needs_model))
            Row {
                TextButton(onClick = { isChoosing = true }) {
                    Text(stringResource(R.string.speech_model_choose))
                }
                TextButton(onClick = models::turnOff) {
                    Text(stringResource(R.string.speech_model_no_thanks))
                }
            }
        }
        is ModelChoice.Use -> when (val status = models.statusOf(choice.model)) {
            null -> Unit
            is ModelStatus.NotDownloaded -> Panel {
                NotDownloaded(
                    model = choice.model,
                    hasFailed = status.hasFailed,
                    onDownload = { models.use(choice.model) },
                    onChangeModel = { isChoosing = true }
                )
            }
            is ModelStatus.Downloading -> Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(
                            R.string.transcript_downloading,
                            stringResource(choice.model.nameRes),
                            (status.progress * 100).toInt()
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    ChangeModelButton(onClick = { isChoosing = true })
                }
                LinearProgressIndicator(
                    progress = { status.progress },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            ModelStatus.Downloaded -> if (transcript != null) {
                Panel { Transcript(transcript, onRetry, onChangeModel = { isChoosing = true }) }
            }
        }
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}

@Composable
private fun ChangeModelButton(onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(stringResource(R.string.speech_model_change)) }
}

@Composable
private fun NotDownloaded(
    model: WhisperModel,
    hasFailed: Boolean,
    onDownload: () -> Unit,
    onChangeModel: () -> Unit
) {
    if (hasFailed) {
        Text(
            text = stringResource(R.string.transcript_download_error),
            color = MaterialTheme.colorScheme.error
        )
    } else {
        Text(stringResource(R.string.transcript_not_downloaded, stringResource(model.nameRes)))
    }
    Row {
        TextButton(onClick = onDownload) {
            Text(stringResource(R.string.speech_model_download, model.displaySize()))
        }
        ChangeModelButton(onChangeModel)
    }
}

@Composable
private fun Transcript(state: TranscriptState, onRetry: () -> Unit, onChangeModel: () -> Unit) {
    when (state) {
        is TranscriptState.Text -> TranscriptText(state, onChangeModel)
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

@Composable
private fun TranscriptText(state: TranscriptState.Text, onChangeModel: () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val label = stringResource(R.string.transcript_title)

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = if (state.isComplete) label else stringResource(R.string.transcript_in_progress),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall
        )
        ChangeModelButton(onChangeModel)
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
        Panel {
            Transcript(
                state = TranscriptState.Text("Ciao, ci vediamo alle otto?", isComplete = false),
                onRetry = {},
                onChangeModel = {}
            )
        }
    }
}
