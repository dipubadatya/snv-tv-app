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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay10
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import com.snv.ottplayer.OttApplication
import com.snv.ottplayer.ott.model.VodTrackOption
import com.snv.ottplayer.ott.player.VodPlayerTelemetry
import com.snv.ottplayer.presentation.theme.SnvOttTheme
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private enum class PlayerSheetModal {
    NONE,
    SOURCES,
    AUDIO,
    SUBTITLES,
    QUALITY,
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
                    onSeekBy = { delta -> viewModel.playerManager.seekBy(delta) },
                    onSeekTo = { pos -> viewModel.playerManager.seekTo(pos) },
                    onSelectManualSource = viewModel::selectManualSource,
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
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onSelectManualSource: (Int) -> Unit,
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
    val isLoadingCenter = state.isResolvingSources || (telemetry.isBuffering && state.fatalError == null)
    val activeProviderName = state.activeStream?.source?.providerName.orEmpty().ifBlank { "Stream" }
    val loadingStatusLine = when {
        state.isResolvingSources -> state.statusBanner ?: "Fetching streams..."
        !telemetry.hasFirstFrame -> "Connecting to $activeProviderName..."
        telemetry.usingSoftwareDecoder -> "Buffering ${telemetry.bufferingPercent}% · SW"
        else -> "Buffering ${telemetry.bufferingPercent}%"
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

        // Single center loader ONLY when HUD is hidden during resolving/buffering
        // (When HUD is visible, loading lives directly inside the center Play/Pause button below — zero duplicate spinners)
        if (isLoadingCenter && !controlsVisible && state.fatalError == null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Color(0x80000000)),
                ) {
                    CircularProgressIndicator(
                        color = OttStudioPalette.StarkWhite,
                        trackColor = Color.White.copy(alpha = 0.22f),
                        strokeWidth = 3.dp,
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Text(
                    text = loadingStatusLine,
                    color = Color.White.copy(alpha = 0.90f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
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

        // Compact Netflix / Cinema HUD
        AnimatedVisibility(
            visible = controlsVisible && !isLocked && state.fatalError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0xBD000000),
                            0.25f to Color(0x18000000),
                            0.72f to Color(0x18000000),
                            1f to Color(0xD9000000),
                        ),
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                // Compact Top Bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                ) {
                    CompactHudIconBtn(
                        icon = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        size = 36,
                        onClick = onExit,
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(CinemaRed),
                            )
                            Text(
                                text = "PLAYING ON ${activeProviderName.uppercase()}",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.06.em,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = state.title,
                            color = OttStudioPalette.StarkWhite,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (state.subtitle.isNotBlank()) {
                            Text(
                                text = state.subtitle,
                                color = Color.White.copy(alpha = 0.68f),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CompactHudIconBtn(
                            icon = Icons.Outlined.LockOpen,
                            contentDescription = "Lock screen",
                            size = 34,
                            onClick = { isLocked = true },
                        )
                        if (state.rankedStreams.isNotEmpty()) {
                            CompactHudTextBtn(
                                icon = Icons.Outlined.Dns,
                                label = "${state.activeSourceIndex + 1}/${state.rankedStreams.size}",
                                onClick = { activeModal = PlayerSheetModal.SOURCES },
                            )
                        }
                    }
                }

                // Single Center Transport Row — Play/Pause button morphs cleanly into loader when buffering/resolving
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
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
                        CenterPlayOrLoaderButton(
                            isLoading = isLoadingCenter,
                            isPlaying = telemetry.isPlaying,
                            onClick = {
                                interactionTick = System.currentTimeMillis()
                                if (!state.isResolvingSources) {
                                    onTogglePlayPause()
                                }
                            },
                            modifier = Modifier.focusRequester(playPauseFocus),
                        )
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
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                // Compact Bottom Progress Bar + Icon Controls Row
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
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
                            interactionTick = System.currentTimeMillis()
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
                            thumbColor = OttStudioPalette.StarkWhite,
                            activeTrackColor = CinemaRed,
                            inactiveTrackColor = Color.White.copy(alpha = 0.24f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp),
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CompactHudIconBtn(
                                icon = if (telemetry.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                contentDescription = if (telemetry.isPlaying) "Pause" else "Play",
                                size = 34,
                                onClick = {
                                    interactionTick = System.currentTimeMillis()
                                    onTogglePlayPause()
                                },
                            )
                            val speedLabel = if (telemetry.playbackSpeed == 1.0f || telemetry.playbackSpeed == 2.0f) {
                                "${telemetry.playbackSpeed.toInt()}x"
                            } else {
                                "${telemetry.playbackSpeed}x"
                            }
                            CompactHudTextBtn(
                                label = speedLabel,
                                onClick = {
                                    interactionTick = System.currentTimeMillis()
                                    onCyclePlaybackSpeed()
                                },
                            )
                            Text(
                                text = "${formatDurationMs(displayPos)} / ${formatDurationMs(telemetry.durationMs)}",
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (state.rankedStreams.isNotEmpty()) {
                                CompactHudTextBtn(
                                    icon = Icons.Outlined.Dns,
                                    label = state.activeStream?.qualityLabel ?: "Sources",
                                    onClick = { activeModal = PlayerSheetModal.SOURCES },
                                )
                            }
                            CompactHudIconBtn(
                                icon = Icons.Outlined.Audiotrack,
                                contentDescription = "Audio",
                                size = 34,
                                onClick = { activeModal = PlayerSheetModal.AUDIO },
                            )
                            if (telemetry.subtitleTracks.isNotEmpty()) {
                                CompactHudIconBtn(
                                    icon = Icons.Outlined.ClosedCaption,
                                    contentDescription = "Subtitles",
                                    size = 34,
                                    onClick = { activeModal = PlayerSheetModal.SUBTITLES },
                                )
                            }
                            if (telemetry.videoQualities.isNotEmpty()) {
                                CompactHudIconBtn(
                                    icon = Icons.Outlined.HighQuality,
                                    contentDescription = "Quality",
                                    size = 34,
                                    onClick = { activeModal = PlayerSheetModal.QUALITY },
                                )
                            }
                            CompactHudIconBtn(
                                icon = Icons.Outlined.AspectRatio,
                                contentDescription = "Screen Fit",
                                size = 34,
                                onClick = {
                                    interactionTick = System.currentTimeMillis()
                                    onCycleResizeMode()
                                },
                            )
                        }
                    }
                }
            }
        }

        // Modal Selector Sheets: Sources / Audio / Subtitles / Quality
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
                val indexedStreams = state.rankedStreams.mapIndexed { idx, stream -> idx to stream }
                val languageStreams = indexedStreams.filter { (_, stream) ->
                    stream.languages.any { lang ->
                        lang.equals("Hindi", true) ||
                            lang.equals("English", true) ||
                            lang.equals("Dual Audio", true) ||
                            lang.equals("Tamil", true) ||
                            lang.equals("Telugu", true)
                    }
                }.ifEmpty { indexedStreams.take(4) }
                PlayerSelectionModal(
                    title = "Audio & Language",
                    subtitle = buildString {
                        if (telemetry.audioTracks.isNotEmpty()) {
                            append("${telemetry.audioTracks.size} tracks")
                        } else {
                            append("Default track")
                        }
                        if (languageStreams.size > 1) {
                            append(" · ${languageStreams.size} language sources")
                        }
                    },
                    icon = Icons.Outlined.Audiotrack,
                    onDismiss = { activeModal = PlayerSheetModal.NONE },
                ) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.heightIn(max = 280.dp),
                    ) {
                        if (telemetry.audioTracks.isEmpty()) {
                            item(key = "audio_default_info") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF14151C))
                                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                ) {
                                    Text(
                                        text = "Embedded audio: Default track (switch stream below for Hindi / English).",
                                        color = OttStudioPalette.TextSecondary,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        } else {
                            items(telemetry.audioTracks, key = { it.id }) { track ->
                                PlayerSelectionRow(
                                    primaryText = track.label,
                                    secondaryText = track.detail.ifBlank { "Embedded audio track" },
                                    badgeText = track.language.uppercase(java.util.Locale.US).take(3).ifBlank { "AUD" },
                                    selected = track.isSelected,
                                    onClick = {
                                        onSelectAudioTrack(track)
                                        activeModal = PlayerSheetModal.NONE
                                    },
                                )
                            }
                        }

                        if (languageStreams.size > 1) {
                            item(key = "audio_streams_header") {
                                Text(
                                    text = "SWITCH LANGUAGE STREAM",
                                    color = OttStudioPalette.TextMuted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.08.em,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                                )
                            }
                            items(languageStreams.take(8), key = { (idx, s) -> "lang_src_${idx}_${s.resolvedUrl.hashCode()}" }) { (idx, stream) ->
                                val langLabel = stream.languages.joinToString(" / ").ifBlank { "Multi / Original" }
                                PlayerSelectionRow(
                                    primaryText = "$langLabel · ${stream.qualityLabel}",
                                    secondaryText = stream.source.providerName,
                                    badgeText = (stream.languages.firstOrNull()?.take(3) ?: "SRC").uppercase(java.util.Locale.US),
                                    selected = idx == state.activeSourceIndex,
                                    onClick = {
                                        onSelectManualSource(idx)
                                        activeModal = PlayerSheetModal.NONE
                                    },
                                )
                            }
                        }
                    }
                }
            }
            PlayerSheetModal.SUBTITLES -> {
                PlayerSelectionModal(
                    title = "Subtitles",
                    subtitle = "${telemetry.subtitleTracks.size} languages",
                    icon = Icons.Outlined.ClosedCaption,
                    onDismiss = { activeModal = PlayerSheetModal.NONE },
                ) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.heightIn(max = 240.dp),
                    ) {
                        item(key = "sub_off") {
                            PlayerSelectionRow(
                                primaryText = "Off",
                                secondaryText = "Disable captions",
                                badgeText = "NONE",
                                selected = telemetry.subtitleTracks.none { it.isSelected },
                                onClick = {
                                    onSelectSubtitleTrack(null)
                                    activeModal = PlayerSheetModal.NONE
                                },
                            )
                        }
                        items(telemetry.subtitleTracks, key = { it.id }) { track ->
                            PlayerSelectionRow(
                                primaryText = track.label,
                                secondaryText = track.detail.ifBlank { "Timed text" },
                                badgeText = track.language.uppercase(java.util.Locale.US).take(3),
                                selected = track.isSelected,
                                onClick = {
                                    onSelectSubtitleTrack(track)
                                    activeModal = PlayerSheetModal.NONE
                                },
                            )
                        }
                    }
                }
            }
            PlayerSheetModal.QUALITY -> {
                PlayerSelectionModal(
                    title = "Video Quality",
                    subtitle = telemetry.activeQualityLabel,
                    icon = Icons.Outlined.HighQuality,
                    onDismiss = { activeModal = PlayerSheetModal.NONE },
                ) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.heightIn(max = 250.dp),
                    ) {
                        item(key = "q_auto") {
                            PlayerSelectionRow(
                                primaryText = "Auto (Adaptive)",
                                secondaryText = "Adjusts bitrate smoothly to your connection",
                                badgeText = "ABR",
                                selected = telemetry.videoQualities.none { it.isSelected },
                                onClick = {
                                    onSelectVideoQuality(null)
                                    activeModal = PlayerSheetModal.NONE
                                },
                            )
                        }
                        items(telemetry.videoQualities, key = { it.id }) { track ->
                            PlayerSelectionRow(
                                primaryText = track.label,
                                secondaryText = track.detail.ifBlank { "Adaptive video track" },
                                badgeText = track.label.substringBefore(' ').take(6),
                                selected = track.isSelected,
                                onClick = {
                                    onSelectVideoQuality(track)
                                    activeModal = PlayerSheetModal.NONE
                                },
                            )
                        }
                    }
                }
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
                .background(Color(0xF7000000))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 16.dp),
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
            .background(if (isPlaying) Color(0xFF12141B) else Color(0xFF0A0B0F))
            .border(
                width = if (focused || isPlaying) 1.5.dp else 1.dp,
                color = when {
                    focused -> Color.White
                    isPlaying -> Color.White.copy(alpha = 0.85f)
                    else -> Color.White.copy(alpha = 0.16f)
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
                        .background(Color(0xFF1F222D))
                        .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = stream.qualityLabel,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = stream.sizeLabel.ifBlank { "${stream.latencyMs}ms" },
                    color = Color.White.copy(alpha = 0.65f),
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
private fun PlayerSelectionModal(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val closeInteraction = remember { MutableInteractionSource() }
    val closeFocused by closeInteraction.collectIsFocusedAsState()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            contentAlignment = Alignment.CenterEnd,
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .padding(horizontal = 24.dp, vertical = 20.dp),
        ) {
            Surface(
                color = Color(0xF50B0C10),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .widthIn(min = 280.dp, max = 380.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF171923))
                                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(10.dp)),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = CinemaRed,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = title,
                                    color = OttStudioPalette.TextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (subtitle.isNotBlank()) {
                                    Text(
                                        text = subtitle,
                                        color = OttStudioPalette.TextMuted,
                                        fontSize = 11.sp,
                                    )
                                }
                            }
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(
                                    width = if (closeFocused) 2.dp else 1.dp,
                                    color = if (closeFocused) Color.White else Color.White.copy(alpha = 0.12f),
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
                                contentDescription = "Close",
                                tint = OttStudioPalette.TextPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    content()
                }
            }
        }
    }
}

@Composable
private fun PlayerSelectionRow(
    primaryText: String,
    secondaryText: String,
    badgeText: String = "",
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    selected -> Color(0xFF1A151B)
                    focused -> Color(0xFF1C1F2A)
                    else -> Color(0xFF13151C)
                },
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused -> Color.White
                    selected -> CinemaRed.copy(alpha = 0.85f)
                    else -> Color.White.copy(alpha = 0.07f)
                },
                shape = RoundedCornerShape(12.dp),
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (selected) CinemaRed else Color.White.copy(alpha = 0.16f)),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = primaryText,
                color = OttStudioPalette.TextPrimary,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (secondaryText.isNotBlank()) {
                Text(
                    text = secondaryText,
                    color = OttStudioPalette.TextMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (badgeText.isNotBlank()) {
            Text(
                text = badgeText,
                color = if (selected) Color.White else OttStudioPalette.TextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (selected) CinemaRed.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.07f))
                    .border(
                        1.dp,
                        if (selected) CinemaRed.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.08f),
                        RoundedCornerShape(6.dp),
                    )
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "Selected",
                tint = CinemaRed,
                modifier = Modifier.size(16.dp),
            )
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
