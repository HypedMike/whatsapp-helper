package com.hypedmike.whatsapphelper.features.ai_chat

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hypedmike.whatsapphelper.features.ai.data.AiError
import com.hypedmike.whatsapphelper.features.ai.data.AiException
import com.hypedmike.whatsapphelper.features.ai.data.AiSettingsStore
import com.hypedmike.whatsapphelper.features.ai.data.ChatMessage
import com.hypedmike.whatsapphelper.features.ai.data.createAiClient
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Shared by all screens, so the chat is still there after visiting another one. */
class AiChatViewModel(application: Application) : AndroidViewModel(application) {
    /** Null until the user has set up the AI. */
    val aiSettings = AiSettingsStore.get(application).settings

    private var answerJob: Job? = null

    /** Oldest first, without the answer that is being written. */
    var messages by mutableStateOf<List<ChatMessage>>(emptyList())
        private set

    /** What the AI has written so far, or null if it isn't answering. */
    var answer by mutableStateOf<String?>(null)
        private set

    /** Why there is no answer to the last message. */
    var error by mutableStateOf<AiError?>(null)
        private set

    /** Whether the last message has no answer, because it failed or was stopped. */
    val canRetry: Boolean
        get() = answer == null && messages.lastOrNull()?.isFromUser == true

    fun send(text: String) {
        if (text.isBlank() || answer != null) return
        messages = messages + ChatMessage(isFromUser = true, text = text.trim())
        requestAnswer()
    }

    fun retry() {
        if (canRetry) requestAnswer()
    }

    /** Keeps what was written so far. */
    fun stop() {
        answerJob?.cancel()
        finishAnswer()
    }

    fun startNewChat() {
        answerJob?.cancel()
        answer = null
        error = null
        messages = emptyList()
    }

    private fun requestAnswer() {
        val settings = aiSettings.value ?: return
        error = null
        answer = ""
        answerJob = viewModelScope.launch {
            try {
                createAiClient(settings).chat(messages).collect { answer = answer.orEmpty() + it }
                finishAnswer()
            } catch (e: AiException) {
                Log.w("AiChat", "Could not get an answer", e)
                answer = null
                error = e.error
            }
        }
    }

    private fun finishAnswer() {
        val text = answer.orEmpty().trim()
        if (text.isNotEmpty()) messages = messages + ChatMessage(isFromUser = false, text = text)
        answer = null
    }
}
