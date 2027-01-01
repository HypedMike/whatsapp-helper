package com.hypedmike.whatsapphelper

import android.net.Uri
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.hypedmike.whatsapphelper.features.ai_chat.AiChatViewModel
import com.hypedmike.whatsapphelper.features.ai_chat.views.AiChatView
import com.hypedmike.whatsapphelper.features.app_update.views.AppUpdatePrompt
import com.hypedmike.whatsapphelper.features.audio_to_text.SpeechModelsViewModel
import com.hypedmike.whatsapphelper.features.home.views.HomeView
import com.hypedmike.whatsapphelper.features.media_cleaner.MediaCleanerViewModel
import com.hypedmike.whatsapphelper.features.media_cleaner.views.MediaCleanerView
import com.hypedmike.whatsapphelper.features.media_visualizer.MediaVisualizerViewModel
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaFile
import com.hypedmike.whatsapphelper.features.media_visualizer.data.MediaType
import com.hypedmike.whatsapphelper.features.media_visualizer.views.ImageView
import com.hypedmike.whatsapphelper.features.media_visualizer.views.MediaDaysView
import com.hypedmike.whatsapphelper.features.media_visualizer.views.MediaFilesView
import com.hypedmike.whatsapphelper.features.media_visualizer.views.MediaVisualizerView
import com.hypedmike.whatsapphelper.features.media_visualizer.views.VideoView
import com.hypedmike.whatsapphelper.features.media_visualizer.views.titleRes
import com.hypedmike.whatsapphelper.features.media_visualizer.views.toDisplayDate
import com.hypedmike.whatsapphelper.features.messages_graveyard.views.MessagesGraveyardView
import com.hypedmike.whatsapphelper.features.settings.views.SettingsTab
import com.hypedmike.whatsapphelper.features.settings.views.SettingsView
import java.time.LocalDate

private object Routes {
    const val HOME = "home"
    const val MEDIA_VISUALIZER = "media_visualizer"
    const val MEDIA_DAYS = "media_visualizer/{type}"
    const val MEDIA_FILES = "media_visualizer/{type}/{date}"
    const val MEDIA_FILE = "media_file/{type}/{id}?name={name}"
    const val MESSAGES_GRAVEYARD = "messages_graveyard"
    const val MEDIA_CLEANER = "media_cleaner"
    const val AI_CHAT = "ai_chat"
    const val SETTINGS = "settings/{tab}"

    fun settings(tab: SettingsTab) = "settings/${tab.name}"
    fun mediaDays(type: MediaType) = "media_visualizer/${type.name}"
    fun mediaFiles(type: MediaType, date: LocalDate) = "media_visualizer/${type.name}/$date"
    fun mediaFile(file: MediaFile) =
        "media_file/${file.type.name}/${Uri.encode(file.documentId)}?name=${Uri.encode(file.name)}"
}

private val NavBackStackEntry.mediaType: MediaType
    get() = MediaType.valueOf(requireNotNull(arguments?.getString("type")))

private val NavBackStackEntry.date: LocalDate
    get() = LocalDate.parse(requireNotNull(arguments?.getString("date")))

private val NavBackStackEntry.fileId: String
    get() = requireNotNull(arguments?.getString("id"))

private val NavBackStackEntry.fileName: String
    get() = arguments?.getString("name").orEmpty()

