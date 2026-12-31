package com.hypedmike.whatsapphelper.features.ai.data

import android.content.Context
import androidx.core.content.edit
import java.net.URI
import java.net.URISyntaxException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val OLLAMA_PORT = 11434

enum class AiProvider { OLLAMA, GEMINI, CLAUDE }

/** How many questions the user can have sent to the AI at the same time. */
val PARALLEL_REQUESTS = 1..10

sealed interface AiSettings {
    val provider: AiProvider
    val model: String

    /** [address] is a complete one, as returned by [parseAiAddress]. */
    data class Ollama(val address: String, override val model: String) : AiSettings {
        override val provider get() = AiProvider.OLLAMA
    }

    data class Gemini(val apiKey: String, override val model: String) : AiSettings {
        override val provider get() = AiProvider.GEMINI

        // Keeps the key out of logs.
        override fun toString() = "Gemini(model=$model)"
    }

    data class Claude(val apiKey: String, override val model: String) : AiSettings {
        override val provider get() = AiProvider.CLAUDE

        // Keeps the key out of logs.
        override fun toString() = "Claude(model=$model)"
    }
}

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

/**
 * Remembers the settings across restarts. Shared by all features that use the AI. They are in the
 * app's private storage, and excluded from cloud backups because of the API key.
 */
class AiSettingsStore private constructor(context: Context) {
    private val preferences = context.getSharedPreferences("ai", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(load(loadProvider()))

    /** Null until the user has set up the AI. */
    val settings: StateFlow<AiSettings?> = current.asStateFlow()

    private val currentParallelRequests = MutableStateFlow(
        preferences.getInt(KEY_PARALLEL_REQUESTS, PARALLEL_REQUESTS.first)
            .coerceIn(PARALLEL_REQUESTS)
    )

    /** How many photos to ask about at the same time, whichever AI is used. */
    val parallelRequests: StateFlow<Int> = currentParallelRequests.asStateFlow()

    fun saveParallelRequests(count: Int) {
        preferences.edit { putInt(KEY_PARALLEL_REQUESTS, count) }
        currentParallelRequests.value = count
    }

    /** What was last saved for [provider], even if another one is used now. */
    fun load(provider: AiProvider): AiSettings? = when (provider) {
        AiProvider.OLLAMA -> {
            val address = preferences.getString(KEY_OLLAMA_ADDRESS, null)
            val model = preferences.getString(KEY_OLLAMA_MODEL, null)
            if (address != null && model != null) AiSettings.Ollama(address, model) else null
        }
        AiProvider.GEMINI -> {
            val apiKey = preferences.getString(KEY_GEMINI_API_KEY, null)
            val model = preferences.getString(KEY_GEMINI_MODEL, null)
            if (apiKey != null && model != null) AiSettings.Gemini(apiKey, model) else null
        }
        AiProvider.CLAUDE -> {
            val apiKey = preferences.getString(KEY_CLAUDE_API_KEY, null)
            val model = preferences.getString(KEY_CLAUDE_MODEL, null)
            if (apiKey != null && model != null) AiSettings.Claude(apiKey, model) else null
        }
    }

    /** Uses [settings] from now on. */
    fun save(settings: AiSettings) {
        preferences.edit {
            putString(KEY_PROVIDER, settings.provider.name)
            when (settings) {
                is AiSettings.Ollama -> {
                    putString(KEY_OLLAMA_ADDRESS, settings.address)
                    putString(KEY_OLLAMA_MODEL, settings.model)
                }
                is AiSettings.Gemini -> {
                    putString(KEY_GEMINI_API_KEY, settings.apiKey)
                    putString(KEY_GEMINI_MODEL, settings.model)
                }
                is AiSettings.Claude -> {
                    putString(KEY_CLAUDE_API_KEY, settings.apiKey)
                    putString(KEY_CLAUDE_MODEL, settings.model)
                }
            }
        }
        current.value = settings
    }

    private fun loadProvider(): AiProvider {
        val saved = preferences.getString(KEY_PROVIDER, null)
        // Earlier versions only supported Ollama.
        return AiProvider.entries.firstOrNull { it.name == saved } ?: AiProvider.OLLAMA
    }

    companion object {
        private const val KEY_PROVIDER = "provider"
        private const val KEY_OLLAMA_ADDRESS = "address"
        private const val KEY_OLLAMA_MODEL = "model"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_CLAUDE_API_KEY = "claude_api_key"
        private const val KEY_CLAUDE_MODEL = "claude_model"
        private const val KEY_PARALLEL_REQUESTS = "parallel_requests"

        @Volatile
        private var instance: AiSettingsStore? = null

        fun get(context: Context): AiSettingsStore = instance ?: synchronized(this) {
            instance ?: AiSettingsStore(context.applicationContext).also { instance = it }
        }
    }
}
