package com.hypedmike.whatsapphelper.features.media_cleaner.data

import android.util.Log
import com.hypedmike.whatsapphelper.features.ai.data.AiError
import com.hypedmike.whatsapphelper.features.ai.data.AiException
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

// One photo may confuse the AI, but several in a row mean that something else is wrong.
private const val MAX_BAD_ANSWERS_IN_A_ROW = 3

// Online AIs limit the questions per minute. If waiting doesn't help, it may be a daily limit.
private const val MAX_WAITS_IN_A_ROW = 4
private val WAIT = 30.seconds

sealed interface ScanEvent {
    data class Started(val photo: Photo) : ScanEvent

    /** The AI is busy. The same photo is tried again after a while. */
    data object Waiting : ScanEvent

    /** The AI rated the photo, whose content has this [hash]. */
    data class Scored(val photo: Photo, val hash: String, val score: PhotoScore) : ScanEvent

    /** The same picture was rated before, so the AI wasn't asked. */
    data class Recalled(val photo: Photo, val score: PhotoScore) : ScanEvent

    /** The photo couldn't be read or rated. The scan goes on. */
    data class Skipped(val photo: Photo) : ScanEvent
}

/**
 * Rates the [photos], up to [parallel] at the same time. [recall] returns the score of a picture
 * that was rated before, or null to ask the AI. Fails with an [AiException] if there is no point in
 * going on, for example because the AI can't be reached. Photos that are with the AI at that moment
 * are still finished, because they may have been paid for.
 *
 * Collect it on a single thread, such as the main one.
 */
fun scanPhotos(
    photos: List<Photo>,
    parallel: Int,
    hashPhoto: suspend (Photo) -> String,
    recall: suspend (Photo, hash: String) -> PhotoScore?,
    readPhoto: suspend (Photo) -> ByteArray,
    ratePhoto: suspend (ByteArray) -> PhotoScore,
    wait: suspend () -> Unit = { delay(WAIT) }
): Flow<ScanEvent> = flow {
    val scan = PhotoScan(hashPhoto, recall, readPhoto, ratePhoto, wait)
    val remaining = photos.iterator()
    channelFlow {
        repeat(parallel) {
            launch {
                while (scan.failure == null && remaining.hasNext()) {
                    scan.handle(remaining.next(), ::send)
                }
            }
        }
    }.collect { emit(it) }
    // Only now, because failing earlier would lose the scores of the other photos.
    scan.failure?.let { throw it }
}

/** What the photos that are scanned at the same time share. */
private class PhotoScan(
    private val hashPhoto: suspend (Photo) -> String,
    private val recall: suspend (Photo, String) -> PhotoScore?,
    private val readPhoto: suspend (Photo) -> ByteArray,
    private val ratePhoto: suspend (ByteArray) -> PhotoScore,
    private val wait: suspend () -> Unit
) {
    /** Why the scan has to stop. */
    var failure: AiException? = null
        private set

    private var badAnswersInARow = 0
    private var ratedCount = 0

    suspend fun handle(photo: Photo, emit: suspend (ScanEvent) -> Unit) {
        emit(ScanEvent.Started(photo))
        val event = try {
            val hash = hashPhoto(photo)
            val known = recall(photo, hash)
            if (known != null) {
                ScanEvent.Recalled(photo, known)
            } else {
                val jpeg = readPhoto(photo)
                ScanEvent.Scored(photo, hash, ratePatiently(jpeg, emit))
            }
        } catch (e: IOException) {
            // For example, it is damaged or was deleted meanwhile.
            Log.w("PhotoScan", "Could not read photo ${photo.id}", e)
            ScanEvent.Skipped(photo)
        } catch (e: SecurityException) {
            Log.w("PhotoScan", "No access to photo ${photo.id}", e)
            ScanEvent.Skipped(photo)
        } catch (e: AiException) {
            Log.w("PhotoScan", "Could not rate photo ${photo.id}", e)
            if (isFatal(e)) {
                if (failure == null) failure = e
                return
            }
            ScanEvent.Skipped(photo)
        }
        emit(event)
    }

    private fun isFatal(e: AiException): Boolean = when (e.error) {
        AiError.REFUSED -> false // Only about this photo.
        AiError.BAD_ANSWER -> ++badAnswersInARow >= MAX_BAD_ANSWERS_IN_A_ROW
        else -> true
    }

    private suspend fun ratePatiently(
        jpeg: ByteArray,
        emit: suspend (ScanEvent) -> Unit
    ): PhotoScore {
        var waits = 0
        var ratedBefore = ratedCount
        while (true) {
            try {
                return ratePhoto(jpeg).also {
                    ratedCount++
                    badAnswersInARow = 0
                }
            } catch (e: AiException) {
                if (e.error != AiError.BUSY) throw e
                // Waiting helps if other photos were rated meanwhile. This one just was unlucky.
                if (ratedCount != ratedBefore) waits = 0
                ratedBefore = ratedCount
                if (waits == MAX_WAITS_IN_A_ROW || failure != null) throw e
                waits++
                emit(ScanEvent.Waiting)
                wait()
                if (failure != null) throw e
            }
        }
    }
}
