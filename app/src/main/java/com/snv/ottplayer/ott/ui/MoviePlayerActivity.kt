package com.snv.ottplayer.ott.ui

import android.content.Context
import android.media.AudioManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.snv.ottplayer.OttApplication
import com.snv.ottplayer.ott.data.OttImageUrlHelper
import com.snv.ottplayer.ott.model.EpisodeItem
import com.snv.ottplayer.ott.model.VodResizeMode
import com.snv.ottplayer.ott.model.VodTrackOption
import com.snv.ottplayer.ott.player.VodPlayerTelemetry
import com.snv.ottplayer.presentation.theme.ScreenOrientationHelper
import com.snv.ottplayer.presentation.theme.SnvOttTheme
import com.snv.ottplayer.presentation.theme.TvRemoteFeedback
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class PlayerSheetModal {
    NONE,
    SOURCES,
    AUDIO,
    SUBTITLES,
    QUALITY,
    EPISODES,
}

class MoviePlayerActivity : ComponentActivity() {
    companion object {
        const val EXTRA_MEDIA_ID = "extra_player_media_id"
        const val EXTRA_EPISODE_ID = "extra_player_episode_id"
        const val EXTRA_TITLE = "extra_player_title"
        const val EXTRA_SUBTITLE = "extra_player_subtitle"
        const val EXTRA_RESUME_MS = "extra_player_resume_ms"
        const val EXTRA_START_FROM_BEGINNING = "extra_player_start_from_beginning"
        const val EXTRA_OPEN_SOURCES_SHEET = "extra_player_open_sources_sheet"
    }

    private val viewModel: MoviePlayerViewModel by viewModels {
        val app = application as OttApplication
        MoviePlayerViewModel.Factory(app, app.container)
    }

    private var mediaId: String = ""
    private var episodeId: String? = null
    private var extraTitle: String = ""
    private var extraSubtitle: String = ""
    private var initialResumeMs: Long = 0L
    private var startFromBeginning: Boolean = false
    private var openSourcesOnStart: Boolean = false
    private var isFullscreenLandscape by mutableStateOf(true)

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        ScreenOrientationHelper.applyPlayerOrientation(this, viewModel.isTvDevice, fullscreenLandscape = true)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        mediaId = intent.getStringExtra(EXTRA_MEDIA_ID).orEmpty()
        episodeId = intent.getStringExtra(EXTRA_EPISODE_ID)
        extraTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        extraSubtitle = intent.getStringExtra(EXTRA_SUBTITLE).orEmpty()
        initialResumeMs = intent.getLongExtra(EXTRA_RESUME_MS, 0L)
        startFromBeginning = intent.getBooleanExtra(EXTRA_START_FROM_BEGINNING, false)
        openSourcesOnStart = intent.getBooleanExtra(EXTRA_OPEN_SOURCES_SHEET, false)

        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            SnvOttTheme {
                val state by viewModel.uiState.collectAsState()
                val telemetry by viewModel.telemetry.collectAsState()
                val keepScreenAwake = (telemetry.isPlaying || telemetry.isBuffering || state.isResolvingSources) && state.fatalError == null

                DisposableEffect(keepScreenAwake) {
                    if (keepScreenAwake) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                    onDispose { }
                }

                MoviePlayerScreenContent(
                    state = state,
                    telemetry = telemetry,
                    isTvDevice = viewModel.isTvDevice,
                    openSourcesOnStart = openSourcesOnStart,
                    onToggleMobileOrientation = {
                        if (!viewModel.isTvDevice) {
                            val nextLandscape = !isFullscreenLandscape
                            isFullscreenLandscape = nextLandscape
                            if (nextLandscape) {
                                ScreenOrientationHelper.applyPlayerOrientation(
                                    this@MoviePlayerActivity,
                                    isTv = false,
                                    fullscreenLandscape = true,
                                )
                            } else {
                                ScreenOrientationHelper.lockPortraitForMobileExit(this@MoviePlayerActivity)
                            }
                        }
                    },
                    onAttachPlayerView = viewModel::attachPlayerView,
                    onTogglePlayPause = { viewModel.playerManager.togglePlayPause() },
                    onToggleMute = { viewModel.playerManager.toggleMute() },
                    onSeekBy = { delta -> viewModel.playerManager.seekBy(delta) },
                    onSeekTo = { pos -> viewModel.playerManager.seekTo(pos) },
                    onSelectManualSource = viewModel::selectManualSource,
                    onSwitchEpisode = viewModel::switchEpisode,
                    onNextEpisode = { viewModel.playNextEpisode() },
                    onLoadSeasonEpisodes = viewModel::loadSeasonInPlayer,
                    onSelectAudioTrack = viewModel::selectAudioTrack,
                    onSelectSubtitleTrack = viewModel::selectSubtitleTrack,
                    onSelectVideoQuality = viewModel::selectVideoQuality,
                    onCycleResizeMode = viewModel::cycleResizeMode,
                    onSetResizeMode = viewModel::setResizeMode,
                    onCyclePlaybackSpeed = viewModel::cyclePlaybackSpeed,
                    onSetPlaybackSpeed = viewModel::setPlaybackSpeed,
                    onRetry = viewModel::retryActiveOrFallback,
                    onRefreshSources = viewModel::refreshSources,
                    onClearBanner = viewModel::clearStatusBanner,
                    onAdjustBrightness = ::adjustScreenBrightness,
                    onExit = { finish() },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.startOrResumePlayback(
            mediaId = mediaId,
            episodeId = episodeId,
            fallbackTitle = extraTitle,
            fallbackSubtitle = extraSubtitle,
            initialResumeMs = initialResumeMs,
            startFromBeginning = startFromBeginning,
        )
    }

    override fun onStop() {
        super.onStop()
        viewModel.onPauseOrStop()
    }

    override fun onDestroy() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        viewModel.onPauseOrStop()
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        TvRemoteFeedback.onActivityDispatchKeyEvent(
            decorView = window?.decorView,
            event = event,
            isTextInputActive = false,
        )
        return super.dispatchKeyEvent(event)
    }

    override fun finish() {
        super.finish()
        applySmoothCloseTransition()
    }

    private fun adjustScreenBrightness(deltaFraction: Float) {
        val attrs = window.attributes
        val current = if (attrs.screenBrightness < 0f) 0.5f else attrs.screenBrightness
        val updated = (current + deltaFraction).coerceIn(0.05f, 1.0f)
        attrs.screenBrightness = updated
        window.attributes = attrs
    }
}

private val CinemaRed = Color(0xFFE50914)

