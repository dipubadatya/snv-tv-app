
package com.snv.ottplayer.presentation.home

import android.view.KeyEvent
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snv.ottplayer.domain.model.Channel
import com.snv.ottplayer.domain.model.DohProvider
import com.snv.ottplayer.domain.model.EpgProgram
import com.snv.ottplayer.domain.model.PlaybackTelemetry
import com.snv.ottplayer.domain.model.PlaybackTrackInfo
import com.snv.ottplayer.domain.model.PlayerConfig
import com.snv.ottplayer.domain.model.PlayerEngineKind
import com.snv.ottplayer.domain.model.VideoResizeMode
import com.snv.ottplayer.presentation.components.ChannelLogoImage
import com.snv.ottplayer.presentation.components.SnvAddSourceModal
import com.snv.ottplayer.presentation.components.SnvCategorySidebarDialog
import com.snv.ottplayer.presentation.components.SnvMobileBottomNav
import com.snv.ottplayer.presentation.components.SnvSettingsModal
import com.snv.ottplayer.presentation.components.SnvTopNavbar
import com.snv.ottplayer.presentation.components.formatChannelNumberBadge
import com.snv.ottplayer.presentation.components.formatRemainingShort
import com.snv.ottplayer.presentation.components.formatTimeIST
import com.snv.ottplayer.presentation.components.getProgressFraction
import com.snv.ottplayer.presentation.components.tvFocusable
import com.snv.ottplayer.presentation.player.HomeUiState
import com.snv.ottplayer.presentation.player.MobilePanel
import com.snv.ottplayer.presentation.player.NavTab
import com.snv.ottplayer.presentation.player.SnvCategorySelection
import com.snv.ottplayer.presentation.player.SnvCategoryType
import com.snv.ottplayer.presentation.player.SnvVideoPlayerBox
import com.snv.ottplayer.presentation.player.buildSnvQuickCategories
import com.snv.ottplayer.presentation.theme.SnvColors
import kotlinx.coroutines.delay

/**
 * Clean Cinema-Grade Smart TV & Mobile HomeScreen:
 * - Warm Espresso-Bronze & Deep Slate cinema backdrop with seamless borderless glass panes
 * - 3-Column Master-Detail-Preview IPTV layout (Categories | Channels | Live Preview + EPG + Color Keys)
 * - Soft horizontal-sweep D-pad highlight bars, crisp white logo stages, and clean tabular typography
 */
private object CinemaPalette {
    val DeepSlate = Color(0xFF0E0D0C)
    val EspressoTop = Color(0xFF28211C)
    val EspressoMid = Color(0xFF191614)
    val CardSurface = Color(0xFF1A1816)
    val CardSurfaceElevated = Color(0xFF24211E)
    val TileBackdrop = Color(0xFFF8FAFC)
    val FocusRing = Color(0xFFFFFFFF)
    val LiveEmerald = Color(0xFF10B981)
    val WarmGold = Color(0xFFEAB308)
    val Hairline = Color(0x18FFFFFF)
    val HairlineStrong = Color(0x30FFFFFF)
    val TextPrimary = Color(0xFFFAF8F5)
    val TextSecondary = Color(0xFFD6D0C8)
    val TextMuted = Color(0xFF968E84)

    val AmbientTvBrush = Brush.verticalGradient(
        colors = listOf(
            EspressoTop,
            EspressoMid,
            DeepSlate,
        ),
    )

