package com.hypedmike.whatsapphelper.features.messages_graveyard.data

import android.app.Notification
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import java.io.File
import java.time.Instant

data class SavedMessage(
    /** Identifies the chat even if its title changes. */
    val chatId: String,
    val chatTitle: String,
    /** Empty for messages sent by the user. */
    val sender: String,
    val text: String,
    val sentAt: Instant,
    /** Whether the sender deleted it after it arrived. */
    val isDeleted: Boolean = false,
    /** The saved audio of a voice message. Null for other messages, or if there is none. */
    val audio: File? = null
)

/**
 * The messages shown in this notification, including earlier unread ones from the same chat.
 * Empty for other notifications, such as calls, backups or the summary of all chats.
 */
fun StatusBarNotification.toMessages(): List<SavedMessage> {
    val style = NotificationCompat.MessagingStyle
        .extractMessagingStyleFromNotification(notification) ?: return emptyList()
    val title = style.conversationTitle?.toString()
        ?: notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        ?: style.messages.firstNotNullOfOrNull { it.person?.name }?.toString()
        ?: return emptyList()
    val chatId = notification.shortcutId ?: tag ?: title

    return style.messages.mapNotNull { message ->
        val text = message.text?.toString()
        if (text.isNullOrBlank()) return@mapNotNull null
        SavedMessage(
            chatId = chatId,
            chatTitle = title,
            sender = message.person?.name?.toString().orEmpty(),
            text = text,
            sentAt = Instant.ofEpochMilli(message.timestamp)
        )
    }
}
