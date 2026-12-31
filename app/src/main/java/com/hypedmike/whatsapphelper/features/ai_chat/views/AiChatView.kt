package com.hypedmike.whatsapphelper.features.ai_chat.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.ai.data.AiProvider
import com.hypedmike.whatsapphelper.features.ai.data.ChatMessage
import com.hypedmike.whatsapphelper.features.ai.views.messageRes
import com.hypedmike.whatsapphelper.features.ai.views.withLocalNetworkAccess
import com.hypedmike.whatsapphelper.features.ai_chat.AiChatViewModel
import com.hypedmike.whatsapphelper.ui.components.AppButton

/** Lets the user chat with the AI they set up. */
@Composable
fun AiChatView(viewModel: AiChatViewModel, onOpenAiSettings: () -> Unit) {
    val settings by viewModel.aiSettings.collectAsState()
    if (settings == null) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.ai_chat_needs_setup))
            AppButton(text = stringResource(R.string.ai_settings_set_up), onClick = onOpenAiSettings)
        }
        return
    }

    var draft by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val send = withLocalNetworkAccess(settings?.provider) {
        viewModel.send(draft)
        draft = ""
        listState.requestScrollToItem(0)
    }
    val answer = viewModel.answer

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        if (viewModel.messages.isEmpty()) {
            Text(
                text = stringResource(R.string.ai_chat_empty),
                modifier = Modifier
                    .weight(1f)
                    .padding(16.dp)
            )
        } else {
            // Starts at the bottom, so the newest text stays visible while it is written.
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                state = listState,
                reverseLayout = true,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)
            ) {
                if (answer != null) {
                    item {
                        MessageBubble(
                            text = answer.ifEmpty { stringResource(R.string.ai_chat_writing) },
                            isFromUser = false
                        )
                    }
                }
                if (viewModel.canRetry) {
                    item { RetrySection(viewModel, settings?.provider) }
                }
                items(viewModel.messages.asReversed()) { message: ChatMessage ->
                    MessageBubble(message.text, message.isFromUser)
                }
            }
        }
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.ai_chat_message)) },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences
                ),
                maxLines = 5
            )
            if (answer != null) {
                FilledIconButton(onClick = viewModel::stop) {
                    Icon(
                        painter = painterResource(R.drawable.ic_stop),
                        contentDescription = stringResource(R.string.ai_chat_stop)
                    )
                }
            } else {
                FilledIconButton(onClick = send, enabled = draft.isNotBlank()) {
                    Icon(
                        painter = painterResource(R.drawable.ic_send),
                        contentDescription = stringResource(R.string.ai_chat_send)
                    )
                }
            }
        }
    }
}

@Composable
private fun RetrySection(viewModel: AiChatViewModel, provider: AiProvider?) {
    val retry = withLocalNetworkAccess(provider, viewModel::retry)
    Column {
        viewModel.error?.let {
            Text(text = stringResource(it.messageRes), color = MaterialTheme.colorScheme.error)
        }
        TextButton(onClick = retry) { Text(stringResource(R.string.try_again)) }
    }
}

@Composable
private fun MessageBubble(text: String, isFromUser: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            // Leaves room on the other side, so it is clear who wrote it.
            .padding(start = if (isFromUser) 48.dp else 0.dp, end = if (isFromUser) 0.dp else 48.dp),
        contentAlignment = if (isFromUser) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = if (isFromUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            }
        ) {
            SelectionContainer {
                Text(text = text, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
            }
        }
    }
}