    val CardGradientBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF211E1B),
            Color(0xFF151311),
        ),
    )

    val ActiveCardBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF332A23),
            Color(0xFF1D1916),
        ),
    )
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    isTvDevice: Boolean,
    activeChannel: Channel?,
    config: PlayerConfig,
    telemetry: PlaybackTelemetry,
    nowNextEpg: List<EpgProgram>,
    onSelectTab: (NavTab) -> Unit,
    onSelectCategorySelection: (SnvCategorySelection) -> Unit,
    onSetSubFilter: (String) -> Unit,
    onSetMobilePanel: (MobilePanel) -> Unit,
    onToggleTheater: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onSelectProvider: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleFavoriteChannel: (Channel) -> Unit,
    onSelectChannel: (Channel, SurfaceView?) -> Unit,
    onBindSurface: (Channel, SurfaceView) -> Unit,
    onSurfaceLayoutChanged: (Int, Int, VideoResizeMode) -> Unit,
    onZapChannel: (Int, SurfaceView?) -> Unit,
    onTogglePause: () -> Unit,
    onSeekBy: (Long) -> Boolean = { false },
    onSeekFraction: (Float) -> Boolean = { false },
    onToggleMute: () -> Unit,
    onCycleSoundBoost: () -> Unit,
    onSetSoundBoost: (Int) -> Unit,
    onSetResizeMode: (VideoResizeMode) -> Unit,
    onCycleResizeMode: () -> Unit,
    onTrackSelect: (PlaybackTrackInfo) -> Unit,
    onResetAutoQuality: () -> Unit = {},
    onSetEngine: (PlayerEngineKind, SurfaceView?) -> Unit,
    onToggleTunneling: (SurfaceView?) -> Unit,
    onToggleSoftAudio: (SurfaceView?) -> Unit,
    onToggleInsecureSsl: (SurfaceView?) -> Unit,
    onDohSelect: (DohProvider, SurfaceView?) -> Unit,
    onAudioDelayDelta: (Long) -> Unit,
    onRetryPlayback: () -> Unit,
    onRefreshChannelsAndGuide: () -> Unit,
    onRefreshEpgGuide: () -> Unit,
    onAddM3u: (name: String, url: String, epgUrl: String?) -> Unit,
    onAddXtream: (name: String, serverUrl: String, user: String, pass: String) -> Unit,
    onAddStalker: (name: String, portalUrl: String, mac: String?) -> Unit,
    onUpdateProvider: (
        providerId: String,
        name: String,
        url: String?,
        epgUrl: String?,
        username: String?,
        password: String?,
        macAddress: String?,
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onDeleteProvider: (String) -> Unit = {},
    onSubmitPremiumCode: (code: String, onResult: (Boolean, String?) -> Unit) -> Unit = { _, cb -> cb(false, "Invalid Premium Code. Please try again.") },
    onLockAccess: (() -> Unit)? = null,
    onToggleReminder: (Channel, EpgProgram) -> Unit,
    onRemoveReminder: (String) -> Unit,
    onMiniPlayerExpand: () -> Unit,
    onMiniPlayerClose: () -> Unit,
    externalSearchTrigger: Int = 0,
    onConsumeExternalSearch: () -> Unit = {},
    onBackToDashboard: (() -> Unit)? = null,
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    var categoriesDrawerOpen by remember { mutableStateOf(false) }
    var settingsModalOpen by remember { mutableStateOf(false) }
    var addSourceModalOpen by remember { mutableStateOf(false) }
    var searchTriggerCount by remember { mutableIntStateOf(0) }
    var searchInputActive by remember { mutableStateOf(false) }
    var digitTunerBuffer by remember { mutableStateOf("") }

    LaunchedEffect(externalSearchTrigger) {
        if (externalSearchTrigger > 0) {
            searchTriggerCount++
            onConsumeExternalSearch()
        }
    }

    fun tuneByChannelNumberInput(rawDigits: String) {
        val targetNum = rawDigits.toIntOrNull() ?: return
        val list = state.channels.ifEmpty { state.allChannels }
        val match = state.allChannels.firstOrNull { it.number == targetNum }
            ?: list.getOrNull(targetNum - 1)
        if (match != null) {
            onSelectChannel(match, null)
            onSelectTab(NavTab.LIVE_TV)
        }
    }

    LaunchedEffect(digitTunerBuffer) {
        if (digitTunerBuffer.isNotEmpty()) {
            delay(950L)
            val snapshot = digitTunerBuffer
            digitTunerBuffer = ""
            tuneByChannelNumberInput(snapshot)
        }
    }

    val quickCategories = remember(state.availableLanguages, state.availableGenres) {
        buildSnvQuickCategories(state.availableLanguages, state.availableGenres)
    }

    val recentChannelIds = remember(state.history) {
        state.history.map { it.channelId }.distinct()
    }
    val dockChannels = remember(recentChannelIds, state.allChannels, activeChannel?.id) {
        val byId = state.allChannels.associateBy { it.id }
        val recent = recentChannelIds.mapNotNull { byId[it] }
        (recent.ifEmpty { state.allChannels }).take(10)
    }

    val isWideScreenResolved = rememberIsWideScreen(isTvDevice)
    val topBarEntryRequester = remember { FocusRequester() }
    val contentReturnRequester = remember { FocusRequester() }

    BackHandler(
        enabled = !categoriesDrawerOpen && !settingsModalOpen && !addSourceModalOpen &&
                (state.searchQuery.isNotEmpty() || state.selectedTab != NavTab.LIVE_TV || onBackToDashboard != null),
    ) {
        when {
            state.searchQuery.isNotEmpty() -> onSearchChange("")
            onBackToDashboard != null -> onBackToDashboard()
            else -> onSelectTab(NavTab.LIVE_TV)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CinemaPalette.AmbientTvBrush)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .onPreviewKeyEvent { ev ->
                val native = ev.nativeKeyEvent
                if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                val keyCode = native.keyCode

                val modalOpen = categoriesDrawerOpen || settingsModalOpen || addSourceModalOpen
                if (modalOpen) return@onPreviewKeyEvent false
                if (searchInputActive && keyCode != KeyEvent.KEYCODE_ESCAPE && keyCode != KeyEvent.KEYCODE_BACK &&
                    keyCode != KeyEvent.KEYCODE_GUIDE && keyCode != KeyEvent.KEYCODE_MENU
                ) {
                    return@onPreviewKeyEvent false
                }

                val digitChar = when (keyCode) {
                    in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> ('0' + (keyCode - KeyEvent.KEYCODE_0)).toString()
                    in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> ('0' + (keyCode - KeyEvent.KEYCODE_NUMPAD_0)).toString()
                    else -> null
                }
                if (digitChar != null && !native.isCtrlPressed && !native.isAltPressed) {
                    if (digitTunerBuffer.length < 4) {
                        digitTunerBuffer += digitChar
                    }
                    return@onPreviewKeyEvent true
                }

                if (digitTunerBuffer.isNotEmpty() && (keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_DPAD_CENTER)) {
                    val snapshot = digitTunerBuffer
                    digitTunerBuffer = ""
                    tuneByChannelNumberInput(snapshot)
                    return@onPreviewKeyEvent true
                }

                when (keyCode) {
                    KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_G, KeyEvent.KEYCODE_TV -> {
                        onSelectTab(if (state.selectedTab == NavTab.GUIDE) NavTab.LIVE_TV else NavTab.GUIDE)
                        true
                    }
                    KeyEvent.KEYCODE_H, KeyEvent.KEYCODE_HOME -> {
                        onSelectTab(NavTab.LIVE_TV)
                        true
                    }
                    KeyEvent.KEYCODE_V -> {
                        onSelectTab(NavTab.DISCOVER)
                        true
                    }
                    KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_BOOKMARK -> {
                        categoriesDrawerOpen = true
                        true
                    }
                    KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS -> {
                        settingsModalOpen = true
                        true
                    }
                    KeyEvent.KEYCODE_SLASH, KeyEvent.KEYCODE_SEARCH -> {
                        searchTriggerCount++
                        true
                    }
                    KeyEvent.KEYCODE_F -> {
                        if (native.isCtrlPressed) {
                            searchTriggerCount++
                        } else if (activeChannel != null) {
                            onToggleFullscreen()
                        }
                        true
                    }
                    KeyEvent.KEYCODE_F11 -> {
                        if (activeChannel != null) onToggleFullscreen()
                        true
                    }
                    KeyEvent.KEYCODE_T -> {
                        onToggleTheater()
                        true
                    }
                    KeyEvent.KEYCODE_R -> {
                        onCycleResizeMode()
                        true
                    }
                    KeyEvent.KEYCODE_M, KeyEvent.KEYCODE_VOLUME_MUTE -> {
                        onToggleMute()
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> {
                        onTogglePause()
                        true
                    }
                    KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_MEDIA_NEXT -> {
                        onZapChannel(1, null)
                        true
                    }
                    KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                        onZapChannel(-1, null)
                        true
                    }
                    KeyEvent.KEYCODE_PROG_RED -> {
                        activeChannel?.let { onToggleFavoriteChannel(it) }
                        true
                    }
                    KeyEvent.KEYCODE_PROG_GREEN -> {
                        onRetryPlayback()
                        true
                    }
                    KeyEvent.KEYCODE_PROG_YELLOW -> {
                        searchTriggerCount++
                        true
                    }
                    KeyEvent.KEYCODE_PROG_BLUE -> {
                        onSelectTab(NavTab.GUIDE)
                        true
                    }
                    KeyEvent.KEYCODE_ESCAPE -> {
                        when {
                            state.searchQuery.isNotEmpty() -> {
                                onSearchChange("")
                                true
                            }
                            onBackToDashboard != null -> {
                                onBackToDashboard()
                                true
                            }
                            state.selectedTab != NavTab.LIVE_TV -> {
                                onSelectTab(NavTab.LIVE_TV)
                                true
                            }
                            else -> false
                        }
                    }
                    else -> false
                }
            },
    ) {
        val containerWidth = maxWidth
        val containerHeight = maxHeight
        val isLandscape = containerWidth > containerHeight
        val isWideScreen = isTvDevice || isLandscape || containerWidth >= 680.dp
        val showFullMeta = isTvDevice || containerWidth >= 960.dp
        val isCompactHeight = containerHeight < 520.dp
        val isMobileLandscape = isLandscape && isCompactHeight && !isTvDevice

        Row(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                SnvTopNavbar(
                    isWideScreen = isWideScreen,
                    showFullMeta = showFullMeta,
                    showCenterTabs = isWideScreen,
                    showBrandMark = true,
                    showSettingsButton = true,
                    isCompactHeight = isCompactHeight,
                    nowMs = nowMs,
                    selectedTab = state.selectedTab,
                    onSelectTab = onSelectTab,
                    providers = state.providers,
                    selectedProviderId = state.selectedProviderId,
                    providerStatuses = state.providerStatuses,
                    totalChannelsCount = state.allChannels.size,
                    isPremiumUnlocked = state.isPremiumUnlocked,
                    hasPremiumServers = state.hasPremiumServers,
                    premiumServerIds = state.premiumServerIds,
                    onSubmitPremiumCode = onSubmitPremiumCode,
                    onSelectProvider = onSelectProvider,
                    onUpdateProvider = onUpdateProvider,
                    onDeleteProvider = onDeleteProvider,
                    onRefreshPlaylist = onRefreshChannelsAndGuide,
                    onOpenAddSource = { addSourceModalOpen = true },
                    isSyncing = state.isSyncing,
                    activeCategory = state.activeCategory,
                    onOpenCategoriesDrawer = { categoriesDrawerOpen = true },
                    searchQuery = state.searchQuery,
                    searchTriggerCount = searchTriggerCount,
                    onSearchChange = onSearchChange,
                    onSearchFocusChange = { active -> searchInputActive = active },
                    remindersCount = state.reminders.size,
                    onOpenSettings = { settingsModalOpen = true },
                    onBrandClick = onBackToDashboard,
                    topBarEntryRequester = topBarEntryRequester,
                    onMoveDown = if (state.selectedTab == NavTab.LIVE_TV && isWideScreen && !isMobileLandscape) {
                        { runCatching { contentReturnRequester.requestFocus() } }
                    } else {
                        null
                    },
                )

                if (state.isSyncing && state.allChannels.isEmpty() && state.selectedTab != NavTab.LIVE_TV) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = CinemaPalette.TextPrimary,
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            text = "Loading channels & TV guide…",
                            color = CinemaPalette.TextSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds(),
                ) {
                    Crossfade(
                        targetState = state.selectedTab,
                        animationSpec = tween(durationMillis = 180),
                        label = "snvMainTabCrossfade",
                    ) { currentTab ->
                        when (currentTab) {
                            NavTab.LIVE_TV -> {
                                if (isMobileLandscape) {
                                    MobileLandscapeLiveTvView(
                                        state = state,
                                        activeChannel = activeChannel,
                                        config = config,
                                        telemetry = telemetry,
                                        nowNextEpg = nowNextEpg,
                                        quickCategories = quickCategories,
                                        nowMs = nowMs,
                                        containerWidth = containerWidth,
                                        onSelectCategorySelection = onSelectCategorySelection,
                                        onSelectChannel = { ch -> onSelectChannel(ch, null) },
                                        onBindSurface = onBindSurface,
                                        onSurfaceLayoutChanged = onSurfaceLayoutChanged,
                                        onZapChannel = onZapChannel,
                                        onTogglePause = onTogglePause,
                                        onSeekBy = onSeekBy,
                                        onSeekFraction = onSeekFraction,
                                        onToggleMute = onToggleMute,
                                        onCycleSoundBoost = onCycleSoundBoost,
                                        onSetSoundBoost = onSetSoundBoost,
                                        onToggleFavoriteChannel = onToggleFavoriteChannel,
                                        onSetResizeMode = onSetResizeMode,
                                        onCycleResizeMode = onCycleResizeMode,
                                        onTrackSelect = onTrackSelect,
                                        onResetAutoQuality = onResetAutoQuality,
                                        onSetEngine = onSetEngine,
                                        onToggleTunneling = onToggleTunneling,
                                        onToggleSoftAudio = onToggleSoftAudio,
                                        onToggleInsecureSsl = onToggleInsecureSsl,
                                        onDohSelect = onDohSelect,
                                        onAudioDelayDelta = onAudioDelayDelta,
                                        onRetryPlayback = onRetryPlayback,
                                        onSelectProvider = onSelectProvider,
                                        onToggleTheater = onToggleTheater,
                                        onToggleFullscreen = onToggleFullscreen,
                                        onRetryLoadPlaylists = onRefreshChannelsAndGuide,
                                    )
                                } else if (isWideScreen) {
                                    DesktopLiveTvView(
                                        state = state,
                                        activeChannel = activeChannel,
                                        config = config,
                                        telemetry = telemetry,
                                        nowNextEpg = nowNextEpg,
                                        quickCategories = quickCategories,
                                        dockChannels = dockChannels,
                                        nowMs = nowMs,
                                        containerWidth = containerWidth,
                                        containerHeight = containerHeight,
                                        isCompactHeight = isCompactHeight,
                                        onSelectCategorySelection = onSelectCategorySelection,
                                        onSetSubFilter = onSetSubFilter,
                                        onSearchChange = onSearchChange,
                                        onSelectChannel = { ch -> onSelectChannel(ch, null) },
                                        onBindSurface = onBindSurface,
                                        onSurfaceLayoutChanged = onSurfaceLayoutChanged,
                                        onZapChannel = onZapChannel,
                                        onTogglePause = onTogglePause,
                                        onSeekBy = onSeekBy,
                                        onSeekFraction = onSeekFraction,
                                        onToggleMute = onToggleMute,
                                        onCycleSoundBoost = onCycleSoundBoost,
                                        onSetSoundBoost = onSetSoundBoost,
                                        onToggleFavoriteChannel = onToggleFavoriteChannel,
                                        onSetResizeMode = onSetResizeMode,
                                        onCycleResizeMode = onCycleResizeMode,
                                        onTrackSelect = onTrackSelect,
                                        onResetAutoQuality = onResetAutoQuality,
                                        onSetEngine = onSetEngine,
                                        onToggleTunneling = onToggleTunneling,
                                        onToggleSoftAudio = onToggleSoftAudio,
                                        onToggleInsecureSsl = onToggleInsecureSsl,
                                        onDohSelect = onDohSelect,
                                        onAudioDelayDelta = onAudioDelayDelta,
                                        onRetryPlayback = onRetryPlayback,
                                        onSelectProvider = onSelectProvider,
                                        onToggleTheater = onToggleTheater,
                                        onToggleFullscreen = onToggleFullscreen,
                                        onOpenFullGuide = { onSelectTab(NavTab.GUIDE) },
                                        onToggleReminder = onToggleReminder,
                                        onTriggerSearch = { searchTriggerCount++ },
                                        topBarEntryRequester = topBarEntryRequester,
                                        contentReturnRequester = contentReturnRequester,
                                        onRetryLoadPlaylists = onRefreshChannelsAndGuide,
                                    )
                                } else {
                                    MobileLiveTvView(
                                        state = state,
                                        activeChannel = activeChannel,
                                        config = config,
                                        telemetry = telemetry,
                                        nowNextEpg = nowNextEpg,
                                        quickCategories = quickCategories,
                                        nowMs = nowMs,
                                        containerWidth = containerWidth,
                                        containerHeight = containerHeight,
                                        gridCols = if (containerWidth >= 600.dp) 3 else 2,
                                        onSelectCategorySelection = onSelectCategorySelection,
                                        onSetSubFilter = onSetSubFilter,
                                        onSetMobilePanel = onSetMobilePanel,
                                        onSearchChange = onSearchChange,
                                        onSelectChannel = { ch -> onSelectChannel(ch, null) },
                                        onBindSurface = onBindSurface,
                                        onSurfaceLayoutChanged = onSurfaceLayoutChanged,
                                        onZapChannel = onZapChannel,
                                        onTogglePause = onTogglePause,
                                        onSeekBy = onSeekBy,
                                        onSeekFraction = onSeekFraction,
                                        onToggleMute = onToggleMute,
                                        onCycleSoundBoost = onCycleSoundBoost,
                                        onSetSoundBoost = onSetSoundBoost,
                                        onToggleFavoriteChannel = onToggleFavoriteChannel,
                                        onSetResizeMode = onSetResizeMode,
                                        onCycleResizeMode = onCycleResizeMode,
                                        onTrackSelect = onTrackSelect,
                                        onResetAutoQuality = onResetAutoQuality,
                                        onSetEngine = onSetEngine,
                                        onToggleTunneling = onToggleTunneling,
                                        onToggleSoftAudio = onToggleSoftAudio,
                                        onToggleInsecureSsl = onToggleInsecureSsl,
                                        onDohSelect = onDohSelect,
                                        onAudioDelayDelta = onAudioDelayDelta,
                                        onRetryPlayback = onRetryPlayback,
                                        onSelectProvider = onSelectProvider,
                                        onToggleTheater = onToggleTheater,
                                        onToggleFullscreen = onToggleFullscreen,
                                        onOpenFullGuide = { onSelectTab(NavTab.GUIDE) },
                                        onToggleReminder = onToggleReminder,
                                        onRetryLoadPlaylists = onRefreshChannelsAndGuide,
                                    )
                                }
                            }

                            NavTab.GUIDE -> {
                                SnvTvGuideScreen(
                                    allChannels = state.allChannels,
                                    epgByChannelId = state.epgByChannelId,
                                    favoriteIds = state.favoriteIds,
                                    activeChannelId = activeChannel?.id,
                                    activeCategory = state.activeCategory,
                                    quickCategories = quickCategories,
                                    reminders = state.reminders,
                                    isWideScreen = isWideScreen,
                                    nowMs = nowMs,
                                    onSelectCategory = onSelectCategorySelection,
                                    onSelectChannel = { ch ->
                                        onSelectChannel(ch, null)
                                        onSelectTab(NavTab.LIVE_TV)
                                    },
                                    onToggleReminder = onToggleReminder,
                                )
                            }

                            NavTab.DISCOVER -> {
                                SnvShowsDiscoveryScreen(
                                    allChannels = state.allChannels,
                                    epgByChannelId = state.epgByChannelId,
                                    reminders = state.reminders,
                                    isWideScreen = isWideScreen,
                                    nowMs = nowMs,
                                    onSelectChannel = { ch ->
                                        onSelectChannel(ch, null)
                                        onSelectTab(NavTab.LIVE_TV)
                                    },
                                    onToggleReminder = onToggleReminder,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Mobile floating mini-player bar when browsing Guide or Shows
        if (!isWideScreen && activeChannel != null && (state.selectedTab != NavTab.LIVE_TV || state.isMiniPlayer)) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 86.dp, start = 16.dp, end = 16.dp),
            ) {
                Surface(
                    color = CinemaPalette.CardSurfaceElevated.copy(alpha = 0.98f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, CinemaPalette.HairlineStrong),
                    shadowElevation = 16.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onSelectTab(NavTab.LIVE_TV)
                            if (state.isMiniPlayer) onMiniPlayerExpand()
                        },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        ChannelLogoImage(
                            logoUrl = activeChannel.logoUrl,
                            channelName = activeChannel.name,
                            shape = RoundedCornerShape(10.dp),
                            backgroundColor = CinemaPalette.TileBackdrop,
                            padding = 3.dp,
                            modifier = Modifier.size(42.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeChannel.name,
                                color = CinemaPalette.TextPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(CinemaPalette.LiveEmerald),
                                )
                                Text(
                                    text = nowNextEpg.firstOrNull { it.isLiveAt(nowMs) }?.title ?: "Live Broadcast",
                                    color = CinemaPalette.TextSecondary,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(CinemaPalette.TextPrimary)
                                .clickable { onTogglePause() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (telemetry.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = "Play / Pause",
                                tint = CinemaPalette.DeepSlate,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .clickable(onClick = onMiniPlayerClose),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close mini player",
                                tint = CinemaPalette.TextPrimary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }
        }

        if (!isWideScreen) {
            SnvMobileBottomNav(
                selectedTab = state.selectedTab,
                onSelectTab = onSelectTab,
                onOpenCategories = { categoriesDrawerOpen = true },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        // Direct TV Channel Number Tuner OSD Overlay (`0..9`)
        AnimatedVisibility(
            visible = digitTunerBuffer.isNotEmpty(),
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 70.dp, end = 22.dp),
        ) {
            Surface(
                color = CinemaPalette.CardSurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CinemaPalette.HairlineStrong),
                shadowElevation = 18.dp,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = "TUNE",
                        color = CinemaPalette.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    )
                    Text(
                        text = "CH $digitTunerBuffer",
                        color = CinemaPalette.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
    }

    if (categoriesDrawerOpen) {
        SnvCategorySidebarDialog(
            isWideScreen = isWideScreenResolved,
            allChannels = state.allChannels,
            availableLanguages = state.availableLanguages,
            availableGenres = state.availableGenres,
            favoriteIds = state.favoriteIds,
            recentIds = recentChannelIds,
            activeCategory = state.activeCategory,
            onSelectCategory = { sel ->
                onSelectCategorySelection(sel)
                if (state.selectedTab == NavTab.DISCOVER) {
                    onSelectTab(NavTab.LIVE_TV)
                }
            },
            onDismiss = { categoriesDrawerOpen = false },
        )
    }

    if (settingsModalOpen) {
        SnvSettingsModal(
            state = state,
            config = config,
            isWideScreen = isWideScreenResolved,
            accessUnlocked = state.isPremiumUnlocked,
            onSubmitPremiumCode = onSubmitPremiumCode,
            onLockAccess = onLockAccess,
            onSelectProvider = onSelectProvider,
            onUpdateProvider = onUpdateProvider,
            onDeleteProvider = onDeleteProvider,
            onRefreshChannelsAndGuide = onRefreshChannelsAndGuide,
            onRefreshEpgGuide = onRefreshEpgGuide,
            onAddM3u = onAddM3u,
            onAddXtream = onAddXtream,
            onAddStalker = onAddStalker,
            onSetResizeMode = onSetResizeMode,
            onSetEngine = { engine -> onSetEngine(engine, null) },
            onToggleTheater = onToggleTheater,
            onToggleMute = onToggleMute,
            onWatchReminder = { ch ->
                settingsModalOpen = false
                onSelectChannel(ch, null)
                onSelectTab(NavTab.LIVE_TV)
            },
            onRemoveReminder = onRemoveReminder,
            onDismiss = { settingsModalOpen = false },
        )
    }

    if (addSourceModalOpen) {
        SnvAddSourceModal(
            onAddM3u = { n, u, e ->
                onAddM3u(n, u, e)
                addSourceModalOpen = false
            },
            onAddXtream = { n, s, u, p ->
                onAddXtream(n, s, u, p)
                addSourceModalOpen = false
            },
            onAddStalker = { n, u, m ->
                onAddStalker(n, u, m)
                addSourceModalOpen = false
            },
            onDismiss = { addSourceModalOpen = false },
        )
    }
}

@Composable
private fun rememberIsWideScreen(isTvDevice: Boolean): Boolean {
    val cfg = LocalConfiguration.current
    return isTvDevice || cfg.screenWidthDp > cfg.screenHeightDp || cfg.screenWidthDp >= 680
}

/* ========================================================================= */
/* APPLE TV / WEBOS STYLE QUICK CATEGORY PILL BAR                            */
/* ========================================================================= */
@Composable
private fun QuickCategoryPillsBar(
    quickCategories: List<SnvCategorySelection>,
    activeCategory: SnvCategorySelection,
    onSelect: (SnvCategorySelection) -> Unit,
    horizontalPadding: Dp,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(quickCategories, key = { "${it.type}_${it.value}" }) { cat ->
            val active = cat.type == activeCategory.type && cat.value == activeCategory.value
            val interactionSource = remember { MutableInteractionSource() }
            val isFocused by interactionSource.collectIsFocusedAsState()

            val scale by animateFloatAsState(
                targetValue = if (isFocused) 1.045f else 1f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "pillScale",
            )
            val bgColor by animateColorAsState(
                targetValue = when {
                    active -> Color.White
                    isFocused -> Color(0x33FFFFFF)
                    else -> Color(0x14FFFFFF)
                },
                label = "pillBg",
            )
            val borderColor by animateColorAsState(
                targetValue = when {
                    isFocused -> CinemaPalette.FocusRing
                    active -> Color.White
                    else -> CinemaPalette.Hairline
                },
                label = "pillBorder",
            )

            Box(
                modifier = Modifier
                    .scale(scale)
                    .clip(CircleShape)
                    .background(bgColor)
                    .border(if (isFocused) 1.5.dp else 1.dp, borderColor, CircleShape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                    ) { onSelect(cat) }
                    .padding(horizontal = 20.dp, vertical = 9.dp),
            ) {
                Text(
                    text = cat.label,
                    color = if (active) CinemaPalette.DeepSlate else CinemaPalette.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = if (active || isFocused) FontWeight.Bold else FontWeight.SemiBold,
                    letterSpacing = 0.2.sp,
                )
            }
        }
    }
}

/* ========================================================================= */
/* DESKTOP / SMART TV 10-FOOT 3-COLUMN CINEMA IPTV SPLIT LAYOUT              */
/* ========================================================================= */
private object IptvSplitPalette {
    val PaneBg = Color(0xFF151311).copy(alpha = 0.88f)
    val PaneHeaderBg = Color(0xFF1C1916).copy(alpha = 0.94f)
    val PaneBorder = Color.White.copy(alpha = 0.07f)

    // Smooth cinema horizontal sweep highlight (inspired by Samsung/TiviMate OSD)
    val FocusSweepBrush = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFF3A82F6).copy(alpha = 0.88f),
            Color(0xFF2563EB).copy(alpha = 0.55f),
            Color(0xFF1D4ED8).copy(alpha = 0.14f),
        ),
    )
    val SelectedSweepBrush = Brush.horizontalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.14f),
            Color.White.copy(alpha = 0.05f),
            Color.Transparent,
        ),
    )
    val ProgressBrush = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFFF5F5F4),
            Color(0xFFD6D3D1),
        ),
    )

    val LiveGold = Color(0xFFEAB308)
    val SkyAccent = Color(0xFF60A5FA)
    val KeyRed = Color(0xFFEF4444)
    val KeyGreen = Color(0xFF10B981)
    val KeyYellow = Color(0xFFF59E0B)
    val KeyBlue = Color(0xFF3B82F6)
}

