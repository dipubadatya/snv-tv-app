
package com.snv.ottplayer.presentation.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.util.Rational
import android.view.KeyEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.Crop169
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import com.snv.ottplayer.domain.model.AudioExtensionMode
import com.snv.ottplayer.domain.model.Channel
import com.snv.ottplayer.domain.model.DohProvider
import com.snv.ottplayer.domain.model.EpgProgram
import com.snv.ottplayer.domain.model.PlaybackTelemetry
import com.snv.ottplayer.domain.model.PlaybackTrackInfo
import com.snv.ottplayer.domain.model.PlayerConfig
import com.snv.ottplayer.domain.model.PlayerEngineKind
import com.snv.ottplayer.domain.model.PlaylistProvider
import com.snv.ottplayer.domain.model.VideoResizeMode
import com.snv.ottplayer.presentation.components.ChannelLogoImage
import com.snv.ottplayer.presentation.components.formatRemainingShort
import com.snv.ottplayer.presentation.components.formatTimeIST
import com.snv.ottplayer.presentation.components.getProgressFraction
import com.snv.ottplayer.presentation.components.tvFocusable
import com.snv.ottplayer.presentation.theme.SnvColors
import kotlinx.coroutines.delay

private enum class PlayerMenuPage {
    ROOT,
    QUALITY,
    ASPECT,
    AUDIO,
}

private val CinemaRed = Color(0xFFE50914)
private val PlayerMenuGlass = Color(0xF214171F)

