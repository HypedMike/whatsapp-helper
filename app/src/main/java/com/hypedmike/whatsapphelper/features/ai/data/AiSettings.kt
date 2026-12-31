package com.hypedmike.whatsapphelper.features.ai.data

import android.content.Context
import androidx.core.content.edit
import java.net.URI
import java.net.URISyntaxException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val OLLAMA_PORT = 11434

/** [address] is a complete one, as returned by [parseAiAddress]. */
data class AiSettings(val address: String, val model: String)

/**
 * Completes an address typed by the user, for example "192.168.1.10" to
 * "http://192.168.1.10:11434". Returns null if it isn't valid.
 */
fun parseAiAddress(typed: String): String? {
    val trimmed = typed.trim()
    val hasScheme = "://" in trimmed
    val uri = try {
        URI(if (hasScheme) trimmed else "http://$trimmed")
    } catch (_: URISyntaxException) {
        return null
    }
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return null
    if (uri.host == null || uri.query != null || uri.fragment != null) return null
    // A complete URL may be meant for a proxy on the standard port, so leave it as it is.
    val port = when {
        uri.port != -1 -> ":${uri.port}"
        hasScheme -> ""
        else -> ":$OLLAMA_PORT"
    }
    return "$scheme://${uri.host}$port${uri.path.orEmpty().trimEnd('/')}"
}

/** Remembers the settings across restarts. Shared by all features that use the AI. */
class AiSettingsStore private constructor(context: Context) {
    private val preferences = context.getSharedPreferences("ai", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(load())

    /** Null until the user has set up the AI. */
    val settings: StateFlow<AiSettings?> = current.asStateFlow()

    fun save(settings: AiSettings) {
        preferences.edit {
            putString(KEY_ADDRESS, settings.address)
            putString(KEY_MODEL, settings.model)
        }
        current.value = settings
    }

    private fun load(): AiSettings? {
        val address = preferences.getString(KEY_ADDRESS, null) ?: return null
        val model = preferences.getString(KEY_MODEL, null) ?: return null
        return AiSettings(address, model)
    }

    companion object {
        private const val KEY_ADDRESS = "address"
        private const val KEY_MODEL = "model"

        @Volatile
        private var instance: AiSettingsStore? = null

        fun get(context: Context): AiSettingsStore = instance ?: synchronized(this) {
            instance ?: AiSettingsStore(context.applicationContext).also { instance = it }
        }
    }
}
