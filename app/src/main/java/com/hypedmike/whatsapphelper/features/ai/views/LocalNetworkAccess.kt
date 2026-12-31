package com.hypedmike.whatsapphelper.features.ai.views

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.hypedmike.whatsapphelper.features.ai.data.AiProvider

/**
 * Returns a function that runs [action] after asking for access to the local network, which
 * Android 17 and later require to reach the user's own computer. Doesn't ask if the [provider] is on
 * the internet, or null. Without access, [action] runs too:
 * the AI may be somewhere else, and otherwise it fails like any unreachable address.
 */
@Composable
fun withLocalNetworkAccess(provider: AiProvider?, action: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val currentAction by rememberUpdatedState(action)
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { currentAction() }

    return {
        if (provider != AiProvider.OLLAMA ||
            Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN ||
            context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            currentAction()
        } else {
            launcher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }
}
