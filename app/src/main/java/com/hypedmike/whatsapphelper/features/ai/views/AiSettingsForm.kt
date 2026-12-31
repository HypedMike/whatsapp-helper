package com.hypedmike.whatsapphelper.features.ai.views

import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.ai.data.AiError
import com.hypedmike.whatsapphelper.features.ai.data.AiException
import com.hypedmike.whatsapphelper.features.ai.data.AiProvider
import com.hypedmike.whatsapphelper.features.ai.data.AiSettings
import com.hypedmike.whatsapphelper.features.ai.data.PARALLEL_REQUESTS
import com.hypedmike.whatsapphelper.features.ai.data.createAiClient
import com.hypedmike.whatsapphelper.features.ai.data.parseAiAddress
import com.hypedmike.whatsapphelper.ui.components.AppButton
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@get:StringRes
val AiError.messageRes: Int
    get() = when (this) {
        AiError.UNREACHABLE -> R.string.ai_error_unreachable
        AiError.MODEL_NOT_FOUND -> R.string.ai_error_model_not_found
        AiError.ACCESS_DENIED -> R.string.ai_error_access_denied
        AiError.NO_CREDIT -> R.string.ai_error_no_credit
        AiError.BUSY -> R.string.ai_error_busy
        AiError.REFUSED -> R.string.ai_error_refused
        AiError.BAD_ANSWER -> R.string.ai_error_bad_answer
    }

@get:StringRes
val AiProvider.nameRes: Int
    get() = when (this) {
        AiProvider.OLLAMA -> R.string.ai_provider_ollama
        AiProvider.GEMINI -> R.string.ai_provider_gemini
        AiProvider.CLAUDE -> R.string.ai_provider_claude
    }

private sealed interface ModelSearch {
    data object NotStarted : ModelSearch
    data object Running : ModelSearch
    data class Found(val models: List<String>) : ModelSearch
    data class Failed(val error: AiError) : ModelSearch
}

