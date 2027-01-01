package com.provideo

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.provideo.core.design.theme.ProVideoColors
import com.provideo.core.design.theme.ProVideoTheme
import com.provideo.domain.model.PlaybackEngineType
import com.provideo.domain.repository.SettingsRepository
import com.provideo.domain.repository.VideoLibraryRepository
import com.provideo.feature.cinema.CinemaSettingsScreen
import com.provideo.feature.equalizer.EqualizerScreen
import com.provideo.feature.equalizer.EqualizerViewModel
import com.provideo.feature.folders.FolderDetailScreen
import com.provideo.feature.folders.FoldersScreen
import com.provideo.feature.history.FavoritesScreen
import com.provideo.feature.history.HistoryScreen
import com.provideo.feature.home.HomeScreen
import com.provideo.feature.library.LibraryViewModel
import com.provideo.feature.library.VideosScreen
import com.provideo.feature.network.NetworkStreamingScreen
import com.provideo.feature.network.NetworkStreamingViewModel
import com.provideo.feature.player.PlayerScreen
import com.provideo.feature.player.PlayerViewModel
import com.provideo.feature.settings.AboutScreen
import com.provideo.feature.settings.GestureSettingsScreen
import com.provideo.feature.settings.PlaybackEngineSettingsScreen
import com.provideo.feature.settings.SettingsScreen
import com.provideo.feature.settings.VideoInfoScreen
import com.provideo.feature.subtitles.OnlineSubtitlesScreen
import com.provideo.feature.subtitles.SubtitleSettingsScreen
import com.provideo.feature.subtitles.SubtitlesViewModel
import com.provideo.navigation.Routes
import com.provideo.playback.manager.PlaybackCapabilityManager
import com.provideo.playback.manager.PlaybackEngineManager
import com.provideo.playback.session.LibVLCBackgroundService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

