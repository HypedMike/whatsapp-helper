package com.hypedmike.whatsapphelper.features.media_visualizer.data

import android.content.Context
import androidx.core.content.edit

enum class SortOrder { LATEST_FIRST, OLDEST_FIRST }

/** Remembers the chosen order across restarts. */
class SortOrderStore(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences("media_visualizer", Context.MODE_PRIVATE)

    fun load(): SortOrder {
        val saved = preferences.getString(KEY_SORT_ORDER, null)
        return SortOrder.entries.firstOrNull { it.name == saved } ?: SortOrder.LATEST_FIRST
    }

    fun save(order: SortOrder) = preferences.edit { putString(KEY_SORT_ORDER, order.name) }

    private companion object {
        const val KEY_SORT_ORDER = "sort_order"
    }
}
