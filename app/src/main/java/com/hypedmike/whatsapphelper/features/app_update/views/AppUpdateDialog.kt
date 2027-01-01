package com.hypedmike.whatsapphelper.features.app_update.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.app_update.AppUpdateViewModel
import com.hypedmike.whatsapphelper.features.app_update.UpdateState
import com.hypedmike.whatsapphelper.features.app_update.data.AppRelease
import com.hypedmike.whatsapphelper.ui.theme.WhatsappHelperTheme
import kotlin.math.roundToInt

/** Looks for a newer version every time the app is opened, and offers to install it. */
@Composable
fun AppUpdatePrompt(viewModel: AppUpdateViewModel = viewModel()) {
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.checkForUpdate() }

    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state = viewModel.state
    val install = {
        (viewModel.state as? UpdateState.Downloaded)?.let {
            context.startActivity(viewModel.installIntent(it.apk))
        }
        Unit
    }
    LaunchedEffect(state as? UpdateState.Downloaded) {
        // Android doesn't let apps open the installer while they are in the background.
        // The user can still tap the button when they come back.
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) install()
    }
    AppUpdateDialog(
        state = state,
        onDownload = viewModel::download,
        onInstall = install,
        onDecline = viewModel::decline
    )
}

@Composable
private fun AppUpdateDialog(
    state: UpdateState,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onDecline: () -> Unit
) {
    val release = when (state) {
        UpdateState.None -> return
        is UpdateState.Available -> state.release
        is UpdateState.Downloading -> state.release
        is UpdateState.Downloaded -> state.release
    }
    AlertDialog(
        onDismissRequest = onDecline,
        // So that a tap next to it doesn't stop the download.
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.update_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (state) {
                    is UpdateState.Downloading -> {
                        val percent = (state.progress * 100).roundToInt()
                        Text(stringResource(R.string.update_downloading, percent))
                        LinearProgressIndicator(
                            progress = { state.progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    is UpdateState.Downloaded -> Text(stringResource(R.string.update_downloaded))
                    else -> {
                        val megabytes = (release.apkSize / 1_000_000.0).roundToInt()
                        Text(stringResource(R.string.update_message, release.version, megabytes))
                    }
                }
                if (state is UpdateState.Available && state.hasFailed) {
                    Text(
                        text = stringResource(R.string.update_error),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            when (state) {
                is UpdateState.Available -> TextButton(onClick = onDownload) {
                    Text(stringResource(R.string.update_download))
                }
                is UpdateState.Downloaded -> TextButton(onClick = onInstall) {
                    Text(stringResource(R.string.update_install))
                }
                else -> Unit
            }
        },
        dismissButton = {
            TextButton(onClick = onDecline) {
                Text(
                    stringResource(
                        if (state is UpdateState.Downloading) {
                            R.string.update_cancel
                        } else {
                            R.string.update_not_now
                        }
                    )
                )
            }
        }
    )
}

@Preview
@Composable
fun AppUpdateDialogPreview() {
    WhatsappHelperTheme {
        AppUpdateDialog(
            state = UpdateState.Available(AppRelease("1.0.15", "", 33_713_065, "")),
            onDownload = {},
            onInstall = {},
            onDecline = {}
        )
    }
}
