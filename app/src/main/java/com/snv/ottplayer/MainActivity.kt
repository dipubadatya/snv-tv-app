
package com.snv.ottplayer

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.content.Intent
import com.snv.ottplayer.data.remote.DashboardCoverUrls
import com.snv.ottplayer.data.remote.RemotePlaylistConfigLoader
import com.snv.ottplayer.ott.ui.MovieHomeActivity
import com.snv.ottplayer.ott.ui.OttHomeTab
import com.snv.ottplayer.ott.ui.OttCoilImageLoader
import com.snv.ottplayer.ott.ui.applySmoothOpenTransition
import com.snv.ottplayer.presentation.components.OtaUpdateDialog
import com.snv.ottplayer.presentation.components.SnvIntroOverlay
import com.snv.ottplayer.presentation.components.SnvIntroSession
import com.snv.ottplayer.presentation.components.SnvSettingsModal
import com.snv.ottplayer.presentation.components.SnvSettingsSection
import com.snv.ottplayer.presentation.dashboard.MainTvDashboardScreen
import com.snv.ottplayer.presentation.home.HomeScreen
import com.snv.ottplayer.presentation.player.AppScreen
import com.snv.ottplayer.presentation.player.NavTab
import com.snv.ottplayer.presentation.player.OttPlayerViewModel
import com.snv.ottplayer.presentation.player.PlayerScreen
import com.snv.ottplayer.presentation.player.buildSnvQuickCategories
import com.snv.ottplayer.presentation.theme.ScreenOrientationHelper
import com.snv.ottplayer.presentation.theme.SnvOttTheme
import com.snv.ottplayer.presentation.theme.TvRemoteFeedback
import androidx.compose.runtime.DisposableEffect

class MainActivity : ComponentActivity() {
    private val viewModel: OttPlayerViewModel by viewModels {
        val app = application as OttApplication
        OttPlayerViewModel.Factory(app, app.container)
    }

