package com.hypedmike.whatsapphelper.features.audio_to_text.views

import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.audio_to_text.ModelStatus
import com.hypedmike.whatsapphelper.features.audio_to_text.SpeechModelsViewModel
import com.hypedmike.whatsapphelper.features.audio_to_text.data.ModelChoice

/** Shows how audio is turned into text. Tapping it lets the user change that. */
@Composable
fun SpeechModelSetting(models: SpeechModelsViewModel) {
    var isChoosing by rememberSaveable { mutableStateOf(false) }

    val value = when (val choice = models.choice) {
        ModelChoice.Undecided -> stringResource(R.string.speech_model_undecided)
        ModelChoice.Off -> stringResource(R.string.speech_model_off)
        is ModelChoice.Use -> {
            val name = stringResource(choice.model.nameRes)
            when (val status = models.statusOf(choice.model)) {
                is ModelStatus.Downloading -> "$name · " + stringResource(
                    R.string.speech_model_downloading,
                    (status.progress * 100).toInt()
                )
                is ModelStatus.NotDownloaded ->
                    "$name · " + stringResource(R.string.speech_model_not_downloaded)
                ModelStatus.Downloaded, null -> name
            }
        }
    }
    ListItem(
        headlineContent = { Text(stringResource(R.string.audio_to_text)) },
        supportingContent = { Text(value) },
        modifier = Modifier.clickable { isChoosing = true }
    )
    if (isChoosing) SpeechModelDialog(models, onDismiss = { isChoosing = false })
}