@Composable
fun SnvVideoPlayerBox(
    channel: Channel?,
    allChannels: List<Channel>,
    favoriteIds: Set<String>,
    epgByChannelId: Map<String, List<EpgProgram>>,
    nowNextEpg: List<EpgProgram>,
    activeCategory: SnvCategorySelection,
    quickCategories: List<SnvCategorySelection>,
    config: PlayerConfig,
    telemetry: PlaybackTelemetry,
    soundBoostPercent: Int,
    isMuted: Boolean,
    theaterMode: Boolean,
    isFullscreen: Boolean,
    isWideScreen: Boolean,
    isInPipMode: Boolean,
    nowMs: Long,
    providers: List<PlaylistProvider>,
    selectedProviderId: String?,
    onBindSurface: (Channel, SurfaceView) -> Unit,
    onSurfaceLayoutChanged: (Int, Int, VideoResizeMode) -> Unit,
    onSelectChannel: (Channel, SurfaceView?) -> Unit,
    onZapChannel: (Int, SurfaceView?) -> Unit,
    onTogglePause: () -> Unit,
    onSeekBy: (Long) -> Boolean = { false },
    onSeekFraction: (Float) -> Boolean = { false },
    onToggleMute: () -> Unit,
    onCycleSoundBoost: () -> Unit,
    onSetSoundBoost: (Int) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    onSelectCategory: (SnvCategorySelection) -> Unit,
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
    modifier: Modifier = Modifier,
    hudEntryRequester: FocusRequester? = null,
    onMoveLeftFromBox: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var surfaceRef by remember { mutableStateOf<SurfaceView?>(null) }
    var showControls by remember { mutableStateOf(!isFullscreen) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var settingsOpen by remember { mutableStateOf(false) }
    var settingsMenuPage by remember { mutableStateOf(PlayerMenuPage.ROOT) }
    var channelDrawerOpen by remember { mutableStateOf(false) }
    var toastText by remember { mutableStateOf<String?>(null) }
    var digitTunerBuffer by remember { mutableStateOf("") }
    var isScrubbing by remember { mutableStateOf(false) }

    val rootPlayerRequester = remember { FocusRequester() }
    val internalHudPlayRequester = remember { FocusRequester() }
    val activeHudEntryRequester = hudEntryRequester ?: internalHudPlayRequester

    BackHandler(enabled = settingsOpen || channelDrawerOpen || (isFullscreen && showControls)) {
        when {
            settingsOpen -> settingsOpen = false
            channelDrawerOpen -> channelDrawerOpen = false
            isFullscreen && showControls -> showControls = false
        }
    }

    fun handleSeekStep(deltaMs: Long) {
        val sought = onSeekBy(deltaMs)
        toastText = when {
            sought && deltaMs < 0L -> "-10s"
            sought && deltaMs > 0L -> "+10s"
            else -> "Live broadcast"
        }
        showControls = true
        interactionTick++
    }

    fun tuneChannelByDigits(raw: String) {
        val target = raw.toIntOrNull() ?: return
        val match = allChannels.firstOrNull { it.number == target } ?: allChannels.getOrNull(target - 1)
        if (match != null) {
            onSelectChannel(match, surfaceRef)
            showControls = true
            interactionTick++
        }
    }

    LaunchedEffect(digitTunerBuffer) {
        if (digitTunerBuffer.isNotEmpty()) {
            delay(950L)
            val snapshot = digitTunerBuffer
            digitTunerBuffer = ""
            tuneChannelByDigits(snapshot)
        }
    }

    val nowProg = remember(nowNextEpg, nowMs) {
        nowNextEpg.firstOrNull { it.isLiveAt(nowMs) } ?: nowNextEpg.firstOrNull()
    }
    val isFavorite = channel != null && channel.id in favoriteIds

    LaunchedEffect(showControls, settingsOpen, channelDrawerOpen, isFullscreen, channel?.id) {
        if (!isFullscreen) return@LaunchedEffect
        if (!settingsOpen && !channelDrawerOpen) {
            delay(40L)
            if (showControls) {
                runCatching { activeHudEntryRequester.requestFocus() }
            } else {
                runCatching { rootPlayerRequester.requestFocus() }
            }
        }
    }

    // Auto-hide controls after 3.4 seconds; resets on click, scrub drag, OR D-Pad movement
    LaunchedEffect(showControls, interactionTick, telemetry.isPlaying, settingsOpen, channelDrawerOpen, isFullscreen, isScrubbing) {
        if (showControls && telemetry.isPlaying && !settingsOpen && !channelDrawerOpen && !isScrubbing) {
            delay(3_400L)
            showControls = false
        }
    }

    LaunchedEffect(toastText) {
        if (toastText != null) {
            delay(1_300L)
            toastText = null
        }
    }

    val containerBg = Color.Black
    val qualityTag = remember(telemetry.videoHeight, channel?.isHd) {
        when {
            telemetry.videoHeight > 0 -> "${telemetry.videoHeight}p"
            channel?.isHd == true -> "HD"
            else -> null
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .background(containerBg)
            .clipToBounds()
            .then(
                if (isFullscreen) {
                    Modifier
                        .focusRequester(rootPlayerRequester)
                        .focusable()
                } else {
                    Modifier
                },
            )
            .onPreviewKeyEvent { ev ->
                val native = ev.nativeKeyEvent
                if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false

                // Direct 0..9 TV Remote & PC keyboard numeric channel entry inside player
                val digitChar = when (native.keyCode) {
                    in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> ('0' + (native.keyCode - KeyEvent.KEYCODE_0)).toString()
                    in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> ('0' + (native.keyCode - KeyEvent.KEYCODE_NUMPAD_0)).toString()
                    else -> null
                }
                if (digitChar != null && !settingsOpen && !channelDrawerOpen && !native.isCtrlPressed && !native.isAltPressed) {
                    if (digitTunerBuffer.length < 4) digitTunerBuffer += digitChar
                    return@onPreviewKeyEvent true
                }
                if (digitTunerBuffer.isNotEmpty() && (native.keyCode == KeyEvent.KEYCODE_ENTER || native.keyCode == KeyEvent.KEYCODE_DPAD_CENTER)) {
                    val snapshot = digitTunerBuffer
                    digitTunerBuffer = ""
                    tuneChannelByDigits(snapshot)
                    return@onPreviewKeyEvent true
                }

                // Keep controls alive on ANY D-Pad navigation when OSD is open
                if (showControls) {
                    interactionTick++
                }

                when (native.keyCode) {
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                    KeyEvent.KEYCODE_BUTTON_SELECT,
                    KeyEvent.KEYCODE_BUTTON_A,
                    -> {
                        if (!showControls && !settingsOpen && !channelDrawerOpen) {
                            if (isFullscreen) {
                                // Original TV shortcut: OK opens Quick Channel List / Mini-Guide without stopping video
                                channelDrawerOpen = true
                            } else {
                                showControls = true
                                interactionTick++
                            }
                            true
                        } else {
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (!showControls && !settingsOpen && !channelDrawerOpen) {
                            onZapChannel(-1, surfaceRef)
                            toastText = "Previous channel"
                            true
                        } else {
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (!showControls && !settingsOpen && !channelDrawerOpen) {
                            onZapChannel(1, surfaceRef)
                            toastText = "Next channel"
                            true
                        } else {
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (!showControls && !settingsOpen && !channelDrawerOpen) {
                            if (isFullscreen) {
                                val stepDir = if (native.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) 1 else -1
                                if (telemetry.isSeekable && telemetry.durationMs > 0L) {
                                    handleSeekStep(stepDir * 10_000L)
                                } else if (quickCategories.isNotEmpty()) {
                                    val curIdx = quickCategories.indexOfFirst {
                                        it.type == activeCategory.type &&
                                            it.value.equals(activeCategory.value, ignoreCase = true)
                                    }.let { if (it < 0) 0 else it }
                                    val nextIdx = ((curIdx + stepDir) % quickCategories.size + quickCategories.size) % quickCategories.size
                                    val nextCat = quickCategories[nextIdx]
                                    onSelectCategory(nextCat)
                                    toastText = "Category: ${nextCat.label}"
                                } else {
                                    showControls = true
                                    interactionTick++
                                }
                            } else if (native.keyCode == KeyEvent.KEYCODE_DPAD_LEFT && onMoveLeftFromBox != null) {
                                onMoveLeftFromBox()
                            } else {
                                showControls = true
                                interactionTick++
                            }
                            true
                        } else {
                            false
                        }
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_MEDIA_PLAY,
                    KeyEvent.KEYCODE_MEDIA_PAUSE,
                    KeyEvent.KEYCODE_SPACE,
                    -> {
                        onTogglePause()
                        showControls = true
                        interactionTick++
                        true
                    }
                    KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_MEDIA_NEXT -> {
                        onZapChannel(1, surfaceRef)
                        showControls = true
                        interactionTick++
                        true
                    }
                    KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                        onZapChannel(-1, surfaceRef)
                        showControls = true
                        interactionTick++
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_J, KeyEvent.KEYCODE_LEFT_BRACKET -> {
                        handleSeekStep(-10_000L)
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_RIGHT_BRACKET -> {
                        handleSeekStep(10_000L)
                        true
                    }
                    KeyEvent.KEYCODE_F, KeyEvent.KEYCODE_F11 -> {
                        onToggleFullscreen()
                        true
                    }
                    KeyEvent.KEYCODE_M, KeyEvent.KEYCODE_VOLUME_MUTE -> {
                        onToggleMute()
                        toastText = if (isMuted) "Unmuted" else "Muted"
                        showControls = true
                        interactionTick++
                        true
                    }
                    KeyEvent.KEYCODE_T -> {
                        if (isWideScreen && !isFullscreen) {
                            onToggleTheater()
                            true
                        } else {
                            false
                        }
                    }
                    KeyEvent.KEYCODE_R -> {
                        onCycleResizeMode()
                        toastText = "Aspect ratio updated"
                        showControls = true
                        interactionTick++
                        true
                    }
                    KeyEvent.KEYCODE_I, KeyEvent.KEYCODE_INFO -> {
                        showControls = !showControls
                        if (showControls) interactionTick++
                        true
                    }
                    KeyEvent.KEYCODE_L, KeyEvent.KEYCODE_C -> {
                        channelDrawerOpen = !channelDrawerOpen
                        settingsOpen = false
                        showControls = true
                        true
                    }
                    KeyEvent.KEYCODE_A -> {
                        settingsMenuPage = PlayerMenuPage.AUDIO
                        settingsOpen = true
                        channelDrawerOpen = false
                        showControls = true
                        true
                    }
                    KeyEvent.KEYCODE_Q -> {
                        settingsMenuPage = PlayerMenuPage.QUALITY
                        settingsOpen = true
                        channelDrawerOpen = false
                        showControls = true
                        true
                    }
                    KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS -> {
                        settingsMenuPage = PlayerMenuPage.ROOT
                        settingsOpen = !settingsOpen
                        channelDrawerOpen = false
                        showControls = true
                        true
                    }
                    KeyEvent.KEYCODE_ESCAPE,
                    KeyEvent.KEYCODE_BACK,
                    KeyEvent.KEYCODE_BUTTON_B,
                    -> {
                        when {
                            settingsOpen -> {
                                settingsOpen = false
                                true
                            }
                            channelDrawerOpen -> {
                                channelDrawerOpen = false
                                true
                            }
                            showControls && isFullscreen -> {
                                showControls = false
                                true
                            }
                            isFullscreen -> {
                                onToggleFullscreen()
                                true
                            }
                            else -> false
                        }
                    }
                    else -> false
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                showControls = !showControls
                interactionTick++
            },
    ) {
        val density = LocalDensity.current
        val containerW = with(density) { maxWidth.toPx().toInt() }.coerceAtLeast(1)
        val containerH = with(density) { maxHeight.toPx().toInt() }.coerceAtLeast(1)
        val isCompactBox = maxHeight < 250.dp

        if (channel == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF121214))
                    .then(hudEntryRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                    .onPreviewKeyEvent { ev ->
                        if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
                            ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT &&
                            onMoveLeftFromBox != null
                        ) {
                            onMoveLeftFromBox()
                            true
                        } else {
                            false
                        }
                    }
                    .focusable(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Surface(
                    color = SnvColors.SurfaceGlassPlayer,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.11f)),
                    modifier = Modifier.size(52.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Tv,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Pick a channel to start watching",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        } else {
            val videoAspect = when (config.resizeMode) {
                VideoResizeMode.RATIO_16_9 -> 16f / 9f
                VideoResizeMode.RATIO_4_3 -> 4f / 3f
                VideoResizeMode.FIT, VideoResizeMode.FILL -> {
                    if (telemetry.videoWidth > 0 && telemetry.videoHeight > 0) {
                        telemetry.videoWidth.toFloat() / telemetry.videoHeight.toFloat()
                    } else {
                        16f / 9f
                    }
                }
            }

            val (targetW, targetH) = remember(containerW, containerH, videoAspect, config.resizeMode) {
                val cRatio = containerW.toFloat() / containerH.toFloat()
                when (config.resizeMode) {
                    VideoResizeMode.RATIO_16_9 -> containerW to containerH
                    VideoResizeMode.FILL -> {
                        if (cRatio > videoAspect) {
                            containerW to (containerW / videoAspect).toInt()
                        } else {
                            (containerH * videoAspect).toInt() to containerH
                        }
                    }
                    else -> {
                        if (cRatio > videoAspect) {
                            (containerH * videoAspect).toInt() to containerH
                        } else {
                            containerW to (containerW / videoAspect).toInt()
                        }
                    }
                }
            }

            val widthDp = with(density) { targetW.toDp() }
            val heightDp = with(density) { targetH.toDp() }
            val latestChannel by rememberUpdatedState(channel)
            val latestResizeMode by rememberUpdatedState(config.resizeMode)

            LaunchedEffect(containerW, containerH, config.resizeMode, channel.id) {
                onSurfaceLayoutChanged(containerW, containerH, config.resizeMode)
            }

            AndroidView(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(widthDp)
                    .height(heightDp),
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        keepScreenOn = true
                        layoutParams = FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                        )
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                surfaceRef = this@apply
                                onBindSurface(latestChannel, this@apply)
                            }

                            override fun surfaceChanged(
                                holder: SurfaceHolder,
                                format: Int,
                                width: Int,
                                height: Int,
                            ) {
                                onSurfaceLayoutChanged(containerW, containerH, latestResizeMode)
                            }

                            override fun surfaceDestroyed(holder: SurfaceHolder) {
                                keepScreenOn = false
                                if (surfaceRef == this@apply) {
                                    surfaceRef = null
                                }
                            }
                        })
                    }
                },
                update = { sv ->
                    if (surfaceRef !== sv) {
                        surfaceRef = sv
                    }
                    val shouldStayAwake = telemetry.isPlaying || telemetry.isBuffering || telemetry.isRetrying
                    if (sv.keepScreenOn != shouldStayAwake) {
                        sv.keepScreenOn = shouldStayAwake
                    }
                },
            )

            LaunchedEffect(channel.id) {
                val sv = surfaceRef
                if (sv != null) {
                    onBindSurface(channel, sv)
                }
            }

            if (!isInPipMode) {
                if (digitTunerBuffer.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = if (isFullscreen) 24.dp else 14.dp, end = 20.dp),
                    ) {
                        Surface(
                            color = SnvColors.SurfaceSheet,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, SnvColors.AccentCyan),
                            shadowElevation = 16.dp,
                        ) {
                            Text(
                                text = "TUNE · CH $digitTunerBuffer",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                toastText?.let { msg ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = if (isFullscreen) 56.dp else 44.dp),
                    ) {
                        Surface(
                            color = SnvColors.SurfaceGlassPlayer,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        ) {
                            Text(
                                text = msg,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                if ((telemetry.isBuffering || telemetry.isRetrying) && telemetry.statusNotice == null) {
                    Box(modifier = Modifier.align(Alignment.Center)) {
                        Surface(
                            color = SnvColors.SurfaceGlassPlayer,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                )
                                Text(
                                    text = telemetry.loadingStage
                                        ?: if (telemetry.isRetrying) {
                                            "Reconnecting..."
                                        } else {
                                            "Loading stream..."
                                        },
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }

                telemetry.statusNotice?.let { notice ->
                    StreamOfflineOverlay(
                        notice = notice,
                        detail = telemetry.statusDetail
                            ?: "Please wait while we reconnect automatically, or switch to another channel.",
                        isFullscreen = isFullscreen,
                        providers = providers,
                        selectedProviderId = selectedProviderId,
                        onRetryPlayback = onRetryPlayback,
                        onNextChannel = { onZapChannel(1, surfaceRef) },
                        onSelectProvider = onSelectProvider,
                    )
                }

                val osdVisible =
                    (showControls || !telemetry.isPlaying || settingsOpen || channelDrawerOpen) &&
                            telemetry.statusNotice == null

                AnimatedVisibility(
                    visible = osdVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(84.dp)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent),
                                    ),
                                ),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(if (isFullscreen) 172.dp else 142.dp)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f), Color.Black.copy(alpha = 0.90f)),
                                    ),
                                ),
                        )

                        // TOP BAR (Transparent Breathable Channel Lockup + Borderless Quick Pin/PiP)
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .padding(horizontal = if (isFullscreen) 22.dp else if (isWideScreen) 16.dp else 12.dp, vertical = if (isFullscreen) 18.dp else 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            val titleShadow = Shadow(
                                color = Color.Black.copy(alpha = 0.72f),
                                offset = Offset(0f, 1.5f),
                                blurRadius = 6f,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f, fill = false),
                            ) {
                                ChannelLogoImage(
                                    logoUrl = channel.logoUrl,
                                    channelName = channel.name,
                                    shape = RoundedCornerShape(7.dp),
                                    backgroundColor = Color.Transparent,
                                    padding = 0.dp,
                                    modifier = Modifier.size(if (isFullscreen) 34.dp else 28.dp),
                                )
                                Column {
                                    Text(
                                        text = channel.name,
                                        style = TextStyle(
                                            color = Color.White,
                                            fontSize = if (isFullscreen) 15.sp else 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            shadow = titleShadow,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (qualityTag != null) {
                                        Text(
                                            text = qualityTag,
                                            style = TextStyle(
                                                color = Color.White.copy(alpha = 0.78f),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                shadow = titleShadow,
                                            ),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.width(12.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                PlayerCircleBtn(
                                    icon = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                    tint = if (isFavorite) SnvColors.FavGold else Color.White.copy(alpha = 0.92f),
                                    active = false,
                                    contentDescription = "Favourite",
                                    onClick = {
                                        onToggleFavorite(channel)
                                        interactionTick++
                                    },
                                )
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    PlayerCircleBtn(
                                        icon = Icons.Filled.PictureInPictureAlt,
                                        tint = Color.White.copy(alpha = 0.92f),
                                        active = false,
                                        contentDescription = "Picture in picture",
                                        onClick = {
                                            enterPipIfPossible(context, telemetry)
                                        },
                                    )
                                }
                            }
                        }

                        // CENTER CINEMA TRANSPORT CONTROLS: [Prev CH]  [-10s]  [Play/Pause]  [+10s]  [Next CH]
                        val zapBtnSize = when {
                            isFullscreen -> 44.dp
                            isCompactBox -> 32.dp
                            else -> 38.dp
                        }
                        val seekBtnSize = when {
                            isFullscreen -> 50.dp
                            isCompactBox -> 38.dp
                            else -> 44.dp
                        }
                        val playBtnSize = when {
                            isFullscreen -> 68.dp
                            isCompactBox -> 46.dp
                            else -> 58.dp
                        }
                        Row(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .then(if (isCompactBox) Modifier.padding(bottom = 14.dp) else Modifier),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (isFullscreen) 22.dp else if (isCompactBox) 10.dp else 16.dp),
                        ) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.56f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                                modifier = Modifier
                                    .size(zapBtnSize)
                                    .clip(CircleShape)
                                    .tvFocusable(shape = CircleShape)
                                    .onPreviewKeyEvent { ev ->
                                        if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
                                            ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT &&
                                            !isFullscreen &&
                                            onMoveLeftFromBox != null
                                        ) {
                                            onMoveLeftFromBox()
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                    .clickable {
                                        onZapChannel(-1, surfaceRef)
                                        interactionTick++
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.SkipPrevious,
                                        contentDescription = "Previous channel",
                                        tint = Color.White,
                                        modifier = Modifier.size(if (isCompactBox) 18.dp else 21.dp),
                                    )
                                }
                            }

                            Surface(
                                color = Color.Black.copy(alpha = 0.56f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                modifier = Modifier
                                    .size(seekBtnSize)
                                    .clip(CircleShape)
                                    .tvFocusable(shape = CircleShape)
                                    .clickable { handleSeekStep(-10_000L) },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Replay10,
                                        contentDescription = "Rewind 10 seconds",
                                        tint = Color.White,
                                        modifier = Modifier.size(if (isFullscreen) 26.dp else if (isCompactBox) 20.dp else 23.dp),
                                    )
                                }
                            }

                            Surface(
                                color = Color.Black.copy(alpha = 0.62f),
                                shape = CircleShape,
                                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.28f)),
                                shadowElevation = 10.dp,
                                modifier = Modifier
                                    .size(playBtnSize)
                                    .clip(CircleShape)
                                    .focusRequester(activeHudEntryRequester)
                                    .tvFocusable(shape = CircleShape)
                                    .clickable {
                                        onTogglePause()
                                        interactionTick++
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (telemetry.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = if (telemetry.isPlaying) "Pause" else "Play",
                                        tint = Color.White,
                                        modifier = Modifier.size(if (isFullscreen) 34.dp else if (isCompactBox) 24.dp else 28.dp),
                                    )
                                }
                            }

                            Surface(
                                color = Color.Black.copy(alpha = 0.56f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                modifier = Modifier
                                    .size(seekBtnSize)
                                    .clip(CircleShape)
                                    .tvFocusable(shape = CircleShape)
                                    .clickable { handleSeekStep(10_000L) },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Forward10,
                                        contentDescription = "Forward 10 seconds",
                                        tint = Color.White,
                                        modifier = Modifier.size(if (isFullscreen) 26.dp else if (isCompactBox) 20.dp else 23.dp),
                                    )
                                }
                            }

                            Surface(
                                color = Color.Black.copy(alpha = 0.56f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                                modifier = Modifier
                                    .size(zapBtnSize)
                                    .clip(CircleShape)
                                    .tvFocusable(shape = CircleShape)
                                    .clickable {
                                        onZapChannel(1, surfaceRef)
                                        interactionTick++
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.SkipNext,
                                        contentDescription = "Next channel",
                                        tint = Color.White,
                                        modifier = Modifier.size(if (isCompactBox) 18.dp else 21.dp),
                                    )
                                }
                            }
                        }

                        // BOTTOM CINEMA BAR (Clean Title + Interactive Scrub Track + Quick Icons)
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(if (isFullscreen) 20.dp else if (isWideScreen) 16.dp else 12.dp),
                        ) {
                            Text(
                                text = nowProg?.title ?: channel.name,
                                color = Color.White,
                                fontSize = if (isFullscreen) 18.sp else if (isWideScreen) 16.sp else 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )

                            Spacer(Modifier.height(8.dp))

                            val streamHasDuration = telemetry.durationMs > 0L
                            val playProgress = when {
                                streamHasDuration -> (telemetry.positionMs.toFloat() / telemetry.durationMs.toFloat()).coerceIn(0.01f, 1f)
                                nowProg != null -> getProgressFraction(nowProg.startTimeMs, nowProg.endTimeMs, nowMs).coerceIn(0.03f, 1f)
                                else -> 1f
                            }
                            val bufferedProgress = if (streamHasDuration) {
                                (telemetry.bufferedMs.toFloat() / telemetry.durationMs.toFloat()).coerceIn(playProgress, 1f)
                            } else {
                                0f
                            }

                            CinemaSeekTrackBar(
                                progress = playProgress,
                                bufferedProgress = bufferedProgress,
                                durationMs = telemetry.durationMs,
                                isSeekable = telemetry.isSeekable,
                                onScrubbingChanged = { scrubbing ->
                                    isScrubbing = scrubbing
                                    if (scrubbing) interactionTick++
                                },
                                onSeekFraction = { f ->
                                    val sought = onSeekFraction(f)
                                    if (!sought) {
                                        toastText = "Live broadcast"
                                    } else if (telemetry.durationMs > 0L) {
                                        val targetMs = (f * telemetry.durationMs).toLong()
                                        toastText = formatPlayerClock(targetMs)
                                    }
                                    interactionTick++
                                },
                                onSeekStep = { deltaMs ->
                                    handleSeekStep(deltaMs)
                                },
                            )

                            Spacer(Modifier.height(6.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                // Bottom-Left Controls: Play/Pause, Mute, Sound Boost, Live / Time Readout
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.14f))
                                            .tvFocusable(shape = CircleShape)
                                            .clickable {
                                                onTogglePause()
                                                interactionTick++
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (telemetry.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = if (telemetry.isPlaying) "Pause" else "Play",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }

                                    PlayerCircleBtn(
                                        icon = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                        tint = if (isMuted) SnvColors.WarnAmber else Color.White.copy(alpha = 0.92f),
                                        active = false,
                                        contentDescription = if (isMuted) "Unmute" else "Mute",
                                        onClick = {
                                            onToggleMute()
                                            interactionTick++
                                        },
                                    )

                                    Box(
                                        modifier = Modifier
                                            .height(28.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (soundBoostPercent > 100) Color.White.copy(alpha = 0.92f)
                                                else Color.White.copy(alpha = 0.10f),
                                            )
                                            .tvFocusable(shape = RoundedCornerShape(8.dp))
                                            .clickable {
                                                onCycleSoundBoost()
                                                val next = when (soundBoostPercent) {
                                                    100 -> 150
                                                    150 -> 200
                                                    200 -> 300
                                                    else -> 100
                                                }
                                                toastText = "Boost $next%"
                                                interactionTick++
                                            }
                                            .padding(horizontal = 9.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = if (soundBoostPercent > 100) "${soundBoostPercent}%" else "1×",
                                            color = if (soundBoostPercent > 100) SnvColors.ActivePillText else Color.White.copy(alpha = 0.88f),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }

                                    if (!isCompactBox) {
                                        if (telemetry.durationMs > 0L && !telemetry.isLiveStream) {
                                            Text(
                                                text = "${formatPlayerClock(telemetry.positionMs)} / ${formatPlayerClock(telemetry.durationMs)}",
                                                color = Color.White.copy(alpha = 0.72f),
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                            )
                                        } else {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(CinemaRed),
                                                )
                                                Text(
                                                    text = if (nowProg != null) {
                                                        "LIVE · ${formatRemainingShort(nowProg.endTimeMs, nowMs)}"
                                                    } else {
                                                        "LIVE"
                                                    },
                                                    color = Color.White.copy(alpha = 0.76f),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }

                                // Bottom-Right Controls: Audio Track, Aspect Ratio, Settings Gear, Channels, Theater, Fullscreen
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(if (isFullscreen || isWideScreen) 6.dp else 3.dp),
                                ) {
                                    PlayerCircleBtn(
                                        icon = Icons.Filled.GraphicEq,
                                        tint = if (settingsOpen && settingsMenuPage == PlayerMenuPage.AUDIO) SnvColors.ActivePillText else Color.White.copy(alpha = 0.90f),
                                        active = settingsOpen && settingsMenuPage == PlayerMenuPage.AUDIO,
                                        contentDescription = "Audio track",
                                        onClick = {
                                            if (settingsOpen && settingsMenuPage == PlayerMenuPage.AUDIO) {
                                                settingsOpen = false
                                            } else {
                                                settingsMenuPage = PlayerMenuPage.AUDIO
                                                settingsOpen = true
                                                channelDrawerOpen = false
                                            }
                                            interactionTick++
                                        },
                                    )
                                    PlayerCircleBtn(
                                        icon = Icons.Filled.AspectRatio,
                                        tint = if (settingsOpen && settingsMenuPage == PlayerMenuPage.ASPECT) SnvColors.ActivePillText else Color.White.copy(alpha = 0.90f),
                                        active = settingsOpen && settingsMenuPage == PlayerMenuPage.ASPECT,
                                        contentDescription = "Aspect ratio",
                                        onClick = {
                                            if (settingsOpen && settingsMenuPage == PlayerMenuPage.ASPECT) {
                                                settingsOpen = false
                                            } else {
                                                settingsMenuPage = PlayerMenuPage.ASPECT
                                                settingsOpen = true
                                                channelDrawerOpen = false
                                            }
                                            interactionTick++
                                        },
                                    )
                                    PlayerCircleBtn(
                                        icon = Icons.Filled.Settings,
                                        tint = if (settingsOpen && settingsMenuPage == PlayerMenuPage.ROOT) SnvColors.ActivePillText else Color.White.copy(alpha = 0.90f),
                                        active = settingsOpen && settingsMenuPage == PlayerMenuPage.ROOT,
                                        contentDescription = "Player settings",
                                        onClick = {
                                            if (settingsOpen && settingsMenuPage == PlayerMenuPage.ROOT) {
                                                settingsOpen = false
                                            } else {
                                                settingsMenuPage = PlayerMenuPage.ROOT
                                                settingsOpen = true
                                                channelDrawerOpen = false
                                            }
                                            interactionTick++
                                        },
                                    )
                                    PlayerCircleBtn(
                                        icon = Icons.AutoMirrored.Filled.List,
                                        tint = if (channelDrawerOpen) SnvColors.ActivePillText else Color.White.copy(alpha = 0.90f),
                                        active = channelDrawerOpen,
                                        contentDescription = "Channels",
                                        onClick = {
                                            channelDrawerOpen = !channelDrawerOpen
                                            settingsOpen = false
                                            interactionTick++
                                        },
                                    )
                                    if (isWideScreen && !isFullscreen) {
                                        PlayerCircleBtn(
                                            icon = Icons.Outlined.Crop169,
                                            tint = if (theaterMode) SnvColors.ActivePillText else Color.White.copy(alpha = 0.90f),
                                            active = theaterMode,
                                            contentDescription = if (theaterMode) "Smaller player" else "Bigger player",
                                            onClick = {
                                                onToggleTheater()
                                                interactionTick++
                                            },
                                        )
                                    }
                                    PlayerCircleBtn(
                                        icon = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                        tint = Color.White.copy(alpha = 0.92f),
                                        active = false,
                                        contentDescription = if (isFullscreen) "Exit full screen" else "Full screen",
                                        onClick = onToggleFullscreen,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (settingsOpen && channel != null) {
        SnvPlayerSettingsSheet(
            initialMenu = settingsMenuPage,
            soundBoostPercent = soundBoostPercent,
            config = config,
            telemetry = telemetry,
            isWideScreen = isWideScreen || isFullscreen,
            isFullscreen = isFullscreen,
            theaterMode = theaterMode,
            onToggleTheater = if (isWideScreen && !isFullscreen) {
                {
                    onToggleTheater()
                    toastText = if (theaterMode) "Standard view" else "Theater mode"
                }
            } else {
                null
            },
            onSetSoundBoost = { pct ->
                onSetSoundBoost(pct)
                toastText = "Boost $pct%"
            },
            onSetResizeMode = { mode ->
                onSetResizeMode(mode)
                toastText = when (mode) {
                    VideoResizeMode.FIT -> "Fit (Default)"
                    VideoResizeMode.FILL -> "Smart Fill"
                    VideoResizeMode.RATIO_16_9 -> "Crop / 16:9"
                    VideoResizeMode.RATIO_4_3 -> "4:3 Classic"
                }
                settingsOpen = false
            },
            onTrackSelect = { tr ->
                onTrackSelect(tr)
                settingsOpen = false
            },
            onResetAutoQuality = {
                onResetAutoQuality()
                settingsOpen = false
            },
            onDismiss = { settingsOpen = false },
        )
    }

    if (channelDrawerOpen && channel != null) {
        SnvPlayerChannelDrawer(
            currentChannel = channel,
            allChannels = allChannels,
            epgByChannelId = epgByChannelId,
            activeCategory = activeCategory,
            quickCategories = quickCategories,
            nowMs = nowMs,
            onSelectCategory = onSelectCategory,
            onSelectChannel = { picked ->
                onSelectChannel(picked, surfaceRef)
            },
            onOpenSettings = {
                channelDrawerOpen = false
                settingsMenuPage = PlayerMenuPage.ROOT
                settingsOpen = true
            },
            onDismiss = { channelDrawerOpen = false },
        )
    }
}

@Composable
private fun PlayerCircleBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    active: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(if (active) Color.White else Color.Transparent)
            .tvFocusable(shape = CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun CinemaSeekTrackBar(
    progress: Float,
    bufferedProgress: Float,
    durationMs: Long,
    isSeekable: Boolean,
    onScrubbingChanged: (Boolean) -> Unit,
    onSeekFraction: (Float) -> Unit,
    onSeekStep: (Long) -> Unit,
) {
    var widthPx by remember { mutableIntStateOf(1) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    var focused by remember { mutableStateOf(false) }

    val latestProgress by rememberUpdatedState(progress)
    val latestOnScrubbing by rememberUpdatedState(onScrubbingChanged)
    val latestOnSeekFraction by rememberUpdatedState(onSeekFraction)

    val displayedPct = if (dragging) dragFraction else progress.coerceIn(0.01f, 1f)
    val barHeight = if (dragging || focused) 5.dp else 3.5.dp
    val knobSize = if (dragging || focused) 14.dp else 10.dp

    Column(modifier = Modifier.fillMaxWidth()) {
        if (dragging && durationMs > 0L) {
            val previewMs = (dragFraction * durationMs).toLong().coerceIn(0L, durationMs)
            Box(
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.84f))
                    .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = formatPlayerClock(previewMs),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(8.dp))
                .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
                .onFocusChanged { focused = it.isFocused }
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
                .tvFocusable(shape = RoundedCornerShape(8.dp))
                .pointerInput(isSeekable) {
                    detectTapGestures { offset ->
                        if (!isSeekable) {
                            latestOnSeekFraction(0f)
                            return@detectTapGestures
                        }
                        val tapped = (offset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                        latestOnSeekFraction(tapped)
                    }
                }
                .pointerInput(isSeekable) {
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            if (!isSeekable) {
                                latestOnSeekFraction(0f)
                                return@detectHorizontalDragGestures
                            }
                            dragging = true
                            latestOnScrubbing(true)
                            dragFraction = (startOffset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, _ ->
                            if (!isSeekable) return@detectHorizontalDragGestures
                            change.consume()
                            dragFraction = (change.position.x / widthPx.toFloat()).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            if (!dragging) return@detectHorizontalDragGestures
                            val target = dragFraction
                            dragging = false
                            latestOnScrubbing(false)
                            latestOnSeekFraction(target)
                        },
                        onDragCancel = {
                            dragging = false
                            latestOnScrubbing(false)
                            dragFraction = latestProgress
                        },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            // Dual-layer OTT progress bar: semi-transparent grey buffered chunks + solid white playback track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.24f)),
            ) {
                if (bufferedProgress > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(bufferedProgress.coerceIn(0f, 1f))
                            .background(Color.White.copy(alpha = 0.45f)),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(displayedPct)
                        .background(Color.White),
                )
            }

            // Crisp white thumb dot positioned accurately along track
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (displayedPct > 0.015f) {
                    Spacer(Modifier.weight(displayedPct.coerceAtMost(0.99f)))
                }
                Box(
                    modifier = Modifier
                        .size(knobSize)
                        .clip(CircleShape)
                        .background(Color.White),
                )
                val rem = (1f - displayedPct).coerceAtLeast(0.001f)
                if (displayedPct < 0.99f) {
                    Spacer(Modifier.weight(rem))
                }
            }
        }
    }
}

private fun formatPlayerClock(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0L) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
    }
}

private fun extractVideoHeightPx(track: PlaybackTrackInfo): Int {
    Regex("""\d+\s*[x×]\s*(\d+)""", RegexOption.IGNORE_CASE).find(track.label)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
        return it
    }
    Regex("""(\d{3,4})\s*p""", RegexOption.IGNORE_CASE).find(track.label)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
        return it
    }
    return 0
}

