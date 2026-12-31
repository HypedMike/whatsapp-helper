package com.hypedmike.whatsapphelper.features.media_cleaner.data

import android.util.Log
import com.hypedmike.whatsapphelper.features.ai.data.AiError
import com.hypedmike.whatsapphelper.features.ai.data.AiException
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

// One photo may confuse the AI, but several in a row mean that something else is wrong.
private const val MAX_BAD_ANSWERS_IN_A_ROW = 3

// Online AIs limit the questions per minute. If waiting doesn't help, it may be a daily limit.
private const val MAX_WAITS_IN_A_ROW = 4
private val WAIT = 30.seconds

sealed interface ScanEvent {
    data class Started(val photo: Photo) : ScanEvent
    /** The AI is busy. The same photo is tried again after a while. */
    data object Waiting : ScanEvent
    data class Scored(val photo: Photo, val score: PhotoScore) : ScanEvent

    /** The photo couldn't be read or rated. The scan goes on. */
    data class Skipped(val photo: Photo) : ScanEvent
}

/**
 * Rates the [photos] one after the other. Fails with an [AiException] if there is no point in
 * going on, for example because the AI can't be reached.
 */
fun scanPhotos(
    photos: List<Photo>,
    readPhoto: suspend (Photo) -> ByteArray,
    ratePhoto: suspend (ByteArray) -> PhotoScore,
    wait: suspend () -> Unit = { delay(WAIT) }
): Flow<ScanEvent> = flow {
    var badAnswers = 0
    for (photo in photos) {
        emit(ScanEvent.Started(photo))
        val jpeg = try {
            readPhoto(photo)
        } catch (e: IOException) {
            // For example, it is damaged or was deleted meanwhile.
            Log.w("PhotoScan", "Could not read photo ${photo.id}", e)
            null
        } catch (e: SecurityException) {
            Log.w("PhotoScan", "No access to photo ${photo.id}", e)
            null
        }
        var waits = 0
        suspend fun ratePatiently(jpeg: ByteArray): PhotoScore {
            while (true) {
                try {
                    return ratePhoto(jpeg)
                } catch (e: AiException) {
                    if (e.error != AiError.BUSY || waits == MAX_WAITS_IN_A_ROW) throw e
                    waits++
                    emit(ScanEvent.Waiting)
                    wait()
                }
            }
        }
        val score = try {
            jpeg?.let { ratePatiently(it) }.also { if (it != null) badAnswers = 0 }
        } catch (e: AiException) {
            when (e.error) {
                AiError.REFUSED -> Unit // Only about this photo.
                AiError.BAD_ANSWER -> if (++badAnswers == MAX_BAD_ANSWERS_IN_A_ROW) throw e
                else -> throw e
            }
            Log.w("PhotoScan", "Could not rate photo ${photo.id}", e)
            null
        }
        emit(if (score == null) ScanEvent.Skipped(photo) else ScanEvent.Scored(photo, score))
    }
}