@Composable
private fun DesktopLiveTvView(
    state: HomeUiState,
    activeChannel: Channel?,
    config: PlayerConfig,
    telemetry: PlaybackTelemetry,
    nowNextEpg: List<EpgProgram>,
    quickCategories: List<SnvCategorySelection>,
    dockChannels: List<Channel>,
    nowMs: Long,
    containerWidth: Dp,
    containerHeight: Dp,
    isCompactHeight: Boolean,
    onSelectCategorySelection: (SnvCategorySelection) -> Unit,
    onSetSubFilter: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectChannel: (Channel) -> Unit,
    onBindSurface: (Channel, SurfaceView) -> Unit,
    onSurfaceLayoutChanged: (Int, Int, VideoResizeMode) -> Unit,
    onZapChannel: (Int, SurfaceView?) -> Unit,
    onTogglePause: () -> Unit,
    onSeekBy: (Long) -> Boolean = { false },
    onSeekFraction: (Float) -> Boolean = { false },
    onToggleMute: () -> Unit,
    onCycleSoundBoost: () -> Unit,
    onSetSoundBoost: (Int) -> Unit,
    onToggleFavoriteChannel: (Channel) -> Unit,
    onSetResizeMode: (VideoResizeMode) -> Unit,
    onCycleResizeMode: () -> Unit,
    onTrackSelect: (PlaybackTrackInfo) -> Unit,
    onResetAutoQuality: () -> Unit = {},
    onSetEngine: (PlayerEngineKind, SurfaceView?) -> Unit,
    onToggleTunneling: (SurfaceView?) -> Unit,
    onToggleSoftAudio: (SurfaceView?) -> Unit,
    onToggleInsecureSsl: (SurfaceView?) -> Unit,
    onDohSelect: (DohProvider, SurfaceView?) -> Unit,
    onAudioDelayDelta: (Long) -> Unit,
    onRetryPlayback: () -> Unit,
    onSelectProvider: (String) -> Unit,
    onToggleTheater: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onOpenFullGuide: () -> Unit,
    onToggleReminder: (Channel, EpgProgram) -> Unit,
    onTriggerSearch: () -> Unit = {},
    topBarEntryRequester: FocusRequester? = null,
    contentReturnRequester: FocusRequester? = null,
    onRetryLoadPlaylists: () -> Unit = {},
) {
    val _keepDockAndFilter = dockChannels.isNotEmpty() || onSetSubFilter.toString().isNotEmpty()

    val col1EntryRequester = remember { FocusRequester() }
    val col2EntryRequester = contentReturnRequester ?: remember { FocusRequester() }
    val col2FallbackRequester = remember { FocusRequester() }
    val col3PreviewRequester = remember { FocusRequester() }

    val channelListState = rememberLazyListState()
    var focusedCategory by remember { mutableStateOf<SnvCategorySelection?>(null) }
    var previewFocusChannel by remember { mutableStateOf<Channel?>(activeChannel) }
    var lastObservedCategory by remember { mutableStateOf(state.activeCategory) }
    var lastObservedSearch by remember { mutableStateOf(state.searchQuery) }

    // Restore exact channel scroll & D-Pad focus on mount (including when returning from Fullscreen)
    LaunchedEffect(Unit) {
        if (activeChannel != null) {
            val activeIdx = state.channels.indexOfFirst { it.id == activeChannel.id }
            if (activeIdx >= 0) {
                channelListState.scrollToItem((activeIdx - 2).coerceAtLeast(0))
            }
        }
        delay(40L)
        if (state.channels.isNotEmpty()) {
            val ok = runCatching { col2EntryRequester.requestFocus() }.isSuccess
            if (!ok) {
                runCatching { col2FallbackRequester.requestFocus() }
            }
        } else {
            runCatching { col1EntryRequester.requestFocus() }
        }
    }

    // Scroll channel list to top ONLY when user actively switches category or search query
    LaunchedEffect(state.activeCategory, state.searchQuery) {
        if (previewFocusChannel != null && state.channels.none { it.id == previewFocusChannel?.id }) {
            previewFocusChannel = null
        }
        val changed = state.activeCategory != lastObservedCategory || state.searchQuery != lastObservedSearch
        lastObservedCategory = state.activeCategory
        lastObservedSearch = state.searchQuery
        if (changed && state.channels.isNotEmpty()) {
            channelListState.scrollToItem(0)
        }
    }

    // Smooth 60fps D-Pad debounce for Category focus (Column 1)
    LaunchedEffect(focusedCategory) {
        val target = focusedCategory ?: return@LaunchedEffect
        delay(110L)
        if (target != state.activeCategory) {
            onSelectCategorySelection(target)
        }
    }

    // Build Column 1 Categories: Recently Viewed, Favourites, All Channels, Languages, Genres
    val sidebarCategories = remember(quickCategories) {
        val base = listOf(
            SnvCategorySelection(SnvCategoryType.RECENT, "recent", "Recently Viewed"),
            SnvCategorySelection(SnvCategoryType.FAVORITES, "favorites", "Favourites"),
            SnvCategorySelection(SnvCategoryType.ALL, "all", "All Channels"),
        )
        val rest = quickCategories.filterNot {
            it.type == SnvCategoryType.ALL ||
                    it.type == SnvCategoryType.FAVORITES ||
                    it.type == SnvCategoryType.RECENT
        }
        base + rest
    }

    val categoryCounts = remember(state.allChannels, state.favoriteIds, state.history, sidebarCategories) {
        val byId = state.allChannels.associateBy { it.id }
        val recentCount = state.history.map { it.channelId }.distinct().count { it in byId }
        val favCount = state.allChannels.count { it.id in state.favoriteIds }
        sidebarCategories.associate { cat ->
            val count = when (cat.type) {
                SnvCategoryType.ALL -> state.allChannels.size
                SnvCategoryType.FAVORITES -> favCount
                SnvCategoryType.RECENT -> recentCount
                SnvCategoryType.LANGUAGE -> state.allChannels.count { it.language.equals(cat.value, ignoreCase = true) }
                SnvCategoryType.GENRE -> com.snv.ottplayer.data.filter.IndianChannelProcessor
                    .filterForGenreTab(state.allChannels, cat.value)
                    .size
            }
            "${cat.type.name}:${cat.value}" to count
        }
    }

    val displayChannel = previewFocusChannel ?: activeChannel ?: state.channels.firstOrNull()

    fun requestCol1Focus() {
        runCatching { col1EntryRequester.requestFocus() }
    }

    fun requestCol2Focus() {
        val ok = runCatching { col2EntryRequester.requestFocus() }.isSuccess
        if (!ok) {
            runCatching { col2FallbackRequester.requestFocus() }
        }
    }

    fun requestCol3Focus() {
        runCatching { col3PreviewRequester.requestFocus() }
    }

    val outerPadH = if (isCompactHeight) 14.dp else 20.dp
    val outerPadV = if (isCompactHeight) 8.dp else 12.dp
    val colGap = if (containerWidth >= 1100.dp) 12.dp else 8.dp

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = outerPadH, vertical = outerPadV),
        horizontalArrangement = Arrangement.spacedBy(colGap),
    ) {
        if (!state.theaterMode) {
            // =================================================================
            // COLUMN 1 (Left - 24%): Clean Category Sidebar
            // =================================================================
            IptvCategoryColumn(
                categories = sidebarCategories,
                countsMap = categoryCounts,
                activeCategory = state.activeCategory,
                entryRequester = col1EntryRequester,
                onCategoryFocused = { focusedCategory = it },
                onSelectCategory = { cat ->
                    focusedCategory = cat
                    onSelectCategorySelection(cat)
                    requestCol2Focus()
                },
                onMoveRight = { requestCol2Focus() },
                onMoveUpToTopBar = { topBarEntryRequester?.let { runCatching { it.requestFocus() } } },
                modifier = Modifier
                    .weight(0.24f)
                    .fillMaxHeight(),
            )

            // =================================================================
            // COLUMN 2 (Middle - 36%): Clean Full-Height Channel List
            // =================================================================
            IptvChannelListColumn(
                state = state,
                activeChannel = activeChannel,
                previewFocusChannel = previewFocusChannel,
                nowMs = nowMs,
                listState = channelListState,
                entryRequester = col2EntryRequester,
                fallbackRequester = col2FallbackRequester,
                onSearchChange = onSearchChange,
                onChannelFocused = { ch -> previewFocusChannel = ch },
                onSelectChannel = { ch ->
                    previewFocusChannel = ch
                    onSelectChannel(ch)
                },
                onOpenFullscreen = { ch ->
                    if (ch.id != activeChannel?.id) {
                        onSelectChannel(ch)
                    }
                    onToggleFullscreen()
                },
                onToggleFavoriteChannel = onToggleFavoriteChannel,
                onResetCategory = {
                    onSearchChange("")
                    onSelectCategorySelection(SnvCategorySelection(SnvCategoryType.ALL, "all", "All Channels"))
                },
                onMoveLeft = { requestCol1Focus() },
                onMoveRight = { requestCol3Focus() },
                onMoveUpToTopBar = { topBarEntryRequester?.let { runCatching { it.requestFocus() } } },
                onRetryLoadPlaylists = onRetryLoadPlaylists,
                modifier = Modifier
                    .weight(0.36f)
                    .fillMaxHeight(),
            )
        }

        // =====================================================================
        // COLUMN 3 (Right - 40% or 100% Theater): Preview Player + EPG + Keys
        // =====================================================================
        IptvPreviewEpgColumn(
            state = state,
            activeChannel = activeChannel,
            displayChannel = displayChannel,
            config = config,
            telemetry = telemetry,
            nowNextEpg = nowNextEpg,
            quickCategories = quickCategories,
            nowMs = nowMs,
            containerHeight = containerHeight,
            isCompactHeight = isCompactHeight,
            previewRequester = col3PreviewRequester,
            onBindSurface = onBindSurface,
            onSurfaceLayoutChanged = onSurfaceLayoutChanged,
            onSelectChannel = onSelectChannel,
            onZapChannel = onZapChannel,
            onTogglePause = onTogglePause,
            onSeekBy = onSeekBy,
            onSeekFraction = onSeekFraction,
            onToggleMute = onToggleMute,
            onCycleSoundBoost = onCycleSoundBoost,
            onSetSoundBoost = onSetSoundBoost,
            onToggleFavoriteChannel = onToggleFavoriteChannel,
            onSelectCategorySelection = onSelectCategorySelection,
            onSetResizeMode = onSetResizeMode,
            onCycleResizeMode = onCycleResizeMode,
            onTrackSelect = onTrackSelect,
            onResetAutoQuality = onResetAutoQuality,
            onSetEngine = onSetEngine,
            onToggleTunneling = onToggleTunneling,
            onToggleSoftAudio = onToggleSoftAudio,
            onToggleInsecureSsl = onToggleInsecureSsl,
            onDohSelect = onDohSelect,
            onAudioDelayDelta = onAudioDelayDelta,
            onRetryPlayback = onRetryPlayback,
            onSelectProvider = onSelectProvider,
            onToggleTheater = onToggleTheater,
            onToggleFullscreen = onToggleFullscreen,
            onOpenFullGuide = onOpenFullGuide,
            onTriggerSearch = onTriggerSearch,
            onToggleReminder = onToggleReminder,
            onMoveLeft = { requestCol2Focus() },
            modifier = Modifier
                .weight(if (state.theaterMode) 1f else 0.40f)
                .fillMaxHeight(),
        )
    }
}

