package com.hypedmike.whatsapphelper.features.messages_graveyard.data

import android.content.Context
import androidx.core.content.edit

/** Remembers whether only deleted messages are shown. */
class TombstoneFilterStore(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences("messages_graveyard", Context.MODE_PRIVATE)

    fun load(): Boolean = preferences.getBoolean(KEY_ONLY_TOMBSTONES, true)

    fun save(onlyTombstones: Boolean) =
        preferences.edit { putBoolean(KEY_ONLY_TOMBSTONES, onlyTombstones) }

    private companion object {
        const val KEY_ONLY_TOMBSTONES = "only_tombstones"
    }
}