/**
 * Lets the user choose which AI to use. [current] are the settings in use, and [savedFor] returns
 * the last ones of any provider.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSettingsForm(
    current: AiSettings?,
    savedFor: (AiProvider) -> AiSettings?,
    onSave: (AiSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    var provider by rememberSaveable { mutableStateOf(current?.provider ?: AiProvider.OLLAMA) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            AiProvider.entries.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = option == provider,
                    onClick = { provider = option },
                    shape = SegmentedButtonDefaults.itemShape(index, AiProvider.entries.size),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Text(stringResource(option.nameRes))
                }
            }
        }
        // Each provider has its own fields.
        key(provider) {
            ProviderFields(
                provider = provider,
                saved = savedFor(provider),
                current = current,
                onSave = onSave
            )
        }
    }
}

@Composable
private fun ProviderFields(
    provider: AiProvider,
    saved: AiSettings?,
    current: AiSettings?,
    onSave: (AiSettings) -> Unit
) {
    var typedAddress by rememberSaveable {
        mutableStateOf((saved as? AiSettings.Ollama)?.address.orEmpty())
    }
    // Not saveable, because Android would keep a copy of the key outside the app.
    var apiKey by remember {
        mutableStateOf(
            when (saved) {
                is AiSettings.Gemini -> saved.apiKey
                is AiSettings.Claude -> saved.apiKey
                is AiSettings.Ollama, null -> ""
            }
        )
    }
    var model by rememberSaveable { mutableStateOf(saved?.model.orEmpty()) }
    var search by remember { mutableStateOf<ModelSearch>(ModelSearch.NotStarted) }
    val scope = rememberCoroutineScope()

    // Null while the address or key is missing. The model may be empty.
    val entered = when (provider) {
        AiProvider.OLLAMA ->
            parseAiAddress(typedAddress)?.let { AiSettings.Ollama(it, model.trim()) }
        AiProvider.GEMINI ->
            apiKey.trim().takeIf(::isPossibleApiKey)?.let { AiSettings.Gemini(it, model.trim()) }
        AiProvider.CLAUDE ->
            apiKey.trim().takeIf(::isPossibleApiKey)?.let { AiSettings.Claude(it, model.trim()) }
    }
    val isSearching = search == ModelSearch.Running

    val findModels = withLocalNetworkAccess(provider) {
        if (entered != null) {
            search = ModelSearch.Running
            scope.launch {
                search = try {
                    val models = createAiClient(entered).imageModels()
                    // The others have many models with different prices, so let the user choose.
                    if (model.isBlank() && provider == AiProvider.OLLAMA) {
                        model = models.firstOrNull().orEmpty()
                    }
                    ModelSearch.Found(models)
                } catch (e: AiException) {
                    Log.w("AiSettings", "Could not list the models", e)
                    ModelSearch.Failed(e.error)
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (provider) {
            AiProvider.OLLAMA -> {
                Text(stringResource(R.string.ai_settings_ollama_message))
                AddressField(typedAddress, onChange = { typedAddress = it }, enabled = !isSearching)
            }
            AiProvider.GEMINI -> {
                Text(stringResource(R.string.ai_settings_gemini_message))
                Text(
                    text = stringResource(R.string.ai_settings_gemini_privacy),
                    color = MaterialTheme.colorScheme.error
                )
                ApiKeyField(
                    value = apiKey,
                    onChange = { apiKey = it },
                    hint = R.string.ai_settings_gemini_key_hint,
                    enabled = !isSearching
                )
            }
            AiProvider.CLAUDE -> {
                Text(stringResource(R.string.ai_settings_claude_message))
                Text(
                    text = stringResource(R.string.ai_settings_claude_privacy),
                    color = MaterialTheme.colorScheme.error
                )
                ApiKeyField(
                    value = apiKey,
                    onChange = { apiKey = it },
                    hint = R.string.ai_settings_claude_key_hint,
                    enabled = !isSearching
                )
            }
        }
        TextButton(onClick = findModels, enabled = entered != null && !isSearching) {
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
        val isSaved = entered != null && entered == current
        AppButton(
            text = stringResource(if (isSaved) R.string.saved else R.string.save),
            onClick = { entered?.let(onSave) },
            enabled = entered != null && entered.model.isNotEmpty() && !isSaved
        )
    }
}

/** Lets the user choose how many photos are sent to the AI at once. */
@Composable
fun ParallelRequestsSetting(count: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.ai_settings_parallel, count)
    Column(modifier = modifier) {
        Text(text = label, style = MaterialTheme.typography.titleMedium)
        Slider(
            value = count.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            modifier = Modifier.semantics { contentDescription = label },
            valueRange = PARALLEL_REQUESTS.first.toFloat()..PARALLEL_REQUESTS.last.toFloat(),
            steps = PARALLEL_REQUESTS.last - PARALLEL_REQUESTS.first - 1
        )
        Text(
            text = stringResource(R.string.ai_settings_parallel_hint),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

/** Anything else can't be sent, for example if more than the key was pasted. */
private fun isPossibleApiKey(text: String): Boolean =
    text.isNotEmpty() && text.all { it in '!'..'~' }

@Composable
private fun AddressField(value: String, onChange: (String) -> Unit, enabled: Boolean) {
    val isInvalid = value.isNotBlank() && parseAiAddress(value) == null
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        label = { Text(stringResource(R.string.ai_settings_address)) },
        placeholder = { Text("192.168.1.10:11434") },
        supportingText = if (isInvalid) {
            { Text(stringResource(R.string.ai_settings_address_invalid)) }
        } else {
            null
        },
        isError = isInvalid,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        singleLine = true
    )
}

@Composable
private fun ApiKeyField(
    value: String,
    onChange: (String) -> Unit,
    @StringRes hint: Int,
    enabled: Boolean
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        label = { Text(stringResource(R.string.ai_settings_api_key)) },
        supportingText = { Text(stringResource(hint)) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        singleLine = true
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