@Composable
private fun IptvCategoryColumn(
    categories: List<SnvCategorySelection>,
    countsMap: Map<String, Int>,
    activeCategory: SnvCategorySelection,
    entryRequester: FocusRequester,
    onCategoryFocused: (SnvCategorySelection) -> Unit,
    onSelectCategory: (SnvCategorySelection) -> Unit,
    onMoveRight: () -> Unit,
    onMoveUpToTopBar: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val activeEntryIndex = remember(categories, activeCategory) {
        val idx = categories.indexOfFirst {
            it.type == activeCategory.type && it.value.equals(activeCategory.value, ignoreCase = true)
        }
        if (idx >= 0) idx else 0
    }
    val categoryListState = rememberLazyListState()
    LaunchedEffect(Unit) {
        if (activeEntryIndex > 0) {
            categoryListState.scrollToItem((activeEntryIndex - 2).coerceAtLeast(0))
        }
    }

    Surface(
        color = IptvSplitPalette.PaneBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, IptvSplitPalette.PaneBorder),
        shadowElevation = 12.dp,
        modifier = modifier.focusGroup(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Column 1 Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(IptvSplitPalette.PaneHeaderBg)
                    .padding(horizontal = 16.dp, vertical = 13.dp),
            ) {
                Text(
                    text = "Live Channels",
                    color = IptvSplitPalette.LiveGold,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                )
                Text(
                    text = "${categories.size}",
                    color = CinemaPalette.TextMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            HorizontalDivider(color = IptvSplitPalette.PaneBorder)

            LazyColumn(
                state = categoryListState,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f),
            ) {
                itemsIndexed(
                    items = categories,
                    key = { _, cat -> "col1_${cat.type.name}_${cat.value}" },
                ) { idx, cat ->
                    val isSelected = cat.type == activeCategory.type &&
                            cat.value.equals(activeCategory.value, ignoreCase = true)
                    val count = countsMap["${cat.type.name}:${cat.value}"] ?: 0
                    val interaction = remember { MutableInteractionSource() }
                    val isFocused by interaction.collectIsFocusedAsState()
                    val rowScale by animateFloatAsState(
                        targetValue = if (isFocused) 1.03f else 1.0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                        label = "catRowScale",
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                scaleX = rowScale
                                scaleY = rowScale
                            }
                            .then(
                                if (idx == activeEntryIndex) {
                                    Modifier.focusRequester(entryRequester)
                                } else {
                                    Modifier
                                },
                            )
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                when {
                                    isFocused -> IptvSplitPalette.FocusSweepBrush
                                    isSelected -> IptvSplitPalette.SelectedSweepBrush
                                    else -> Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                },
                            )
                            .then(
                                if (isFocused) {
                                    Modifier
                                        .border(3.dp, Color(0x5538BDF8), RoundedCornerShape(10.dp))
                                        .border(2.dp, Color.White, RoundedCornerShape(10.dp))
                                } else {
                                    Modifier
                                },
                            )
                            .onFocusChanged { focusState ->
                                if (focusState.isFocused) {
                                    onCategoryFocused(cat)
                                }
                            }
                            .onPreviewKeyEvent { ev ->
                                if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                                    when (ev.nativeKeyEvent.keyCode) {
                                        KeyEvent.KEYCODE_DPAD_LEFT -> true
                                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                            onMoveRight()
                                            true
                                        }
                                        KeyEvent.KEYCODE_DPAD_UP -> {
                                            if (idx == 0) {
                                                onMoveUpToTopBar()
                                                true
                                            } else {
                                                false
                                            }
                                        }
                                        KeyEvent.KEYCODE_DPAD_DOWN -> idx == categories.lastIndex
                                        KeyEvent.KEYCODE_DPAD_CENTER,
                                        KeyEvent.KEYCODE_ENTER,
                                        KeyEvent.KEYCODE_NUMPAD_ENTER,
                                        -> {
                                            onSelectCategory(cat)
                                            true
                                        }
                                        else -> false
                                    }
                                } else {
                                    false
                                }
                            }
                            .clickable(interactionSource = interaction, indication = LocalIndication.current) {
                                onSelectCategory(cat)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            if (isSelected && !isFocused) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(14.dp)
                                        .clip(CircleShape)
                                        .background(IptvSplitPalette.LiveGold),
                                )
                            }
                            Text(
                                text = cat.label,
                                color = if (isFocused || isSelected) Color.White else CinemaPalette.TextSecondary,
                                fontSize = 13.5.sp,
                                fontWeight = if (isFocused || isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = count.toString(),
                            color = if (isFocused) Color.White.copy(alpha = 0.92f) else CinemaPalette.TextMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IptvChannelListColumn(
    state: HomeUiState,
    activeChannel: Channel?,
    previewFocusChannel: Channel?,
    nowMs: Long,
    listState: androidx.compose.foundation.lazy.LazyListState,
    entryRequester: FocusRequester,
    fallbackRequester: FocusRequester,
    onSearchChange: (String) -> Unit,
    onChannelFocused: (Channel) -> Unit,
    onSelectChannel: (Channel) -> Unit,
    onOpenFullscreen: (Channel) -> Unit,
    onToggleFavoriteChannel: (Channel) -> Unit,
    onResetCategory: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onMoveUpToTopBar: () -> Unit = {},
    onRetryLoadPlaylists: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val targetChannelId = previewFocusChannel?.id ?: activeChannel?.id
    val entryIndex = remember(state.channels, targetChannelId) {
        val idx = targetChannelId?.let { tid -> state.channels.indexOfFirst { it.id == tid } } ?: -1
        if (idx >= 0) idx else 0
    }

    Surface(
        color = IptvSplitPalette.PaneBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, IptvSplitPalette.PaneBorder),
        shadowElevation = 12.dp,
        modifier = modifier
            .focusRequester(fallbackRequester)
            .focusGroup(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Minimal single-line dismissible indicator ONLY when an active search filter is applied
            if (state.searchQuery.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(IptvSplitPalette.PaneHeaderBg)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = "Filter: \"${state.searchQuery}\"",
                        color = IptvSplitPalette.SkyAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Clear search",
                        tint = CinemaPalette.TextSecondary,
                        modifier = Modifier
                            .size(16.dp)
                            .tvFocusable(shape = CircleShape)
                            .clickable { onSearchChange("") },
                    )
                }
                HorizontalDivider(color = IptvSplitPalette.PaneBorder)
            }

            when {
                state.isSyncing && state.channels.isEmpty() -> {
                    Column(modifier = Modifier.weight(1f)) {
                        if (state.providers.isEmpty()) {
                            Text(
                                text = "Loading playlists...",
                                color = CinemaPalette.TextSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                        SnvChannelSkeletonList(modifier = Modifier.weight(1f))
                    }
                }
                state.channels.isEmpty() -> {
                    val isRemoteUnavailable = state.providers.isEmpty() || state.statusMessage != null
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = when {
                                isRemoteUnavailable -> state.statusMessage ?: "Unable to load playlists. Please check your connection."
                                state.activeCategory.type == SnvCategoryType.FAVORITES -> "No favourites saved yet"
                                state.activeCategory.type == SnvCategoryType.RECENT -> "No recently watched channels"
                                else -> "No channels match your filter"
                            },
                            color = CinemaPalette.TextSecondary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (isRemoteUnavailable) "Retry" else "Browse All Channels",
                            color = CinemaPalette.DeepSlate,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White)
                                .tvFocusable(shape = CircleShape)
                                .clickable {
                                    if (isRemoteUnavailable) onRetryLoadPlaylists() else onResetCategory()
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        itemsIndexed(
                            items = state.channels,
                            key = { _, ch -> "col2_${ch.id}" },
                        ) { idx, ch ->
                            val isPlaying = ch.id == activeChannel?.id
                            val isFav = ch.id in state.favoriteIds
                            val chNow = state.epgByChannelId[ch.id]?.firstOrNull { it.isLiveAt(nowMs) }
                            val interaction = remember { MutableInteractionSource() }
                            val isFocused by interaction.collectIsFocusedAsState()
                            val rowScale by animateFloatAsState(
                                targetValue = if (isFocused) 1.025f else 1.0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                                label = "chRowScale",
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        scaleX = rowScale
                                        scaleY = rowScale
                                    }
                                    .then(
                                        if (idx == entryIndex) {
                                            Modifier.focusRequester(entryRequester)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        when {
                                            isFocused -> IptvSplitPalette.FocusSweepBrush
                                            isPlaying -> IptvSplitPalette.SelectedSweepBrush
                                            else -> Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                        },
                                    )
                                    .then(
                                        if (isFocused) {
                                            Modifier
                                                .border(3.dp, Color(0x5538BDF8), RoundedCornerShape(10.dp))
                                                .border(2.dp, Color.White, RoundedCornerShape(10.dp))
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .onFocusChanged { focusState ->
                                        if (focusState.isFocused) {
                                            onChannelFocused(ch)
                                        }
                                    }
                                    .onPreviewKeyEvent { ev ->
                                        if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                                            when (ev.nativeKeyEvent.keyCode) {
                                                KeyEvent.KEYCODE_DPAD_LEFT -> {
                                                    onMoveLeft()
                                                    true
                                                }
                                                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                                    onMoveRight()
                                                    true
                                                }
                                                KeyEvent.KEYCODE_DPAD_UP -> {
                                                    if (idx == 0) {
                                                        onMoveUpToTopBar()
                                                        true
                                                    } else {
                                                        false
                                                    }
                                                }
                                                KeyEvent.KEYCODE_DPAD_DOWN -> idx == state.channels.lastIndex
                                                KeyEvent.KEYCODE_DPAD_CENTER,
                                                KeyEvent.KEYCODE_ENTER,
                                                KeyEvent.KEYCODE_NUMPAD_ENTER,
                                                    -> {
                                                    if (isPlaying) {
                                                        onOpenFullscreen(ch)
                                                    } else {
                                                        onSelectChannel(ch)
                                                    }
                                                    true
                                                }
                                                else -> false
                                            }
                                        } else {
                                            false
                                        }
                                    }
                                    .combinedClickable(
                                        interactionSource = interaction,
                                        indication = LocalIndication.current,
                                        onClick = {
                                            if (isPlaying) {
                                                onOpenFullscreen(ch)
                                            } else {
                                                onSelectChannel(ch)
                                            }
                                        },
                                        onDoubleClick = {
                                            onOpenFullscreen(ch)
                                        },
                                    )
                                    .padding(horizontal = 10.dp, vertical = 7.5.dp),
                            ) {
                                // Tabular Channel Number
                                Text(
                                    text = formatChannelNumberBadge(ch.number, idx).removePrefix("CH "),
                                    color = if (isFocused) Color.White else CinemaPalette.TextMuted,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(34.dp),
                                )

                                // Crisp White-Backed 16:10 Channel Logo Tile
                                ChannelLogoImage(
                                    logoUrl = ch.logoUrl,
                                    channelName = ch.name,
                                    shape = RoundedCornerShape(6.dp),
                                    backgroundColor = CinemaPalette.TileBackdrop,
                                    padding = 2.dp,
                                    modifier = Modifier
                                        .width(44.dp)
                                        .height(30.dp),
                                )

                                // Channel Name & Current Program Title
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = ch.name,
                                            color = if (isFocused || isPlaying) Color.White else CinemaPalette.TextPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (ch.isHd) {
                                            HdBadge()
                                        }
                                    }
                                    Text(
                                        text = chNow?.title ?: "${ch.language} · ${ch.genre}",
                                        color = if (isFocused) Color.White.copy(alpha = 0.88f) else CinemaPalette.TextMuted,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                if (isFav || isFocused) {
                                    Icon(
                                        imageVector = if (isFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                        contentDescription = "Favourite",
                                        tint = if (isFav) SnvColors.FavGold else Color.White.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { onToggleFavoriteChannel(ch) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IptvPreviewEpgColumn(
    state: HomeUiState,
    activeChannel: Channel?,
    displayChannel: Channel?,
    config: PlayerConfig,
    telemetry: PlaybackTelemetry,
    nowNextEpg: List<EpgProgram>,
    quickCategories: List<SnvCategorySelection>,
    nowMs: Long,
    containerHeight: Dp,
    isCompactHeight: Boolean,
    previewRequester: FocusRequester,
    onBindSurface: (Channel, SurfaceView) -> Unit,
    onSurfaceLayoutChanged: (Int, Int, VideoResizeMode) -> Unit,
    onSelectChannel: (Channel) -> Unit,
    onZapChannel: (Int, SurfaceView?) -> Unit,
    onTogglePause: () -> Unit,
    onSeekBy: (Long) -> Boolean,
    onSeekFraction: (Float) -> Boolean,
    onToggleMute: () -> Unit,
    onCycleSoundBoost: () -> Unit,
    onSetSoundBoost: (Int) -> Unit,
    onToggleFavoriteChannel: (Channel) -> Unit,
    onSelectCategorySelection: (SnvCategorySelection) -> Unit,
    onSetResizeMode: (VideoResizeMode) -> Unit,
    onCycleResizeMode: () -> Unit,
    onTrackSelect: (PlaybackTrackInfo) -> Unit,
    onResetAutoQuality: () -> Unit,
    onSetEngine: (PlayerEngineKind, SurfaceView?) -> Unit,
    onToggleTunneling: (SurfaceView?) -> Unit,
    onToggleSoftAudio: (SurfaceView?) -> Unit,
    onToggleInsecureSsl: (SurfaceView?) -> Unit,
    onDohSelect: (DohProvider, SurfaceView?) -> Unit,
    onAudioDelayDelta: (Long) -> Unit,
    onRetryPlayback: () -> Unit,
    onSelectProvider: (String) -> Unit,
    onToggleTheater: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onOpenFullGuide: () -> Unit,
    onTriggerSearch: () -> Unit,
    onToggleReminder: (Channel, EpgProgram) -> Unit,
    onMoveLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val channelPrograms = remember(displayChannel?.id, state.epgByChannelId, activeChannel?.id, nowNextEpg) {
        val byChannel = displayChannel?.let { state.epgByChannelId[it.id] }.orEmpty()
        if (byChannel.isNotEmpty()) {
            byChannel
        } else if (displayChannel?.id == activeChannel?.id) {
            nowNextEpg
        } else {
            emptyList()
        }
    }
    val nowProg = remember(channelPrograms, nowMs) {
        channelPrograms.firstOrNull { it.isLiveAt(nowMs) }
    }
    val upcomingProgs = remember(channelPrograms, nowMs) {
        channelPrograms.filter { it.startTimeMs > nowMs }.take(3)
    }

    val previewMaxH = when {
        state.theaterMode -> (containerHeight * 0.68f).coerceIn(220.dp, 540.dp)
        isCompactHeight -> (containerHeight * 0.44f).coerceIn(130.dp, 220.dp)
        else -> (containerHeight * 0.43f).coerceIn(190.dp, 340.dp)
    }

    var previewFocused by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.focusGroup(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // TOP HALF: 16:9 Mini Live Stream Video Preview
        Surface(
            color = Color.Black,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(
                width = if (previewFocused) 2.5.dp else 1.dp,
                color = if (previewFocused) Color.White else IptvSplitPalette.PaneBorder,
            ),
            shadowElevation = 18.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(previewMaxH)
                .clipToBounds()
                .onFocusChanged { previewFocused = it.hasFocus }
                .onPreviewKeyEvent { ev ->
                    if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                        when (ev.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_RIGHT -> true
                            else -> false
                        }
                    } else {
                        false
                    }
                },
        ) {
            SnvVideoPlayerBox(
                channel = activeChannel,
                allChannels = state.allChannels,
                favoriteIds = state.favoriteIds,
                epgByChannelId = state.epgByChannelId,
                nowNextEpg = nowNextEpg,
                activeCategory = state.activeCategory,
                quickCategories = quickCategories,
                config = config,
                telemetry = telemetry,
                soundBoostPercent = state.soundBoostPercent,
                isMuted = state.isMuted,
                theaterMode = state.theaterMode,
                isFullscreen = false,
                isWideScreen = true,
                isInPipMode = false,
                nowMs = nowMs,
                providers = state.providers,
                selectedProviderId = state.selectedProviderId,
                onBindSurface = onBindSurface,
                onSurfaceLayoutChanged = onSurfaceLayoutChanged,
                onSelectChannel = { ch, _ -> onSelectChannel(ch) },
                onZapChannel = onZapChannel,
                onTogglePause = onTogglePause,
                onSeekBy = onSeekBy,
                onSeekFraction = onSeekFraction,
                onToggleMute = onToggleMute,
                onCycleSoundBoost = onCycleSoundBoost,
                onSetSoundBoost = onSetSoundBoost,
                onToggleFavorite = onToggleFavoriteChannel,
                onSelectCategory = onSelectCategorySelection,
                onSetResizeMode = onSetResizeMode,
                onCycleResizeMode = onCycleResizeMode,
                onTrackSelect = onTrackSelect,
                onResetAutoQuality = onResetAutoQuality,
                onSetEngine = onSetEngine,
                onToggleTunneling = onToggleTunneling,
                onToggleSoftAudio = onToggleSoftAudio,
                onToggleInsecureSsl = onToggleInsecureSsl,
                onDohSelect = onDohSelect,
                onAudioDelayDelta = onAudioDelayDelta,
                onRetryPlayback = onRetryPlayback,
                onSelectProvider = onSelectProvider,
                onToggleTheater = onToggleTheater,
                onToggleFullscreen = onToggleFullscreen,
                modifier = Modifier.fillMaxSize(),
                hudEntryRequester = previewRequester,
                onMoveLeftFromBox = onMoveLeft,
            )
        }

        // BOTTOM HALF: EPG Program Schedule + Footer Color Keys
        Surface(
            color = IptvSplitPalette.PaneBg,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, IptvSplitPalette.PaneBorder),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Scrollable EPG Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (displayChannel != null) {
                        val isFav = displayChannel.id in state.favoriteIds
                        val resLabel = when {
                            telemetry.videoHeight >= 1080 -> "FHD"
                            telemetry.videoHeight >= 720 -> "HD"
                            displayChannel.isHd -> "HD"
                            else -> "SD"
                        }

                        // Channel Title & FHD/HD Badge Row
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            ChannelLogoImage(
                                logoUrl = displayChannel.logoUrl,
                                channelName = displayChannel.name,
                                shape = RoundedCornerShape(7.dp),
                                backgroundColor = CinemaPalette.TileBackdrop,
                                padding = 2.dp,
                                modifier = Modifier
                                    .width(42.dp)
                                    .height(28.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    Text(
                                        text = displayChannel.name,
                                        color = Color.White,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color.White.copy(alpha = 0.10f))
                                            .border(1.dp, CinemaPalette.HairlineStrong, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 1.dp),
                                    ) {
                                        Text(
                                            text = resLabel,
                                            color = CinemaPalette.TextPrimary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                        )
                                    }
                                }
                                Text(
                                    text = "${displayChannel.language} · ${displayChannel.genre}",
                                    color = CinemaPalette.TextMuted,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = if (isFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = "Favourite channel",
                                tint = if (isFav) SnvColors.FavGold else CinemaPalette.TextSecondary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .tvFocusable(shape = CircleShape)
                                    .clickable { onToggleFavoriteChannel(displayChannel) },
                            )
                        }

                        HorizontalDivider(color = IptvSplitPalette.PaneBorder)

                        // Now Playing Section (Clean Samsung/Cinema Style)
                        if (nowProg != null) {
                            val pct = getProgressFraction(nowProg.startTimeMs, nowProg.endTimeMs, nowMs)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "ON NOW",
                                        color = CinemaPalette.TextMuted,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp,
                                    )
                                    Text(
                                        text = formatRemainingShort(nowProg.endTimeMs, nowMs),
                                        color = CinemaPalette.LiveEmerald,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Text(
                                    text = nowProg.title,
                                    color = Color.White,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.14f)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(pct)
                                            .background(IptvSplitPalette.ProgressBrush),
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = formatTimeIST(nowProg.startTimeMs),
                                        color = CinemaPalette.TextMuted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = formatTimeIST(nowProg.endTimeMs),
                                        color = CinemaPalette.TextMuted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(CinemaPalette.LiveEmerald),
                                )
                                Text(
                                    text = "Live Broadcast · Program info updating",
                                    color = CinemaPalette.TextSecondary,
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        // Upcoming Scheduled Programs
                        if (upcomingProgs.isNotEmpty()) {
                            HorizontalDivider(color = IptvSplitPalette.PaneBorder)
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                upcomingProgs.forEach { prog ->
                                    val reminderSet = state.reminders.any {
                                        it.channelId == displayChannel.id && it.startMs == prog.startTimeMs
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .tvFocusable(shape = RoundedCornerShape(6.dp))
                                            .clickable { onToggleReminder(displayChannel, prog) }
                                            .padding(vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = "${formatTimeIST(prog.startTimeMs)} - ${formatTimeIST(prog.endTimeMs)}",
                                            color = IptvSplitPalette.LiveGold.copy(alpha = 0.85f),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = prog.title,
                                            color = CinemaPalette.TextSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (reminderSet) {
                                            Text(
                                                text = "REM",
                                                color = IptvSplitPalette.LiveGold,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Select a channel to view live preview and schedule.",
                            color = CinemaPalette.TextMuted,
                            fontSize = 13.sp,
                        )
                    }
                }

                // Footer Quick Action Color Keys Bar
                HorizontalDivider(color = IptvSplitPalette.PaneBorder)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(IptvSplitPalette.PaneHeaderBg)
                        .onPreviewKeyEvent { ev ->
                            if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
                                ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                            ) {
                                true
                            } else {
                                false
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    IptvColorKeyBadge(
                        dotColor = IptvSplitPalette.KeyRed,
                        label = if (displayChannel != null && displayChannel.id in state.favoriteIds) "Saved" else "Fav",
                        onClick = { displayChannel?.let(onToggleFavoriteChannel) },
                        modifier = Modifier
                            .weight(1f)
                            .onPreviewKeyEvent { ev ->
                                if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
                                    ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                                ) {
                                    onMoveLeft()
                                    true
                                } else {
                                    false
                                }
                            },
                    )
                    IptvColorKeyBadge(
                        dotColor = IptvSplitPalette.KeyGreen,
                        label = "Refresh",
                        onClick = onRetryPlayback,
                        modifier = Modifier.weight(1f),
                    )
                    IptvColorKeyBadge(
                        dotColor = IptvSplitPalette.KeyYellow,
                        label = "Search",
                        onClick = onTriggerSearch,
                        modifier = Modifier.weight(1f),
                    )
                    IptvColorKeyBadge(
                        dotColor = IptvSplitPalette.KeyBlue,
                        label = "Guide",
                        onClick = onOpenFullGuide,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.dp, CinemaPalette.HairlineStrong, RoundedCornerShape(7.dp))
                            .tvFocusable(shape = RoundedCornerShape(7.dp))
                            .onPreviewKeyEvent { ev ->
                                if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
                                    ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                                ) {
                                    true
                                } else {
                                    false
                                }
                            }
                            .clickable(onClick = onToggleFullscreen)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Fullscreen,
                            contentDescription = "Fullscreen",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "OK",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IptvColorKeyBadge(
    dotColor: Color,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, IptvSplitPalette.PaneBorder, RoundedCornerShape(7.dp))
            .tvFocusable(shape = RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            color = CinemaPalette.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/* ========================================================================= */
/* MOBILE PORTRAIT LIVE TV (Sticky 16:9 player -> Now strip -> Full Cards)   */
/* ========================================================================= */
@Composable
private fun MobileLiveTvView(
    state: HomeUiState,
    activeChannel: Channel?,
    config: PlayerConfig,
    telemetry: PlaybackTelemetry,
    nowNextEpg: List<EpgProgram>,
    quickCategories: List<SnvCategorySelection>,
    nowMs: Long,
    containerWidth: Dp,
    containerHeight: Dp,
    gridCols: Int,
    onSelectCategorySelection: (SnvCategorySelection) -> Unit,
    onSetSubFilter: (String) -> Unit,
    onSetMobilePanel: (MobilePanel) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectChannel: (Channel) -> Unit,
    onBindSurface: (Channel, SurfaceView) -> Unit,
    onSurfaceLayoutChanged: (Int, Int, VideoResizeMode) -> Unit,
    onZapChannel: (Int, SurfaceView?) -> Unit,
    onTogglePause: () -> Unit,
    onSeekBy: (Long) -> Boolean = { false },
    onSeekFraction: (Float) -> Boolean = { false },
    onToggleMute: () -> Unit,
    onCycleSoundBoost: () -> Unit,
    onSetSoundBoost: (Int) -> Unit,
    onToggleFavoriteChannel: (Channel) -> Unit,
    onSetResizeMode: (VideoResizeMode) -> Unit,
    onCycleResizeMode: () -> Unit,
    onTrackSelect: (PlaybackTrackInfo) -> Unit,
    onResetAutoQuality: () -> Unit = {},
    onSetEngine: (PlayerEngineKind, SurfaceView?) -> Unit,
    onToggleTunneling: (SurfaceView?) -> Unit,
    onToggleSoftAudio: (SurfaceView?) -> Unit,
    onToggleInsecureSsl: (SurfaceView?) -> Unit,
    onDohSelect: (DohProvider, SurfaceView?) -> Unit,
    onAudioDelayDelta: (Long) -> Unit,
    onRetryPlayback: () -> Unit,
    onSelectProvider: (String) -> Unit,
    onToggleTheater: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onOpenFullGuide: () -> Unit,
    onToggleReminder: (Channel, EpgProgram) -> Unit,
    onRetryLoadPlaylists: () -> Unit = {},
) {
    val nowProg = remember(nowNextEpg, nowMs) { nowNextEpg.firstOrNull { it.isLiveAt(nowMs) } }
    val nextProg = remember(nowNextEpg, nowMs, nowProg) {
        nowNextEpg.firstOrNull { it.startTimeMs >= (nowProg?.endTimeMs ?: nowMs) }
    }

    val playerH = (containerWidth * 9f / 16f).coerceAtMost((containerHeight * 0.29f).coerceAtLeast(164.dp))
    val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val mobileBottomScrollPad = 116.dp + navBottomPad

    Column(modifier = Modifier.fillMaxSize()) {
        // 1. Sticky 16:9 Inline Player
        SnvVideoPlayerBox(
            channel = activeChannel,
            allChannels = state.allChannels,
            favoriteIds = state.favoriteIds,
            epgByChannelId = state.epgByChannelId,
            nowNextEpg = nowNextEpg,
            activeCategory = state.activeCategory,
            quickCategories = quickCategories,
            config = config,
            telemetry = telemetry,
            soundBoostPercent = state.soundBoostPercent,
            isMuted = state.isMuted,
            theaterMode = false,
            isFullscreen = false,
            isWideScreen = false,
            isInPipMode = false,
            nowMs = nowMs,
            providers = state.providers,
            selectedProviderId = state.selectedProviderId,
            onBindSurface = onBindSurface,
            onSurfaceLayoutChanged = onSurfaceLayoutChanged,
            onSelectChannel = { ch, _ -> onSelectChannel(ch) },
            onZapChannel = onZapChannel,
            onTogglePause = onTogglePause,
            onSeekBy = onSeekBy,
            onSeekFraction = onSeekFraction,
            onToggleMute = onToggleMute,
            onCycleSoundBoost = onCycleSoundBoost,
            onSetSoundBoost = onSetSoundBoost,
            onToggleFavorite = onToggleFavoriteChannel,
            onSelectCategory = onSelectCategorySelection,
            onSetResizeMode = onSetResizeMode,
            onCycleResizeMode = onCycleResizeMode,
            onTrackSelect = onTrackSelect,
            onResetAutoQuality = onResetAutoQuality,
            onSetEngine = onSetEngine,
            onToggleTunneling = onToggleTunneling,
            onToggleSoftAudio = onToggleSoftAudio,
            onToggleInsecureSsl = onToggleInsecureSsl,
            onDohSelect = onDohSelect,
            onAudioDelayDelta = onAudioDelayDelta,
            onRetryPlayback = onRetryPlayback,
            onSelectProvider = onSelectProvider,
            onToggleTheater = onToggleTheater,
            onToggleFullscreen = onToggleFullscreen,
            modifier = Modifier
                .fillMaxWidth()
                .height(playerH)
                .clipToBounds(),
        )

        // 2. Compact Mobile Now/Next Strip
        if (activeChannel != null) {
            Surface(
                color = CinemaPalette.CardSurface.copy(alpha = 0.98f),
                border = BorderStroke(0.5.dp, CinemaPalette.Hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = formatChannelNumberBadge(activeChannel.number),
                                color = CinemaPalette.DeepSlate,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White)
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                            Text(
                                text = activeChannel.name,
                                color = CinemaPalette.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (activeChannel.isHd) {
                                HdBadge()
                            }
                        }
                        if (nowProg != null) {
                            Text(
                                text = formatRemainingShort(nowProg.endTimeMs, nowMs),
                                color = CinemaPalette.LiveEmerald,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Text(
                        text = nowProg?.title ?: "${activeChannel.language} · ${activeChannel.genre}",
                        color = CinemaPalette.TextPrimary.copy(alpha = 0.92f),
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (nowProg != null) {
                        val pct = getProgressFraction(nowProg.startTimeMs, nowProg.endTimeMs, nowMs)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(pct)
                                    .background(CinemaPalette.LiveEmerald),
                            )
                        }
                    }
                    if (nextProg != null) {
                        Text(
                            text = "Next · ${formatTimeIST(nextProg.startTimeMs)} · ${nextProg.title}",
                            color = CinemaPalette.TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // 3. Scrollable quick category pills
        QuickCategoryPillsBar(
            quickCategories = quickCategories,
            activeCategory = state.activeCategory,
            onSelect = onSelectCategorySelection,
            horizontalPadding = 16.dp,
        )

        Spacer(Modifier.height(10.dp))

        // 4. Segmented switcher: Channels (N) | Schedule
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, CinemaPalette.Hairline, CircleShape)
                    .padding(3.dp),
            ) {
                listOf(
                    MobilePanel.CHANNELS to "Channels (${state.channels.size})",
                    MobilePanel.SCHEDULE to "Schedule",
                ).forEach { (panel, label) ->
                    val active = state.mobilePanel == panel
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (active) Color.White else Color.Transparent)
                            .clickable { onSetMobilePanel(panel) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = if (active) CinemaPalette.DeepSlate else CinemaPalette.TextPrimary.copy(alpha = 0.88f),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // 5. Full-Bleed Grid of channels OR Schedule panel
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Crossfade(
                targetState = state.mobilePanel,
                animationSpec = tween(durationMillis = 160),
                label = "mobilePanelCrossfade",
            ) { panel ->
                if (panel == MobilePanel.SCHEDULE) {
                    val schedulePrograms = activeChannel?.let { state.epgByChannelId[it.id] }.orEmpty()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, bottom = mobileBottomScrollPad),
                    ) {
                        SnvNowNextSchedulePanel(
                            channel = activeChannel,
                            programs = if (schedulePrograms.isNotEmpty()) schedulePrograms else nowNextEpg,
                            reminders = state.reminders,
                            isWideScreen = false,
                            nowMs = nowMs,
                            onOpenFullGuide = onOpenFullGuide,
                            onToggleReminder = onToggleReminder,
                            onWatchChannel = onSelectChannel,
                        )
                    }
                } else if (state.isSyncing && state.channels.isEmpty()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (state.providers.isEmpty()) {
                            Text(
                                text = "Loading playlists...",
                                color = CinemaPalette.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                        SnvChannelSkeletonGrid(cols = gridCols, bottomPad = mobileBottomScrollPad)
                    }
                } else if (state.channels.isEmpty()) {
                    val isRemoteUnavailable = state.providers.isEmpty() || state.statusMessage != null
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 24.dp, end = 24.dp, bottom = mobileBottomScrollPad),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = when {
                                isRemoteUnavailable -> state.statusMessage ?: "Unable to load playlists. Please check your connection."
                                state.activeCategory.type == SnvCategoryType.FAVORITES -> "No favourites yet. Star any channel to pin it here."
                                else -> "No channels match your filter."
                            },
                            color = CinemaPalette.TextSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )
                        if (isRemoteUnavailable) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Retry",
                                color = CinemaPalette.DeepSlate,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .tvFocusable(shape = CircleShape)
                                    .clickable { onRetryLoadPlaylists() }
                                    .padding(horizontal = 18.dp, vertical = 8.dp),
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(gridCols),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 6.dp,
                            bottom = mobileBottomScrollPad,
                        ),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(state.channels, key = { _, ch -> ch.id }) { idx, ch ->
                            val isCur = ch.id == activeChannel?.id
                            val isFav = ch.id in state.favoriteIds
                            val chNow = state.epgByChannelId[ch.id]?.firstOrNull { it.isLiveAt(nowMs) }
                            val pct = chNow?.let { getProgressFraction(it.startTimeMs, it.endTimeMs, nowMs) } ?: 0f

                            LiveTvGlassCard(
                                channel = ch,
                                numberBadge = formatChannelNumberBadge(ch.number, idx),
                                nowProgram = chNow,
                                progressFraction = pct,
                                isCurrent = isCur,
                                isFavorite = isFav,
                                onSelect = { onSelectChannel(ch) },
                                onToggleFavorite = { onToggleFavoriteChannel(ch) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberSkeletonPulseAlpha(): Float {
    val transition = rememberInfiniteTransition(label = "snvSkeletonPulse")
    val alpha by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.68f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "snvSkeletonAlpha",
    )
    return alpha
}

@Composable
private fun SnvChannelSkeletonList(modifier: Modifier = Modifier) {
    val pulse = rememberSkeletonPulseAlpha()
    val blockColor = Color.White.copy(alpha = 0.10f * pulse + 0.04f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        repeat(8) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.04f))
                    .border(1.dp, CinemaPalette.Hairline, RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(68.dp)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(blockColor),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .height(13.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(blockColor),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.48f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(blockColor),
                    )
                }
            }
        }
    }
}

@Composable
private fun SnvChannelSkeletonGrid(cols: Int, bottomPad: Dp = 104.dp) {
    val pulse = rememberSkeletonPulseAlpha()
    val blockColor = Color.White.copy(alpha = 0.10f * pulse + 0.04f)
    LazyVerticalGrid(
        columns = GridCells.Fixed(cols),
        userScrollEnabled = false,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(8) {
            Surface(
                color = CinemaPalette.CardSurface.copy(alpha = 0.96f),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, CinemaPalette.Hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .background(blockColor),
                    )
                    Column(
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.80f)
                                .height(13.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(blockColor),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .height(10.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(blockColor),
                        )
                    }
                }
            }
        }
    }
}

/* ========================================================================= */
/* FULL-BLEED 16:9 CHANNEL STAGE (Full-sized artwork/logo, no tiny boxes)    */
/* ========================================================================= */
@Composable
private fun LiveTvCardStageHeader(
    channel: Channel,
    numberBadge: String,
    isCur: Boolean,
    isFav: Boolean,
    onToggleFavorite: (() -> Unit)?,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(CinemaPalette.TileBackdrop),
    ) {
        // Full edge-to-edge channel artwork/logo filling the entire 16:9 stage
        ChannelLogoImage(
            logoUrl = channel.logoUrl,
            channelName = channel.name,
            shape = RoundedCornerShape(0.dp),
            backgroundColor = CinemaPalette.TileBackdrop,
            padding = 6.dp,
            modifier = Modifier.fillMaxSize(),
        )

        // Subtle top scrim so badges stay crisp over bright logos
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0x4D000000), Color.Transparent),
                    ),
                ),
        )

        // Prominent Channel Number pill at top-left
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .clip(CircleShape)
                .background(Color(0xD90E0D0C))
                .border(1.dp, Color(0x38FFFFFF), CircleShape)
                .padding(horizontal = 9.dp, vertical = 3.5.dp),
        ) {
            Text(
                text = numberBadge,
                color = Color.White,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.3.sp,
                maxLines = 1,
            )
        }

        // Top-right LIVE / HD / Favourite Star
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (isCur) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(CinemaPalette.LiveEmerald)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "LIVE",
                        color = Color(0xFF031710),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                    )
                }
            } else if (channel.isHd) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xD90E0D0C))
                        .border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(5.dp))
                        .padding(horizontal = 5.5.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "HD",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.4.sp,
                    )
                }
            }
            if (onToggleFavorite != null) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(0xD90E0D0C))
                        .clickable(onClick = onToggleFavorite),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = "Favourite",
                        tint = if (isFav) SnvColors.FavGold else Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

/* ========================================================================= */
/* SMART TV FULL-BLEED CHANNEL CARD (Mobile, PC & Android TV)                */
/* ========================================================================= */
@Composable
private fun LiveTvGlassCard(
    channel: Channel,
    numberBadge: String,
    nowProgram: EpgProgram?,
    progressFraction: Float,
    isCurrent: Boolean,
    isFavorite: Boolean,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardInteraction = remember { MutableInteractionSource() }
    val isFocused by cardInteraction.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "liveCardScale",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White
            isCurrent -> CinemaPalette.LiveEmerald
            else -> CinemaPalette.HairlineStrong
        },
        label = "liveCardBorder",
    )

    Surface(
        color = Color.Transparent,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (isFocused || isCurrent) 2.dp else 1.dp,
            color = borderColor,
        ),
        shadowElevation = if (isFocused) 18.dp else 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(18.dp))
            .background(if (isCurrent) CinemaPalette.ActiveCardBrush else CinemaPalette.CardGradientBrush)
            .clickable(
                interactionSource = cardInteraction,
                indication = LocalIndication.current,
                onClick = onSelect,
            ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Full edge-to-edge 16:9 artwork header
            LiveTvCardStageHeader(
                channel = channel,
                numberBadge = numberBadge,
                isCur = isCurrent,
                isFav = isFavorite,
                onToggleFavorite = onToggleFavorite,
            )

            // Clean, crisp typography & progress footer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = channel.name,
                    color = CinemaPalette.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = nowProgram?.title ?: "${channel.language} · ${channel.genre}",
                    color = if (isCurrent) CinemaPalette.LiveEmerald else CinemaPalette.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (nowProgram != null) {
                    Spacer(Modifier.height(1.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progressFraction)
                                .background(
                                    if (isCurrent) CinemaPalette.LiveEmerald else Color.White.copy(alpha = 0.80f),
                                ),
                        )
                    }
                }
            }
        }
    }
}

