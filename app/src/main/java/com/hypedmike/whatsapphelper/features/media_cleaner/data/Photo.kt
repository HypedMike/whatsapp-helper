package com.hypedmike.whatsapphelper.features.media_cleaner.data

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import androidx.core.net.toUri
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A photo on the phone. An edited photo is a different one, because [modifiedAt] changes. */
data class Photo(
    val id: Long,
    val name: String,
    val takenAt: Instant,
    val modifiedAt: Instant,
    val size: Long,
    /** Only set if the photo isn't in the gallery. Android can't move such photos to the trash. */
    val hiddenUri: String? = null
) {
    val isHidden get() = hiddenUri != null
}

val Photo.uri: Uri
    get() = hiddenUri?.toUri()
        ?: ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)

/** Includes both days. */
data class DateRange(val first: LocalDate, val last: LocalDate) {
    fun contains(photo: Photo, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        photo.takenAt.atZone(zone).toLocalDate() in first..last
}
