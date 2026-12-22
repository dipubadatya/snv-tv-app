package com.snv.ottplayer.ott.ui

import android.content.Context
import android.content.pm.ActivityInfo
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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SkipNext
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import com.snv.ottplayer.ott.model.VodTrackOption
import com.snv.ottplayer.ott.player.VodPlayerTelemetry
import com.snv.ottplayer.presentation.theme.SnvOttTheme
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

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        mediaId = intent.getStringExtra(EXTRA_MEDIA_ID).orEmpty()
        episodeId = intent.getStringExtra(EXTRA_EPISODE_ID)
        extraTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        extraSubtitle = intent.getStringExtra(EXTRA_SUBTITLE).orEmpty()
        initialResumeMs = intent.getLongExtra(EXTRA_RESUME_MS, 0L)

        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            SnvOttTheme {
                val state by viewModel.uiState.collectAsState()
                val telemetry by viewModel.telemetry.collectAsState()

                MoviePlayerScreenContent(
                    state = state,
                    telemetry = telemetry,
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
                    onCyclePlaybackSpeed = viewModel::cyclePlaybackSpeed,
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
    onCyclePlaybackSpeed: () -> Unit,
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
        else -> "Connecting to $compactProvider..."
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
                if (activeModal != PlayerSheetModal.NONE || isLocked) return@onPreviewKeyEvent false
                interactionTick = System.currentTimeMillis()
                when (native.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                        onSeekBy(-10_000L)
                        gestureBadgeText = "-10s"
                        gestureBadgeTimestamp = System.currentTimeMillis()
                        controlsVisible = true
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        onSeekBy(10_000L)
                        gestureBadgeText = "+10s"
                        gestureBadgeTimestamp = System.currentTimeMillis()
                        controlsVisible = true
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        -> {
                        if (!controlsVisible) {
                            onTogglePlayPause()
                            controlsVisible = true
                            true
                        } else {
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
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
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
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
                        modifier = Modifier.fillMaxSize(),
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

                // Back button cleanly placed for mobile/TV/PC
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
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
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 36.dp),
                ) {
                    var logoFailed by remember(state.logoUrl) { mutableStateOf(false) }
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
                    Text(
                        text = state.searchingSourceLabel.ifBlank { "Searching sources..." },
                        color = Color.White.copy(alpha = 0.86f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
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

        // Compact Fatal Playback Error Card
        if (state.fatalError != null) {
            Surface(
                color = OttStudioPalette.CardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OttStudioPalette.BorderStrong),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(20.dp)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth(0.90f),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(18.dp),
                ) {
                    Text(
                        text = "Playback Issue",
                        color = OttStudioPalette.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = state.fatalError,
                        color = OttStudioPalette.TextSecondary,
                        fontSize = 13.sp,
                    )
                    if (state.errorDetails.isNotEmpty()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(OttStudioPalette.Background)
                                .padding(10.dp),
                        ) {
                            state.errorDetails.takeLast(2).forEach { msg ->
                                Text(
                                    text = "• $msg",
                                    color = OttStudioPalette.TextMuted,
                                    fontSize = 11.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OttPrimaryButton(
                            label = "Retry",
                            filledWhite = true,
                            height = 42.dp,
                            onClick = onRetry,
                            modifier = Modifier.weight(1f),
                        )
                        OttPrimaryButton(
                            label = "Sources",
                            filledWhite = false,
                            height = 42.dp,
                            onClick = { activeModal = PlayerSheetModal.SOURCES },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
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
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                // Top Bar: Back Arrow + Bold Movie/Series Title + Episode Line (for Series)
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
                        size = 36,
                        transparentBg = true,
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
                    if (state.rankedStreams.size > 1) {
                        CompactHudIconBtn(
                            icon = Icons.Outlined.Dns,
                            contentDescription = "Switch Source",
                            size = 34,
                            transparentBg = true,
                            onClick = { activeModal = PlayerSheetModal.SOURCES },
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
                    title = state.title,
                    telemetry = telemetry,
                    onSelectVideoQuality = { opt ->
                        onSelectVideoQuality(opt)
                        activeModal = PlayerSheetModal.NONE
                    },
                    onCyclePlaybackSpeed = onCyclePlaybackSpeed,
                    onCycleResizeMode = onCycleResizeMode,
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
    onSeekTo: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onNextEpisode: () -> Unit,
    onToggleMute: () -> Unit,
    onCycleResizeMode: () -> Unit,
    onOpenModal: (PlayerSheetModal) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier,
    ) {
        val dur = telemetry.durationMs.coerceAtLeast(1L)
        val playerPos = telemetry.positionMs.coerceIn(0L, dur)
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

        Slider(
            value = sliderFraction,
            onValueChange = { fraction ->
                onInteraction()
                isScrubbing = true
                scrubFraction = fraction.coerceIn(0f, 1f)
            },
            onValueChangeFinished = {
                if (isScrubbing) {
                    val targetMs = (scrubFraction * dur).toLong().coerceIn(0L, dur)
                    onSeekTo(targetMs)
                    isScrubbing = false
                }
            },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = CinemaRed,
                inactiveTrackColor = Color.White.copy(alpha = 0.24f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp),
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            // Bottom-Left: Mute/Speaker + Next Episode (or Play/Pause for Movies) + Timestamp
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                )
            }

            // Bottom-Center: Clean "Episodes" button for Series & Anime
            if (state.isSeriesContent || state.episodes.isNotEmpty()) {
                val epInteraction = remember { MutableInteractionSource() }
                val epFocused by epInteraction.collectIsFocusedAsState()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VideoLibrary,
                        contentDescription = "Episodes",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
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

            // Bottom-Right: Sources (Cloud) + Audio + CC + Aspect + Settings (all compact icons matching Image 1)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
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
        listOf("All languages") + detected
    }
    var selectedLanguage by remember(streams) { mutableStateOf("All languages") }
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
            val matchLang = selectedLanguage == "All languages" || st.languages.any { it.equals(selectedLanguage, true) }
            val matchProv = selectedProvider == "All" || rootProvider.equals(selectedProvider, true)
            if (matchLang && matchProv) idx to st else null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xC2050608))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 18.dp),
        ) {
            val isWidePane = maxWidth >= 600.dp
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Header Row matching Reference Image 3
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sources",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (title.isNotBlank()) {
                            Text(
                                text = title,
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SourceHeaderPill(
                            label = if (isRefreshing) "Refreshing..." else "Refresh streams",
                            onClick = { if (!isRefreshing) onRefreshStreams() },
                        )
                        SourceHeaderPill(
                            label = "Close",
                            onClick = onDismiss,
                        )
                    }
                }

                // Language Filter Chips Row
                if (languageTabs.size > 1) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(languageTabs, key = { it }) { lang ->
                            val active = selectedLanguage == lang
                            val interaction = remember { MutableInteractionSource() }
                            val focused by interaction.collectIsFocusedAsState()
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (active) Color.White else Color(0xFF15171F))
                                    .border(
                                        width = if (focused) 2.dp else 1.dp,
                                        color = if (focused) Color.White else Color.White.copy(alpha = 0.14f),
                                        shape = CircleShape,
                                    )
                                    .focusable(interactionSource = interaction)
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = null,
                                    ) { selectedLanguage = lang }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = lang,
                                    color = if (active) Color.Black else Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                if (streams.isEmpty()) {
                    // Failed / Empty Diagnostics View inside Sources Screen
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF111319))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                            .padding(18.dp),
                    ) {
                        Text(
                            text = if (isRefreshing) "Scanning sources..." else "No playable streams resolved yet",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        errorDetails.forEach { reason ->
                            Text(
                                text = "• $reason",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 12.sp,
                            )
                        }
                    }
                } else if (isWidePane) {
                    // Landscape / TV Two-Pane Layout matching Reference Image 3
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .width(175.dp)
                                .fillMaxHeight(),
                        ) {
                            items(providerGroups, key = { it.first }) { (prov, count) ->
                                ProviderFilterItem(
                                    label = prov,
                                    count = count,
                                    selected = selectedProvider == prov,
                                    onClick = { selectedProvider = prov },
                                )
                            }
                        }

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        ) {
                            items(indexedFiltered, key = { (idx, st) -> "${idx}_${st.resolvedUrl}" }) { (idx, stream) ->
                                FullscreenSourceCard(
                                    stream = stream,
                                    isPlaying = idx == activeIndex,
                                    onClick = { onSelectStream(idx) },
                                )
                            }
                        }
                    }
                } else {
                    // Compact Phone Portrait Layout
                    if (providerGroups.size > 2) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            items(providerGroups, key = { it.first }) { (prov, count) ->
                                val active = selectedProvider == prov
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) Color(0xFF232632) else Color(0xFF101218))
                                        .border(
                                            1.dp,
                                            if (active) Color.White.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.12f),
                                            RoundedCornerShape(10.dp),
                                        )
                                        .clickable { selectedProvider = prov }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                ) {
                                    Text(
                                        text = "$prov ($count)",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                }
                            }
                        }
                    }
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        items(indexedFiltered, key = { (idx, st) -> "${idx}_${st.resolvedUrl}" }) { (idx, stream) ->
                            FullscreenSourceCard(
                                stream = stream,
                                isPlaying = idx == activeIndex,
                                onClick = { onSelectStream(idx) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceHeaderPill(
    label: String,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF181A22))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(10.dp),
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun ProviderFilterItem(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0xFF191B23) else Color.Transparent)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused -> Color.White
                    selected -> Color.White.copy(alpha = 0.30f)
                    else -> Color.White.copy(alpha = 0.08f)
                },
                shape = RoundedCornerShape(10.dp),
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = count.toString(),
            color = Color.White.copy(alpha = 0.65f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun FullscreenSourceCard(
    stream: com.snv.ottplayer.ott.model.ResolvedMediaStream,
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isPlaying) Color(0x99161820) else Color(0x660B0D12))
            .border(
                width = if (focused || isPlaying) 1.5.dp else 1.dp,
                color = when {
                    focused -> Color.White
                    isPlaying -> Color.White.copy(alpha = 0.72f)
                    else -> Color.White.copy(alpha = 0.14f)
                },
                shape = RoundedCornerShape(14.dp),
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stream.source.providerName,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isPlaying) {
                        Text(
                            text = "Playing",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(CinemaRed)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                val summaryLine = buildList {
                    add(stream.qualityLabel)
                    if (stream.sizeLabel.isNotBlank()) add(stream.sizeLabel)
                    if (stream.languages.isNotEmpty()) add(stream.languages.joinToString(", "))
                }.joinToString(" · ")
                Text(
                    text = summaryLine.ifBlank { stream.statusNote },
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 12.sp,
                )
                if (stream.description.isNotBlank()) {
                    Text(
                        text = stream.description,
                        color = Color.White.copy(alpha = 0.56f),
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = stream.qualityLabel,
                        color = Color.Black,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = stream.sizeLabel.ifBlank { "${stream.latencyMs}ms" },
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 11.sp,
                )
            }
        }

        val badges = (stream.codecTags + stream.languages).distinct().take(6)
        if (badges.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(badges, key = { it }) { badge ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF14161E))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = badge,
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TranslucentPlayerOverlayShell(
    heading: String,
    subtitle: String,
    onDismiss: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xC2050608))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = heading,
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            color = Color.White.copy(alpha = 0.62f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                SourceHeaderPill(
                    label = "Close",
                    onClick = onDismiss,
                )
            }
            content()
        }
    }
}

