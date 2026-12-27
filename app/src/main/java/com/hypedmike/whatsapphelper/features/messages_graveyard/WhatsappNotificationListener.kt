package com.hypedmike.whatsapphelper.features.messages_graveyard

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.hypedmike.whatsapphelper.features.messages_graveyard.data.MessageStore
import com.hypedmike.whatsapphelper.features.messages_graveyard.data.SavedMessage
import com.hypedmike.whatsapphelper.features.messages_graveyard.data.findDeletedMessages
import com.hypedmike.whatsapphelper.features.messages_graveyard.data.toMessages
import java.util.concurrent.Executors

/** Run by Android while notification access is on, even when the app is closed. */
class WhatsappNotificationListener : NotificationListenerService() {
    private val executor = Executors.newSingleThreadExecutor()

    /** The latest notification of each chat, by chat id. Only used on the [executor]. */
    private val latest = mutableMapOf<String, List<SavedMessage>>()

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
                MessageStore.get(this).save(messages, deleted)
                latest[chatId] = messages
            } catch (e: Exception) {
                Log.e("MessagesGraveyard", "Could not save a notification", e)
            }
        }
    }

    private companion object {
        const val WHATSAPP_PACKAGE = "com.whatsapp"
    }
}