@OptIn(UnstableApi::class)
@Composable
private fun MoviePlayerScreenContent(
    state: MoviePlayerUiState,
    telemetry: VodPlayerTelemetry,
    isTvDevice: Boolean = false,
    openSourcesOnStart: Boolean = false,
    onToggleMobileOrientation: () -> Unit = {},
    onAttachPlayerView: (PlayerView?) -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleMute: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onSelectManualSource: (Int) -> Unit,
    onSwitchEpisode: (EpisodeItem) -> Unit,
    onNextEpisode: () -> Unit,
    onLoadSeasonEpisodes: (Int) -> Unit,
    onSelectAudioTrack: (VodTrackOption) -> Unit,
    onSelectSubtitleTrack: (VodTrackOption?) -> Unit,
    onSelectVideoQuality: (VodTrackOption?) -> Unit,
    onCycleResizeMode: () -> Unit,
    onSetResizeMode: (VodResizeMode) -> Unit,
    onCyclePlaybackSpeed: () -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onRetry: () -> Unit,
    onRefreshSources: () -> Unit,
    onClearBanner: () -> Unit,
    onAdjustBrightness: (Float) -> Unit,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var activeModal by remember { mutableStateOf(PlayerSheetModal.NONE) }
    var gestureBadgeText by remember { mutableStateOf<String?>(null) }
    var gestureBadgeTimestamp by remember { mutableLongStateOf(0L) }
    var interactionTick by remember { mutableLongStateOf(0L) }
    var dragAccumulatedY by remember { mutableFloatStateOf(0f) }
    var handledInitialSourcesOpen by remember { mutableStateOf(false) }

    LaunchedEffect(openSourcesOnStart, state.rankedStreams.size) {
        if (openSourcesOnStart && !handledInitialSourcesOpen && state.rankedStreams.isNotEmpty()) {
            handledInitialSourcesOpen = true
            activeModal = PlayerSheetModal.SOURCES
            controlsVisible = true
        }
    }

    val playPauseFocus = remember { FocusRequester() }
    val isStage1Splash = state.isResolvingSources && state.rankedStreams.isEmpty() && state.fatalError == null
    val isLoadingCenter = state.isResolvingSources || (telemetry.isBuffering && state.fatalError == null)
    val compactProvider = state.activeStream?.source?.providerName
        ?.let { MoviePlayerViewModel.compactProviderName(it) }
        .orEmpty()
        .ifBlank { "Stream" }
    val loadingStatusLine = when {
        state.isResolvingSources -> state.searchingSourceLabel.ifBlank { state.statusBanner ?: "Searching sources..." }
        !telemetry.hasFirstFrame -> "Connecting to $compactProvider..."
        telemetry.usingSoftwareDecoder -> "Buffering ${telemetry.bufferingPercent}% · SW"
        else -> "Buffering ${telemetry.bufferingPercent}%..."
    }

    LaunchedEffect(controlsVisible, interactionTick, activeModal, isLoadingCenter, isLocked) {
        if (controlsVisible && activeModal == PlayerSheetModal.NONE && !isLoadingCenter) {
            delay(if (isLocked) 2_500L else 4_200L)
            controlsVisible = false
        }
    }

    LaunchedEffect(state.statusBanner) {
        if (state.statusBanner != null) {
            delay(2_400L)
            onClearBanner()
        }
    }

    LaunchedEffect(gestureBadgeTimestamp) {
        if (gestureBadgeText != null) {
            delay(1_000L)
            gestureBadgeText = null
        }
    }

    BackHandler {
        when {
            activeModal != PlayerSheetModal.NONE -> activeModal = PlayerSheetModal.NONE
            isLocked -> isLocked = false
            controlsVisible -> controlsVisible = false
            else -> onExit()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { ev ->
                val native = ev.nativeKeyEvent
                if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                if (activeModal != PlayerSheetModal.NONE || isLocked || state.fatalError != null) return@onPreviewKeyEvent false
                interactionTick = System.currentTimeMillis()
                when {
                    native.keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                        native.keyCode == KeyEvent.KEYCODE_MEDIA_REWIND ||
                        native.keyCode == KeyEvent.KEYCODE_J ||
                        native.keyCode == KeyEvent.KEYCODE_LEFT_BRACKET
                        -> {
                        onSeekBy(-10_000L)
                        gestureBadgeText = "-10s"
                        gestureBadgeTimestamp = System.currentTimeMillis()
                        controlsVisible = true
                        true
                    }
                    native.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
                        native.keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD ||
                        native.keyCode == KeyEvent.KEYCODE_L ||
                        native.keyCode == KeyEvent.KEYCODE_RIGHT_BRACKET
                        -> {
                        onSeekBy(10_000L)
                        gestureBadgeText = "+10s"
                        gestureBadgeTimestamp = System.currentTimeMillis()
                        controlsVisible = true
                        true
                    }
                    TvRemoteFeedback.isPlayPauseKey(native.keyCode) -> {
                        val playing = !telemetry.isPlaying
                        onTogglePlayPause()
                        gestureBadgeText = if (playing) "Play" else "Paused"
                        gestureBadgeTimestamp = System.currentTimeMillis()
                        controlsVisible = true
                        true
                    }
                    TvRemoteFeedback.isConfirmKey(native.keyCode) -> {
                        if (!controlsVisible) {
                            onTogglePlayPause()
                            controlsVisible = true
                            true
                        } else {
                            false
                        }
                    }
                    native.keyCode == KeyEvent.KEYCODE_M || native.keyCode == KeyEvent.KEYCODE_VOLUME_MUTE -> {
                        onToggleMute()
                        gestureBadgeText = if (telemetry.isMuted) "Unmuted" else "Muted"
                        gestureBadgeTimestamp = System.currentTimeMillis()
                        controlsVisible = true
                        true
                    }
                    native.keyCode == KeyEvent.KEYCODE_MEDIA_NEXT || native.keyCode == KeyEvent.KEYCODE_N -> {
                        if (state.isSeriesContent) {
                            onNextEpisode()
                            controlsVisible = true
                            true
                        } else {
                            false
                        }
                    }
                    native.keyCode == KeyEvent.KEYCODE_CAPTIONS -> {
                        activeModal = PlayerSheetModal.SUBTITLES
                        true
                    }
                    native.keyCode == KeyEvent.KEYCODE_A -> {
                        activeModal = PlayerSheetModal.AUDIO
                        true
                    }
                    native.keyCode == KeyEvent.KEYCODE_MENU ||
                        native.keyCode == KeyEvent.KEYCODE_SETTINGS ||
                        native.keyCode == KeyEvent.KEYCODE_S
                        -> {
                        activeModal = PlayerSheetModal.SOURCES
                        true
                    }
                    TvRemoteFeedback.isBackKey(native.keyCode) -> {
                        if (controlsVisible) {
                            controlsVisible = false
                        } else {
                            onExit()
                        }
                        true
                    }
                    native.keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                        native.keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
                        native.keyCode == KeyEvent.KEYCODE_I ||
                        native.keyCode == KeyEvent.KEYCODE_INFO
                        -> {
                        controlsVisible = true
                        runCatching { playPauseFocus.requestFocus() }
                        false
                    }
                    else -> false
                }
            },
    ) {
        val totalWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val totalHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    keepScreenOn = true
                }.also { view ->
                    onAttachPlayerView(view)
                }
            },
            update = { view -> onAttachPlayerView(view) },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(totalWidthPx, isLocked) {
                    detectTapGestures(
                        onTap = {
                            controlsVisible = !controlsVisible
                            interactionTick = System.currentTimeMillis()
                        },
                        onDoubleTap = { offset ->
                            if (isLocked) return@detectTapGestures
                            val isLeft = offset.x < totalWidthPx * 0.45f
                            val delta = if (isLeft) -10_000L else 10_000L
                            onSeekBy(delta)
                            gestureBadgeText = if (isLeft) "-10s" else "+10s"
                            gestureBadgeTimestamp = System.currentTimeMillis()
                            interactionTick = System.currentTimeMillis()
                        },
                    )
                }
                .pointerInput(totalWidthPx, totalHeightPx, isLocked) {
                    detectDragGestures(
                        onDragStart = { dragAccumulatedY = 0f },
                        onDrag = { change, dragAmount ->
                            if (isLocked) return@detectDragGestures
                            change.consume()
                            val isLeftHalf = change.position.x < totalWidthPx / 2f
                            val normalizedDelta = -dragAmount.y / totalHeightPx
                            if (isLeftHalf) {
                                onAdjustBrightness(normalizedDelta * 1.4f)
                                gestureBadgeText = "Brightness"
                                gestureBadgeTimestamp = System.currentTimeMillis()
                            } else {
                                dragAccumulatedY += -dragAmount.y
                                val stepPx = (totalHeightPx / 18f).coerceAtLeast(18f)
                                if (kotlin.math.abs(dragAccumulatedY) >= stepPx) {
                                    val dir = if (dragAccumulatedY > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
                                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, 0)
                                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                    val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                    val pct = ((curVol * 100f) / maxVol).roundToInt()
                                    gestureBadgeText = "Volume $pct%"
                                    gestureBadgeTimestamp = System.currentTimeMillis()
                                    dragAccumulatedY = 0f
                                }
                            }
                        },
                    )
                },
        )

        DisposableEffect(Unit) {
            onDispose { onAttachPlayerView(null) }
        }

        // Stage 1: Backdrop + Centered Marquee Logo + Compact Source Search (matches Reference Image 2)
        AnimatedVisibility(
            visible = isStage1Splash,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(240)),
            modifier = Modifier.fillMaxSize(),
        ) {
            StagePreloadBackdropOverlay(
                state = state,
                imageLoader = imageLoader,
                onExit = onExit,
            )
        }

        // Single center loader ONLY when HUD is hidden during connecting/buffering
        if (!isStage1Splash && isLoadingCenter && !controlsVisible && state.fatalError == null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.align(Alignment.Center),
            ) {
                CircularProgressIndicator(
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.18f),
                    strokeWidth = 3.dp,
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier.size(34.dp),
                )
                Text(
                    text = loadingStatusLine,
                    color = Color.White.copy(alpha = 0.90f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Compact Gesture / Track Feedback Pill
        AnimatedVisibility(
            visible = gestureBadgeText != null || state.statusBanner != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp),
        ) {
            Surface(
                color = Color(0xDC111216),
                shape = CircleShape,
                border = BorderStroke(1.dp, OttStudioPalette.BorderStrong),
                shadowElevation = 0.dp,
            ) {
                Text(
                    text = gestureBadgeText ?: state.statusBanner.orEmpty(),
                    color = OttStudioPalette.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }

        // Compact Spatial Glass Playback Error Card
        if (state.fatalError != null) {
            OttCompactErrorCard(
                title = "Playback Issue",
                message = state.fatalError,
                details = state.errorDetails.asReversed(),
                primaryLabel = "Retry",
                onPrimaryClick = onRetry,
                secondaryLabel = "Sources",
                onSecondaryClick = { activeModal = PlayerSheetModal.SOURCES },
                onDismiss = onExit,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(20.dp)
                    .fillMaxWidth(0.90f),
            )
        }

        // Lock Overlay Chip when locked
        AnimatedVisibility(
            visible = isLocked && controlsVisible && state.fatalError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(16.dp),
        ) {
            CompactHudIconBtn(
                icon = Icons.Outlined.Lock,
                contentDescription = "Unlock screen",
                size = 38,
                onClick = { isLocked = false },
            )
        }

        // Stage 2: Exact Clean Cinema HUD matching Reference Image 1 (hidden during Stage 1 splash, lock, or sheet overlays)
        AnimatedVisibility(
            visible = !isStage1Splash && controlsVisible && !isLocked && activeModal == PlayerSheetModal.NONE && state.fatalError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0x9E000000),
                            0.24f to Color(0x00000000),
                            0.74f to Color(0x00000000),
                            1f to Color(0xB8000000),
                        ),
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .displayCutoutPadding()
                    .padding(horizontal = 24.dp, vertical = 14.dp),
            ) {
                // Top Bar: Circular Translucent Back Arrow + Bold Movie/Series Title + Episode Line (Reference Layout)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                ) {
                    CompactHudIconBtn(
                        icon = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        size = 38,
                        transparentBg = false,
                        onClick = onExit,
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = state.title,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (state.subtitle.isNotBlank()) {
                            Text(
                                text = state.subtitle,
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (!isTvDevice) {
                        CompactHudIconBtn(
                            icon = Icons.Outlined.ScreenRotation,
                            contentDescription = "Rotate screen",
                            size = 34,
                            transparentBg = true,
                            onClick = {
                                interactionTick = System.currentTimeMillis()
                                onToggleMobileOrientation()
                            },
                        )
                    }
                }

                // Mid-left Lock Toggle + Optional Skip Recap Pill matching Reference Image 2
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 4.dp, bottom = 78.dp),
                ) {
                    CompactHudIconBtn(
                        icon = Icons.Outlined.LockOpen,
                        contentDescription = "Lock screen",
                        size = 34,
                        transparentBg = true,
                        onClick = { isLocked = true },
                    )
                    if (state.isSeriesContent && telemetry.positionMs in 1_000L..180_000L) {
                        val skipInteraction = remember { MutableInteractionSource() }
                        val skipFocused by skipInteraction.collectIsFocusedAsState()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xB8181A22))
                                .border(
                                    width = if (skipFocused) 2.dp else 1.dp,
                                    color = if (skipFocused) Color.White else Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .focusable(interactionSource = skipInteraction)
                                .clickable(
                                    interactionSource = skipInteraction,
                                    indication = null,
                                ) {
                                    interactionTick = System.currentTimeMillis()
                                    onSeekBy(85_000L)
                                    gestureBadgeText = "Skipped Recap"
                                    gestureBadgeTimestamp = System.currentTimeMillis()
                                }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SkipNext,
                                contentDescription = "Skip Recap",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Skip Recap",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                // Clean Center Transport Row: -10s | Spinner or Large Play/Pause | +10s + "Connecting to..."
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(42.dp),
                    ) {
                        CompactHudIconBtn(
                            icon = Icons.Outlined.Replay10,
                            contentDescription = "Rewind 10s",
                            size = 44,
                            transparentBg = true,
                            onClick = {
                                interactionTick = System.currentTimeMillis()
                                onSeekBy(-10_000L)
                            },
                        )
                        if (isLoadingCenter) {
                            CircularProgressIndicator(
                                color = Color.White,
                                trackColor = Color.White.copy(alpha = 0.16f),
                                strokeWidth = 3.2.dp,
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier
                                    .size(38.dp)
                                    .focusRequester(playPauseFocus),
                            )
                        } else {
                            val playInteraction = remember { MutableInteractionSource() }
                            val playFocused by playInteraction.collectIsFocusedAsState()
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(CircleShape)
                                    .background(if (playFocused) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                                    .border(
                                        width = if (playFocused) 2.dp else 0.dp,
                                        color = if (playFocused) Color.White else Color.Transparent,
                                        shape = CircleShape,
                                    )
                                    .focusRequester(playPauseFocus)
                                    .focusable(interactionSource = playInteraction)
                                    .clickable(
                                        interactionSource = playInteraction,
                                        indication = null,
                                    ) {
                                        interactionTick = System.currentTimeMillis()
                                        onTogglePlayPause()
                                    },
                            ) {
                                Icon(
                                    imageVector = if (telemetry.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (telemetry.isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(46.dp),
                                )
                            }
                        }
                        CompactHudIconBtn(
                            icon = Icons.Outlined.Forward10,
                            contentDescription = "Forward 10s",
                            size = 44,
                            transparentBg = true,
                            onClick = {
                                interactionTick = System.currentTimeMillis()
                                onSeekBy(10_000L)
                            },
                        )
                    }
                    if (isLoadingCenter) {
                        Text(
                            text = loadingStatusLine,
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Isolated Scrubber + Compact Bottom Controls Row (matches Reference Image 1)
                PlayerBottomScrubberBar(
                    telemetry = telemetry,
                    state = state,
                    onInteraction = { interactionTick = System.currentTimeMillis() },
                    onSeekBy = onSeekBy,
                    onSeekTo = onSeekTo,
                    onTogglePlayPause = onTogglePlayPause,
                    onNextEpisode = onNextEpisode,
                    onToggleMute = onToggleMute,
                    onCycleResizeMode = onCycleResizeMode,
                    onOpenModal = { modal -> activeModal = modal },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                )
            }
        }

        // Translucent Overlay Sheets: Sources / Audio / Subtitles / Quality / Episodes
        when (activeModal) {
            PlayerSheetModal.NONE -> Unit
            PlayerSheetModal.SOURCES -> {
                FullscreenSourcesOverlay(
                    title = state.title,
                    streams = state.rankedStreams,
                    activeIndex = state.activeSourceIndex,
                    errorDetails = state.errorDetails,
                    isRefreshing = state.isResolvingSources,
                    onRefreshStreams = onRefreshSources,
                    onSelectStream = { idx ->
                        onSelectManualSource(idx)
                        activeModal = PlayerSheetModal.NONE
                    },
                    onDismiss = { activeModal = PlayerSheetModal.NONE },
                )
            }
            PlayerSheetModal.AUDIO -> {
                TranslucentAudioOverlay(
                    title = state.title,
                    audioTracks = telemetry.audioTracks,
                    rankedStreams = state.rankedStreams,
                    activeSourceIndex = state.activeSourceIndex,
                    onSelectAudioTrack = { track ->
                        onSelectAudioTrack(track)
                        activeModal = PlayerSheetModal.NONE
                    },
                    onSelectStream = { idx ->
                        onSelectManualSource(idx)
                        activeModal = PlayerSheetModal.NONE
                    },
                    onDismiss = { activeModal = PlayerSheetModal.NONE },
                )
            }
            PlayerSheetModal.SUBTITLES -> {
                TranslucentSubtitlesOverlay(
                    title = state.title,
                    subtitleTracks = telemetry.subtitleTracks,
                    onSelectSubtitleTrack = { track ->
                        onSelectSubtitleTrack(track)
                        activeModal = PlayerSheetModal.NONE
                    },
                    onDismiss = { activeModal = PlayerSheetModal.NONE },
                )
            }
            PlayerSheetModal.QUALITY -> {
                TranslucentSettingsOverlay(
                    telemetry = telemetry,
                    streamsCount = state.rankedStreams.size,
                    activeProviderName = compactProvider,
                    onSelectVideoQuality = { opt ->
                        onSelectVideoQuality(opt)
                        activeModal = PlayerSheetModal.NONE
                    },
                    onSelectSubtitleTrack = { track ->
                        onSelectSubtitleTrack(track)
                        activeModal = PlayerSheetModal.NONE
                    },
                    onSelectAudioTrack = { track ->
                        onSelectAudioTrack(track)
                        activeModal = PlayerSheetModal.NONE
                    },
                    onSelectStream = { idx ->
                        onSelectManualSource(idx)
                        activeModal = PlayerSheetModal.NONE
                    },
                    rankedStreams = state.rankedStreams,
                    activeSourceIndex = state.activeSourceIndex,
                    onSetPlaybackSpeed = onSetPlaybackSpeed,
                    onSetResizeMode = onSetResizeMode,
                    onOpenSources = { activeModal = PlayerSheetModal.SOURCES },
                    onDismiss = { activeModal = PlayerSheetModal.NONE },
                )
            }
            PlayerSheetModal.EPISODES -> {
                TranslucentEpisodesOverlay(
                    title = state.title,
                    backdropUrl = state.backdropUrl,
                    seasonNumbers = state.seasonNumbers,
                    episodes = state.episodes,
                    activeEpisodeId = state.activeEpisodeId,
                    isLoadingSeason = state.isLoadingSeasonEpisodes,
                    onLoadSeason = onLoadSeasonEpisodes,
                    onSelectEpisode = { ep ->
                        onSwitchEpisode(ep)
                        activeModal = PlayerSheetModal.NONE
                    },
                    onDismiss = { activeModal = PlayerSheetModal.NONE },
                )
            }
        }
    }
}

@Composable
private fun PlayerBottomScrubberBar(
    telemetry: VodPlayerTelemetry,
    state: MoviePlayerUiState,
    onInteraction: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onNextEpisode: () -> Unit,
    onToggleMute: () -> Unit,
    onCycleResizeMode: () -> Unit,
    onOpenModal: (PlayerSheetModal) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier,
    ) {
        val dur = telemetry.durationMs.coerceAtLeast(1L)
        val playerPos = telemetry.positionMs.coerceIn(0L, dur)
        val bufferedFraction = (telemetry.bufferedPositionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        var isScrubbing by remember { mutableStateOf(false) }
        var scrubFraction by remember { mutableFloatStateOf(0f) }
        val sliderFraction = if (isScrubbing) {
            scrubFraction
        } else {
            (playerPos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        }
        val displayPos = if (isScrubbing) {
            (scrubFraction * dur).toLong().coerceIn(0L, dur)
        } else {
            playerPos
        }

        OttDualBufferSeekBar(
            progressFraction = sliderFraction,
            bufferedFraction = maxOf(sliderFraction, bufferedFraction),
            durationMs = telemetry.durationMs,
            displayPosMs = displayPos,
            isScrubbing = isScrubbing,
            onScrubStart = { frac ->
                onInteraction()
                isScrubbing = true
                scrubFraction = frac
            },
            onScrubChange = { frac ->
                onInteraction()
                scrubFraction = frac
            },
            onScrubCommit = { frac ->
                onInteraction()
                val targetMs = (frac * dur).toLong().coerceIn(0L, dur)
                isScrubbing = false
                onSeekTo(targetMs)
            },
            onScrubCancel = {
                isScrubbing = false
            },
            onSeekStep = { deltaMs ->
                onInteraction()
                onSeekBy(deltaMs)
            },
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            // Bottom-Left: Mute/Speaker + Next Episode (or Play/Pause for Movies) + Timestamp
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                CompactHudIconBtn(
                    icon = if (telemetry.isMuted) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp,
                    contentDescription = if (telemetry.isMuted) "Unmute" else "Mute",
                    size = 32,
                    transparentBg = true,
                    onClick = {
                        onInteraction()
                        onToggleMute()
                    },
                )
                val hasNextEpisode = remember(state.episodes, state.activeEpisodeId) {
                    val idx = state.episodes.indexOfFirst { it.id == state.activeEpisodeId }
                    idx >= 0 && idx + 1 < state.episodes.size
                }
                if (state.isSeriesContent && hasNextEpisode) {
                    CompactHudIconBtn(
                        icon = Icons.Outlined.SkipNext,
                        contentDescription = "Next Episode",
                        size = 32,
                        transparentBg = true,
                        onClick = {
                            onInteraction()
                            onNextEpisode()
                        },
                    )
                } else {
                    CompactHudIconBtn(
                        icon = if (telemetry.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = if (telemetry.isPlaying) "Pause" else "Play",
                        size = 32,
                        transparentBg = true,
                        onClick = {
                            onInteraction()
                            onTogglePlayPause()
                        },
                    )
                }
                Text(
                    text = "${formatDurationMs(displayPos)} / ${formatDurationMs(telemetry.durationMs)}",
                    color = Color.White.copy(alpha = 0.90f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Bottom-Center: Clean "Episodes" button for Series & Anime
            if (state.isSeriesContent || state.episodes.isNotEmpty()) {
                val epInteraction = remember { MutableInteractionSource() }
                val epFocused by epInteraction.collectIsFocusedAsState()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (epFocused) Color.White.copy(alpha = 0.20f) else Color.Transparent)
                        .border(
                            width = if (epFocused) 1.5.dp else 0.dp,
                            color = if (epFocused) Color.White else Color.Transparent,
                            shape = RoundedCornerShape(8.dp),
                        )
                        .focusable(interactionSource = epInteraction)
                        .clickable(
                            interactionSource = epInteraction,
                            indication = null,
                        ) { onOpenModal(PlayerSheetModal.EPISODES) }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VideoLibrary,
                        contentDescription = "Episodes",
                        tint = Color.White,
                        modifier = Modifier.size(17.dp),
                    )
                    Text(
                        text = "Episodes",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }

            // Bottom-Right: Sources (Cloud) + Audio + CC + Aspect + Settings (safe scroll guard so right icons never clip)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                CompactHudIconBtn(
                    icon = Icons.Outlined.CloudQueue,
                    contentDescription = "Sources",
                    size = 32,
                    transparentBg = true,
                    onClick = { onOpenModal(PlayerSheetModal.SOURCES) },
                )
                CompactHudIconBtn(
                    icon = Icons.Outlined.Audiotrack,
                    contentDescription = "Audio & Language",
                    size = 32,
                    transparentBg = true,
                    onClick = { onOpenModal(PlayerSheetModal.AUDIO) },
                )
                CompactHudIconBtn(
                    icon = Icons.Outlined.ClosedCaption,
                    contentDescription = "Subtitles",
                    size = 32,
                    transparentBg = true,
                    onClick = { onOpenModal(PlayerSheetModal.SUBTITLES) },
                )
                CompactHudIconBtn(
                    icon = Icons.Outlined.AspectRatio,
                    contentDescription = "Screen Fit (${telemetry.resizeMode.label})",
                    size = 32,
                    transparentBg = true,
                    onClick = {
                        onInteraction()
                        onCycleResizeMode()
                    },
                )
                CompactHudIconBtn(
                    icon = Icons.Outlined.Settings,
                    contentDescription = "Quality & Settings",
                    size = 32,
                    transparentBg = true,
                    onClick = { onOpenModal(PlayerSheetModal.QUALITY) },
                )
            }
        }
    }
}

@Composable
private fun OttDualBufferSeekBar(
    progressFraction: Float,
    bufferedFraction: Float,
    durationMs: Long,
    displayPosMs: Long,
    isScrubbing: Boolean,
    onScrubStart: (Float) -> Unit,
    onScrubChange: (Float) -> Unit,
    onScrubCommit: (Float) -> Unit,
    onScrubCancel: () -> Unit,
    onSeekStep: (Long) -> Unit,
) {
    var widthPx by remember { mutableIntStateOf(1) }
    var focused by remember { mutableStateOf(false) }
    var activeFraction by remember { mutableFloatStateOf(progressFraction.coerceIn(0f, 1f)) }
    val latestOnStart by rememberUpdatedState(onScrubStart)
    val latestOnChange by rememberUpdatedState(onScrubChange)
    val latestOnCommit by rememberUpdatedState(onScrubCommit)
    val latestOnCancel by rememberUpdatedState(onScrubCancel)

    val displayedPct = progressFraction.coerceIn(0f, 1f)
    val bufferedPct = bufferedFraction.coerceIn(displayedPct, 1f)
    val barHeight = if (isScrubbing || focused) 5.5.dp else 3.5.dp
    val thumbSize = if (isScrubbing || focused) 15.dp else 12.dp

    Column(modifier = Modifier.fillMaxWidth()) {
        if (isScrubbing && durationMs > 0L) {
            Box(
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xD9101218))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Text(
                    text = formatDurationMs(displayPosMs),
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .clip(RoundedCornerShape(8.dp))
                .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
                .onFocusChanged { focused = it.isFocused }
                .border(
                    width = if (focused) 1.5.dp else 0.dp,
                    color = if (focused) Color.White.copy(alpha = 0.72f) else Color.Transparent,
                    shape = RoundedCornerShape(8.dp),
                )
                .focusable()
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown) {
                        when (ev.key) {
                            Key.DirectionLeft -> {
                                onSeekStep(-10_000L)
                                true
                            }
                            Key.DirectionRight -> {
                                onSeekStep(10_000L)
                                true
                            }
                            else -> false
                        }
                    } else {
                        false
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val tapped = (offset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                        activeFraction = tapped
                        latestOnCommit(tapped)
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            val frac = (startOffset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                            activeFraction = frac
                            latestOnStart(frac)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val frac = (change.position.x / widthPx.toFloat()).coerceIn(0f, 1f)
                            activeFraction = frac
                            latestOnChange(frac)
                        },
                        onDragEnd = {
                            latestOnCommit(activeFraction)
                        },
                        onDragCancel = {
                            latestOnCancel()
                        },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            // Dual-buffer progress track: semi-transparent base -> buffered chunks -> solid white playhead
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.24f)),
            ) {
                if (bufferedPct > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(bufferedPct)
                            .background(Color.White.copy(alpha = 0.45f)),
                    )
                }
                if (displayedPct > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(displayedPct)
                            .background(Color.White),
                    )
                }
            }

            // Crisp white circular thumb
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (displayedPct > 0.008f) {
                    Spacer(Modifier.weight(displayedPct.coerceAtMost(0.992f)))
                }
                Box(
                    modifier = Modifier
                        .size(thumbSize)
                        .clip(CircleShape)
                        .background(Color.White),
                )
                val remaining = (1f - displayedPct).coerceAtLeast(0.001f)
                if (displayedPct < 0.992f) {
                    Spacer(Modifier.weight(remaining))
                }
            }
        }
    }
}

