package com.hypedmike.whatsapphelper

import android.database.sqlite.SQLiteException
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.hypedmike.whatsapphelper.features.messages_graveyard.data.VoiceMessageSaver
import com.hypedmike.whatsapphelper.ui.theme.WhatsappHelperTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WhatsappHelperTheme {
                AppNavigation()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // The notification listener does this too, but not while notification access is off.
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                VoiceMessageSaver.get(applicationContext).deleteOld()
            } catch (e: SQLiteException) {
                Log.e("MainActivity", "Could not delete the old voice messages", e)
            }
        }
    }
}