private fun formatVideoBitrateMbps(bitrate: Int): String? {
    if (bitrate <= 0) return null
    val mbps = bitrate / 1_000_000.0
    return if (mbps >= 0.1) {
        String.format(java.util.Locale.US, "%.1f Mbps", mbps)
    } else {
        "${bitrate / 1000} Kbps"
    }
}

@Composable
private fun SnvPlayerSettingsSheet(
    initialMenu: PlayerMenuPage,
    soundBoostPercent: Int,
    config: PlayerConfig,
    telemetry: PlaybackTelemetry,
    isWideScreen: Boolean,
    isFullscreen: Boolean,
    theaterMode: Boolean,
    onToggleTheater: (() -> Unit)? = null,
    onSetSoundBoost: (Int) -> Unit,
    onSetResizeMode: (VideoResizeMode) -> Unit,
    onTrackSelect: (PlaybackTrackInfo) -> Unit,
    onResetAutoQuality: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cfg = LocalConfiguration.current
    val maxSheetHeight = (cfg.screenHeightDp * 0.72f).coerceAtLeast(240f).dp
    var menuPage by remember(initialMenu) { mutableStateOf(initialMenu) }
    val rootFirstRequester = remember { FocusRequester() }
    val subMenuFirstRequester = remember { FocusRequester() }

    LaunchedEffect(menuPage) {
        delay(60L)
        if (menuPage == PlayerMenuPage.ROOT) {
            runCatching { rootFirstRequester.requestFocus() }
        } else {
            runCatching { subMenuFirstRequester.requestFocus() }
        }
    }

    // Deduplicate & sort video quality tracks highest-first (e.g. 1080p, 720p, 576p)
    val videoOptions = remember(telemetry.tracks) {
        telemetry.tracks
            .filter { it.type == C.TRACK_TYPE_VIDEO }
            .map { tr -> tr to extractVideoHeightPx(tr) }
            .sortedWith(compareByDescending<Pair<PlaybackTrackInfo, Int>> { it.second }.thenByDescending { it.first.bitrate })
            .distinctBy { (tr, h) -> if (h > 0) "h_$h" else tr.label }
    }
    val autoResolutionText = remember(telemetry.videoHeight, videoOptions) {
        val activeH = telemetry.videoHeight.takeIf { it > 0 }
            ?: videoOptions.firstOrNull { it.first.selected }?.second?.takeIf { it > 0 }
            ?: videoOptions.firstOrNull()?.second?.takeIf { it > 0 }
        if (activeH != null) "${activeH}p" else null
    }
    val currentQualityLabel = remember(telemetry.isAutoQuality, autoResolutionText, videoOptions) {
        if (telemetry.isAutoQuality) {
            if (autoResolutionText != null) "Auto ($autoResolutionText)" else "Auto"
        } else {
            val picked = videoOptions.firstOrNull { it.first.selected }
            if (picked != null && picked.second > 0) "${picked.second}p" else picked?.first?.label ?: "SD"
        }
    }

    val audioTracks = remember(telemetry.tracks) {
        telemetry.tracks
            .filter { it.type == C.TRACK_TYPE_AUDIO }
            .distinctBy { it.label.trim().lowercase() }
    }
    val currentAudioLabel = remember(audioTracks) {
        audioTracks.firstOrNull { it.selected }?.label
            ?: audioTracks.firstOrNull()?.label
            ?: "Default"
    }

    val aspectOptions = remember {
        listOf(
            VideoResizeMode.FIT to "Fit (Default)",
            VideoResizeMode.FILL to "Smart Fill",
            VideoResizeMode.RATIO_16_9 to "Crop / 16:9",
            VideoResizeMode.RATIO_4_3 to "4:3 Classic",
        )
    }
    val currentAspectShort = when (config.resizeMode) {
        VideoResizeMode.FIT -> "Fit"
        VideoResizeMode.FILL -> "Fill"
        VideoResizeMode.RATIO_16_9 -> "Crop"
        VideoResizeMode.RATIO_4_3 -> "4:3"
    }

    val handleBackNavigation: () -> Unit = {
        if (menuPage != PlayerMenuPage.ROOT && initialMenu == PlayerMenuPage.ROOT) {
            menuPage = PlayerMenuPage.ROOT
        } else if (menuPage != PlayerMenuPage.ROOT) {
            menuPage = PlayerMenuPage.ROOT
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        ImmersiveDialogEffect()
        BackHandler { handleBackNavigation() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.24f))
                .systemBarsPadding()
                .displayCutoutPadding()
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.Back)) {
                        handleBackNavigation()
                        true
                    } else {
                        false
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = if (isWideScreen) Alignment.BottomEnd else Alignment.BottomCenter,
        ) {
            val cardModifier = if (isWideScreen) {
                Modifier
                    .padding(end = if (isFullscreen) 22.dp else 16.dp, bottom = if (isFullscreen) 78.dp else 64.dp)
                    .width(268.dp)
                    .heightIn(max = maxSheetHeight)
            } else {
                Modifier
                    .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 24.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
            }

            Surface(
                color = PlayerMenuGlass,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                shadowElevation = 28.dp,
                modifier = cardModifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            ) {
                AnimatedContent(
                    targetState = menuPage,
                    transitionSpec = {
                        val goingDeeper = targetState != PlayerMenuPage.ROOT
                        (slideInHorizontally(tween(180)) { w -> if (goingDeeper) w / 3 else -w / 3 } + fadeIn(tween(160)))
                            .togetherWith(
                                slideOutHorizontally(tween(150)) { w -> if (goingDeeper) -w / 4 else w / 4 } + fadeOut(tween(120)),
                            )
                    },
                    label = "playerMenuNavigation",
                ) { page ->
                    when (page) {
                        PlayerMenuPage.ROOT -> {
                            Column(
                                modifier = Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(vertical = 8.dp),
                            ) {
                                Text(
                                    text = "SETTINGS",
                                    color = Color.White.copy(alpha = 0.50f),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )

                                PlayerSettingRootRow(
                                    icon = Icons.Filled.Hd,
                                    label = "Quality",
                                    value = currentQualityLabel,
                                    modifier = Modifier.focusRequester(rootFirstRequester),
                                    onClick = { menuPage = PlayerMenuPage.QUALITY },
                                )
                                PlayerSettingRootRow(
                                    icon = Icons.Filled.AspectRatio,
                                    label = "Aspect Ratio",
                                    value = currentAspectShort,
                                    onClick = { menuPage = PlayerMenuPage.ASPECT },
                                )
                                PlayerSettingRootRow(
                                    icon = Icons.Filled.GraphicEq,
                                    label = "Audio Track",
                                    value = currentAudioLabel,
                                    onClick = { menuPage = PlayerMenuPage.AUDIO },
                                )
                                if (onToggleTheater != null) {
                                    PlayerSettingRootRow(
                                        icon = Icons.Outlined.Crop169,
                                        label = "Screen Layout",
                                        value = if (theaterMode) "Theater" else "Standard",
                                        onClick = onToggleTheater,
                                    )
                                }

                                Spacer(Modifier.height(4.dp))
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                                Spacer(Modifier.height(4.dp))

                                // Sound Boost Slider Row (Matches reference red slider at bottom of floating Settings card)
                                val sliderLevel = when (soundBoostPercent) {
                                    100 -> 0f
                                    150 -> 1f
                                    200 -> 2f
                                    else -> 3f
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .onPreviewKeyEvent { ev ->
                                            if (ev.type == KeyEventType.KeyDown) {
                                                val tiers = listOf(100, 150, 200, 300)
                                                val idx = tiers.indexOf(soundBoostPercent).coerceAtLeast(0)
                                                when (ev.key) {
                                                    Key.DirectionLeft -> {
                                                        onSetSoundBoost(tiers[(idx - 1).coerceAtLeast(0)])
                                                        true
                                                    }
                                                    Key.DirectionRight -> {
                                                        onSetSoundBoost(tiers[(idx + 1).coerceAtMost(tiers.lastIndex)])
                                                        true
                                                    }
                                                    else -> false
                                                }
                                            } else {
                                                false
                                            }
                                        }
                                        .tvFocusable(shape = RoundedCornerShape(8.dp))
                                        .clickable {
                                            val next = when (soundBoostPercent) {
                                                100 -> 150
                                                150 -> 200
                                                200 -> 300
                                                else -> 100
                                            }
                                            onSetSoundBoost(next)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = "Sound boost",
                                        tint = Color.White.copy(alpha = 0.65f),
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "Boost",
                                        color = Color.White.copy(alpha = 0.88f),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Slider(
                                        value = sliderLevel,
                                        onValueChange = { raw ->
                                            val snapped = when (kotlin.math.round(raw).toInt().coerceIn(0, 3)) {
                                                0 -> 100
                                                1 -> 150
                                                2 -> 200
                                                else -> 300
                                            }
                                            if (snapped != soundBoostPercent) {
                                                onSetSoundBoost(snapped)
                                            }
                                        },
                                        valueRange = 0f..3f,
                                        steps = 2,
                                        colors = SliderDefaults.colors(
                                            thumbColor = Color.White,
                                            activeTrackColor = CinemaRed,
                                            inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                                            activeTickColor = Color.Transparent,
                                            inactiveTickColor = Color.Transparent,
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(28.dp),
                                    )
                                    Text(
                                        text = "$soundBoostPercent%",
                                        color = Color.White.copy(alpha = 0.68f),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }

                        PlayerMenuPage.ASPECT -> {
                            SubMenuContainer(
                                title = "ASPECT RATIO",
                                onBack = { menuPage = PlayerMenuPage.ROOT },
                            ) {
                                aspectOptions.forEachIndexed { idx, (mode, label) ->
                                    MenuSelectRow(
                                        label = label,
                                        selected = config.resizeMode == mode,
                                        modifier = if (idx == 0) Modifier.focusRequester(subMenuFirstRequester) else Modifier,
                                        onLeftBack = { menuPage = PlayerMenuPage.ROOT },
                                        onClick = { onSetResizeMode(mode) },
                                    )
                                }
                            }
                        }

                        PlayerMenuPage.QUALITY -> {
                            SubMenuContainer(
                                title = "QUALITY",
                                onBack = { menuPage = PlayerMenuPage.ROOT },
                            ) {
                                MenuSelectRow(
                                    label = if (autoResolutionText != null) "Auto ($autoResolutionText)" else "Auto",
                                    selected = telemetry.isAutoQuality,
                                    modifier = Modifier.focusRequester(subMenuFirstRequester),
                                    onLeftBack = { menuPage = PlayerMenuPage.ROOT },
                                    onClick = onResetAutoQuality,
                                )
                                videoOptions.forEach { (tr, heightPx) ->
                                    val labelText = if (heightPx > 0) "${heightPx}p" else tr.label
                                    val bitrateText = formatVideoBitrateMbps(tr.bitrate)
                                    MenuSelectRow(
                                        label = labelText,
                                        trailingText = bitrateText,
                                        selected = !telemetry.isAutoQuality && tr.selected,
                                        onLeftBack = { menuPage = PlayerMenuPage.ROOT },
                                        onClick = { onTrackSelect(tr) },
                                    )
                                }
                            }
                        }

                        PlayerMenuPage.AUDIO -> {
                            SubMenuContainer(
                                title = "AUDIO TRACK",
                                onBack = { menuPage = PlayerMenuPage.ROOT },
                            ) {
                                if (audioTracks.isEmpty()) {
                                    MenuSelectRow(
                                        label = "Default Stream Audio",
                                        selected = true,
                                        modifier = Modifier.focusRequester(subMenuFirstRequester),
                                        onLeftBack = { menuPage = PlayerMenuPage.ROOT },
                                        onClick = { onDismiss() },
                                    )
                                } else {
                                    audioTracks.forEachIndexed { idx, tr ->
                                        MenuSelectRow(
                                            label = tr.label,
                                            selected = tr.selected,
                                            modifier = if (idx == 0) Modifier.focusRequester(subMenuFirstRequester) else Modifier,
                                            onLeftBack = { menuPage = PlayerMenuPage.ROOT },
                                            onClick = { onTrackSelect(tr) },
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
}

@Composable
private fun PlayerSettingRootRow(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .background(if (focused) Color.White.copy(alpha = 0.12f) else Color.Transparent)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionRight) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .tvFocusable(shape = RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = if (focused) 0.96f else 0.58f),
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            color = Color.White.copy(alpha = if (focused) 1f else 0.90f),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = value,
                color = Color.White.copy(alpha = if (focused) 0.92f else 0.54f),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = Color.White.copy(alpha = if (focused) 0.92f else 0.44f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun SubMenuContainer(
    title: String,
    onBack: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .tvFocusable(shape = RoundedCornerShape(8.dp))
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft) {
                        onBack()
                        true
                    } else {
                        false
                    }
                }
                .clickable(onClick = onBack)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.ChevronLeft,
                contentDescription = "Back",
                tint = Color.White.copy(alpha = 0.72f),
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = title,
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
            )
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
        Spacer(Modifier.height(4.dp))
        content()
    }
}

@Composable
private fun MenuSelectRow(
    label: String,
    selected: Boolean,
    trailingText: String? = null,
    modifier: Modifier = Modifier,
    onLeftBack: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 42.dp)
            .background(
                when {
                    focused -> Color.White.copy(alpha = 0.14f)
                    selected -> Color.White.copy(alpha = 0.06f)
                    else -> Color.Transparent
                },
            )
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft && onLeftBack != null) {
                    onLeftBack()
                    true
                } else {
                    false
                }
            }
            .tvFocusable(shape = RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(end = 16.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Signature crimson active bar on left (matches `| Crop (Cover)` in reference)
        Box(
            modifier = Modifier
                .padding(start = 12.dp, end = 10.dp)
                .width(3.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (selected) CinemaRed else Color.Transparent),
        )
        Text(
            text = label,
            color = if (selected || focused) Color.White else Color.White.copy(alpha = 0.70f),
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                color = Color.White.copy(alpha = 0.48f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun SnvPlayerChannelDrawer(
    currentChannel: Channel,
    allChannels: List<Channel>,
    epgByChannelId: Map<String, List<EpgProgram>>,
    activeCategory: SnvCategorySelection,
    quickCategories: List<SnvCategorySelection>,
    nowMs: Long,
    onSelectCategory: (SnvCategorySelection) -> Unit,
    onSelectChannel: (Channel) -> Unit,
    onOpenSettings: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    var filterQuery by remember { mutableStateOf("") }
    var searchBoxFocused by remember { mutableStateOf(false) }
    val drawerListState = rememberLazyListState()
    val currentRowRequester = remember { FocusRequester() }
    val firstRowRequester = remember { FocusRequester() }
    val list = remember(allChannels, activeCategory, filterQuery, epgByChannelId, nowMs) {
        val q = filterQuery.trim().lowercase()
        val base = if (q.isNotEmpty()) {
            allChannels.filter { ch ->
                ch.name.lowercase().contains(q) ||
                        (ch.number?.toString()?.contains(q) == true) ||
                        epgByChannelId[ch.id]?.any { it.isLiveAt(nowMs) && it.title.lowercase().contains(q) } == true
            }
        } else {
            when (activeCategory.type) {
                SnvCategoryType.ALL -> allChannels
                SnvCategoryType.LANGUAGE -> allChannels.filter { it.language.equals(activeCategory.value, ignoreCase = true) }
                SnvCategoryType.GENRE -> allChannels.filter { it.genre.equals(activeCategory.value, ignoreCase = true) }
                else -> allChannels
            }
        }
        base.take(80)
    }

    val currentIdx = remember(list, currentChannel.id) {
        list.indexOfFirst { it.id == currentChannel.id }
    }

    LaunchedEffect(Unit) {
        if (currentIdx > 0) {
            drawerListState.scrollToItem((currentIdx - 2).coerceAtLeast(0))
        }
        delay(50L)
        val ok = if (currentIdx >= 0) {
            runCatching { currentRowRequester.requestFocus() }.isSuccess
        } else {
            false
        }
        if (!ok) {
            runCatching { firstRowRequester.requestFocus() }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        ImmersiveDialogEffect()
        BackHandler {
            if (filterQuery.isNotEmpty()) {
                filterQuery = ""
            } else {
                onDismiss()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .systemBarsPadding()
                .displayCutoutPadding()
                .imePadding()
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.Back)) {
                        if (filterQuery.isNotEmpty()) {
                            filterQuery = ""
                        } else {
                            onDismiss()
                        }
                        true
                    } else {
                        false
                    }
                }
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Surface(
                color = SnvColors.SurfaceStudio,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                modifier = Modifier
                    .fillMaxHeight()
                    .width(340.dp)
                    .clickable(enabled = false, onClick = {}),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Channels", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${activeCategory.label} · ${list.size}",
                                color = Color.White.copy(alpha = 0.5f),
                                fontSize = 12.sp,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .tvFocusable(shape = CircleShape)
                                    .clickable(onClick = onOpenSettings),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Settings, contentDescription = "Player settings", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .tvFocusable(shape = CircleShape)
                                    .clickable(onClick = onDismiss),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    // Search bar
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .padding(horizontal = 14.dp)
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(
                                width = if (searchBoxFocused) 2.dp else 1.dp,
                                color = if (searchBoxFocused) Color.White else Color.White.copy(alpha = 0.12f),
                                shape = CircleShape,
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(16.dp))
                        BasicTextField(
                            value = filterQuery,
                            onValueChange = { filterQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 13.5.sp),
                            cursorBrush = SolidColor(Color.White),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { searchBoxFocused = it.isFocused },
                            decorationBox = { inner ->
                                if (filterQuery.isEmpty()) {
                                    Text("Search channel or number", color = Color.White.copy(alpha = 0.4f), fontSize = 13.sp)
                                }
                                inner()
                            },
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(quickCategories, key = { "${it.type}_${it.value}" }) { cat ->
                            val selected = cat.type == activeCategory.type && cat.value == activeCategory.value
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) Color.White else Color.White.copy(alpha = 0.06f))
                                    .border(1.dp, Color.White.copy(alpha = 0.11f), CircleShape)
                                    .tvFocusable(shape = CircleShape)
                                    .clickable { onSelectCategory(cat) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = cat.label,
                                    color = if (selected) SnvColors.ActivePillText else Color.White.copy(alpha = 0.78f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    LazyColumn(
                        state = drawerListState,
                        contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        itemsIndexed(list, key = { _, ch -> ch.id }) { idx, ch ->
                            val isCurrent = ch.id == currentChannel.id
                            val chNow = epgByChannelId[ch.id]?.firstOrNull { it.isLiveAt(nowMs) }
                            val pct = chNow?.let { getProgressFraction(it.startTimeMs, it.endTimeMs, nowMs) } ?: 0f

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        when {
                                            isCurrent -> Modifier.focusRequester(currentRowRequester)
                                            idx == 0 -> Modifier.focusRequester(firstRowRequester)
                                            else -> Modifier
                                        },
                                    )
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isCurrent) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.02f))
                                    .border(
                                        1.dp,
                                        if (isCurrent) SnvColors.PlayingGreen.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.06f),
                                        RoundedCornerShape(14.dp),
                                    )
                                    .tvFocusable(shape = RoundedCornerShape(14.dp))
                                    .clickable { onSelectChannel(ch) }
                                    .padding(10.dp),
                            ) {
                                ChannelLogoImage(
                                    logoUrl = ch.logoUrl,
                                    channelName = ch.name,
                                    shape = RoundedCornerShape(10.dp),
                                    backgroundColor = SnvColors.LogoPlateLight,
                                    padding = 3.dp,
                                    modifier = Modifier.size(40.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = ch.name,
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (ch.isHd) {
                                            Text(
                                                text = "HD",
                                                color = Color.White.copy(alpha = 0.65f),
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        if (isCurrent) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(SnvColors.OkGreen),
                                            )
                                            Text("Playing ·", color = SnvColors.OkGreen, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                        }
                                        Text(
                                            text = chNow?.title ?: "${ch.language} · ${ch.genre}",
                                            color = Color.White.copy(alpha = 0.50f),
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (chNow != null) {
                                        Spacer(Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(2.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.12f)),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxHeight()
                                                    .fillMaxWidth(pct)
                                                    .background(if (isCurrent) Color.White else Color.White.copy(alpha = 0.45f)),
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
    }
}

/**
 * Ensures Compose Dialogs do not reveal the Android navigation bar when opened.
 */
@Composable
private fun ImmersiveDialogEffect() {
    val view = LocalView.current
    LaunchedEffect(view) {
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
        if (dialogWindow != null) {
            WindowCompat.setDecorFitsSystemWindows(dialogWindow, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                dialogWindow.isNavigationBarContrastEnforced = false
            }
            WindowCompat.getInsetsController(dialogWindow, dialogWindow.decorView).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.navigationBars())
            }
        }
    }
}

/**
 * Safe PiP invocation with aspect ratio bounds verification to avoid OS crashes.
 */
private fun enterPipIfPossible(context: Context, telemetry: PlaybackTelemetry) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
        .filterIsInstance<ComponentActivity>()
        .firstOrNull() ?: return

    val w = telemetry.videoWidth.toFloat()
    val h = telemetry.videoHeight.toFloat()
    val rawRatio = if (w > 0f && h > 0f) w / h else (16f / 9f)

    // Android requires Rational aspect ratio strictly between 0.418410 and 2.390000
    val safeRatio = rawRatio.coerceIn(0.42f, 2.38f)
    val rational = Rational((safeRatio * 1000).toInt(), 1000)

    runCatching {
        activity.enterPictureInPictureMode(
            PictureInPictureParams.Builder()
                .setAspectRatio(rational)
                .build(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StreamOfflineOverlay(
    notice: String,
    detail: String,
    isFullscreen: Boolean,
    providers: List<PlaylistProvider>,
    selectedProviderId: String?,
    onRetryPlayback: () -> Unit,
    onNextChannel: () -> Unit,
    onSelectProvider: (String) -> Unit,
) {
    val retryRequester = remember { FocusRequester() }
    val alternateServers = remember(providers, selectedProviderId) {
        providers.filter { it.id != selectedProviderId }.take(4)
    }

    LaunchedEffect(notice, isFullscreen) {
        if (isFullscreen) {
            delay(50L)
            runCatching { retryRequester.requestFocus() }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xDC05070C))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        val compactBox = maxHeight < 290.dp
        val showHeaderBadge = maxHeight >= 240.dp
        val showAlternateServers = isFullscreen || maxHeight >= 220.dp

        Surface(
            color = Color(0xF5131824),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, Color(0x30FFFFFF)),
            shadowElevation = 24.dp,
            modifier = Modifier
                .widthIn(min = 260.dp, max = 456.dp)
                .fillMaxWidth(0.92f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = if (compactBox) 18.dp else 24.dp,
                        vertical = if (compactBox) 16.dp else 22.dp,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (showHeaderBadge) {
                    Box(
                        modifier = Modifier
                            .size(if (compactBox) 34.dp else 40.dp)
                            .clip(CircleShape)
                            .background(Color(0x24F59E0B))
                            .border(1.dp, Color(0x4DFBBF24), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WifiOff,
                            contentDescription = null,
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier.size(if (compactBox) 17.dp else 20.dp),
                        )
                    }
                    Spacer(Modifier.height(if (compactBox) 8.dp else 12.dp))
                }

                Text(
                    text = notice,
                    color = Color.White,
                    fontSize = if (compactBox) 15.sp else 17.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = detail,
                    color = Color(0xFFCBD5E1),
                    fontSize = if (compactBox) 12.sp else 13.sp,
                    lineHeight = if (compactBox) 16.5.sp else 18.5.sp,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(if (compactBox) 12.dp else 16.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .focusRequester(retryRequester)
                            .tvFocusable(shape = CircleShape, scaleOnFocus = 1.05f)
                            .clickable(onClick = onRetryPlayback)
                            .padding(horizontal = 18.dp, vertical = 9.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = Color(0xFF0A0D14),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Try again",
                            color = Color(0xFF0A0D14),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1F2638))
                            .border(1.dp, Color(0x38FFFFFF), CircleShape)
                            .tvFocusable(shape = CircleShape, scaleOnFocus = 1.05f)
                            .clickable(onClick = onNextChannel)
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = "Next channel",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                if (alternateServers.isNotEmpty() && showAlternateServers) {
                    Spacer(Modifier.height(if (compactBox) 12.dp else 16.dp))
                    HorizontalDivider(color = Color(0x1EFFFFFF))
                    Spacer(Modifier.height(if (compactBox) 9.dp else 12.dp))
                    Text(
                        text = "Try another server",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.2.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        alternateServers.forEach { srv ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier
                                    .widthIn(max = 190.dp)
                                    .heightIn(min = 34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF1B2130))
                                    .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(10.dp))
                                    .tvFocusable(shape = RoundedCornerShape(10.dp), scaleOnFocus = 1.04f)
                                    .clickable { onSelectProvider(srv.id) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.5.dp)
                                        .clip(CircleShape)
                                        .background(SnvColors.OkGreen),
                                )
                                Text(
                                    text = srv.name,
                                    color = Color(0xFFF1F5F9),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}