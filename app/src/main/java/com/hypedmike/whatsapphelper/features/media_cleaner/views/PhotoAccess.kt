package com.hypedmike.whatsapphelper.features.media_cleaner.views

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager

enum class PhotoAccess {
    NONE,

    /** Only the photos the user picked. */
    PARTIAL,
    FULL
}

internal val photoPermissions = arrayOf(
    Manifest.permission.READ_MEDIA_IMAGES,
    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
)

internal fun Context.photoAccess(): PhotoAccess {
    fun has(permission: String) =
        checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    return when {
        has(Manifest.permission.READ_MEDIA_IMAGES) -> PhotoAccess.FULL
        has(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> PhotoAccess.PARTIAL
        else -> PhotoAccess.NONE
    }
}
