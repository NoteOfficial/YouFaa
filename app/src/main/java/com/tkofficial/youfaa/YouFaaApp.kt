package com.tkofficial.youfaa

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaMotion
import com.tkofficial.youfaa.core.designsystem.YouFaaTheme
import com.tkofficial.youfaa.core.model.AppLanguage
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.ui.components.SoftSnackbarHost
import com.tkofficial.youfaa.feature.channel.ChannelScreen
import com.tkofficial.youfaa.feature.channel.ChannelViewModel
import com.tkofficial.youfaa.feature.explore.ExploreScreen
import com.tkofficial.youfaa.feature.explore.ExploreViewModel
import com.tkofficial.youfaa.feature.home.HomeScreen
import com.tkofficial.youfaa.feature.home.HomeViewModel
import com.tkofficial.youfaa.feature.library.LibraryScreen
import com.tkofficial.youfaa.feature.main.MainViewModel
import com.tkofficial.youfaa.feature.player.CommentsSheet
import com.tkofficial.youfaa.feature.player.CommentsViewModel
import com.tkofficial.youfaa.feature.player.MiniPlayerBar
import com.tkofficial.youfaa.feature.player.VideoPlayerOverlay
import com.tkofficial.youfaa.feature.playlist.LocalPlaylistDetailScreen
import com.tkofficial.youfaa.feature.playlist.PublicPlaylistScreen
import com.tkofficial.youfaa.feature.playlist.PublicPlaylistViewModel
import com.tkofficial.youfaa.feature.search.SearchScreen
import com.tkofficial.youfaa.feature.search.SearchViewModel
import com.tkofficial.youfaa.feature.settings.ApiSettingsScreen
import com.tkofficial.youfaa.feature.settings.SettingsScreen
import com.tkofficial.youfaa.feature.shorts.ShortsScreen
import com.tkofficial.youfaa.feature.shorts.ShortsViewModel
import com.tkofficial.youfaa.feature.you.YouScreen
import com.tkofficial.youfaa.navigation.TopLevelDestination
import com.tkofficial.youfaa.navigation.YouFaaNavigationBar
import com.tkofficial.youfaa.navigation.YouFaaNavigationRail
import com.tkofficial.youfaa.navigation.YouFaaRoute
import com.tkofficial.youfaa.player.YouFaaPlayerController
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun YouFaaApp(
    isInPipMode: Boolean = false,
    onPipEligibleChanged: (Boolean) -> Unit = {},
    onEnterPip: () -> Unit = {},
) {
    val baseContext = LocalContext.current.applicationContext
    val container = remember(baseContext) {
        (baseContext as? YouFaaApplication)?.container ?: AppContainer(baseContext as Application)
    }

    val mainViewModel: MainViewModel = viewModel(
        factory = MainViewModel.Factory(
            preferencesRepository = container.preferencesRepository,
            instanceRepository = container.instanceRepository,
            videoRepository = container.videoRepository,
        ),
    )
    val preferences by mainViewModel.preferences.collectAsStateWithLifecycle()
    val toastMessage by mainViewModel.toastMessage.collectAsStateWithLifecycle()
    val instances by mainViewModel.instances.collectAsStateWithLifecycle()
    val activeInstance by mainViewModel.activeInstance.collectAsStateWithLifecycle()
    val lastHealthCheckEpochMs by mainViewModel.lastHealthCheckEpochMs.collectAsStateWithLifecycle()
    val lastDiscoveryError by mainViewModel.lastDiscoveryError.collectAsStateWithLifecycle()
    val isProbingInstances by mainViewModel.isProbingInstances.collectAsStateWithLifecycle()
    val cacheEntryCount by mainViewModel.cacheEntryCount.collectAsStateWithLifecycle()

    val playerController = remember(baseContext, container) {
        YouFaaPlayerController(
            context = baseContext,
            videoRepository = container.videoRepository,
            localLibraryRepository = container.localLibraryRepository,
            preferencesProvider = { mainViewModel.preferences.value },
        )
    }
    DisposableEffect(playerController) {
        onDispose { playerController.release() }
    }

    val playerState by playerController.state.collectAsStateWithLifecycle()
    val canEnterPip = remember(baseContext) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            baseContext.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }
    LaunchedEffect(
        playerState.isPlaying,
        playerState.isExpanded,
        playerState.activeVideo != null,
        playerState.isAudioOnly,
        playerState.isWebEmbedFallback,
    ) {
        onPipEligibleChanged(
            playerState.activeVideo != null &&
                playerState.isExpanded &&
                playerState.isPlaying &&
                !playerState.isAudioOnly &&
                !playerState.isWebEmbedFallback,
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, preferences.backgroundAudioEnabled, isInPipMode) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                playerController.pauseForBackgroundIfDisabled(
                    backgroundAudioEnabled = preferences.backgroundAudioEnabled,
                    isInPipMode = isInPipMode,
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationDeniedMsg = stringResource(R.string.notification_permission_denied_note)
    var askedNotificationThisSession by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            mainViewModel.showToast(notificationDeniedMsg)
        }
    }
    LaunchedEffect(preferences.backgroundAudioEnabled, playerState.isPlaying) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            preferences.backgroundAudioEnabled &&
            playerState.isPlaying &&
            !askedNotificationThisSession
        ) {
            val granted = ContextCompat.checkSelfPermission(
                baseContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                askedNotificationThisSession = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val activityContext = LocalContext.current
    val localizedContext = remember(activityContext, preferences.language) {
        applyAppLanguage(activityContext, preferences.language)
    }

    val commentsViewModel: CommentsViewModel = viewModel(
        factory = CommentsViewModel.Factory(
            videoRepository = container.videoRepository,
            preferencesProvider = { mainViewModel.preferences.value },
        ),
    )
    var activeCommentsVideoId by remember { mutableStateOf<String?>(null) }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedContext.resources.configuration,
    ) {
        YouFaaTheme(preferences = preferences) {
            val colors = LocalYouFaaColors.current
            val dimens = LocalYouFaaDimens.current
            val motion = LocalYouFaaMotion.current
            val scope = rememberCoroutineScope()

            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentDestination = backStackEntry?.destination

            val selectedTopLevel = TopLevelDestination.entries.firstOrNull { dest ->
                when (dest) {
                    TopLevelDestination.HOME -> currentDestination?.hasRoute<YouFaaRoute.Home>() == true
                    TopLevelDestination.SHORTS -> currentDestination?.hasRoute<YouFaaRoute.Shorts>() == true
                    TopLevelDestination.EXPLORE -> currentDestination?.hasRoute<YouFaaRoute.Explore>() == true
                    TopLevelDestination.LIBRARY -> currentDestination?.hasRoute<YouFaaRoute.Library>() == true
                    TopLevelDestination.YOU -> currentDestination?.hasRoute<YouFaaRoute.You>() == true
                }
            }
            val showTopLevelChrome = selectedTopLevel != null && !isInPipMode

            fun navigateToTab(destination: TopLevelDestination) {
                navController.navigate(destination.route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }

            fun openChannel(channelId: String) {
                if (channelId.isNotBlank()) {
                    playerController.collapseToMiniPlayer()
                    navController.navigate(YouFaaRoute.Channel(channelId))
                }
            }

            fun openPlaylist(playlistId: String) {
                if (playlistId.isNotBlank()) {
                    playerController.collapseToMiniPlayer()
                    navController.navigate(YouFaaRoute.PublicPlaylist(playlistId))
                }
            }

            fun openVideo(video: Video, queue: List<Video> = emptyList()) {
                playerController.openVideo(video = video, queue = queue, expandPlayer = true)
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background),
            ) {
                val useNavigationRail = maxWidth >= 600.dp

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = colors.background,
                    contentWindowInsets = WindowInsets.statusBars,
                    bottomBar = {
                        if (showTopLevelChrome && !useNavigationRail) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                if (playerState.activeVideo != null && !playerState.isExpanded) {
                                    MiniPlayerBar(
                                        state = playerState,
                                        onExpand = playerController::expandPlayer,
                                        onTogglePlay = playerController::togglePlayPause,
                                        onNext = playerController::playNextInQueue,
                                        onClose = playerController::dismissPlayer,
                                        modifier = Modifier.padding(horizontal = dimens.sm, vertical = dimens.xxs),
                                    )
                                }
                                YouFaaNavigationBar(
                                    selectedDestination = selectedTopLevel,
                                    onSelectDestination = ::navigateToTab,
                                )
                            }
                        } else if (!isInPipMode && playerState.activeVideo != null && !playerState.isExpanded) {
                            MiniPlayerBar(
                                state = playerState,
                                onExpand = playerController::expandPlayer,
                                onTogglePlay = playerController::togglePlayPause,
                                onNext = playerController::playNextInQueue,
                                onClose = playerController::dismissPlayer,
                                modifier = Modifier
                                    .windowInsetsPadding(WindowInsets.navigationBars)
                                    .padding(horizontal = dimens.md, vertical = dimens.xs),
                            )
                        }
                    },
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            if (showTopLevelChrome && useNavigationRail) {
                                YouFaaNavigationRail(
                                    selectedDestination = selectedTopLevel,
                                    onSelectDestination = ::navigateToTab,
                                )
                            }

                            NavHost(
                                navController = navController,
                                startDestination = YouFaaRoute.Home,
                                enterTransition = { motion.screenEnter() },
                                exitTransition = { motion.screenExit() },
                                popEnterTransition = { motion.screenEnter() },
                                popExitTransition = { motion.screenExit() },
                                modifier = Modifier.weight(1f),
                            ) {
                                composable<YouFaaRoute.Home> {
                                    val homeViewModel: HomeViewModel = viewModel(
                                        factory = HomeViewModel.Factory(
                                            videoRepository = container.videoRepository,
                                            localLibraryRepository = container.localLibraryRepository,
                                            preferencesProvider = { mainViewModel.preferences.value },
                                        ),
                                    )
                                    HomeScreen(
                                        viewModel = homeViewModel,
                                        onOpenSearch = { navController.navigate(YouFaaRoute.Search) },
                                        onOpenSettings = { navController.navigate(YouFaaRoute.Settings) },
                                        onOpenApiSettings = { navController.navigate(YouFaaRoute.ApiSettings) },
                                        onOpenVideo = ::openVideo,
                                        onOpenChannel = ::openChannel,
                                        onSaveWatchLater = { vid ->
                                            scope.launch {
                                                container.localLibraryRepository.toggleWatchLater(vid, currentlySaved = false)
                                                mainViewModel.showToast(vid.title)
                                            }
                                        },
                                        onEnqueueVideo = { vid ->
                                            playerController.enqueue(vid)
                                            mainViewModel.showToast(vid.title)
                                        },
                                        onOpenLibrary = { navigateToTab(TopLevelDestination.LIBRARY) },
                                    )
                                }

                                composable<YouFaaRoute.Shorts> {
                                    val shortsViewModel: ShortsViewModel = viewModel(
                                        factory = ShortsViewModel.Factory(
                                            videoRepository = container.videoRepository,
                                            localLibraryRepository = container.localLibraryRepository,
                                            preferencesProvider = { mainViewModel.preferences.value },
                                        ),
                                    )
                                    val isShortsActive =
                                        selectedTopLevel == TopLevelDestination.SHORTS && !playerState.isExpanded
                                    LaunchedEffect(isShortsActive) {
                                        if (isShortsActive && playerState.isPlaying) {
                                            playerController.pause()
                                        }
                                    }
                                    ShortsScreen(
                                        viewModel = shortsViewModel,
                                        videoRepository = container.videoRepository,
                                        isScreenActive = isShortsActive,
                                        onOpenChannel = ::openChannel,
                                        onOpenComments = { videoId -> activeCommentsVideoId = videoId },
                                    )
                                }

                                composable<YouFaaRoute.Explore> {
                                    val exploreViewModel: ExploreViewModel = viewModel(
                                        factory = ExploreViewModel.Factory(
                                            videoRepository = container.videoRepository,
                                            preferencesProvider = { mainViewModel.preferences.value },
                                        ),
                                    )
                                    ExploreScreen(
                                        viewModel = exploreViewModel,
                                        onOpenSearch = { navController.navigate(YouFaaRoute.Search) },
                                        onSelectRegion = mainViewModel::setRegionCode,
                                        onOpenVideo = ::openVideo,
                                        onOpenChannel = ::openChannel,
                                    )
                                }

                                composable<YouFaaRoute.Library> {
                                    LibraryScreen(
                                        localLibraryRepository = container.localLibraryRepository,
                                        downloadRepository = container.downloadRepository,
                                        onOpenVideo = ::openVideo,
                                        onPlayLocalDownload = { entity ->
                                            val savedUri = entity.savedUriString
                                            if (!savedUri.isNullOrBlank()) {
                                                playerController.openLocalMediaFile(
                                                    video = Video(
                                                        id = entity.videoId,
                                                        title = entity.title,
                                                        channelId = entity.channelId,
                                                        channelName = entity.channelName,
                                                        thumbnailUrl = entity.thumbnailUrl,
                                                        durationSeconds = entity.durationSeconds,
                                                    ),
                                                    localUriString = savedUri,
                                                    isAudioFile = entity.isAudioOnly,
                                                )
                                            }
                                        },
                                        onShowMessage = { msg -> mainViewModel.showToast(msg) },
                                        onOpenChannel = ::openChannel,
                                        onOpenLocalPlaylist = { plId ->
                                            navController.navigate(YouFaaRoute.LocalPlaylist(plId))
                                        },
                                    )
                                }

                                composable<YouFaaRoute.You> {
                                    YouScreen(
                                        onOpenSettings = { navController.navigate(YouFaaRoute.Settings) },
                                        onOpenApiSettings = { navController.navigate(YouFaaRoute.ApiSettings) },
                                        onToggleReduceMotion = mainViewModel::setReduceMotion,
                                        onSupportNotice = { target -> mainViewModel.showToast(target) },
                                        localLibraryRepository = container.localLibraryRepository,
                                        downloadRepository = container.downloadRepository,
                                        onOpenVideo = ::openVideo,
                                        onPlayLocalDownload = { entity ->
                                            val savedUri = entity.savedUriString
                                            if (!savedUri.isNullOrBlank()) {
                                                playerController.openLocalMediaFile(
                                                    video = Video(
                                                        id = entity.videoId,
                                                        title = entity.title,
                                                        channelId = entity.channelId,
                                                        channelName = entity.channelName,
                                                        thumbnailUrl = entity.thumbnailUrl,
                                                        durationSeconds = entity.durationSeconds,
                                                    ),
                                                    localUriString = savedUri,
                                                    isAudioFile = entity.isAudioOnly,
                                                )
                                            }
                                        },
                                        onOpenLibrary = { navigateToTab(TopLevelDestination.LIBRARY) },
                                    )
                                }

                                composable<YouFaaRoute.Search> {
                                    val searchViewModel: SearchViewModel = viewModel(
                                        factory = SearchViewModel.Factory(
                                            videoRepository = container.videoRepository,
                                            localLibraryRepository = container.localLibraryRepository,
                                            paginationCoordinator = container.paginationCoordinator,
                                            preferencesProvider = { mainViewModel.preferences.value },
                                        ),
                                    )
                                    SearchScreen(
                                        viewModel = searchViewModel,
                                        onBack = { navController.popBackStack() },
                                        onOpenVideo = ::openVideo,
                                        onOpenVideoId = { videoId ->
                                            openVideo(Video(id = videoId, title = videoId))
                                        },
                                        onOpenChannel = ::openChannel,
                                        onOpenPlaylist = ::openPlaylist,
                                    )
                                }

                                composable<YouFaaRoute.Channel> { entry ->
                                    val route = entry.toRoute<YouFaaRoute.Channel>()
                                    val channelViewModel: ChannelViewModel = viewModel(
                                        key = "ch_${route.channelId}",
                                        factory = ChannelViewModel.Factory(
                                            channelId = route.channelId,
                                            videoRepository = container.videoRepository,
                                            localLibraryRepository = container.localLibraryRepository,
                                            preferencesProvider = { mainViewModel.preferences.value },
                                        ),
                                    )
                                    ChannelScreen(
                                        viewModel = channelViewModel,
                                        onBack = { navController.popBackStack() },
                                        onOpenVideo = ::openVideo,
                                        onOpenPlaylist = ::openPlaylist,
                                    )
                                }

                                composable<YouFaaRoute.PublicPlaylist> { entry ->
                                    val route = entry.toRoute<YouFaaRoute.PublicPlaylist>()
                                    val playlistViewModel: PublicPlaylistViewModel = viewModel(
                                        key = "pl_${route.playlistId}",
                                        factory = PublicPlaylistViewModel.Factory(
                                            playlistId = route.playlistId,
                                            videoRepository = container.videoRepository,
                                            preferencesProvider = { mainViewModel.preferences.value },
                                        ),
                                    )
                                    PublicPlaylistScreen(
                                        viewModel = playlistViewModel,
                                        onBack = { navController.popBackStack() },
                                        onOpenVideo = ::openVideo,
                                        onOpenChannel = ::openChannel,
                                    )
                                }

                                composable<YouFaaRoute.LocalPlaylist> { entry ->
                                    val route = entry.toRoute<YouFaaRoute.LocalPlaylist>()
                                    LocalPlaylistDetailScreen(
                                        playlistId = route.playlistId,
                                        localLibraryRepository = container.localLibraryRepository,
                                        onBack = { navController.popBackStack() },
                                        onOpenVideo = ::openVideo,
                                    )
                                }

                                composable<YouFaaRoute.Settings> {
                                    SettingsScreen(
                                        onBack = { navController.popBackStack() },
                                        onOpenApiSettings = { navController.navigate(YouFaaRoute.ApiSettings) },
                                        onSelectTheme = mainViewModel::setThemeId,
                                        onSelectThemeMode = mainViewModel::setThemeMode,
                                        onSelectLanguage = mainViewModel::setLanguage,
                                        onSetReduceMotion = mainViewModel::setReduceMotion,
                                        onSetHapticsEnabled = mainViewModel::setHapticsEnabled,
                                        onSetBackgroundAudio = mainViewModel::setBackgroundAudioEnabled,
                                        onSetAudioOnlyMode = { enabled ->
                                            mainViewModel.setAudioOnlyMode(enabled)
                                            playerController.setAudioOnlyMode(enabled)
                                        },
                                        onShowToast = { msg -> mainViewModel.showToast(msg) },
                                    )
                                }

                                composable<YouFaaRoute.ApiSettings> {
                                    val cacheClearedLabel = stringResource(R.string.api_cache_cleared)
                                    ApiSettingsScreen(
                                        instances = instances,
                                        activeInstance = activeInstance,
                                        lastHealthCheckEpochMs = lastHealthCheckEpochMs,
                                        lastDiscoveryError = lastDiscoveryError,
                                        isProbing = isProbingInstances,
                                        cacheEntryCount = cacheEntryCount,
                                        onBack = { navController.popBackStack() },
                                        onSelectProvider = mainViewModel::setPreferredProvider,
                                        onSelectManualInstance = mainViewModel::setManualInstanceUrl,
                                        onSetAutoFailover = mainViewModel::setAutoFailover,
                                        onSetAutoplayNext = mainViewModel::setAutoplayNext,
                                        onSetDataSaver = mainViewModel::setDataSaver,
                                        onSelectPreferredQuality = mainViewModel::setPreferredQuality,
                                        onSetBackgroundAudio = mainViewModel::setBackgroundAudioEnabled,
                                        onSetAudioOnlyMode = { enabled ->
                                            mainViewModel.setAudioOnlyMode(enabled)
                                            playerController.setAudioOnlyMode(enabled)
                                        },
                                        onSelectRegion = mainViewModel::setRegionCode,
                                        onRefreshAndProbe = mainViewModel::refreshAndProbeInstances,
                                        onClearCache = { mainViewModel.clearApiCache(cacheClearedLabel) },
                                        onRefreshCacheCount = mainViewModel::refreshCacheCount,
                                        onShowMessage = { msg -> mainViewModel.showToast(msg) },
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = playerState.activeVideo != null && (playerState.isExpanded || isInPipMode),
                    enter = fadeIn(motion.fastTween()) + slideInVertically(initialOffsetY = { it / 4 }),
                    exit = fadeOut(motion.fastTween()) + slideOutVertically(targetOffsetY = { it / 4 }),
                ) {
                    VideoPlayerOverlay(
                        playerController = playerController,
                        localLibraryRepository = container.localLibraryRepository,
                        downloadRepository = container.downloadRepository,
                        videoRepository = container.videoRepository,
                        isInPipMode = isInPipMode,
                        canEnterPip = canEnterPip,
                        onEnterPip = onEnterPip,
                        onToggleAudioOnly = { enabled ->
                            mainViewModel.setAudioOnlyMode(enabled)
                            playerController.setAudioOnlyMode(enabled)
                        },
                        onOpenChannel = ::openChannel,
                        onOpenComments = { videoId -> activeCommentsVideoId = videoId },
                        onShowMessage = { msg -> mainViewModel.showToast(msg) },
                    )
                }

                SoftSnackbarHost(
                    message = toastMessage,
                    onDismiss = mainViewModel::dismissToast,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(
                            horizontal = dimens.md,
                            vertical = if (showTopLevelChrome && !useNavigationRail) {
                                dimens.navigationBarHeight + dimens.md
                            } else {
                                dimens.md
                            },
                        ),
                )
            }

            activeCommentsVideoId?.let { commentVideoId ->
                CommentsSheet(
                    videoId = commentVideoId,
                    viewModel = commentsViewModel,
                    onDismissRequest = { activeCommentsVideoId = null },
                    onOpenChannel = { cid ->
                        activeCommentsVideoId = null
                        openChannel(cid)
                    },
                )
            }
        }
    }
}

private fun applyAppLanguage(context: Context, language: AppLanguage): Context {
    if (language == AppLanguage.SYSTEM) return context
    val locale = Locale.forLanguageTag(language.languageTag)
    val config = Configuration(context.resources.configuration)
    config.setLocale(locale)
    return context.createConfigurationContext(config)
}
