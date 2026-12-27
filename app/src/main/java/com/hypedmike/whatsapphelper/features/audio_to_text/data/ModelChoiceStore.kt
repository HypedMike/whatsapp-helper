package com.hypedmike.whatsapphelper.features.audio_to_text.data

import android.content.Context
import androidx.core.content.edit

/** What the user wants to turn audio into text with. */
sealed interface ModelChoice {
    /** The user hasn't been asked yet. */
    data object Undecided : ModelChoice

    /** The user doesn't want audio to be turned into text. */
    data object Off : ModelChoice
    data class Use(val model: WhisperModel) : ModelChoice
}

/** Remembers the choice across restarts. */
class ModelChoiceStore(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences("audio_to_text", Context.MODE_PRIVATE)

    fun load(): ModelChoice {
        val saved = preferences.getString(KEY_MODEL, null)
        if (saved == OFF) return ModelChoice.Off
        val model = WhisperModel.entries.firstOrNull { it.name == saved }
        return if (model != null) ModelChoice.Use(model) else ModelChoice.Undecided
    }

    fun save(choice: ModelChoice) = preferences.edit {
        when (choice) {
            ModelChoice.Undecided -> remove(KEY_MODEL)
            ModelChoice.Off -> putString(KEY_MODEL, OFF)
            is ModelChoice.Use -> putString(KEY_MODEL, choice.model.name)
        }
    }

    private companion object {
        const val KEY_MODEL = "model"
        const val OFF = "OFF"
    }
}