    private var isInPipMode by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        ScreenOrientationHelper.applyBrowseOrientation(this, viewModel.deviceProfile.isTv)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        hideSystemNavigationBar()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        setContent {
            SnvOttTheme {
                val homeState by viewModel.homeState.collectAsState()
                val currentScreen by viewModel.currentScreen.collectAsState()
                val activeChannel by viewModel.activeChannel.collectAsState()
                val config by viewModel.playerConfig.collectAsState()
                val telemetry by viewModel.telemetry.collectAsState()
                val nowNext by viewModel.activeNowNextEpg.collectAsState()
                val availableAppUpdate by viewModel.availableAppUpdate.collectAsState()
                val otaDownloadState by viewModel.otaDownloadState.collectAsState()
                var showIntro by remember { mutableStateOf(!SnvIntroSession.hasCompletedThisSession) }
                var dashboardSettingsOpen by remember { mutableStateOf(false) }
                var dashboardSettingsSection by remember { mutableStateOf(SnvSettingsSection.DISPLAY) }
                var homeSearchTrigger by remember { mutableIntStateOf(0) }

                val quickCategories = remember(homeState.availableLanguages, homeState.availableGenres) {
                    buildSnvQuickCategories(homeState.availableLanguages, homeState.availableGenres)
                }
                val isTv = viewModel.deviceProfile.isTv
                val keepScreenAwake = !showIntro && activeChannel != null && (telemetry.isPlaying || telemetry.isBuffering || telemetry.isRetrying)
                val orientationConfig = LocalConfiguration.current.orientation
                var suppressAutoLandscapeUntilPortrait by remember { mutableStateOf(false) }

                // Prevent TV/phone screen sleep & screensaver during active Live TV playback; release cleanly when stopped/idle
                DisposableEffect(keepScreenAwake) {
                    if (keepScreenAwake) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                    onDispose { }
                }

                // TV stays permanently landscape; Mobile auto-rotates/enters fullscreen seamlessly
                LaunchedEffect(isTv, homeState.isFullscreenPlayer, isInPipMode) {
                    if (isTv) {
                        ScreenOrientationHelper.applyBrowseOrientation(this@MainActivity, isTv = true)
                    } else if (homeState.isFullscreenPlayer && !isInPipMode) {
                        suppressAutoLandscapeUntilPortrait = false
                        ScreenOrientationHelper.applyPlayerOrientation(this@MainActivity, isTv = false, fullscreenLandscape = true)
                    } else if (!homeState.isFullscreenPlayer) {
                        if (orientationConfig == Configuration.ORIENTATION_LANDSCAPE) {
                            suppressAutoLandscapeUntilPortrait = true
                            ScreenOrientationHelper.lockPortraitForMobileExit(this@MainActivity)
                        } else {
                            ScreenOrientationHelper.applyBrowseOrientation(this@MainActivity, isTv = false)
                        }
                    }
                }

                LaunchedEffect(orientationConfig, activeChannel?.id, currentScreen, isTv, isInPipMode, showIntro) {
                    if (isTv || isInPipMode || showIntro) return@LaunchedEffect
                    if (orientationConfig == Configuration.ORIENTATION_PORTRAIT) {
                        suppressAutoLandscapeUntilPortrait = false
                        ScreenOrientationHelper.applyBrowseOrientation(this@MainActivity, isTv = false)
                    } else if (
                        orientationConfig == Configuration.ORIENTATION_LANDSCAPE &&
                        !homeState.isFullscreenPlayer &&
                        activeChannel != null &&
                        currentScreen == AppScreen.HOME_SHELL &&
                        !suppressAutoLandscapeUntilPortrait
                    ) {
                        viewModel.setFullscreenPlayer(true)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                ) {
                    if (!showIntro) {
                        val ch = activeChannel
                        if (ch != null && (homeState.isFullscreenPlayer || isInPipMode)) {
                            PlayerScreen(
                                channel = ch,
                                allChannels = homeState.allChannels,
                                favoriteIds = homeState.favoriteIds,
                                epgByChannelId = homeState.epgByChannelId,
                                activeCategory = homeState.activeCategory,
                                quickCategories = quickCategories,
                                providers = homeState.providers,
                                selectedProviderId = homeState.selectedProviderId,
                                isInPipMode = isInPipMode,
                                config = config,
                                telemetry = telemetry,
                                nowNextEpg = nowNext,
                                soundBoostPercent = homeState.soundBoostPercent,
                                isMuted = homeState.isMuted,
                                onBindSurface = viewModel::bindSurfaceForChannel,
                                onSurfaceLayoutChanged = viewModel::updateSurfaceLayout,
                                onToggleFavorite = viewModel::toggleChannelFavorite,
                                onTogglePause = { viewModel.togglePause() },
                                onSeekBy = viewModel::seekBy,
                                onSeekFraction = viewModel::seekToFraction,
                                onToggleMute = viewModel::toggleMute,
                                onCycleSoundBoost = viewModel::cycleSoundBoost,
                                onSetSoundBoost = viewModel::setSoundBoost,
                                onSelectCategory = viewModel::selectCategorySelection,
                                onZapChannel = viewModel::zapChannel,
                                onSelectChannel = viewModel::playChannel,
                                onCycleResizeMode = viewModel::cycleResizeMode,
                                onSetResizeMode = viewModel::setResizeMode,
                                onSetEngine = viewModel::setEngineKind,
                                onToggleTunneling = viewModel::toggleTunneling,
                                onToggleSoftAudio = viewModel::toggleSoftAudio,
                                onToggleInsecureSsl = viewModel::toggleAllowInsecureSsl,
                                onDohSelect = viewModel::setDohProvider,
                                onAudioDelayDelta = viewModel::updateAudioDelay,
                                onTrackSelect = viewModel::selectTrack,
                                onResetAutoQuality = viewModel::resetVideoQualityToAuto,
                                onRetryPlayback = viewModel::retryPlayback,
                                onSelectProvider = viewModel::selectProvider,
                                onExitFullscreen = { viewModel.setFullscreenPlayer(false) },
                            )
                        } else if (currentScreen == AppScreen.DASHBOARD) {
                            val appContainer = (application as OttApplication).container
                            val remoteCoverUrls = remember(homeState.providers.size) {
                                RemotePlaylistConfigLoader(
                                    context = this@MainActivity,
                                    httpClient = appContainer.baseHttpClient,
                                ).readCachedConfig()?.dashboardCovers ?: DashboardCoverUrls()
                            }
                            MainTvDashboardScreen(
                                overlayModalOpen = dashboardSettingsOpen || availableAppUpdate != null,
                                coverOverrides = remoteCoverUrls,
                                loadTrendingHero = {
                                    val live = appContainer.ottCatalogRepository.tmdbClient.fetchTrendingCatalog(limit = 8)
                                    live.ifEmpty {
                                        appContainer.ottCatalogRepository.getCachedCatalog()
                                            .filter { it.backdrop.isNotBlank() && !it.isAdult }
                                            .take(8)
                                    }
                                },
                                onNavigateToLiveTv = { viewModel.openLiveTv() },
                                onNavigateToMovies = {
                                    // Free Live TV ExoPlayer & MediaCodec hardware decoders cleanly before entering OTT
                                    viewModel.releaseLivePlayerForNavigationOrBackground()
                                    OttCoilImageLoader.trimMemory(aggressive = false)
                                    startActivity(Intent(this@MainActivity, MovieHomeActivity::class.java))
                                    applySmoothOpenTransition()
                                },
                                onNavigateToAnime = {
                                    viewModel.releaseLivePlayerForNavigationOrBackground()
                                    OttCoilImageLoader.trimMemory(aggressive = false)
                                    startActivity(
                                        Intent(this@MainActivity, MovieHomeActivity::class.java)
                                            .putExtra(MovieHomeActivity.EXTRA_INITIAL_TAB, OttHomeTab.ANIME.name),
                                    )
                                    applySmoothOpenTransition()
                                },
                                onNavigateToKids = {
                                    viewModel.releaseLivePlayerForNavigationOrBackground()
                                    OttCoilImageLoader.trimMemory(aggressive = false)
                                    startActivity(
                                        Intent(this@MainActivity, MovieHomeActivity::class.java)
                                            .putExtra(MovieHomeActivity.EXTRA_INITIAL_TAB, OttHomeTab.KIDS.name),
                                    )
                                    applySmoothOpenTransition()
                                },
                                onNavigateToShows = { viewModel.openTvShows() },
                                onNavigateToGuide = { viewModel.openTvGuide() },
                                onNavigateToSettings = {
                                    dashboardSettingsSection = SnvSettingsSection.DISPLAY
                                    dashboardSettingsOpen = true
                                },
                                onExitApp = { finish() },
                            )

                            if (dashboardSettingsOpen) {
                                val cfg = LocalConfiguration.current
                                val isWide = viewModel.deviceProfile.isTv ||
                                    cfg.screenWidthDp > cfg.screenHeightDp ||
                                    cfg.screenWidthDp >= 680
                                SnvSettingsModal(
                                    state = homeState,
                                    config = config,
                                    isWideScreen = isWide,
                                    initialSection = dashboardSettingsSection,
                                    accessUnlocked = homeState.isPremiumUnlocked,
                                    onSubmitPremiumCode = viewModel::submitPremiumCode,
                                    onLockAccess = viewModel::lockPremiumAccess,
                                    onSelectProvider = viewModel::selectProvider,
                                    onUpdateProvider = viewModel::updateCustomProvider,
                                    onDeleteProvider = viewModel::deleteCustomProvider,
                                    onRefreshChannelsAndGuide = viewModel::refreshChannelsAndGuide,
                                    onRefreshEpgGuide = { viewModel.refreshEpgGuide() },
                                    onAddM3u = viewModel::addM3uUrl,
                                    onAddXtream = viewModel::addXtream,
                                    onAddStalker = viewModel::addStalker,
                                    onSetResizeMode = viewModel::setResizeMode,
                                    onSetEngine = { engine -> viewModel.setEngineKind(engine, null) },
                                    onToggleTheater = viewModel::toggleTheaterMode,
                                    onToggleMute = viewModel::toggleMute,
                                    onWatchReminder = { reminderChannel ->
                                        dashboardSettingsOpen = false
                                        viewModel.openLiveTv()
                                        viewModel.playChannel(reminderChannel, null)
                                    },
                                    onRemoveReminder = viewModel::removeReminder,
                                    onDismiss = { dashboardSettingsOpen = false },
                                )
                            }
                        } else {
                            HomeScreen(
                                state = homeState,
                                isTvDevice = viewModel.deviceProfile.isTv,
                                activeChannel = ch,
                                config = config,
                                telemetry = telemetry,
                                nowNextEpg = nowNext,
                                onSelectTab = viewModel::selectTab,
                                onSelectCategorySelection = viewModel::selectCategorySelection,
                                onSetSubFilter = viewModel::setSubFilter,
                                onSetMobilePanel = viewModel::setMobilePanel,
                                onToggleTheater = viewModel::toggleTheaterMode,
                                onToggleFullscreen = { viewModel.setFullscreenPlayer(true) },
                                onSelectProvider = viewModel::selectProvider,
                                onSearchChange = viewModel::setSearchQuery,
                                onToggleFavoriteChannel = viewModel::toggleChannelFavorite,
                                onSelectChannel = viewModel::playChannel,
                                onBindSurface = viewModel::bindSurfaceForChannel,
                                onSurfaceLayoutChanged = viewModel::updateSurfaceLayout,
                                onZapChannel = viewModel::zapChannel,
                                onTogglePause = { viewModel.togglePause() },
                                onSeekBy = viewModel::seekBy,
                                onSeekFraction = viewModel::seekToFraction,
                                onToggleMute = viewModel::toggleMute,
                                onCycleSoundBoost = viewModel::cycleSoundBoost,
                                onSetSoundBoost = viewModel::setSoundBoost,
                                onSetResizeMode = viewModel::setResizeMode,
                                onCycleResizeMode = viewModel::cycleResizeMode,
                                onTrackSelect = viewModel::selectTrack,
                                onResetAutoQuality = viewModel::resetVideoQualityToAuto,
                                onSetEngine = viewModel::setEngineKind,
                                onToggleTunneling = viewModel::toggleTunneling,
                                onToggleSoftAudio = viewModel::toggleSoftAudio,
                                onToggleInsecureSsl = viewModel::toggleAllowInsecureSsl,
                                onDohSelect = viewModel::setDohProvider,
                                onAudioDelayDelta = viewModel::updateAudioDelay,
                                onRetryPlayback = viewModel::retryPlayback,
                                onRefreshChannelsAndGuide = viewModel::refreshChannelsAndGuide,
                                onRefreshEpgGuide = { viewModel.refreshEpgGuide() },
                                onAddM3u = viewModel::addM3uUrl,
                                onAddXtream = viewModel::addXtream,
                                onAddStalker = viewModel::addStalker,
                                onUpdateProvider = viewModel::updateCustomProvider,
                                onDeleteProvider = viewModel::deleteCustomProvider,
                                onSubmitPremiumCode = viewModel::submitPremiumCode,
                                onLockAccess = viewModel::lockPremiumAccess,
                                onToggleReminder = { channel, program ->
                                    viewModel.toggleReminder(channel, program)
                                },
                                onRemoveReminder = viewModel::removeReminder,
                                onMiniPlayerExpand = viewModel::expandFromMiniPlayer,
                                onMiniPlayerClose = viewModel::stopPlayback,
                                externalSearchTrigger = homeSearchTrigger,
                                onConsumeExternalSearch = { homeSearchTrigger = 0 },
                                onBackToDashboard = viewModel::returnToDashboard,
                            )
                        }
                    }

                    if (showIntro && !isInPipMode) {
                        SnvIntroOverlay(
                            liveChannels = homeState.allChannels,
                            onFinished = { showIntro = false },
                        )
                    } else if (availableAppUpdate != null && !isInPipMode) {
                        val updateInfo = availableAppUpdate!!
                        val hostView = LocalView.current
                        val priorFocusedView = remember(updateInfo.latestVersionCode) {
                            hostView.rootView.findFocus()
                        }
                        OtaUpdateDialog(
                            updateInfo = updateInfo,
                            downloadState = otaDownloadState,
                            isTv = viewModel.deviceProfile.isTv,
                            onUpdateNow = viewModel::startAppUpdateDownload,
                            onRetry = viewModel::retryAppUpdateDownload,
                            onOpenSettings = viewModel::openUnknownSourcesSettings,
                            onResumePermissionCheck = viewModel::resumePendingApkInstall,
                            onDismissForSession = {
                                viewModel.dismissAppUpdateForSession()
                                priorFocusedView?.post { priorFocusedView.requestFocus() }
                            },
                        )
                    }
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        TvRemoteFeedback.onActivityDispatchKeyEvent(
            decorView = window?.decorView,
            event = event,
            isTextInputActive = TvRemoteFeedback.isSoftKeyboardLikelyOpen(this),
        )
        return super.dispatchKeyEvent(event)
    }

    override fun onStop() {
        super.onStop()
        if (!isInPipMode && !isChangingConfigurations) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            viewModel.releaseLivePlayerForNavigationOrBackground()
        }
    }

    override fun onDestroy() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemNavigationBar()
        }
    }

    private fun hideSystemNavigationBar() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.navigationBars())
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val ch = viewModel.activeChannel.value
        val isMini = viewModel.homeState.value.isMiniPlayer
        val isPlayingScreen = viewModel.currentScreen.value == AppScreen.HOME_SHELL &&
            viewModel.playerController.hasActivePlayer()
        if (isPlayingScreen && ch != null && !isMini && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val snap = viewModel.telemetry.value
            val ratio = if (snap.videoWidth > 0 && snap.videoHeight > 0) {
                Rational(snap.videoWidth, snap.videoHeight)
            } else {
                Rational(16, 9)
            }
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(ratio)
                .build()
            runCatching { enterPictureInPictureMode(params) }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
        if (!isInPictureInPictureMode) {
            hideSystemNavigationBar()
        }
    }
}