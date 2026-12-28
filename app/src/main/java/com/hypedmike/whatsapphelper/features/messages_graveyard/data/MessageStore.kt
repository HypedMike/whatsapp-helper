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
import java.io.File
import java.time.Instant

/** Saves messages in the app's private storage. Shared by the listener and the screen. */
class MessageStore private constructor(context: Context) :
    SQLiteOpenHelper(context, "messages_graveyard.db", null, 3) {

    /** Holds the saved audio of voice messages. Excluded from cloud backups. */
    val audioFolder = File(context.filesDir, "voice_messages")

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
                received_at INTEGER NOT NULL DEFAULT 0,
                audio_file TEXT,
                audio_source TEXT,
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
        if (oldVersion < 3) {
            // When its notification arrived: 0 for messages saved before this was added.
            db.execSQL("ALTER TABLE messages ADD COLUMN received_at INTEGER NOT NULL DEFAULT 0")
            // The name of the saved audio in the audio folder.
            db.execSQL("ALTER TABLE messages ADD COLUMN audio_file TEXT")
            // The WhatsApp file it was copied from. Kept after the copy is deleted.
            db.execSQL("ALTER TABLE messages ADD COLUMN audio_source TEXT")
        }
    }

    /**
     * Saves the [messages] of a notification that arrived at [receivedAt] and aren't saved yet,
     * and marks the [deleted] ones.
     * Blocks, so don't call it on the main thread.
     */
    fun save(messages: List<SavedMessage>, deleted: List<SavedMessage>, receivedAt: Instant) {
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
                    put("received_at", receivedAt.toEpochMilli())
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

    /** Voice messages whose audio was never saved, oldest first. */
    fun voiceMessagesWithoutAudio(receivedAfter: Instant): List<VoiceMessage> =
        readableDatabase.rawQuery(
            "SELECT id, text, sent_at, received_at FROM messages " +
                "WHERE audio_source IS NULL AND received_at > ? ORDER BY sent_at, id",
            arrayOf(receivedAfter.toEpochMilli().toString())
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val text = cursor.getString(1)
                    if (!isVoiceMessage(text)) continue
                    add(
                        VoiceMessage(
                            id = cursor.getLong(0),
                            text = text,
                            sentAt = Instant.ofEpochMilli(cursor.getLong(2)),
                            receivedAt = Instant.ofEpochMilli(cursor.getLong(3))
                        )
                    )
                }
            }
        }

    /** The WhatsApp files that already belong to a message. */
    fun usedAudioSources(): Set<String> = readColumn("audio_source")

    /** The files in [audioFolder] that belong to a message. */
    fun audioFileNames(): Set<String> = readColumn("audio_file")

    /** [fileName] is in [audioFolder], and was copied from [source]. */
    fun setAudio(id: Long, fileName: String, source: String) {
        val values = ContentValues().apply {
            put("audio_file", fileName)
            put("audio_source", source)
        }
        writableDatabase.update("messages", values, "id = ?", arrayOf(id.toString()))
        changes.update { it + 1 }
    }

    /** Detaches the audio of older messages, except deleted ones. Doesn't delete the files. */
    fun forgetAudio(receivedBefore: Instant) {
        val count = writableDatabase.update(
            "messages",
            ContentValues().apply { putNull("audio_file") },
            "audio_file IS NOT NULL AND is_deleted = 0 AND received_at < ?",
            arrayOf(receivedBefore.toEpochMilli().toString())
        )
        if (count > 0) changes.update { it + 1 }
    }

    private fun readColumn(column: String): Set<String> = readableDatabase.rawQuery(
        "SELECT $column FROM messages WHERE $column IS NOT NULL", null
    ).use { cursor ->
        buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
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
        "SELECT chat_id, chat_title, sender, text, sent_at, is_deleted, audio_file FROM messages " +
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
                        isDeleted = cursor.getInt(5) != 0,
                        audio = cursor.getString(6)?.let { File(audioFolder, it) }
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