@Composable
private fun PlayerPopoverScaffold(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.BottomEnd,
    cardMaxWidth: androidx.compose.ui.unit.Dp = 336.dp,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0x6E000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .displayCutoutPadding()
            .padding(horizontal = 24.dp, vertical = 18.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = alignment,
        ) {
            val resolvedMaxWidth = minOf(cardMaxWidth, (maxWidth - 8.dp).coerceAtLeast(260.dp))
            val resolvedMaxHeight = (maxHeight * 0.86f).coerceIn(220.dp, 460.dp)
            Box(
                modifier = Modifier
                    .widthIn(min = 260.dp, max = resolvedMaxWidth)
                    .heightIn(max = resolvedMaxHeight)
                    .clip(RoundedCornerShape(18.dp))
                    .background(OttStudioPalette.GlassFillBrush)
                    .border(1.dp, OttStudioPalette.SpecularRimBrush, RoundedCornerShape(18.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 8.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun PopoverHeaderBar(
    title: String,
    subtitle: String = "",
    onBack: (() -> Unit)? = null,
    trailingActionLabel: String? = null,
    onTrailingAction: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        if (onBack != null) {
            CompactHudIconBtn(
                icon = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "Back",
                size = 30,
                transparentBg = true,
                onClick = onBack,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.56f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!trailingActionLabel.isNullOrBlank() && onTrailingAction != null) {
            CompactHudIconBtn(
                icon = Icons.Outlined.Refresh,
                contentDescription = trailingActionLabel,
                size = 30,
                transparentBg = true,
                onClick = onTrailingAction,
            )
        }
        CompactHudIconBtn(
            icon = Icons.Outlined.Close,
            contentDescription = "Close",
            size = 30,
            transparentBg = true,
            onClick = onDismiss,
        )
    }
}

@Composable
private fun PopoverMenuRow(
    label: String,
    valueText: String = "",
    icon: ImageVector? = null,
    selected: Boolean = false,
    showChevron: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    selected -> Color.White.copy(alpha = 0.11f)
                    focused -> Color.White.copy(alpha = 0.15f)
                    else -> Color.Transparent
                },
            )
            .border(
                width = if (focused) 1.5.dp else 0.dp,
                color = if (focused) Color.White else Color.Transparent,
                shape = RoundedCornerShape(10.dp),
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 11.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.90f),
                modifier = Modifier.size(19.dp),
            )
        }
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (valueText.isNotBlank()) {
            Text(
                text = valueText,
                color = OttStudioPalette.TextSecondary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 118.dp),
            )
        }
        when {
            selected -> Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "Selected",
                tint = Color.White,
                modifier = Modifier.size(17.dp),
            )
            showChevron -> Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.56f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun FullscreenSourcesOverlay(
    title: String,
    streams: List<com.snv.ottplayer.ott.model.ResolvedMediaStream>,
    activeIndex: Int,
    errorDetails: List<String>,
    isRefreshing: Boolean,
    onRefreshStreams: () -> Unit,
    onSelectStream: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val languageTabs = remember(streams) {
        val detected = streams.flatMap { it.languages }.distinct().sorted()
        listOf("All") + detected
    }
    var selectedLanguage by remember(streams) { mutableStateOf("All") }
    val providerGroups = remember(streams) {
        val counts = linkedMapOf<String, Int>()
        streams.forEach { st ->
            val rootProvider = st.source.providerName.substringBefore(" · ").trim().ifBlank { st.source.providerName }
            counts[rootProvider] = (counts[rootProvider] ?: 0) + 1
        }
        listOf("All" to streams.size) + counts.entries.map { it.key to it.value }
    }
    var selectedProvider by remember(streams) { mutableStateOf("All") }

    val indexedFiltered = remember(streams, selectedLanguage, selectedProvider) {
        streams.mapIndexedNotNull { idx, st ->
            val rootProvider = st.source.providerName.substringBefore(" · ").trim().ifBlank { st.source.providerName }
            val matchLang = selectedLanguage == "All" || st.languages.any { it.equals(selectedLanguage, true) }
            val matchProv = selectedProvider == "All" || rootProvider.equals(selectedProvider, true)
            if (matchLang && matchProv) idx to st else null
        }
    }

    PlayerPopoverScaffold(
        onDismiss = onDismiss,
        alignment = Alignment.BottomEnd,
        cardMaxWidth = 440.dp,
    ) {
        PopoverHeaderBar(
            title = if (isRefreshing) "Refreshing sources..." else "Sources (${streams.size})",
            subtitle = title,
            trailingActionLabel = "Refresh streams",
            onTrailingAction = { if (!isRefreshing) onRefreshStreams() },
            onDismiss = onDismiss,
        )

        if (languageTabs.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(languageTabs, key = { "sl_$it" }) { lang ->
                    val active = selectedLanguage == lang
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) Color.White else Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = if (active) 0.8f else 0.12f), CircleShape)
                            .clickable { selectedLanguage = lang }
                            .padding(horizontal = 11.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = lang,
                            color = if (active) Color.Black else Color.White.copy(alpha = 0.88f),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (providerGroups.size > 2) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(providerGroups, key = { "sp_${it.first}" }) { (prov, count) ->
                    val active = selectedProvider == prov
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f))
                            .border(1.dp, Color.White.copy(alpha = if (active) 0.45f else 0.10f), RoundedCornerShape(8.dp))
                            .clickable { selectedProvider = prov }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "$prov · $count",
                            color = Color.White.copy(alpha = if (active) 1f else 0.72f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (streams.isEmpty()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Text(
                    text = if (isRefreshing) "Scanning sources..." else "No playable streams resolved yet",
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                errorDetails.distinct().take(3).forEach { reason ->
                    Text(
                        text = "• $reason",
                        color = OttStudioPalette.TextMuted,
                        fontSize = 11.5.sp,
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(indexedFiltered, key = { (idx, st) -> "src_${idx}_${st.resolvedUrl}" }) { (idx, stream) ->
                    CompactSourceRow(
                        stream = stream,
                        isPlaying = idx == activeIndex,
                        onClick = { onSelectStream(idx) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactSourceRow(
    stream: com.snv.ottplayer.ott.model.ResolvedMediaStream,
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    isPlaying -> Color.White.copy(alpha = 0.12f)
                    focused -> Color.White.copy(alpha = 0.16f)
                    else -> Color.Transparent
                },
            )
            .border(
                width = if (focused) 1.5.dp else 0.dp,
                color = if (focused) Color.White else Color.Transparent,
                shape = RoundedCornerShape(10.dp),
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = stream.source.providerName,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = if (isPlaying) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildList {
                add(stream.qualityLabel)
                if (stream.sizeLabel.isNotBlank()) add(stream.sizeLabel)
                if (stream.languages.isNotEmpty()) add(stream.languages.joinToString(", "))
                val tag = stream.codecTags.firstOrNull()
                if (!tag.isNullOrBlank()) add(tag)
            }.joinToString(" · ")
            Text(
                text = meta.ifBlank { stream.statusNote },
                color = Color.White.copy(alpha = 0.58f),
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (isPlaying) Color.White else Color.White.copy(alpha = 0.10f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(
                text = if (isPlaying) "Playing" else stream.qualityLabel,
                color = if (isPlaying) Color.Black else Color.White.copy(alpha = 0.90f),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun TranslucentSubtitlesOverlay(
    title: String,
    subtitleTracks: List<VodTrackOption>,
    onSelectSubtitleTrack: (VodTrackOption?) -> Unit,
    onDismiss: () -> Unit,
) {
    val groupedByLang = remember(subtitleTracks) {
        val groups = linkedMapOf<String, MutableList<VodTrackOption>>()
        subtitleTracks.forEach { t ->
            val key = t.label.substringBefore(" (").ifBlank { "Other" }
            groups.getOrPut(key) { mutableListOf() }.add(t)
        }
        groups
    }
    var drilledLang by remember(subtitleTracks) { mutableStateOf<String?>(null) }

    PlayerPopoverScaffold(
        onDismiss = onDismiss,
        alignment = Alignment.BottomEnd,
        cardMaxWidth = 328.dp,
    ) {
        PopoverHeaderBar(
            title = drilledLang ?: "Subtitles",
            subtitle = if (drilledLang == null) title else "Choose track",
            onBack = if (drilledLang != null) { { drilledLang = null } } else null,
            onDismiss = onDismiss,
        )
        val activeLang = drilledLang
        if (activeLang != null) {
            val tracks = groupedByLang[activeLang].orEmpty()
            LazyColumn {
                items(tracks, key = { it.id }) { track ->
                    PopoverMenuRow(
                        label = track.label,
                        valueText = track.detail.ifBlank { track.language.uppercase(java.util.Locale.US) },
                        icon = Icons.Outlined.ClosedCaption,
                        selected = track.isSelected,
                        onClick = { onSelectSubtitleTrack(track) },
                    )
                }
            }
        } else {
            LazyColumn {
                item(key = "sub_off") {
                    PopoverMenuRow(
                        label = "Off",
                        icon = Icons.Outlined.ClosedCaption,
                        selected = subtitleTracks.none { it.isSelected },
                        onClick = { onSelectSubtitleTrack(null) },
                    )
                }
                if (groupedByLang.isEmpty()) {
                    item(key = "sub_empty") {
                        Text(
                            text = "No subtitles available in this stream",
                            color = Color.White.copy(alpha = 0.56f),
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                } else {
                    items(groupedByLang.keys.toList(), key = { "sub_l_$it" }) { lang ->
                        val tracks = groupedByLang[lang].orEmpty()
                        val hasSelected = tracks.any { it.isSelected }
                        PopoverMenuRow(
                            label = lang,
                            valueText = if (tracks.size > 1) "${tracks.size} tracks" else "",
                            icon = Icons.Outlined.ClosedCaption,
                            selected = hasSelected && tracks.size == 1,
                            showChevron = tracks.size > 1,
                            onClick = {
                                if (tracks.size == 1) {
                                    onSelectSubtitleTrack(tracks.first())
                                } else {
                                    drilledLang = lang
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TranslucentAudioOverlay(
    title: String,
    audioTracks: List<VodTrackOption>,
    rankedStreams: List<com.snv.ottplayer.ott.model.ResolvedMediaStream>,
    activeSourceIndex: Int,
    onSelectAudioTrack: (VodTrackOption) -> Unit,
    onSelectStream: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val indexedStreams = remember(rankedStreams) {
        val list = rankedStreams.mapIndexed { idx, s -> idx to s }
        list.filter { (_, s) -> s.languages.isNotEmpty() }.ifEmpty { list.take(6) }
    }
    PlayerPopoverScaffold(
        onDismiss = onDismiss,
        alignment = Alignment.BottomEnd,
        cardMaxWidth = 340.dp,
    ) {
        PopoverHeaderBar(
            title = "Audio Tracks",
            subtitle = title,
            onDismiss = onDismiss,
        )
        LazyColumn {
            if (audioTracks.isNotEmpty()) {
                item(key = "hdr_emb") {
                    Text(
                        text = "EMBEDDED AUDIO",
                        color = Color.White.copy(alpha = 0.48f),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                items(audioTracks, key = { it.id }) { track ->
                    PopoverMenuRow(
                        label = track.label,
                        valueText = track.detail.ifBlank { track.language.uppercase(java.util.Locale.US).take(3) },
                        icon = Icons.Outlined.Audiotrack,
                        selected = track.isSelected,
                        onClick = { onSelectAudioTrack(track) },
                    )
                }
            } else {
                item(key = "emb_default") {
                    PopoverMenuRow(
                        label = "Default Track",
                        valueText = "Active",
                        icon = Icons.Outlined.Audiotrack,
                        selected = true,
                        onClick = onDismiss,
                    )
                }
            }

            if (indexedStreams.size > 1) {
                item(key = "hdr_lang_streams") {
                    Text(
                        text = "LANGUAGE STREAMS",
                        color = Color.White.copy(alpha = 0.48f),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
                    )
                }
                items(indexedStreams.take(10), key = { (idx, s) -> "aud_${idx}_${s.resolvedUrl.hashCode()}" }) { (idx, stream) ->
                    val langLabel = stream.languages.joinToString(" / ").ifBlank { "Multi Audio" }
                    PopoverMenuRow(
                        label = "$langLabel · ${MoviePlayerViewModel.compactProviderName(stream.source.providerName)}",
                        valueText = stream.qualityLabel,
                        icon = Icons.Outlined.VolumeUp,
                        selected = idx == activeSourceIndex,
                        onClick = { onSelectStream(idx) },
                    )
                }
            }
        }
    }
}

private enum class SettingsSubPage {
    ROOT,
    SPEED,
    QUALITY,
    SUBTITLES,
    FIT,
    AUDIO,
}

@Composable
private fun TranslucentSettingsOverlay(
    telemetry: VodPlayerTelemetry,
    streamsCount: Int,
    activeProviderName: String,
    rankedStreams: List<com.snv.ottplayer.ott.model.ResolvedMediaStream>,
    activeSourceIndex: Int,
    onSelectVideoQuality: (VodTrackOption?) -> Unit,
    onSelectSubtitleTrack: (VodTrackOption?) -> Unit,
    onSelectAudioTrack: (VodTrackOption) -> Unit,
    onSelectStream: (Int) -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onSetResizeMode: (VodResizeMode) -> Unit,
    onOpenSources: () -> Unit,
    onDismiss: () -> Unit,
) {
    var page by remember { mutableStateOf(SettingsSubPage.ROOT) }
    val speedText = when (telemetry.playbackSpeed) {
        1.0f -> "Normal"
        2.0f -> "2x"
        else -> "${telemetry.playbackSpeed}x"
    }
    val qualityValue = telemetry.videoQualities.firstOrNull { it.isSelected }?.label
        ?: if (telemetry.videoHeight > 0) "Auto (${telemetry.videoHeight}p)" else "Auto"
    val subValue = telemetry.subtitleTracks.firstOrNull { it.isSelected }?.label ?: "Off"
    val audioValue = telemetry.activeAudioLabel

    PlayerPopoverScaffold(
        onDismiss = onDismiss,
        alignment = Alignment.BottomEnd,
        cardMaxWidth = 330.dp,
    ) {
        when (page) {
            SettingsSubPage.ROOT -> {
                LazyColumn {
                    item(key = "set_speed") {
                        PopoverMenuRow(
                            icon = Icons.Outlined.Speed,
                            label = "Playback Speed",
                            valueText = speedText,
                            showChevron = true,
                            onClick = { page = SettingsSubPage.SPEED },
                        )
                    }
                    item(key = "set_quality") {
                        PopoverMenuRow(
                            icon = Icons.Outlined.HighQuality,
                            label = "Quality",
                            valueText = qualityValue,
                            showChevron = true,
                            onClick = { page = SettingsSubPage.QUALITY },
                        )
                    }
                    item(key = "set_subtitles") {
                        PopoverMenuRow(
                            icon = Icons.Outlined.ClosedCaption,
                            label = "Subtitles",
                            valueText = subValue,
                            showChevron = true,
                            onClick = { page = SettingsSubPage.SUBTITLES },
                        )
                    }
                    item(key = "set_fit") {
                        PopoverMenuRow(
                            icon = Icons.Outlined.AspectRatio,
                            label = "Screen Fit",
                            valueText = telemetry.resizeMode.label,
                            showChevron = true,
                            onClick = { page = SettingsSubPage.FIT },
                        )
                    }
                    item(key = "set_audio") {
                        PopoverMenuRow(
                            icon = Icons.Outlined.Audiotrack,
                            label = "Audio Tracks",
                            valueText = audioValue,
                            showChevron = true,
                            onClick = { page = SettingsSubPage.AUDIO },
                        )
                    }
                    item(key = "set_sources") {
                        PopoverMenuRow(
                            icon = Icons.Outlined.CloudQueue,
                            label = "Sources",
                            valueText = if (streamsCount > 0) "$activeProviderName ($streamsCount)" else activeProviderName,
                            showChevron = true,
                            onClick = onOpenSources,
                        )
                    }
                }
            }

            SettingsSubPage.SPEED -> {
                PopoverHeaderBar(
                    title = "Playback Speed",
                    onBack = { page = SettingsSubPage.ROOT },
                    onDismiss = onDismiss,
                )
                val speeds = listOf(0.5f to "0.5x", 0.75f to "0.75x", 1.0f to "Normal", 1.25f to "1.25x", 1.5f to "1.5x", 2.0f to "2x")
                LazyColumn {
                    items(speeds, key = { it.first }) { (spd, label) ->
                        PopoverMenuRow(
                            label = label,
                            selected = telemetry.playbackSpeed == spd,
                            onClick = {
                                onSetPlaybackSpeed(spd)
                                onDismiss()
                            },
                        )
                    }
                }
            }

            SettingsSubPage.QUALITY -> {
                PopoverHeaderBar(
                    title = "Video Quality",
                    onBack = { page = SettingsSubPage.ROOT },
                    onDismiss = onDismiss,
                )
                LazyColumn {
                    item(key = "q_auto") {
                        PopoverMenuRow(
                            label = "Auto (Adaptive)",
                            valueText = "ABR",
                            selected = telemetry.videoQualities.none { it.isSelected },
                            onClick = { onSelectVideoQuality(null) },
                        )
                    }
                    items(telemetry.videoQualities, key = { it.id }) { track ->
                        PopoverMenuRow(
                            label = track.label,
                            valueText = track.detail,
                            selected = track.isSelected,
                            onClick = { onSelectVideoQuality(track) },
                        )
                    }
                }
            }

            SettingsSubPage.SUBTITLES -> {
                PopoverHeaderBar(
                    title = "Subtitles",
                    onBack = { page = SettingsSubPage.ROOT },
                    onDismiss = onDismiss,
                )
                LazyColumn {
                    item(key = "sub_none") {
                        PopoverMenuRow(
                            label = "Off",
                            selected = telemetry.subtitleTracks.none { it.isSelected },
                            onClick = { onSelectSubtitleTrack(null) },
                        )
                    }
                    items(telemetry.subtitleTracks, key = { it.id }) { track ->
                        PopoverMenuRow(
                            label = track.label,
                            valueText = track.detail,
                            selected = track.isSelected,
                            onClick = { onSelectSubtitleTrack(track) },
                        )
                    }
                }
            }

            SettingsSubPage.FIT -> {
                PopoverHeaderBar(
                    title = "Screen Fit",
                    onBack = { page = SettingsSubPage.ROOT },
                    onDismiss = onDismiss,
                )
                LazyColumn {
                    items(VodResizeMode.entries, key = { it.name }) { mode ->
                        PopoverMenuRow(
                            label = mode.label,
                            selected = telemetry.resizeMode == mode,
                            onClick = {
                                onSetResizeMode(mode)
                                onDismiss()
                            },
                        )
                    }
                }
            }

            SettingsSubPage.AUDIO -> {
                PopoverHeaderBar(
                    title = "Audio Tracks",
                    onBack = { page = SettingsSubPage.ROOT },
                    onDismiss = onDismiss,
                )
                val indexedStreams = rankedStreams.mapIndexed { idx, s -> idx to s }
                    .filter { (_, s) -> s.languages.isNotEmpty() }
                    .take(8)
                LazyColumn {
                    items(telemetry.audioTracks, key = { it.id }) { track ->
                        PopoverMenuRow(
                            label = track.label,
                            valueText = track.detail,
                            icon = Icons.Outlined.Audiotrack,
                            selected = track.isSelected,
                            onClick = { onSelectAudioTrack(track) },
                        )
                    }
                    items(indexedStreams, key = { (idx, s) -> "sa_${idx}_${s.resolvedUrl.hashCode()}" }) { (idx, stream) ->
                        val langLabel = stream.languages.joinToString(" / ")
                        PopoverMenuRow(
                            label = "$langLabel · ${MoviePlayerViewModel.compactProviderName(stream.source.providerName)}",
                            valueText = stream.qualityLabel,
                            icon = Icons.Outlined.VolumeUp,
                            selected = idx == activeSourceIndex,
                            onClick = { onSelectStream(idx) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TranslucentEpisodesOverlay(
    title: String,
    backdropUrl: String,
    seasonNumbers: List<Int>,
    episodes: List<EpisodeItem>,
    activeEpisodeId: String?,
    isLoadingSeason: Boolean,
    onLoadSeason: (Int) -> Unit,
    onSelectEpisode: (EpisodeItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val seasons = remember(seasonNumbers, episodes) {
        (seasonNumbers + episodes.map { it.season })
            .distinct()
            .sortedWith(compareBy { if (it == 0) Int.MAX_VALUE else it })
    }
    val activeSeasonDefault = remember(seasons, episodes, activeEpisodeId) {
        episodes.firstOrNull { it.id == activeEpisodeId }?.season
            ?: seasons.firstOrNull { it >= 1 }
            ?: seasons.firstOrNull()
            ?: 1
    }
    var selectedSeason by remember(seasons) { mutableStateOf(activeSeasonDefault) }
    val filteredEps = remember(episodes, selectedSeason) {
        episodes.filter { it.season == selectedSeason }.sortedBy { it.episode }
    }

    LaunchedEffect(selectedSeason) {
        onLoadSeason(selectedSeason)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD8050608))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .displayCutoutPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
            val isWidePane = maxWidth >= 680.dp
            val sideCardPad = if (isWidePane) ((maxWidth - 360.dp) / 2f).coerceAtLeast(32.dp) else 44.dp
            val seasonHeading = if (selectedSeason == 0) "Specials" else "Season $selectedSeason"

            Column(
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxSize(),
            ) {
                // Top Row: "Episodes" + count on left, Season Tabs pill centered, Close X on right
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                ) {
                    Column(modifier = Modifier.widthIn(min = 120.dp)) {
                        Text(
                            text = "Episodes",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (filteredEps.isNotEmpty()) {
                                "$seasonHeading · ${filteredEps.size} episodes"
                            } else {
                                title
                            },
                            color = Color.White.copy(alpha = 0.62f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (seasons.isNotEmpty()) {
                        Surface(
                            color = Color(0xCC161820),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                            shadowElevation = 0.dp,
                            modifier = Modifier.weight(1f, fill = false),
                        ) {
                            LazyRow(
                                contentPadding = PaddingValues(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                items(seasons, key = { "ov_s_$it" }) { sNum ->
                                    val selected = sNum == selectedSeason
                                    val label = if (sNum == 0) "Specials" else "Season $sNum"
                                    val interaction = remember { MutableInteractionSource() }
                                    val focused by interaction.collectIsFocusedAsState()
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (selected) Color.White else Color.Transparent)
                                            .border(
                                                width = if (focused && !selected) 1.5.dp else 0.dp,
                                                color = if (focused && !selected) Color.White else Color.Transparent,
                                                shape = CircleShape,
                                            )
                                            .focusable(interactionSource = interaction)
                                            .clickable(
                                                interactionSource = interaction,
                                                indication = null,
                                            ) { selectedSeason = sNum }
                                            .padding(horizontal = 16.dp, vertical = 7.dp),
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (selected) Color.Black else Color.White.copy(alpha = 0.78f),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val closeInteraction = remember { MutableInteractionSource() }
                    val closeFocused by closeInteraction.collectIsFocusedAsState()
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0x991A1C24))
                            .border(
                                width = if (closeFocused) 2.dp else 1.dp,
                                color = if (closeFocused) Color.White else Color.White.copy(alpha = 0.14f),
                                shape = CircleShape,
                            )
                            .focusable(interactionSource = closeInteraction)
                            .clickable(
                                interactionSource = closeInteraction,
                                indication = null,
                                onClick = onDismiss,
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close Episodes",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Middle Center Stage: Swipeable HorizontalPager of Episode Backdrop Cards + Bottom Number Tiles
                if (isLoadingSeason && filteredEps.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                } else if (filteredEps.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        Text(
                            text = "No episodes available for $seasonHeading.",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 14.sp,
                        )
                    }
                } else {
                    val initialEpIdx = remember(selectedSeason, filteredEps.size, activeEpisodeId) {
                        filteredEps.indexOfFirst { it.id == activeEpisodeId }.coerceAtLeast(0)
                    }
                    val pagerState = rememberPagerState(
                        initialPage = initialEpIdx,
                        pageCount = { filteredEps.size },
                    )
                    val numbersRowState = rememberLazyListState()
                    val scope = rememberCoroutineScope()

                    LaunchedEffect(pagerState.currentPage, filteredEps.size) {
                        if (pagerState.currentPage in filteredEps.indices) {
                            numbersRowState.animateScrollToItem(
                                index = (pagerState.currentPage - 3).coerceAtLeast(0),
                            )
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = sideCardPad),
                        pageSpacing = 18.dp,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) { pageIdx ->
                        val ep = filteredEps[pageIdx]
                        val isCurrentlyPlaying = ep.id == activeEpisodeId
                        val isFocusedPage = pageIdx == pagerState.currentPage
                        PlayerEpisodePagerCard(
                            episode = ep,
                            fallbackBackdrop = backdropUrl,
                            isPlaying = isCurrentlyPlaying,
                            isCentered = isFocusedPage,
                            onClick = { onSelectEpisode(ep) },
                        )
                    }

                    // Bottom Episode Number Strip (1, 2, 3... matching Reference Image 1)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                    ) {
                        LazyRow(
                            state = numbersRowState,
                            contentPadding = PaddingValues(horizontal = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            itemsIndexed(filteredEps, key = { idx, ep -> "num_${selectedSeason}_${ep.episode}_$idx" }) { idx, ep ->
                                val selected = idx == pagerState.currentPage
                                val interaction = remember { MutableInteractionSource() }
                                val focused by interaction.collectIsFocusedAsState()
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) Color.White else Color(0x991A1C24))
                                        .border(
                                            width = if (focused) 2.dp else 1.dp,
                                            color = if (focused) Color.White else Color.White.copy(alpha = 0.12f),
                                            shape = RoundedCornerShape(8.dp),
                                        )
                                        .focusable(interactionSource = interaction)
                                        .clickable(
                                            interactionSource = interaction,
                                            indication = null,
                                        ) {
                                            scope.launch { pagerState.animateScrollToPage(idx) }
                                        },
                                ) {
                                    Text(
                                        text = ep.episode.toString(),
                                        color = if (selected) Color.Black else Color.White.copy(alpha = 0.78f),
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
}

@Composable
private fun PlayerEpisodePagerCard(
    episode: EpisodeItem,
    fallbackBackdrop: String,
    isPlaying: Boolean,
    isCentered: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val artUrl = OttImageUrlHelper.optimizeBackdrop(episode.stillUrl.ifBlank { fallbackBackdrop })
    val cardAlpha = if (isCentered) 1f else 0.42f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 185.dp, max = 232.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF101218))
            .border(
                width = if (isCentered || focused) 2.dp else 1.dp,
                color = if (isCentered || focused) Color.White else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(16.dp),
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
    ) {
        if (artUrl.isNotBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(artUrl)
                    .crossfade(180)
                    .bitmapConfig(android.graphics.Bitmap.Config.RGB_565)
                    .build(),
                imageLoader = imageLoader,
                contentDescription = episode.title,
                contentScale = ContentScale.Crop,
                alpha = cardAlpha,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0x18000000),
                        0.45f to Color(0x70000000),
                        1f to Color(0xEB000000),
                    ),
                ),
        )

        if (isPlaying) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(14.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color.Black),
                )
                Text(
                    text = "Playing",
                    color = Color.Black,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f),
            ) {
                val metaParts = buildList {
                    add("E${episode.episode}")
                    if (episode.durationMinutes > 0) add("${episode.durationMinutes}M")
                    if (episode.airDate.isNotBlank()) add(episode.airDate.uppercase(java.util.Locale.US))
                }
                Text(
                    text = metaParts.joinToString("  ·  "),
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.04.em,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${episode.episode}. ${episode.title}",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (episode.synopsis.isNotBlank()) {
                    Text(
                        text = episode.synopsis,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (isCentered) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onClick),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Play Episode",
                        tint = Color.Black,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CenterPlayOrLoaderButton(
    isLoading: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Box(
        modifier = modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(Color(0x990E1015))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.24f),
                shape = CircleShape,
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = OttStudioPalette.StarkWhite,
                trackColor = Color.White.copy(alpha = 0.22f),
                strokeWidth = 3.dp,
                strokeCap = StrokeCap.Round,
                modifier = Modifier.size(28.dp),
            )
        } else {
            Icon(
                imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = OttStudioPalette.StarkWhite,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

@Composable
private fun CompactHudTextBtn(
    label: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .height(32.dp)
            .clip(CircleShape)
            .background(Color(0x8814151B))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.16f),
                shape = CircleShape,
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = OttStudioPalette.StarkWhite,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(
            text = label,
            color = OttStudioPalette.TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun CompactHudIconBtn(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Int = 36,
    transparentBg: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(if (transparentBg && !focused) Color.Transparent else Color(0x8814151B))
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) Color.White else Color.Transparent,
                shape = CircleShape,
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = OttStudioPalette.StarkWhite,
            modifier = Modifier.size((size * 0.56f).dp),
        )
    }
}

private fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSec = ms / 1000L
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}

@Composable
private fun StagePreloadBackdropOverlay(
    state: MoviePlayerUiState,
    imageLoader: coil.ImageLoader,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val transition = rememberInfiniteTransition(label = "stage_preload")
    val bgScale by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.045f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bg_scale",
    )
    val logoScale by transition.animateFloat(
        initialValue = 0.975f,
        targetValue = 1.035f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "logo_scale",
    )
    val logoAlpha by transition.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "logo_alpha",
    )
    val sweepFraction by transition.animateFloat(
        initialValue = -0.4f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sweep",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07080B)),
    ) {
        val artUrl = OttImageUrlHelper.optimizeBackdrop(state.backdropUrl)
        if (artUrl.isNotBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(artUrl)
                    .crossfade(220)
                    .bitmapConfig(android.graphics.Bitmap.Config.RGB_565)
                    .build(),
                imageLoader = imageLoader,
                contentDescription = state.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = bgScale
                        scaleY = bgScale
                    },
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0x88000000),
                        0.5f to Color(0xA6000000),
                        1f to Color(0xCC000000),
                    ),
                ),
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .displayCutoutPadding()
                .padding(18.dp),
        ) {
            CompactHudIconBtn(
                icon = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "Back",
                size = 40,
                transparentBg = false,
                onClick = onExit,
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 36.dp),
        ) {
            var logoFailed by remember(state.logoUrl) { mutableStateOf(false) }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.graphicsLayer {
                    scaleX = logoScale
                    scaleY = logoScale
                    alpha = logoAlpha
                },
            ) {
                if (state.logoUrl.isNotBlank() && !logoFailed) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(state.logoUrl)
                            .crossfade(180)
                            .build(),
                        imageLoader = imageLoader,
                        contentDescription = state.title,
                        contentScale = ContentScale.Fit,
                        onError = { logoFailed = true },
                        modifier = Modifier
                            .widthIn(max = 320.dp)
                            .heightIn(max = 108.dp),
                    )
                } else {
                    Text(
                        text = state.title,
                        color = Color.White,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (state.subtitle.isNotBlank()) {
                Text(
                    text = state.subtitle,
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Text(
                text = state.searchingSourceLabel.ifBlank { "Searching sources..." },
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Box(
                modifier = Modifier
                    .width(124.dp)
                    .height(2.5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f)),
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = sweepFraction * size.width * 2.2f
                        }
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.92f)),
                )
            }
        }
    }
}