@Composable
private fun TranslucentPillOption(
    label: String,
    countOrBadge: String = "",
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    selected -> Color.White
                    focused -> Color.White.copy(alpha = 0.20f)
                    else -> Color.White.copy(alpha = 0.10f)
                },
            )
            .border(
                width = if (focused && !selected) 1.5.dp else 1.dp,
                color = when {
                    selected -> Color.White
                    focused -> Color.White
                    else -> Color.White.copy(alpha = 0.10f)
                },
                shape = RoundedCornerShape(12.dp),
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        Text(
            text = label,
            color = if (selected) Color.Black else Color.White,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (countOrBadge.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (selected) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.18f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = countOrBadge,
                    color = if (selected) Color.Black else Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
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
    var selectedLang by remember(subtitleTracks) {
        val activeLang = subtitleTracks.firstOrNull { it.isSelected }?.label?.substringBefore(" (")
        mutableStateOf(activeLang ?: "None")
    }

    TranslucentPlayerOverlayShell(
        heading = "Subtitles",
        subtitle = title,
        onDismiss = onDismiss,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .widthIn(min = 170.dp, max = 220.dp)
                    .fillMaxHeight(),
            ) {
                Text(
                    text = "Languages",
                    color = Color.White.copy(alpha = 0.70f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "lang_none") {
                        TranslucentPillOption(
                            label = "None",
                            selected = selectedLang == "None",
                            onClick = {
                                selectedLang = "None"
                                onSelectSubtitleTrack(null)
                            },
                        )
                    }
                    items(groupedByLang.keys.toList(), key = { it }) { lang ->
                        val count = groupedByLang[lang]?.size ?: 0
                        TranslucentPillOption(
                            label = lang,
                            countOrBadge = count.toString(),
                            selected = selectedLang == lang,
                            onClick = { selectedLang = lang },
                        )
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                Text(
                    text = "Subtitles",
                    color = Color.White.copy(alpha = 0.70f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                val tracksForLang = groupedByLang[selectedLang].orEmpty()
                if (selectedLang == "None" || tracksForLang.isEmpty()) {
                    Text(
                        text = if (subtitleTracks.isEmpty()) "No subtitles embedded in this stream" else "None",
                        color = Color.White.copy(alpha = 0.56f),
                        fontSize = 14.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(tracksForLang, key = { it.id }) { track ->
                            TranslucentPillOption(
                                label = track.label,
                                countOrBadge = track.detail.ifBlank { track.language.uppercase(java.util.Locale.US) },
                                selected = track.isSelected,
                                onClick = { onSelectSubtitleTrack(track) },
                            )
                        }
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
    TranslucentPlayerOverlayShell(
        heading = "Audio & Language",
        subtitle = title,
        onDismiss = onDismiss,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                Text(
                    text = "Embedded Audio",
                    color = Color.White.copy(alpha = 0.70f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (audioTracks.isEmpty()) {
                    Text(
                        text = "Default audio active · pick a language stream on the right",
                        color = Color.White.copy(alpha = 0.56f),
                        fontSize = 13.sp,
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(audioTracks, key = { it.id }) { track ->
                            TranslucentPillOption(
                                label = track.label,
                                countOrBadge = track.detail.ifBlank { track.language.uppercase(java.util.Locale.US).take(3) },
                                selected = track.isSelected,
                                onClick = { onSelectAudioTrack(track) },
                            )
                        }
                    }
                }
            }

            if (indexedStreams.size > 1) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    Text(
                        text = "Language Streams",
                        color = Color.White.copy(alpha = 0.70f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(indexedStreams.take(10), key = { (idx, s) -> "aud_${idx}_${s.resolvedUrl.hashCode()}" }) { (idx, stream) ->
                            val langLabel = stream.languages.joinToString(" / ").ifBlank { "Multi / Original" }
                            TranslucentPillOption(
                                label = "$langLabel · ${stream.source.providerName}",
                                countOrBadge = stream.qualityLabel,
                                selected = idx == activeSourceIndex,
                                onClick = { onSelectStream(idx) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TranslucentSettingsOverlay(
    title: String,
    telemetry: VodPlayerTelemetry,
    onSelectVideoQuality: (VodTrackOption?) -> Unit,
    onCyclePlaybackSpeed: () -> Unit,
    onCycleResizeMode: () -> Unit,
    onDismiss: () -> Unit,
) {
    TranslucentPlayerOverlayShell(
        heading = "Playback Settings",
        subtitle = title,
        onDismiss = onDismiss,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                Text(
                    text = "Video Quality",
                    color = Color.White.copy(alpha = 0.70f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "q_auto") {
                        TranslucentPillOption(
                            label = "Auto (Adaptive)",
                            countOrBadge = "ABR",
                            selected = telemetry.videoQualities.none { it.isSelected },
                            onClick = { onSelectVideoQuality(null) },
                        )
                    }
                    items(telemetry.videoQualities, key = { it.id }) { track ->
                        TranslucentPillOption(
                            label = track.label,
                            countOrBadge = track.detail,
                            selected = track.isSelected,
                            onClick = { onSelectVideoQuality(track) },
                        )
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .widthIn(min = 180.dp, max = 240.dp)
                    .fillMaxHeight(),
            ) {
                Text(
                    text = "Player Options",
                    color = Color.White.copy(alpha = 0.70f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                val speedText = if (telemetry.playbackSpeed == 1.0f || telemetry.playbackSpeed == 2.0f) {
                    "${telemetry.playbackSpeed.toInt()}x"
                } else {
                    "${telemetry.playbackSpeed}x"
                }
                TranslucentPillOption(
                    label = "Speed",
                    countOrBadge = speedText,
                    selected = false,
                    onClick = onCyclePlaybackSpeed,
                )
                TranslucentPillOption(
                    label = "Screen Fit",
                    countOrBadge = telemetry.resizeMode.label,
                    selected = false,
                    onClick = onCycleResizeMode,
                )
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xD8050608))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(vertical = 14.dp),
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
