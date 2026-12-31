package com.hypedmike.whatsapphelper.features.home.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.media_visualizer.MediaState
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaType
import com.hypedmike.whatsapphelper.features.media_visualizer.views.RecentMediaSection
import com.hypedmike.whatsapphelper.ui.components.AppButton
import com.hypedmike.whatsapphelper.ui.theme.WhatsappHelperTheme
import java.time.LocalDate

@Composable
fun HomeView(
    onOpenMediaVisualizer: () -> Unit,
    onOpenMessagesGraveyard: () -> Unit,
    onOpenMediaCleaner: () -> Unit,
    onOpenAiChat: () -> Unit,
    mediaState: MediaState,
    onOpenMediaFolder: (MediaType, LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    var lastPressed by remember { mutableStateOf("None") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppButton(text = "Media Visualizer", onClick = onOpenMediaVisualizer)
        AppButton(
            text = stringResource(R.string.messages_graveyard_title),
            onClick = onOpenMessagesGraveyard
        )
        AppButton(
            text = stringResource(R.string.media_cleaner_title),
            onClick = onOpenMediaCleaner
        )
        AppButton(text = stringResource(R.string.ai_chat_title), onClick = onOpenAiChat)
        RecentMediaSection(state = mediaState, onOpenFolder = onOpenMediaFolder)
    }
}

@Preview(showBackground = true)
@Composable
fun HomeViewPreview() {
    WhatsappHelperTheme {
        HomeView(
            onOpenMediaVisualizer = {},
            onOpenMessagesGraveyard = {},
            onOpenMediaCleaner = {},
            onOpenAiChat = {},
            mediaState = MediaState.NotLoaded,
            onOpenMediaFolder = { _, _ -> }
        )
    }
}
