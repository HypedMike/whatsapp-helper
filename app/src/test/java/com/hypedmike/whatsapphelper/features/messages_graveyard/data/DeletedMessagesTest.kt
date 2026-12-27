package com.hypedmike.whatsapphelper.features.messages_graveyard.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class DeletedMessagesTest {
    private fun message(text: String, second: Long, title: String = "Family") =
        SavedMessage("chat", title, "Anna", text, Instant.ofEpochSecond(second))

    private val a = message("A", 1)
    private val b = message("B", 2)
    private val c = message("C", 3)
    private val d = message("D", 4)

    @Test
    fun newMessages_deleteNothing() {
        assertEquals(emptyList<SavedMessage>(), findDeletedMessages(emptyList(), listOf(a)))
        assertEquals(emptyList<SavedMessage>(), findDeletedMessages(listOf(a), listOf(a, b)))
    }

    @Test
    fun missingMessage_isDeleted_whereverItWas() {
        val all = listOf(a, b, c)
        assertEquals(listOf(a), findDeletedMessages(all, listOf(b, c)))
        assertEquals(listOf(b), findDeletedMessages(all, listOf(a, c)))
        assertEquals(listOf(c), findDeletedMessages(all, listOf(a, b)))
        assertEquals(listOf(b), findDeletedMessages(all, listOf(a, c, d)))
    }

    @Test
    fun oldestPushedOutByNewer_isNotDeleted() {
        assertEquals(emptyList<SavedMessage>(), findDeletedMessages(listOf(a, b, c), listOf(b, c, d)))
    }

    @Test
    fun messagesReadBeforeANewOne_areNotDeleted() {
        assertEquals(emptyList<SavedMessage>(), findDeletedMessages(listOf(a, b), listOf(c)))
    }

    @Test
    fun editedMessage_isNotDeleted() {
        val edited = message("B, edited", 2)
        assertEquals(emptyList<SavedMessage>(), findDeletedMessages(listOf(a, b), listOf(a, edited)))
    }

    @Test
    fun messageReplacedByNotice_isDeleted() {
        val notice = message("This message was deleted", 2)
        assertEquals(listOf(b), findDeletedMessages(listOf(a, b), listOf(a, notice)))
    }

    @Test
    fun changedChatTitle_deletesNothing() {
        val renamed = message("A", 1, title = "Family (2 messages)")
        assertEquals(emptyList<SavedMessage>(), findDeletedMessages(listOf(a), listOf(renamed, b)))
    }

    @Test
    fun recognizesNotices() {
        assertTrue(message("🚫 This message was deleted", 1).isDeletedNotice)
        assertTrue(message("Questo messaggio è stato eliminato.", 1).isDeletedNotice)
        assertFalse(message("Was this message deleted?", 1).isDeletedNotice)
    }
}
