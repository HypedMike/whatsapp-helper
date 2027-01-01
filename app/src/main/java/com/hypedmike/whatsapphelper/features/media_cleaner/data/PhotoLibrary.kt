package com.hypedmike.whatsapphelper.features.media_cleaner.data

import android.app.PendingIntent
import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.provider.MediaStore
import android.provider.MediaStore.Images.Media
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Enough to read the text of a screenshot, and small enough to be fast.
private const val MAX_AI_SIDE_PX = 1280
private const val JPEG_QUALITY = 85

/** The photos on the phone that this app may see, except those in the trash. */
class PhotoLibrary(private val contentResolver: ContentResolver) {

    /** All photos, newest first. */
    suspend fun load(): List<Photo> = withContext(Dispatchers.IO) {
        val cursor =
            contentResolver.query(Media.EXTERNAL_CONTENT_URI, COLUMNS, null, null, null)
                ?: throw IOException("Could not read the photos")
        cursor.use {
            buildList {
                while (it.moveToNext()) {
                    val modifiedAt = Instant.ofEpochSecond(it.getLong(3))
                    add(
                        Photo(
                            id = it.getLong(0),
                            name = it.getString(1).orEmpty(),
                            // Missing in images without camera data, such as WhatsApp's.
                            takenAt = if (it.isNull(2)) {
                                modifiedAt
                            } else {
                                Instant.ofEpochMilli(it.getLong(2))
                            },
                            modifiedAt = modifiedAt,
                            size = it.getLong(4)
                        )
                    )
                }
            }.sortedByDescending(Photo::takenAt)
        }
    }

    /** Where the photos are, as returned by [documentIdOf]. */
    suspend fun documentIds(): Set<String> = withContext(Dispatchers.IO) {
        val columns = arrayOf(Media.VOLUME_NAME, Media.RELATIVE_PATH, Media.DISPLAY_NAME)
        val cursor = contentResolver.query(Media.EXTERNAL_CONTENT_URI, columns, null, null, null)
            ?: throw IOException("Could not read the photos")
        cursor.use {
            buildSet {
                while (it.moveToNext()) {
                    add(
                        documentIdOf(
                            volume = it.getString(0).orEmpty(),
                            folder = it.getString(1).orEmpty(),
                            name = it.getString(2).orEmpty()
                        )
                    )
                }
            }
        }
    }

    /** Identifies the picture: a copy of the photo has the same hash, an edited one doesn't. */
    suspend fun hash(photo: Photo): String = withContext(Dispatchers.IO) {
        val input = contentResolver.openInputStream(photo.uri)
            ?: throw IOException("Could not open ${photo.uri}")
        input.use { it.sha256() }
    }

    /** A smaller copy for the AI, without the location and other data saved in the photo. */
    suspend fun readForAi(photo: Photo): ByteArray = withContext(Dispatchers.IO) {
        val source = ImageDecoder.createSource(contentResolver, photo.uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val (width, height) = fitInto(info.size.width, info.size.height, MAX_AI_SIDE_PX)
            decoder.setTargetSize(width, height)
        }
        try {
            ByteArrayOutputStream().also {
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it)) {
                    throw IOException("Could not convert ${photo.uri}")
                }
            }.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    /** Asks the user to confirm. If they do, Android itself removes the [photos]. */
    suspend fun createDeleteRequest(photos: List<Photo>, permanently: Boolean): PendingIntent =
        withContext(Dispatchers.IO) {
            val uris = photos.map { it.uri }
            if (permanently) {
                MediaStore.createDeleteRequest(contentResolver, uris)
            } else {
                MediaStore.createTrashRequest(contentResolver, uris, true)
            }
        }

    companion object {
        /** Android's limit is 2000. */
        const val MAX_PHOTOS_PER_REQUEST = 1000

        private val COLUMNS = arrayOf(
            Media._ID,
            Media.DISPLAY_NAME,
            Media.DATE_TAKEN,
            Media.DATE_MODIFIED,
            Media.SIZE
        )
    }
}

internal fun InputStream.sha256(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val count = read(buffer)
        if (count == -1) break
        digest.update(buffer, 0, count)
    }
    return digest.digest().toHexString()
}

/** Shrinks a size so that no side is longer than [maxSide]. Never enlarges it. */
internal fun fitInto(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
    val longest = maxOf(width, height)
    if (longest <= maxSide) return width to height
    fun shrink(side: Int) = (side.toLong() * maxSide / longest).toInt().coerceAtLeast(1)
    return shrink(width) to shrink(height)
}
