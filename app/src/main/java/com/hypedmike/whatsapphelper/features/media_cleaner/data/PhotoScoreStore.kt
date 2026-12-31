package com.hypedmike.whatsapphelper.features.media_cleaner.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Remembers the scores, so each photo is only sent to the AI once. */
class PhotoScoreStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "media_cleaner.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) = db.execSQL(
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

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    /** The scores that [model] gave to the [photos], unless they were edited since then. */
    suspend fun load(photos: List<Photo>, model: String): Map<Photo, PhotoScore> =
        withContext(Dispatchers.IO) {
            val byId = photos.associateBy(Photo::id)
            readableDatabase.rawQuery(
                "SELECT photo_id, modified_at, core_memory, importance, people FROM scores " +
                    "WHERE model = ?",
                arrayOf(model)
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

    /** Replaces the score given by any other model. */
    suspend fun save(photo: Photo, model: String, score: PhotoScore) {
        withContext(Dispatchers.IO) {
            val values = ContentValues().apply {
                put("photo_id", photo.id)
                put("modified_at", photo.modifiedAt.epochSecond)
                put("model", model)
                put("core_memory", score.coreMemory)
                put("importance", score.importance)
                put("people", score.people)
            }
            writableDatabase.insertWithOnConflict(
                "scores", null, values, SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }
}
