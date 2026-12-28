package com.hypedmike.whatsapphelper.features.messages_graveyard

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.hypedmike.whatsapphelper.features.messages_graveyard.data.MessageStore
import com.hypedmike.whatsapphelper.features.messages_graveyard.data.SavedMessage
import com.hypedmike.whatsapphelper.features.messages_graveyard.data.VoiceMessageSaver
import com.hypedmike.whatsapphelper.features.messages_graveyard.data.findDeletedMessages
import com.hypedmike.whatsapphelper.features.messages_graveyard.data.isVoiceMessage
import com.hypedmike.whatsapphelper.features.messages_graveyard.data.toMessages
import java.time.Instant
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Run by Android while notification access is on, even when the app is closed. */
class WhatsappNotificationListener : NotificationListenerService() {
    private val executor = Executors.newSingleThreadScheduledExecutor()

    /** The latest notification of each chat, by chat id. Only used on the [executor]. */
    private val latest = mutableMapOf<String, List<SavedMessage>>()

    override fun onCreate() {
        super.onCreate()
        executor.scheduleWithFixedDelay(::deleteOldVoiceMessages, 0, 1, TimeUnit.HOURS)
    }

    override fun onListenerConnected() {
        // Catches up on notifications that arrived while the listener wasn't running.
        activeNotifications?.forEach(::saveMessages)
    }

    override fun onNotificationPosted(notification: StatusBarNotification) =
        saveMessages(notification)

    override fun onDestroy() {
        // Messages already queued are still saved.
        executor.shutdown()
        super.onDestroy()
    }

    private fun saveMessages(notification: StatusBarNotification) {
        // Android sends the notifications of every app: ignore all others.
        if (notification.packageName != WHATSAPP_PACKAGE) return
        executor.execute {
            try {
                val messages = notification.toMessages()
                val chatId = messages.firstOrNull()?.chatId ?: return@execute
                val deleted = findDeletedMessages(latest[chatId].orEmpty(), messages)
                MessageStore.get(this).save(
                    messages, deleted, receivedAt = Instant.ofEpochMilli(notification.postTime)
                )
                latest[chatId] = messages
                if (messages.any { isVoiceMessage(it.text) }) saveVoiceMessagesSoon()
            } catch (e: Exception) {
                Log.e("MessagesGraveyard", "Could not save a notification", e)
            }
        }
    }

    /** The notification can arrive before WhatsApp has downloaded the audio, so tries repeatedly. */
    private fun saveVoiceMessagesSoon() {
        for (delay in VOICE_MESSAGE_DELAYS_SECONDS) {
            executor.schedule(::saveVoiceMessages, delay, TimeUnit.SECONDS)
        }
    }

    private fun saveVoiceMessages() {
        try {
            VoiceMessageSaver.get(this).saveNew()
        } catch (e: Exception) {
            Log.e("MessagesGraveyard", "Could not save the voice messages", e)
        }
    }

    private fun deleteOldVoiceMessages() {
        // An exception would stop it from running again.
        try {
            VoiceMessageSaver.get(this).deleteOld()
        } catch (e: Exception) {
            Log.e("MessagesGraveyard", "Could not delete the old voice messages", e)
        }
    }

    private companion object {
        val VOICE_MESSAGE_DELAYS_SECONDS = listOf(2L, 10L, 60L, 300L, 660L)
        const val WHATSAPP_PACKAGE = "com.whatsapp"
    }
}
