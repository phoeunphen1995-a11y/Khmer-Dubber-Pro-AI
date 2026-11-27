package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.QueuePlayNext
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.data.model.VideoProcessingStatus
import com.example.ui.TranslatorViewModel
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.UploadScreen
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.KhmerTranslatorTheme
import com.example.ui.theme.OnCyanPrimary
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

enum class AppRoute(
    val route: String,
    val titleRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    UPLOAD("upload", R.string.nav_upload, Icons.Rounded.CloudUpload, Icons.Outlined.CloudUpload),
    QUEUE("queue", R.string.nav_queue, Icons.Rounded.QueuePlayNext, Icons.Outlined.QueuePlayNext),
    HISTORY("history", R.string.nav_history, Icons.Rounded.History, Icons.Outlined.History),
    DOWNLOADS("downloads", R.string.nav_downloads, Icons.Rounded.Download, Icons.Outlined.Download),
    SETTINGS("settings", R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check before Compose UI or ViewModels initialize
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            KhmerTranslatorTheme {
                KhmerTranslatorApp()
            }
        }
    }
}

@Composable
fun KhmerTranslatorApp(
    viewModel: TranslatorViewModel = viewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AppRoute.UPLOAD.route

    val uploadState by viewModel.uploadState.collectAsStateWithLifecycle()
    val allJobs by viewModel.allJobs.collectAsStateWithLifecycle()
    val completedJobs by viewModel.completedJobs.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val activeOrQueuedCount = remember(allJobs) {
        allJobs.count { it.parsedStatus.isActive || it.parsedStatus == VideoProcessingStatus.QUEUED }
    }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 700.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = StudioBackground,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = StudioSurface,
                        tonalElevation = 4.dp
                    ) {
                        AppRoute.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val badgeCount = when (dest) {
                                AppRoute.QUEUE -> activeOrQueuedCount
                                AppRoute.DOWNLOADS -> completedJobs.size
                                else -> 0
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                modifier = Modifier.testTag("nav_${dest.route}"),
                                icon = {
                                    NavIconWithBadge(
                                        icon = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.titleRes),
                                        badgeCount = badgeCount
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.titleRes),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = OnCyanPrimary,
                                    selectedTextColor = CyanPrimary,
                                    indicatorColor = CyanPrimary,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = StudioSurface
                    ) {
                        AppRoute.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val badgeCount = when (dest) {
                                AppRoute.QUEUE -> activeOrQueuedCount
                                AppRoute.DOWNLOADS -> completedJobs.size
                                else -> 0
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                modifier = Modifier.testTag("rail_${dest.route}"),
                                icon = {
                                    NavIconWithBadge(
                                        icon = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.titleRes),
                                        badgeCount = badgeCount
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.titleRes),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = OnCyanPrimary,
                                    selectedTextColor = CyanPrimary,
                                    indicatorColor = CyanPrimary,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AppRoute.UPLOAD.route,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(AppRoute.UPLOAD.route) {
                        UploadScreen(
                            state = uploadState,
                            onVideosPicked = viewModel::onVideosSelected,
                            onSelectVoice = viewModel::updateBatchVoice,
                            onToggleSubtitles = viewModel::updateBatchSubtitles,
                            onTogglePreserveBgm = viewModel::updateBatchPreserveBgm,
                            onToggleDraftVoice = viewModel::toggleDraftVoice,
                            onRemoveDraft = viewModel::removeDraft,
                            onDismissWarnings = viewModel::dismissWarnings,
                            onStartTranslation = {
                                viewModel.startBatchTranslation {
                                    navigateTo(AppRoute.QUEUE.route)
                                }
                            }
                        )
                    }
                    composable(AppRoute.QUEUE.route) {
                        QueueScreen(
                            jobs = allJobs,
                            onRetryJob = viewModel::retryJob,
                            onCancelJob = viewModel::cancelJob,
                            onDeleteJob = viewModel::deleteJob,
                            onGoToDownloads = { navigateTo(AppRoute.DOWNLOADS.route) },
                            onGoToUpload = { navigateTo(AppRoute.UPLOAD.route) }
                        )
                    }
                    composable(AppRoute.HISTORY.route) {
                        HistoryScreen(
                            jobs = allJobs,
                            parseSegments = viewModel::parseSegments,
                            onRetryJob = viewModel::retryJob,
                            onClearHistory = viewModel::clearHistory
                        )
                    }
                    composable(AppRoute.DOWNLOADS.route) {
                        DownloadsScreen(
                            completedJobs = completedJobs,
                            onSaveToDevice = viewModel::saveVideoToDevice,
                            onCreateShareVideoIntent = viewModel::createShareVideoIntent,
                            onCreateShareSrtIntent = viewModel::createShareSrtIntent
                        )
                    }
                    composable(AppRoute.SETTINGS.route) {
                        SettingsScreen(
                            settings = settings,
                            onUpdateSettings = viewModel::updateSettings
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavIconWithBadge(
    icon: ImageVector,
    contentDescription: String,
    badgeCount: Int
) {
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = CyanPrimary,
                    contentColor = OnCyanPrimary
                ) {
                    Text(badgeCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = contentDescription)
        }
    } else {
        Icon(imageVector = icon, contentDescription = contentDescription)
    }
}
