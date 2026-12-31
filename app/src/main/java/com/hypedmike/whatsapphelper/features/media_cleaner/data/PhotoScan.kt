package com.hypedmike.whatsapphelper.features.media_cleaner.data

import android.util.Log
import com.hypedmike.whatsapphelper.features.ai.data.AiError
import com.hypedmike.whatsapphelper.features.ai.data.AiException
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

// One photo may confuse the AI, but several in a row mean that something else is wrong.
private const val MAX_BAD_ANSWERS_IN_A_ROW = 3

sealed interface ScanEvent {
    data class Started(val photo: Photo) : ScanEvent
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
    ratePhoto: suspend (ByteArray) -> PhotoScore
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
        val score = try {
            jpeg?.let { ratePhoto(it) }.also { if (it != null) badAnswers = 0 }
        } catch (e: AiException) {
            if (e.error != AiError.BAD_ANSWER) throw e
            badAnswers++
            if (badAnswers == MAX_BAD_ANSWERS_IN_A_ROW) throw e
            Log.w("PhotoScan", "Could not rate photo ${photo.id}", e)
            null
        }
        emit(if (score == null) ScanEvent.Skipped(photo) else ScanEvent.Scored(photo, score))
    }
}
