package com.hypedmike.whatsapphelper.features.messages_graveyard

import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaDirectoryStore
import com.hypedmike.whatsapphelper.features.messages_graveyard.data.MessageStore
import com.hypedmike.whatsapphelper.features.messages_graveyard.data.SavedMessage
import com.hypedmike.whatsapphelper.features.messages_graveyard.data.TombstoneFilterStore
import kotlinx.coroutines.launch

class MessagesGraveyardViewModel(application: Application) : AndroidViewModel(application) {
    private val notificationManager = application.getSystemService(NotificationManager::class.java)
    private val listener = ComponentName(application, WhatsappNotificationListener::class.java)

    private val filterStore = TombstoneFilterStore(application)

    /** Opens the system screen with the notification access switch of this app. */
    val accessSettingsIntent: Intent
        get() = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
            Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
            listener.flattenToString()
        )

    var hasAccess by mutableStateOf(checkAccess())
        private set

    /** Voice messages can only be copied from the folder chosen in the media visualizer. */
    var hasMediaDirectory by mutableStateOf(checkMediaDirectory())
        private set

    var onlyTombstones by mutableStateOf(filterStore.load())
        private set

    /** Null until they are read. */
    var messages by mutableStateOf<List<SavedMessage>?>(null)
        private set

    init {
        viewModelScope.launch {
            MessageStore.get(application).messages.collect { messages = it }
        }
    }

    fun showOnlyTombstones(only: Boolean) {
        onlyTombstones = only
        filterStore.save(only)
    }

    /** The user can change it in the system settings at any time. */
    fun refreshAccess() {
        hasAccess = checkAccess()
        hasMediaDirectory = checkMediaDirectory()
    }

    private fun checkMediaDirectory(): Boolean =
        MediaDirectoryStore(getApplication()).load() != null

    private fun checkAccess(): Boolean =
        notificationManager.isNotificationListenerAccessGranted(listener)
}
