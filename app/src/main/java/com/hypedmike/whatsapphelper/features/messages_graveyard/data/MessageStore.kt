package com.hypedmike.whatsapphelper.features.messages_graveyard.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant

/** Saves messages in the app's private storage. Shared by the listener and the screen. */
class MessageStore private constructor(context: Context) :
    SQLiteOpenHelper(context, "messages_graveyard.db", null, 2) {

    private val changes = MutableStateFlow(0)

    /** All saved messages, newest first, updated whenever new ones are saved. */
    val messages: Flow<List<SavedMessage>> =
        changes.map { readAll() }.flowOn(Dispatchers.IO)

    override fun onCreate(db: SQLiteDatabase) {
        // WhatsApp repeats earlier messages in each notification: UNIQUE keeps one copy of each.
        db.execSQL(
            """
            CREATE TABLE messages (
                id INTEGER PRIMARY KEY,
                chat_id TEXT NOT NULL,
                chat_title TEXT NOT NULL,
                sender TEXT NOT NULL,
                text TEXT NOT NULL,
                sent_at INTEGER NOT NULL,
                is_deleted INTEGER NOT NULL DEFAULT 0,
                UNIQUE (chat_id, sent_at, sender, text)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX messages_sent_at ON messages (sent_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE messages ADD COLUMN is_deleted INTEGER NOT NULL DEFAULT 0")
        }
    }

    /**
     * Saves the [messages] of a notification that aren't saved yet, and marks the [deleted] ones.
     * Blocks, so don't call it on the main thread.
     */
    fun save(messages: List<SavedMessage>, deleted: List<SavedMessage>) {
        var anyChanged = false
        val db = writableDatabase
        db.beginTransaction()
        try {
            val (notices, present) = messages.partition { it.isDeletedNotice }
            for (notice in notices) {
                // The notice replaced the original text, but kept its sender and time.
                if (setDeleted(db, notice, true, anyText = true)) anyChanged = true
            }
            for (message in deleted) {
                if (setDeleted(db, message, true)) anyChanged = true
            }
            for (message in present) {
                val values = ContentValues().apply {
                    put("chat_id", message.chatId)
                    put("chat_title", message.chatTitle)
                    put("sender", message.sender)
                    put("text", message.text)
                    put("sent_at", message.sentAt.toEpochMilli())
                }
                val id = db.insertWithOnConflict(
                    "messages", null, values, SQLiteDatabase.CONFLICT_IGNORE
                )
                if (id != -1L) anyChanged = true
                // Still in the notification, so it isn't deleted after all.
                else if (setDeleted(db, message, false)) anyChanged = true
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (anyChanged) changes.update { it + 1 }
    }

    /** Returns whether any message changed. */
    private fun setDeleted(
        db: SQLiteDatabase,
        message: SavedMessage,
        isDeleted: Boolean,
        anyText: Boolean = false
    ): Boolean {
        val value = if (isDeleted) 1 else 0
        var where = "is_deleted != $value AND chat_id = ? AND sender = ? AND sent_at = ?"
        var args = arrayOf(message.chatId, message.sender, message.sentAt.toEpochMilli().toString())
        if (!anyText) {
            where += " AND text = ?"
            args += message.text
        }
        val values = ContentValues().apply { put("is_deleted", value) }
        return db.update("messages", values, where, args) > 0
    }

    private fun readAll(): List<SavedMessage> = readableDatabase.rawQuery(
        "SELECT chat_id, chat_title, sender, text, sent_at, is_deleted FROM messages " +
            "ORDER BY sent_at DESC, id DESC",
        null
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(
                    SavedMessage(
                        chatId = cursor.getString(0),
                        chatTitle = cursor.getString(1),
                        sender = cursor.getString(2),
                        text = cursor.getString(3),
                        sentAt = Instant.ofEpochMilli(cursor.getLong(4)),
                        isDeleted = cursor.getInt(5) != 0
                    )
                )
            }
        }
    }

    companion object {
        @Volatile
        private var instance: MessageStore? = null

        fun get(context: Context): MessageStore = instance ?: synchronized(this) {
            instance ?: MessageStore(context.applicationContext).also { instance = it }
        }
    }
}
