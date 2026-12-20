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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.HighQuality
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
                    onRetry = viewModel::retryActiveOrFallback,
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
    onRetry: () -> Unit,
    onClearBanner: () -> Unit,
    onAdjustBrightness: (Float) -> Unit,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    var controlsVisible by remember { mutableStateOf(true) }
    var activeModal by remember { mutableStateOf(PlayerSheetModal.NONE) }
    var gestureBadgeText by remember { mutableStateOf<String?>(null) }
    var gestureBadgeTimestamp by remember { mutableLongStateOf(0L) }
    var interactionTick by remember { mutableLongStateOf(0L) }
    var dragAccumulatedY by remember { mutableFloatStateOf(0f) }

    val playPauseFocus = remember { FocusRequester() }

    LaunchedEffect(controlsVisible, interactionTick, activeModal) {
        if (controlsVisible && activeModal == PlayerSheetModal.NONE) {
            delay(4_500L)
            controlsVisible = false
        }
    }

    LaunchedEffect(state.statusBanner) {
        if (state.statusBanner != null) {
            delay(2_800L)
            onClearBanner()
        }
    }

    LaunchedEffect(gestureBadgeTimestamp) {
        if (gestureBadgeText != null) {
            delay(1_100L)
            gestureBadgeText = null
        }
    }

    BackHandler {
        when {
            activeModal != PlayerSheetModal.NONE -> activeModal = PlayerSheetModal.NONE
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
                if (activeModal != PlayerSheetModal.NONE) return@onPreviewKeyEvent false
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
                .pointerInput(totalWidthPx) {
                    detectTapGestures(
                        onTap = {
                            controlsVisible = !controlsVisible
                            interactionTick = System.currentTimeMillis()
                        },
                        onDoubleTap = { offset ->
                            val isLeft = offset.x < totalWidthPx * 0.45f
                            val delta = if (isLeft) -10_000L else 10_000L
                            onSeekBy(delta)
                            gestureBadgeText = if (isLeft) "-10s" else "+10s"
                            gestureBadgeTimestamp = System.currentTimeMillis()
                            interactionTick = System.currentTimeMillis()
                        },
                    )
                }
                .pointerInput(totalWidthPx, totalHeightPx) {
                    detectDragGestures(
                        onDragStart = { dragAccumulatedY = 0f },
                        onDrag = { change, dragAmount ->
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

        // Netflix-style Buffering Spinner with % + Shimmer during initial source probe
        if (state.isResolvingSources || (telemetry.isBuffering && state.fatalError == null)) {
            val shimmer = rememberOttShimmerBrush()
            Surface(
                color = Color(0xCC090A0D),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, OttStudioPalette.BorderStrong),
                shadowElevation = 0.dp,
                modifier = Modifier.align(Alignment.Center),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                ) {
                    if (state.isResolvingSources) {
                        Text(
                            text = "Finding best source...",
                            color = OttStudioPalette.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Box(
                            modifier = Modifier
                                .width(140.dp)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(shimmer),
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                color = OttStudioPalette.StarkWhite,
                                trackColor = Color.White.copy(alpha = 0.20f),
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(46.dp),
                            )
                            Text(
                                text = "${telemetry.bufferingPercent}%",
                                color = OttStudioPalette.StarkWhite,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            text = if (telemetry.usingSoftwareDecoder) {
                                "Buffering (SW Decode ${telemetry.bufferingPercent}%)"
                            } else {
                                "Buffering ${telemetry.bufferingPercent}%"
                            },
                            color = OttStudioPalette.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }

        // Status Toast Banner (auto-switch / audio track / quality switch feedback)
        AnimatedVisibility(
            visible = gestureBadgeText != null || state.statusBanner != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 60.dp),
        ) {
            Surface(
                color = Color(0xE014151B),
                shape = CircleShape,
                border = BorderStroke(1.dp, OttStudioPalette.BorderStrong),
                shadowElevation = 0.dp,
            ) {
                Text(
                    text = gestureBadgeText ?: state.statusBanner.orEmpty(),
                    color = OttStudioPalette.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                )
            }
        }

        // Actionable Fatal Error Card with exact root cause & source switch button
        if (state.fatalError != null) {
            Surface(
                color = OttStudioPalette.CardSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, OttStudioPalette.BorderStrong),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .fillMaxWidth(0.92f),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(20.dp),
                ) {
                    Text(
                        text = "Playback Issue",
                        color = OttStudioPalette.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = state.fatalError,
                        color = OttStudioPalette.TextSecondary,
                        fontSize = 13.sp,
                    )
                    if (state.errorDetails.isNotEmpty()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(OttStudioPalette.Background)
                                .padding(10.dp),
                        ) {
                            state.errorDetails.takeLast(3).forEach { msg ->
                                Text(
                                    text = "• $msg",
                                    color = OttStudioPalette.TextMuted,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OttPrimaryButton(
                            label = "Retry",
                            filledWhite = true,
                            onClick = onRetry,
                            modifier = Modifier.weight(1f),
                        )
                        if (state.rankedStreams.size > 1) {
                            OttPrimaryButton(
                                label = "Switch Source",
                                filledWhite = false,
                                onClick = { activeModal = PlayerSheetModal.SOURCES },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Netflix / Prime Style Top & Bottom Player HUD
        AnimatedVisibility(
            visible = controlsVisible && state.fatalError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0xCC090A0D),
                            0.28f to Color(0x22000000),
                            0.68f to Color(0x22000000),
                            1f to Color(0xE0090A0D),
                        ),
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                // Top Header Bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                ) {
                    HudIconButton(
                        icon = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        onClick = onExit,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.title,
                            color = OttStudioPalette.StarkWhite,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val metaSub = buildList {
                            if (state.subtitle.isNotBlank()) add(state.subtitle)
                            state.activeStream?.let { st ->
                                add("${st.source.providerName} · ${st.qualityLabel} ${st.streamFormat.name}")
                            }
                        }.joinToString(" · ")
                        if (metaSub.isNotBlank()) {
                            Text(
                                text = metaSub,
                                color = OttStudioPalette.TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Center Play / Rewind / Forward Controls
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    HudIconButton(
                        icon = Icons.Outlined.Replay10,
                        contentDescription = "Rewind 10s",
                        size = 52,
                        onClick = {
                            interactionTick = System.currentTimeMillis()
                            onSeekBy(-10_000L)
                        },
                    )
                    HudIconButton(
                        icon = if (telemetry.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = if (telemetry.isPlaying) "Pause" else "Play",
                        size = 64,
                        isPrimary = true,
                        onClick = {
                            interactionTick = System.currentTimeMillis()
                            onTogglePlayPause()
                        },
                        modifier = Modifier.focusRequester(playPauseFocus),
                    )
                    HudIconButton(
                        icon = Icons.Outlined.Forward10,
                        contentDescription = "Forward 10s",
                        size = 52,
                        onClick = {
                            interactionTick = System.currentTimeMillis()
                            onSeekBy(10_000L)
                        },
                    )
                }

                // Bottom Scrubber + Option Chips (Sources | Audio | Subtitles | Quality | Fit)
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                ) {
                    val dur = telemetry.durationMs.coerceAtLeast(1L)
                    val pos = telemetry.positionMs.coerceIn(0L, dur)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = formatDurationMs(pos),
                            color = OttStudioPalette.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Slider(
                            value = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
                            onValueChange = { fraction ->
                                interactionTick = System.currentTimeMillis()
                                onSeekTo((fraction * dur).toLong())
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = OttStudioPalette.StarkWhite,
                                activeTrackColor = OttStudioPalette.StarkWhite,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = formatDurationMs(telemetry.durationMs),
                            color = OttStudioPalette.TextSecondary,
                            fontSize = 12.sp,
                        )
                    }

                    // Bottom Options Bar (D-Pad focusable & scrollable on small phones)
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                    ) {
                        if (state.rankedStreams.isNotEmpty()) {
                            item {
                                PlayerOptionChip(
                                    icon = Icons.Outlined.Dns,
                                    label = "Sources (${state.rankedStreams.size})",
                                    onClick = { activeModal = PlayerSheetModal.SOURCES },
                                )
                            }
                        }
                        item {
                            PlayerOptionChip(
                                icon = Icons.Outlined.Audiotrack,
                                label = "Audio: ${telemetry.activeAudioLabel}",
                                onClick = { activeModal = PlayerSheetModal.AUDIO },
                            )
                        }
                        if (telemetry.subtitleTracks.isNotEmpty()) {
                            item {
                                PlayerOptionChip(
                                    icon = Icons.Outlined.ClosedCaption,
                                    label = "CC: ${telemetry.activeSubtitleLabel}",
                                    onClick = { activeModal = PlayerSheetModal.SUBTITLES },
                                )
                            }
                        }
                        if (telemetry.videoQualities.isNotEmpty()) {
                            item {
                                PlayerOptionChip(
                                    icon = Icons.Outlined.HighQuality,
                                    label = "Quality: ${telemetry.activeQualityLabel}",
                                    onClick = { activeModal = PlayerSheetModal.QUALITY },
                                )
                            }
                        }
                        item {
                            PlayerOptionChip(
                                icon = Icons.Outlined.AspectRatio,
                                label = "Screen: ${telemetry.resizeMode.label}",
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
                PlayerSelectionModal(
                    title = "Select Stream Source",
                    onDismiss = { activeModal = PlayerSheetModal.NONE },
                ) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(270.dp),
                    ) {
                        itemsIndexed(state.rankedStreams) { idx, stream ->
                            PlayerSelectionRow(
                                primaryText = stream.source.providerName,
                                secondaryText = stream.statusNote.ifBlank {
                                    "${stream.streamFormat.name} · ${stream.qualityLabel} · ${stream.latencyMs}ms"
                                },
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
            PlayerSheetModal.AUDIO -> {
                PlayerSelectionModal(
                    title = "Audio Track",
                    onDismiss = { activeModal = PlayerSheetModal.NONE },
                ) {
                    if (telemetry.audioTracks.isEmpty()) {
                        Text(
                            text = "Single audio track active in this stream.",
                            color = OttStudioPalette.TextSecondary,
                            fontSize = 13.sp,
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.height(220.dp),
                        ) {
                            items(telemetry.audioTracks, key = { it.id }) { track ->
                                PlayerSelectionRow(
                                    primaryText = track.label,
                                    secondaryText = track.detail,
                                    selected = track.isSelected,
                                    onClick = {
                                        onSelectAudioTrack(track)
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
                    title = "Subtitles & Captions",
                    onDismiss = { activeModal = PlayerSheetModal.NONE },
                ) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(220.dp),
                    ) {
                        item(key = "sub_off") {
                            PlayerSelectionRow(
                                primaryText = "Off",
                                secondaryText = "Disable captions",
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
                                secondaryText = track.detail,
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
                    onDismiss = { activeModal = PlayerSheetModal.NONE },
                ) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(240.dp),
                    ) {
                        item(key = "q_auto") {
                            PlayerSelectionRow(
                                primaryText = "Auto (Recommended)",
                                secondaryText = "Adapts to internet speed automatically",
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
                                secondaryText = track.detail,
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
private fun PlayerSelectionModal(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = OttStudioPalette.CardSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, OttStudioPalette.BorderStrong),
            shadowElevation = 0.dp,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                Text(
                    text = title,
                    color = OttStudioPalette.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                content()
                OttPrimaryButton(
                    label = "Close",
                    filledWhite = false,
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun PlayerSelectionRow(
    primaryText: String,
    secondaryText: String,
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
            .background(if (selected) OttStudioPalette.CardElevated else OttStudioPalette.Background)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused -> Color.White
                    selected -> OttStudioPalette.StarkWhite
                    else -> OttStudioPalette.BorderHairline
                },
                shape = RoundedCornerShape(12.dp),
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(14.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = primaryText,
                color = OttStudioPalette.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (secondaryText.isNotBlank()) {
                Text(
                    text = secondaryText,
                    color = OttStudioPalette.TextMuted,
                    fontSize = 11.sp,
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "Selected",
                tint = OttStudioPalette.StarkWhite,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun PlayerOptionChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xB814151B))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else OttStudioPalette.BorderStrong,
                shape = CircleShape,
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = OttStudioPalette.StarkWhite,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            color = OttStudioPalette.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun HudIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Int = 42,
    isPrimary: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(if (isPrimary) OttStudioPalette.StarkWhite else Color(0x9914151B))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else if (isPrimary) Color.Transparent else OttStudioPalette.BorderStrong,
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
            tint = if (isPrimary) OttStudioPalette.DarkInk else OttStudioPalette.StarkWhite,
            modifier = Modifier.size((size * 0.52f).dp),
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