private data class BottomNavDest(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val bottomNavDestinations = listOf(
    BottomNavDest(Routes.HOME, "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    BottomNavDest(Routes.VIDEOS, "Videos", Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary),
    BottomNavDest(Routes.FOLDERS, "Folders", Icons.Rounded.Folder, Icons.Outlined.Folder),
    BottomNavDest(Routes.HISTORY, "History", Icons.Rounded.History, Icons.Outlined.History),
    BottomNavDest(Routes.SETTINGS, "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings)
)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var libraryRepository: VideoLibraryRepository
    @Inject lateinit var capabilityManager: PlaybackCapabilityManager
    @Inject lateinit var engineManager: PlaybackEngineManager

    private val isInPipModeState = mutableStateOf(false)
    private var isPlayerScreenActive = false
    private var autoPipEnabled = true

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PIP_TOGGLE -> {
                    engineManager.togglePlayPause()
                    updatePipParams()
                }
                ACTION_PIP_REWIND -> engineManager.seekBy(-10_000L)
                ACTION_PIP_FORWARD -> engineManager.seekBy(10_000L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_TOGGLE)
            addAction(ACTION_PIP_REWIND)
            addAction(ACTION_PIP_FORWARD)
        }
        ContextCompat.registerReceiver(this, pipActionReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        val externalUri = extractViewUri(intent)
        setContent {
            val libraryViewModel: LibraryViewModel = hiltViewModel()
            val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()
            autoPipEnabled = libraryState.settings.autoPipEnabled

            ProVideoTheme(themeMode = libraryState.settings.themeMode) {
                ProVideoRootApp(
                    libraryViewModel = libraryViewModel,
                    settingsRepository = settingsRepository,
                    libraryRepository = libraryRepository,
                    capabilityManager = capabilityManager,
                    engineManager = engineManager,
                    externalStartUri = externalUri,
                    isInPipMode = isInPipModeState.value,
                    onPlayerActiveChanged = { active ->
                        isPlayerScreenActive = active
                        updatePipParams()
                    },
                    onRequestPip = { enterPipIfPossible() }
                )
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val snap = engineManager.playbackState.value
        if (isPlayerScreenActive && autoPipEnabled && snap.isPlaying) {
            enterPipIfPossible()
        } else if (snap.isPlaying && snap.activeEngine == PlaybackEngineType.LIBVLC) {
            runCatching { LibVLCBackgroundService.start(this) }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState.value = isInPictureInPictureMode
    }

    private fun enterPipIfPossible() {
        runCatching {
            val params = buildPipParams()
            enterPictureInPictureMode(params)
        }
    }

    private fun updatePipParams() {
        runCatching { setPictureInPictureParams(buildPipParams()) }
    }

    private fun buildPipParams(): PictureInPictureParams {
        val snap = engineManager.playbackState.value
        val ratio = if (snap.videoWidth > 0 && snap.videoHeight > 0) {
            val raw = snap.videoWidth.toFloat() / snap.videoHeight.toFloat()
            val clamped = raw.coerceIn(0.42f, 2.38f)
            Rational((clamped * 1000).toInt(), 1000)
        } else {
            Rational(16, 9)
        }

        val actions = listOf(
            RemoteAction(
                Icon.createWithResource(this, android.R.drawable.ic_media_rew),
                "Rewind",
                "Rewind 10 seconds",
                pipPendingIntent(ACTION_PIP_REWIND, 101)
            ),
            RemoteAction(
                Icon.createWithResource(
                    this,
                    if (snap.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
                ),
                if (snap.isPlaying) "Pause" else "Play",
                if (snap.isPlaying) "Pause playback" else "Resume playback",
                pipPendingIntent(ACTION_PIP_TOGGLE, 102)
            ),
            RemoteAction(
                Icon.createWithResource(this, android.R.drawable.ic_media_ff),
                "Forward",
                "Forward 10 seconds",
                pipPendingIntent(ACTION_PIP_FORWARD, 103)
            )
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .setActions(actions)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(isPlayerScreenActive && autoPipEnabled && snap.isPlaying)
        }
        return builder.build()
    }

    private fun pipPendingIntent(action: String, code: Int): PendingIntent {
        val intent = Intent(action).setPackage(packageName)
        return PendingIntent.getBroadcast(
            this,
            code,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipActionReceiver) }
        super.onDestroy()
    }

    private fun extractViewUri(intent: Intent?): Uri? =
        if (intent?.action == Intent.ACTION_VIEW) intent.data else null

    companion object {
        private const val ACTION_PIP_TOGGLE = "com.provideo.pip.TOGGLE"
        private const val ACTION_PIP_REWIND = "com.provideo.pip.REWIND"
        private const val ACTION_PIP_FORWARD = "com.provideo.pip.FORWARD"
    }
}

@Composable
private fun ProVideoRootApp(
    libraryViewModel: LibraryViewModel,
    settingsRepository: SettingsRepository,
    libraryRepository: VideoLibraryRepository,
    capabilityManager: PlaybackCapabilityManager,
    engineManager: PlaybackEngineManager,
    externalStartUri: Uri?,
    isInPipMode: Boolean,
    onPlayerActiveChanged: (Boolean) -> Unit,
    onRequestPip: () -> Unit
) {
    val navController = rememberNavController()
    val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = !isInPipMode && currentRoute in Routes.bottomNavRoutes
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(currentRoute) {
        onPlayerActiveChanged(currentRoute?.startsWith("player") == true)
    }

    LaunchedEffect(libraryState.statusMessage) {
        val msg = libraryState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        libraryViewModel.clearStatusMessage()
    }

    LaunchedEffect(externalStartUri) {
        if (externalStartUri != null) {
            navController.navigate(
                Routes.player(
                    uri = externalStartUri.toString(),
                    title = externalStartUri.lastPathSegment ?: "External Video"
                )
            )
        }
    }

    Scaffold(
        containerColor = ProVideoColors.TrueBlack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = ProVideoColors.SurfaceDark) {
                    bottomNavDestinations.forEach { dest ->
                        val selected = currentRoute == dest.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    navController.navigate(dest.route) {
                                        popUpTo(Routes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label
                                )
                            },
                            label = { Text(dest.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ProVideoColors.AccentGold,
                                selectedTextColor = ProVideoColors.AccentGold,
                                indicatorColor = ProVideoColors.AccentGold.copy(alpha = 0.14f),
                                unselectedIconColor = ProVideoColors.TextSecondary,
                                unselectedTextColor = ProVideoColors.TextSecondary
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier.padding(
                bottom = if (showBottomBar) innerPadding.calculateBottomPadding() else 0.dp
            )
        ) {
            NavHost(
                navController = navController,
                startDestination = Routes.HOME
            ) {
                composable(Routes.HOME) {
                    HomeScreen(
                        state = libraryState,
                        onPermissionResult = libraryViewModel::refreshPermissionState,
                        onRefreshScan = { libraryViewModel.scanLibrary(force = true) },
                        onAddSafFolder = libraryViewModel::addSafFolder,
                        onPlayVideo = { video, startMs ->
                            navController.navigate(
                                Routes.player(videoId = video.id, uri = video.uri, title = video.title, startMs = startMs ?: -1L)
                            )
                        },
                        onToggleFavorite = libraryViewModel::toggleFavorite,
                        onOpenVideoInfo = { id -> navController.navigate(Routes.videoInfo(id)) },
                        onOpenAllVideos = { navController.navigate(Routes.VIDEOS) },
                        onOpenFavorites = { navController.navigate(Routes.FAVORITES) },
                        onOpenNetworkStream = { navController.navigate(Routes.NETWORK_STREAMING) },
                        onOpenEqualizer = { navController.navigate(Routes.EQUALIZER) },
                        onOpenCinemaSettings = { navController.navigate(Routes.CINEMA_SETTINGS) }
                    )
                }

                composable(Routes.VIDEOS) {
                    VideosScreen(
                        state = libraryState,
                        onQueryChange = libraryViewModel::updateSearchQuery,
                        onSortChange = libraryViewModel::setSort,
                        onToggleSortOrder = libraryViewModel::toggleSortOrder,
                        onToggleFavoritesOnly = libraryViewModel::toggleFavoritesFilter,
                        onToggleUnwatchedOnly = libraryViewModel::toggleUnwatchedFilter,
                        onSetMinResolution = libraryViewModel::setMinResolutionFilter,
                        onPlayVideo = { video ->
                            navController.navigate(Routes.player(videoId = video.id, uri = video.uri, title = video.title))
                        },
                        onToggleFavorite = libraryViewModel::toggleFavorite,
                        onOpenVideoInfo = { id -> navController.navigate(Routes.videoInfo(id)) },
                        onRescan = { libraryViewModel.scanLibrary(force = true) }
                    )
                }

                composable(Routes.FOLDERS) {
                    FoldersScreen(
                        state = libraryState,
                        onAddSafFolder = libraryViewModel::addSafFolder,
                        onRemoveSafFolder = libraryViewModel::removeSafFolder,
                        onToggleHideFolder = libraryViewModel::setFolderHidden,
                        onToggleShowHidden = libraryViewModel::toggleShowHiddenFolders,
                        onOpenFolder = { folder ->
                            navController.navigate(Routes.folderDetail(folder.path, folder.name))
                        }
                    )
                }

                composable(
                    route = Routes.FOLDER_DETAIL,
                    arguments = listOf(
                        navArgument("folderPath") { type = NavType.StringType },
                        navArgument("folderName") { type = NavType.StringType }
                    )
                ) { entry ->
                    val folderPath = Uri.decode(entry.arguments?.getString("folderPath").orEmpty())
                    val folderName = Uri.decode(entry.arguments?.getString("folderName").orEmpty())
                    val folderVideos = libraryState.allVideos.filter { it.folderPath == folderPath }
                    FolderDetailScreen(
                        folderName = folderName,
                        videos = folderVideos,
                        onBack = { navController.popBackStack() },
                        onPlayVideo = { video ->
                            navController.navigate(Routes.player(videoId = video.id, uri = video.uri, title = video.title))
                        },
                        onToggleFavorite = libraryViewModel::toggleFavorite,
                        onOpenVideoInfo = { id -> navController.navigate(Routes.videoInfo(id)) }
                    )
                }

                composable(Routes.HISTORY) {
                    HistoryScreen(
                        history = libraryState.history,
                        onResume = { video ->
                            navController.navigate(
                                Routes.player(videoId = video.id, uri = video.uri, title = video.title, startMs = video.lastPositionMs)
                            )
                        },
                        onStartOver = { video ->
                            navController.navigate(
                                Routes.player(videoId = video.id, uri = video.uri, title = video.title, startMs = 0L)
                            )
                        },
                        onRemoveEntry = libraryViewModel::removeHistoryEntry,
                        onClearHistory = libraryViewModel::clearHistory
                    )
                }

                composable(Routes.FAVORITES) {
                    FavoritesScreen(
                        favorites = libraryState.favorites,
                        onBack = { navController.popBackStack() },
                        onPlayVideo = { video ->
                            navController.navigate(Routes.player(videoId = video.id, uri = video.uri, title = video.title))
                        },
                        onToggleFavorite = libraryViewModel::toggleFavorite,
                        onOpenVideoInfo = { id -> navController.navigate(Routes.videoInfo(id)) }
                    )
                }

                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        settings = libraryState.settings,
                        onOpenEngineSettings = { navController.navigate(Routes.ENGINE_SETTINGS) },
                        onOpenGestureSettings = { navController.navigate(Routes.GESTURE_SETTINGS) },
                        onOpenCinemaSettings = { navController.navigate(Routes.CINEMA_SETTINGS) },
                        onOpenEqualizer = { navController.navigate(Routes.EQUALIZER) },
                        onOpenSubtitleSettings = { navController.navigate(Routes.SUBTITLE_SETTINGS) },
                        onOpenNetworkStreaming = { navController.navigate(Routes.NETWORK_STREAMING) },
                        onOpenAbout = { navController.navigate(Routes.ABOUT) }
                    )
                }

                composable(Routes.ENGINE_SETTINGS) {
                    PlaybackEngineSettingsScreen(
                        settings = libraryState.settings,
                        settingsRepository = settingsRepository,
                        capabilityManager = capabilityManager,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.GESTURE_SETTINGS) {
                    GestureSettingsScreen(
                        settings = libraryState.settings,
                        settingsRepository = settingsRepository,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.CINEMA_SETTINGS) {
                    CinemaSettingsScreen(
                        settings = libraryState.settings,
                        settingsRepository = settingsRepository,
                        onBack = { navController.popBackStack() },
                        onResumeLastCinema = { vid, pos ->
                            navController.navigate(Routes.player(videoId = vid, startMs = pos))
                        }
                    )
                }

                composable(Routes.EQUALIZER) {
                    val eqVm: EqualizerViewModel = hiltViewModel()
                    EqualizerScreen(viewModel = eqVm, onBack = { navController.popBackStack() })
                }

                composable(Routes.SUBTITLE_SETTINGS) {
                    val subVm: SubtitlesViewModel = hiltViewModel()
                    SubtitleSettingsScreen(viewModel = subVm, onBack = { navController.popBackStack() })
                }

                composable(
                    route = Routes.ONLINE_SUBTITLES,
                    arguments = listOf(
                        navArgument("videoId") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("title") { type = NavType.StringType; defaultValue = "" },
                        navArgument("uri") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { entry ->
                    val subVm: SubtitlesViewModel = hiltViewModel()
                    OnlineSubtitlesScreen(
                        viewModel = subVm,
                        videoId = entry.arguments?.getLong("videoId") ?: -1L,
                        initialTitle = Uri.decode(entry.arguments?.getString("title").orEmpty()),
                        videoUri = Uri.decode(entry.arguments?.getString("uri").orEmpty()),
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { navController.navigate(Routes.SUBTITLE_SETTINGS) }
                    )
                }

                composable(Routes.NETWORK_STREAMING) {
                    val netVm: NetworkStreamingViewModel = hiltViewModel()
                    NetworkStreamingScreen(
                        viewModel = netVm,
                        onBack = { navController.popBackStack() },
                        onPlayStream = { url, title, engine, streamId ->
                            navController.navigate(
                                Routes.player(uri = url, title = title, engine = engine.name, streamId = streamId)
                            )
                        }
                    )
                }

                composable(
                    route = Routes.VIDEO_INFO,
                    arguments = listOf(navArgument("videoId") { type = NavType.LongType })
                ) { entry ->
                    val vid = entry.arguments?.getLong("videoId") ?: -1L
                    val video = libraryState.allVideos.firstOrNull { it.id == vid }
                        ?: libraryState.history.firstOrNull { it.id == vid }
                    VideoInfoScreen(
                        video = video,
                        onBack = { navController.popBackStack() },
                        onPlayWithEngine = { item, eng ->
                            navController.navigate(
                                Routes.player(videoId = item.id, uri = item.uri, title = item.title, engine = eng.name)
                            )
                        },
                        onSearchSubtitles = { item ->
                            navController.navigate(Routes.onlineSubtitles(item.id, item.title, item.uri))
                        }
                    )
                }

                composable(Routes.ABOUT) {
                    AboutScreen(
                        libraryRepository = libraryRepository,
                        engineManager = engineManager,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = Routes.PLAYER,
                    arguments = listOf(
                        navArgument("videoId") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("uri") { type = NavType.StringType; defaultValue = "" },
                        navArgument("title") { type = NavType.StringType; defaultValue = "" },
                        navArgument("startMs") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("engine") { type = NavType.StringType; defaultValue = "AUTO" },
                        navArgument("streamId") { type = NavType.LongType; defaultValue = -1L }
                    )
                ) { entry ->
                    val playerVm: PlayerViewModel = hiltViewModel()
                    PlayerScreen(
                        viewModel = playerVm,
                        videoId = entry.arguments?.getLong("videoId") ?: -1L,
                        uri = Uri.decode(entry.arguments?.getString("uri").orEmpty()),
                        title = Uri.decode(entry.arguments?.getString("title").orEmpty()),
                        startMs = entry.arguments?.getLong("startMs") ?: -1L,
                        engine = entry.arguments?.getString("engine") ?: "AUTO",
                        streamId = entry.arguments?.getLong("streamId") ?: -1L,
                        isInPipMode = isInPipMode,
                        onBack = { navController.popBackStack() },
                        onOpenEqualizer = { navController.navigate(Routes.EQUALIZER) },
                        onOpenOnlineSubtitles = { vid, title, uri ->
                            navController.navigate(Routes.onlineSubtitles(vid, title, uri))
                        },
                        onOpenVideoInfo = { vid -> navController.navigate(Routes.videoInfo(vid)) },
                        onRequestPip = onRequestPip
                    )
                }
            }
        }
    }
}
