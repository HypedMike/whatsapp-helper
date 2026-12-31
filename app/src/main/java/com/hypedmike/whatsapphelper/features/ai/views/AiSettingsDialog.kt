package com.hypedmike.whatsapphelper.features.ai.views

import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.ai.data.AiError
import com.hypedmike.whatsapphelper.features.ai.data.AiException
import com.hypedmike.whatsapphelper.features.ai.data.AiSettings
import com.hypedmike.whatsapphelper.features.ai.data.createAiClient
import com.hypedmike.whatsapphelper.features.ai.data.parseAiAddress
import kotlinx.coroutines.launch

@get:StringRes
val AiError.messageRes: Int
    get() = when (this) {
        AiError.UNREACHABLE -> R.string.ai_error_unreachable
        AiError.MODEL_NOT_FOUND -> R.string.ai_error_model_not_found
        AiError.BAD_ANSWER -> R.string.ai_error_bad_answer
    }

private sealed interface ModelSearch {
    data object NotStarted : ModelSearch
    data object Running : ModelSearch
    data class Found(val models: List<String>) : ModelSearch
    data class Failed(val error: AiError) : ModelSearch
}

/** Lets the user enter where their AI is and which model to use. [settings] are the current ones. */
@Composable
fun AiSettingsDialog(
    settings: AiSettings?,
    onSave: (AiSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var typedAddress by rememberSaveable { mutableStateOf(settings?.address.orEmpty()) }
    var model by rememberSaveable { mutableStateOf(settings?.model.orEmpty()) }
    var search by remember { mutableStateOf<ModelSearch>(ModelSearch.NotStarted) }
    val scope = rememberCoroutineScope()
    val address = parseAiAddress(typedAddress)

    val findModels = withLocalNetworkAccess {
        if (address != null) {
            search = ModelSearch.Running
            scope.launch {
                search = try {
                    val models = createAiClient(AiSettings(address, model)).imageModels()
                    if (model.isBlank()) model = models.firstOrNull().orEmpty()
                    ModelSearch.Found(models)
                } catch (e: AiException) {
                    Log.w("AiSettings", "Could not list the models", e)
                    ModelSearch.Failed(e.error)
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ai_settings_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.ai_settings_message))
                OutlinedTextField(
                    value = typedAddress,
                    onValueChange = { typedAddress = it },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = search != ModelSearch.Running,
                    label = { Text(stringResource(R.string.ai_settings_address)) },
                    placeholder = { Text("192.168.1.10:11434") },
                    supportingText = if (typedAddress.isNotBlank() && address == null) {
                        { Text(stringResource(R.string.ai_settings_address_invalid)) }
                    } else {
                        null
                    },
                    isError = typedAddress.isNotBlank() && address == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    singleLine = true
                )
                TextButton(
                    onClick = findModels,
                    enabled = address != null && search != ModelSearch.Running
                ) {
                    Text(stringResource(R.string.ai_settings_find_models))
                }
                SearchResult(search, selected = model, onSelect = { model = it })
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.ai_settings_model)) },
                    supportingText = { Text(stringResource(R.string.ai_settings_model_hint)) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false
                    ),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (address != null) onSave(AiSettings(address, model.trim()))
                    onDismiss()
                },
                enabled = address != null && model.isNotBlank()
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun SearchResult(search: ModelSearch, selected: String, onSelect: (String) -> Unit) {
    when (search) {
        ModelSearch.NotStarted -> Unit
        ModelSearch.Running -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        is ModelSearch.Failed -> Text(
            text = stringResource(search.error.messageRes),
            color = MaterialTheme.colorScheme.error
        )
        is ModelSearch.Found -> if (search.models.isEmpty()) {
            Text(stringResource(R.string.ai_settings_no_models))
        } else {
            Column {
                search.models.forEach { name ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = name == selected,
                                role = Role.RadioButton,
                                onClick = { onSelect(name) }
                            )
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = name == selected, onClick = null)
                        Text(text = name, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
    }
}