@Composable
private fun screenTitle(entry: NavBackStackEntry?): String = when (entry?.destination?.route) {
    Routes.MEDIA_VISUALIZER -> stringResource(R.string.media_visualizer_title)
    Routes.MEDIA_DAYS -> stringResource(entry.mediaType.titleRes)
    Routes.MEDIA_FILES -> entry.date.toDisplayDate()
    Routes.MEDIA_FILE -> entry.fileName
    Routes.MESSAGES_GRAVEYARD -> stringResource(R.string.messages_graveyard_title)
    Routes.MEDIA_CLEANER -> stringResource(R.string.media_cleaner_title)
    Routes.AI_CHAT -> stringResource(R.string.ai_chat_title)
    Routes.SETTINGS -> stringResource(R.string.settings_title)
    else -> stringResource(R.string.app_name)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavigation() {
    val mediaViewModel: MediaVisualizerViewModel = viewModel()
    val speechModelsViewModel: SpeechModelsViewModel = viewModel()
    val mediaCleanerViewModel: MediaCleanerViewModel = viewModel()
    val aiChatViewModel: AiChatViewModel = viewModel()
    // Look for new files as long as the app is visible.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { mediaViewModel.startWatching() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { mediaViewModel.stopWatching() }

    AppUpdatePrompt()

    val navController = rememberNavController()
    val currentEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentEntry?.destination?.route
    val openSettings = { tab: SettingsTab ->
        navController.navigate(Routes.settings(tab)) { launchSingleTop = true }
    }
    val canGoBack = currentRoute != null && currentRoute != Routes.HOME

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = screenTitle(currentEntry),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    if (canGoBack) {
                        IconButton(onClick = { navController.navigateUp() }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_back),
                                contentDescription = stringResource(R.string.back)
                            )
                        }
                    }
                },
                actions = {
                    if (currentRoute == Routes.HOME) {
                        IconButton(onClick = { openSettings(SettingsTab.AI) }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_settings),
                                contentDescription = stringResource(R.string.settings_title)
                            )
                        }
                    }
                    if (currentRoute == Routes.AI_CHAT && aiChatViewModel.messages.isNotEmpty()) {
                        TextButton(onClick = aiChatViewModel::startNewChat) {
                            Text(stringResource(R.string.ai_chat_new))
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            composable(Routes.HOME) {
                HomeView(
                    onOpenMediaVisualizer = {
                        navController.navigate(Routes.MEDIA_VISUALIZER) { launchSingleTop = true }
                    },
                    onOpenMessagesGraveyard = {
                        navController.navigate(Routes.MESSAGES_GRAVEYARD) { launchSingleTop = true }
                    },
                    onOpenMediaCleaner = {
                        navController.navigate(Routes.MEDIA_CLEANER) { launchSingleTop = true }
                    },
                    onOpenAiChat = {
                        navController.navigate(Routes.AI_CHAT) { launchSingleTop = true }
                    },
                    mediaState = mediaViewModel.state,
                    onOpenMediaFolder = { type, date ->
                        navController.navigate(Routes.mediaFiles(type, date)) {
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(Routes.MESSAGES_GRAVEYARD) { MessagesGraveyardView() }
            composable(Routes.MEDIA_CLEANER) {
                MediaCleanerView(
                    viewModel = mediaCleanerViewModel,
                    mediaVisualizer = mediaViewModel,
                    onOpenAiSettings = { openSettings(SettingsTab.AI) }
                )
            }
            composable(Routes.AI_CHAT) {
                AiChatView(
                    viewModel = aiChatViewModel,
                    onOpenAiSettings = { openSettings(SettingsTab.AI) }
                )
            }
            composable(Routes.SETTINGS) { entry ->
                SettingsView(
                    initialTab = SettingsTab.valueOf(
                        requireNotNull(entry.arguments?.getString("tab"))
                    ),
                    mediaVisualizer = mediaViewModel,
                    speechModels = speechModelsViewModel
                )
            }
            composable(Routes.MEDIA_VISUALIZER) {
                MediaVisualizerView(
                    viewModel = mediaViewModel,
                    speechModels = speechModelsViewModel,
                    onOpenType = { type ->
                        navController.navigate(Routes.mediaDays(type)) { launchSingleTop = true }
                    }
                )
            }
            composable(Routes.MEDIA_DAYS) { entry ->
                val type = entry.mediaType
                MediaDaysView(
                    state = mediaViewModel.state,
                    type = type,
                    sortOrder = mediaViewModel.sortOrder,
                    onToggleSortOrder = mediaViewModel::toggleSortOrder,
                    onOpenDay = { date ->
                        navController.navigate(Routes.mediaFiles(type, date)) {
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(Routes.MEDIA_FILES) { entry ->
                MediaFilesView(
                    state = mediaViewModel.state,
                    type = entry.mediaType,
                    date = entry.date,
                    sortOrder = mediaViewModel.sortOrder,
                    onToggleSortOrder = mediaViewModel::toggleSortOrder,
                    uriOf = mediaViewModel::uriOf,
                    speechModels = speechModelsViewModel,
                    onOpenFile = { file ->
                        navController.navigate(Routes.mediaFile(file)) { launchSingleTop = true }
                    }
                )
            }
            composable(
                route = Routes.MEDIA_FILE,
                arguments = listOf(navArgument("name") { defaultValue = "" })
            ) { entry ->
                mediaViewModel.uriOf(entry.fileId)?.let { uri ->
                    if (entry.mediaType == MediaType.VIDEO) {
                        VideoView(uri)
                    } else {
                        ImageView(uri, entry.fileName)
                    }
                }
            }
        }
    }
}