/* ========================================================================= */
/* MOBILE LANDSCAPE LIVE TV (3-4 col full cards + compact floating player)   */
/* ========================================================================= */
@Composable
private fun MobileLandscapeLiveTvView(
    state: HomeUiState,
    activeChannel: Channel?,
    config: PlayerConfig,
    telemetry: PlaybackTelemetry,
    nowNextEpg: List<EpgProgram>,
    quickCategories: List<SnvCategorySelection>,
    nowMs: Long,
    containerWidth: Dp,
    onSelectCategorySelection: (SnvCategorySelection) -> Unit,
    onSelectChannel: (Channel) -> Unit,
    onBindSurface: (Channel, SurfaceView) -> Unit,
    onSurfaceLayoutChanged: (Int, Int, VideoResizeMode) -> Unit,
    onZapChannel: (Int, SurfaceView?) -> Unit,
    onTogglePause: () -> Unit,
    onSeekBy: (Long) -> Boolean = { false },
    onSeekFraction: (Float) -> Boolean = { false },
    onToggleMute: () -> Unit,
    onCycleSoundBoost: () -> Unit,
    onSetSoundBoost: (Int) -> Unit,
    onToggleFavoriteChannel: (Channel) -> Unit,
    onSetResizeMode: (VideoResizeMode) -> Unit,
    onCycleResizeMode: () -> Unit,
    onTrackSelect: (PlaybackTrackInfo) -> Unit,
    onResetAutoQuality: () -> Unit = {},
    onSetEngine: (PlayerEngineKind, SurfaceView?) -> Unit,
    onToggleTunneling: (SurfaceView?) -> Unit,
    onToggleSoftAudio: (SurfaceView?) -> Unit,
    onToggleInsecureSsl: (SurfaceView?) -> Unit,
    onDohSelect: (DohProvider, SurfaceView?) -> Unit,
    onAudioDelayDelta: (Long) -> Unit,
    onRetryPlayback: () -> Unit,
    onSelectProvider: (String) -> Unit,
    onToggleTheater: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onRetryLoadPlaylists: () -> Unit = {},
) {
    val gridCols = if (containerWidth >= 780.dp) 4 else 3
    val showMiniVideo = activeChannel != null && !state.theaterMode
    val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    QuickCategoryPillsBar(
                        quickCategories = quickCategories,
                        activeCategory = state.activeCategory,
                        onSelect = onSelectCategorySelection,
                        horizontalPadding = 2.dp,
                    )
                }
                if (activeChannel != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0x2810B981))
                            .border(1.dp, CinemaPalette.LiveEmerald.copy(alpha = 0.7f), CircleShape)
                            .clickable(onClick = onToggleFullscreen)
                            .padding(horizontal = 13.dp, vertical = 7.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(CinemaPalette.LiveEmerald),
                        )
                        Text(
                            text = "Watch ${activeChannel.name}",
                            color = CinemaPalette.TextPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(115.dp),
                        )
                    }
                }
            }

            if (state.isSyncing && state.channels.isEmpty()) {
                Column(modifier = Modifier.weight(1f)) {
                    if (state.providers.isEmpty()) {
                        Text(
                            text = "Loading playlists...",
                            color = CinemaPalette.TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                    SnvChannelSkeletonGrid(cols = gridCols)
                }
            } else if (state.channels.isEmpty()) {
                val isRemoteUnavailable = state.providers.isEmpty() || state.statusMessage != null
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = when {
                            isRemoteUnavailable -> state.statusMessage ?: "Unable to load playlists. Please check your connection."
                            state.activeCategory.type == SnvCategoryType.FAVORITES -> "No favourites yet. Star any channel to pin it here."
                            else -> "No channels match your filter."
                        },
                        color = CinemaPalette.TextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                    if (isRemoteUnavailable) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Retry",
                            color = CinemaPalette.DeepSlate,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White)
                                .tvFocusable(shape = CircleShape)
                                .clickable { onRetryLoadPlaylists() }
                                .padding(horizontal = 16.dp, vertical = 7.dp),
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(gridCols),
                    contentPadding = PaddingValues(
                        start = 14.dp,
                        end = 14.dp,
                        top = 4.dp,
                        bottom = if (showMiniVideo) 156.dp + navBottomPad else 22.dp + navBottomPad,
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(state.channels, key = { _, ch -> "ml_${ch.id}" }) { idx, ch ->
                        val isCur = ch.id == activeChannel?.id
                        val isFav = ch.id in state.favoriteIds
                        val chNow = state.epgByChannelId[ch.id]?.firstOrNull { it.isLiveAt(nowMs) }
                        val pct = chNow?.let { getProgressFraction(it.startTimeMs, it.endTimeMs, nowMs) } ?: 0f

                        LiveTvGlassCard(
                            channel = ch,
                            numberBadge = formatChannelNumberBadge(ch.number, idx),
                            nowProgram = chNow,
                            progressFraction = pct,
                            isCurrent = isCur,
                            isFavorite = isFav,
                            onSelect = { onSelectChannel(ch) },
                            onToggleFavorite = { onToggleFavoriteChannel(ch) },
                        )
                    }
                }
            }
        }

        // Compact floating 16:9 Live Preview card in corner
        if (showMiniVideo) {
            Surface(
                color = Color.Black,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, CinemaPalette.HairlineStrong),
                shadowElevation = 20.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(14.dp)
                    .width(228.dp)
                    .aspectRatio(16f / 9f)
                    .clipToBounds(),
            ) {
                SnvVideoPlayerBox(
                    channel = activeChannel,
                    allChannels = state.allChannels,
                    favoriteIds = state.favoriteIds,
                    epgByChannelId = state.epgByChannelId,
                    nowNextEpg = nowNextEpg,
                    activeCategory = state.activeCategory,
                    quickCategories = quickCategories,
                    config = config,
                    telemetry = telemetry,
                    soundBoostPercent = state.soundBoostPercent,
                    isMuted = state.isMuted,
                    theaterMode = false,
                    isFullscreen = false,
                    isWideScreen = true,
                    isInPipMode = false,
                    nowMs = nowMs,
                    providers = state.providers,
                    selectedProviderId = state.selectedProviderId,
                    onBindSurface = onBindSurface,
                    onSurfaceLayoutChanged = onSurfaceLayoutChanged,
                    onSelectChannel = { ch, _ -> onSelectChannel(ch) },
                    onZapChannel = onZapChannel,
                    onTogglePause = onTogglePause,
                    onSeekBy = onSeekBy,
                    onSeekFraction = onSeekFraction,
                    onToggleMute = onToggleMute,
                    onCycleSoundBoost = onCycleSoundBoost,
                    onSetSoundBoost = onSetSoundBoost,
                    onToggleFavorite = onToggleFavoriteChannel,
                    onSelectCategory = onSelectCategorySelection,
                    onSetResizeMode = onSetResizeMode,
                    onCycleResizeMode = onCycleResizeMode,
                    onTrackSelect = onTrackSelect,
                    onResetAutoQuality = onResetAutoQuality,
                    onSetEngine = onSetEngine,
                    onToggleTunneling = onToggleTunneling,
                    onToggleSoftAudio = onToggleSoftAudio,
                    onToggleInsecureSsl = onToggleInsecureSsl,
                    onDohSelect = onDohSelect,
                    onAudioDelayDelta = onAudioDelayDelta,
                    onRetryPlayback = onRetryPlayback,
                    onSelectProvider = onSelectProvider,
                    onToggleTheater = onToggleTheater,
                    onToggleFullscreen = onToggleFullscreen,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun HdBadge() {
    Text(
        text = "HD",
        color = CinemaPalette.TextPrimary,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.4.sp,
        modifier = Modifier
            .border(1.dp, CinemaPalette.HairlineStrong, RoundedCornerShape(4.dp))
            .padding(horizontal = 4.5.dp, vertical = 1.dp),
    )
}