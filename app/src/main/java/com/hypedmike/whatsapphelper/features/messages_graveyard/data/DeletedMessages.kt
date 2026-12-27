package com.hypedmike.whatsapphelper.features.messages_graveyard.data

/** What WhatsApp shows in place of a deleted message, in the supported languages. */
private val DELETED_TEXTS = listOf(
    "This message was deleted",
    "Questo messaggio è stato eliminato"
)

/** Whether this is the text left in place of a deleted message, rather than a message. */
val SavedMessage.isDeletedNotice: Boolean
    get() = DELETED_TEXTS.any { text.trimStart { c -> !c.isLetter() }.startsWith(it, ignoreCase = true) }

/**
 * Compares two consecutive notifications of the same chat, oldest message first, and returns the
 * messages that were deleted in between.
 *
 * Messages also disappear when the chat is read, or when newer ones push out the oldest. So a
 * missing message only counts if an earlier one is still there, or if nothing new was added.
 */
fun findDeletedMessages(
    previous: List<SavedMessage>,
    current: List<SavedMessage>
): List<SavedMessage> {
    val before = previous.filterNot { it.isDeletedNotice }
    val after = current.filterNot { it.isDeletedNotice }
    val beforeKeys = before.map { it.key }.toSet()
    val afterKeys = after.map { it.key }.toSet()

    val firstKept = before.indexOfFirst { it.key in afterKeys }
    if (firstKept == -1) return emptyList()
    val added = after.filter { it.key !in beforeKeys }

    return before.filterIndexed { index, message ->
        val isMissing = message.key !in afterKeys
        // An edited message keeps its sender and time.
        val isEdited = added.any { it.sender == message.sender && it.sentAt == message.sentAt }
        isMissing && !isEdited && (index > firstKept || added.isEmpty())
    }
}

private val SavedMessage.key get() = Triple(sender, sentAt, text)
