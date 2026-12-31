package com.hypedmike.whatsapphelper.features.ai.data

import android.content.Context
import androidx.core.content.edit
import java.net.URI
import java.net.URISyntaxException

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

/** Remembers the settings across restarts. */
class AiSettingsStore(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences("ai", Context.MODE_PRIVATE)

    /** Null until the user has set up the AI. */
    fun load(): AiSettings? {
        val address = preferences.getString(KEY_ADDRESS, null) ?: return null
        val model = preferences.getString(KEY_MODEL, null) ?: return null
        return AiSettings(address, model)
    }

    fun save(settings: AiSettings) = preferences.edit {
        putString(KEY_ADDRESS, settings.address)
        putString(KEY_MODEL, settings.model)
    }

    private companion object {
        const val KEY_ADDRESS = "address"
        const val KEY_MODEL = "model"
    }
}
