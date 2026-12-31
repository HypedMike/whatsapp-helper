package com.hypedmike.whatsapphelper.features.media_cleaner.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Remembers the scores, so each picture is only sent to the AI again if the user wants it. They are
 * kept when a photo is deleted, to recognise the picture if it comes back.
 */
class PhotoScoreStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "media_cleaner.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE scores (
                photo_id INTEGER PRIMARY KEY,
                modified_at INTEGER NOT NULL,
                model TEXT NOT NULL,
                core_memory INTEGER NOT NULL,
                importance INTEGER NOT NULL,
                people INTEGER NOT NULL
            )
            """.trimIndent()
        )
        addHashes(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) addHashes(db)
    }

    /** Scores from before version 2 have no hash, so only the photo itself is recognised. */
    private fun addHashes(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE scores ADD COLUMN hash TEXT")
        db.execSQL("ALTER TABLE scores ADD COLUMN scored_at INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE INDEX scores_by_hash ON scores (hash)")
    }

    /** The scores of the [photos], unless they were edited since then. */
    suspend fun load(photos: List<Photo>): Map<Photo, PhotoScore> =
        withContext(Dispatchers.IO) {
            val byId = photos.associateBy(Photo::id)
            readableDatabase.rawQuery(
                "SELECT photo_id, modified_at, core_memory, importance, people FROM scores",
                null
            ).use { cursor ->
                buildMap {
                    while (cursor.moveToNext()) {
                        val photo = byId[cursor.getLong(0)] ?: continue
                        if (photo.modifiedAt.epochSecond != cursor.getLong(1)) continue
                        put(
                            photo,
                            PhotoScore(
                                coreMemory = cursor.getInt(2),
                                importance = cursor.getInt(3),
                                people = cursor.getInt(4)
                            )
                        )
                    }
                }
            }
        }

    /**
     * The latest score of any photo with this [hash], or null if there is none. Also remembers it
     * for [photo].
     */
    suspend fun recall(photo: Photo, hash: String): PhotoScore? = withContext(Dispatchers.IO) {
        val (values, score) = readableDatabase.rawQuery(
            "SELECT model, core_memory, importance, people, scored_at FROM scores " +
                "WHERE hash = ? ORDER BY scored_at DESC LIMIT 1",
            arrayOf(hash)
        ).use { cursor ->
            if (!cursor.moveToFirst()) return@withContext null
            val score = PhotoScore(
                coreMemory = cursor.getInt(1),
                importance = cursor.getInt(2),
                people = cursor.getInt(3)
            )
            valuesOf(photo, hash, cursor.getString(0), score, cursor.getLong(4)) to score
        }
        replace(values)
        score
    }

    /** Remembers the [score] that [model] just gave. Replaces any earlier one of this photo. */
    suspend fun save(photo: Photo, hash: String, model: String, score: PhotoScore) =
        withContext(Dispatchers.IO) {
            replace(valuesOf(photo, hash, model, score, scoredAt = System.currentTimeMillis()))
        }

    private fun valuesOf(
        photo: Photo,
        hash: String,
        model: String,
        score: PhotoScore,
        scoredAt: Long
    ) = ContentValues().apply {
        put("photo_id", photo.id)
        put("modified_at", photo.modifiedAt.epochSecond)
        put("hash", hash)
        put("model", model)
        put("core_memory", score.coreMemory)
        put("importance", score.importance)
        put("people", score.people)
        put("scored_at", scoredAt)
    }

    private fun replace(values: ContentValues) {
        writableDatabase.insertWithOnConflict(
            "scores", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }
}
