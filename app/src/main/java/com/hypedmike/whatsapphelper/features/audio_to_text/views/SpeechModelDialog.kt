package com.hypedmike.whatsapphelper.features.audio_to_text.views

import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.audio_to_text.ModelStatus
import com.hypedmike.whatsapphelper.features.audio_to_text.SpeechModelsViewModel
import com.hypedmike.whatsapphelper.features.audio_to_text.data.ModelChoice
import com.hypedmike.whatsapphelper.features.audio_to_text.data.SpeechModel

@get:StringRes
internal val SpeechModel.nameRes: Int
    get() = when (this) {
        SpeechModel.ITALIAN -> R.string.language_italian
        SpeechModel.ENGLISH -> R.string.language_english
        SpeechModel.TINY -> R.string.speech_model_tiny
        SpeechModel.BASE -> R.string.speech_model_base
        SpeechModel.SMALL -> R.string.speech_model_small
    }

@get:StringRes
private val SpeechModel.descriptionRes: Int?
    get() = when (this) {
        SpeechModel.TINY -> R.string.speech_model_tiny_description
        SpeechModel.BASE -> R.string.speech_model_base_description
        SpeechModel.SMALL -> R.string.speech_model_small_description
        else -> null // The name of the language says it all.
    }

@Composable
internal fun SpeechModel.displaySize(): String =
    Formatter.formatShortFileSize(LocalContext.current, size)

/** Lets the user choose the model to use or none, and delete the downloaded ones. */
@Composable
fun SpeechModelDialog(models: SpeechModelsViewModel, onDismiss: () -> Unit) {
    var toDelete by rememberSaveable { mutableStateOf<SpeechModel?>(null) }
    // Null means off.
    var selected by rememberSaveable {
        mutableStateOf((models.choice as? ModelChoice.Use)?.model)
    }

    toDelete?.let { model ->
        DeleteDialog(
            model = model,
            isInUse = models.choice == ModelChoice.Use(model),
            onDelete = {
                if (selected == model) selected = null
                models.delete(model)
                toDelete = null
            },
            onDismiss = { toDelete = null }
        )
        return
    }

    // The phone's language first, because it is the most likely one.
    val phoneLanguage = LocalConfiguration.current.locales[0].language
    val (manyLanguages, oneLanguage) = SpeechModel.entries
        .sortedByDescending { it.language == phoneLanguage }
        .partition { it.language == null }

    @Composable
    fun ModelOption(model: SpeechModel) {
        val status = models.statusOf(model)
        Option(
            name = stringResource(model.nameRes),
            description = model.descriptionRes?.let { stringResource(it) },
            status = status?.let { model.statusText(it) },
            isSelected = selected == model,
            onSelect = { selected = model },
            onDelete = { toDelete = model }.takeIf { status.canDelete }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.audio_to_text)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.speech_model_message),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Column(modifier = Modifier.selectableGroup()) {
                    Option(
                        name = stringResource(R.string.speech_model_off),
                        description = stringResource(R.string.speech_model_off_description),
                        isSelected = selected == null,
                        onSelect = { selected = null }
                    )
                    SectionTitle(R.string.speech_model_one_language)
                    oneLanguage.forEach { ModelOption(it) }
                    SectionTitle(R.string.speech_model_many_languages)
                    manyLanguages.forEach { ModelOption(it) }
                }
            }
        },
        confirmButton = {
            val model = selected
            TextButton(
                onClick = {
                    if (model == null) models.turnOff() else models.use(model)
                    onDismiss()
                }
            ) {
                Text(
                    if (model != null && models.statusOf(model) is ModelStatus.NotDownloaded) {
                        stringResource(R.string.speech_model_download, model.displaySize())
                    } else {
                        stringResource(R.string.speech_model_confirm)
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

private val ModelStatus?.canDelete: Boolean
    get() = this == ModelStatus.Downloaded || (this as? ModelStatus.NotDownloaded)?.hasFiles == true

@Composable
private fun SpeechModel.statusText(status: ModelStatus): String = when (status) {
    is ModelStatus.NotDownloaded -> if (status.hasFiles) {
        stringResource(R.string.speech_model_partly_downloaded, displaySize())
    } else {
        displaySize()
    }
    is ModelStatus.Downloading ->
        stringResource(R.string.speech_model_downloading, (status.progress * 100).toInt())
    ModelStatus.Downloaded -> stringResource(R.string.speech_model_downloaded, displaySize())
}

@Composable
private fun SectionTitle(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        modifier = Modifier
            .padding(top = 16.dp, bottom = 4.dp)
            .semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun Option(
    name: String,
    description: String?,
    isSelected: Boolean,
    onSelect: () -> Unit,
    status: String? = null,
    onDelete: (() -> Unit)? = null
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .weight(1f)
                .selectable(selected = isSelected, role = Role.RadioButton, onClick = onSelect)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = isSelected, onClick = null)
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (description != null) {
                    Text(text = description, style = MaterialTheme.typography.bodyMedium)
                }
                if (status != null) {
                    Text(text = status, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (onDelete != null) {
            TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) }
        }
    }
}

@Composable
private fun DeleteDialog(
    model: SpeechModel,
    isInUse: Boolean,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.speech_model_delete_title, stringResource(model.nameRes)))
        },
        text = {
            Text(
                stringResource(
                    if (isInUse) {
                        R.string.speech_model_delete_in_use
                    } else {
                        R.string.speech_model_delete_message
                    }
                )
            )
        },
        confirmButton = {
            TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
