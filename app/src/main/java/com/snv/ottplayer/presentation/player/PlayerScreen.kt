package com.snv.ottplayer.presentation.player

import android.content.Context
import android.content.ContextWrapper
import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.snv.ottplayer.domain.model.Channel
import com.snv.ottplayer.domain.model.DohProvider
import com.snv.ottplayer.domain.model.EpgProgram
import com.snv.ottplayer.domain.model.PlaybackTelemetry
import com.snv.ottplayer.domain.model.PlaybackTrackInfo
import com.snv.ottplayer.domain.model.PlayerConfig
import com.snv.ottplayer.domain.model.PlayerEngineKind
import com.snv.ottplayer.domain.model.PlaylistProvider
import com.snv.ottplayer.domain.model.VideoResizeMode
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(
    channel: Channel,
    allChannels: List<Channel>,
    favoriteIds: Set<String>,
    epgByChannelId: Map<String, List<EpgProgram>>,
    activeCategory: SnvCategorySelection,
    quickCategories: List<SnvCategorySelection>,
    providers: List<PlaylistProvider>,
    selectedProviderId: String?,
    isInPipMode: Boolean,
    config: PlayerConfig,
    telemetry: PlaybackTelemetry,
    nowNextEpg: List<EpgProgram>,
    soundBoostPercent: Int,
    isMuted: Boolean,
    onBindSurface: (Channel, SurfaceView) -> Unit,
    onSurfaceLayoutChanged: (Int, Int, VideoResizeMode) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    onTogglePause: () -> Unit,
    onSeekBy: (Long) -> Boolean = { false },
    onSeekFraction: (Float) -> Boolean = { false },
    onToggleMute: () -> Unit,
    onCycleSoundBoost: () -> Unit,
    onSetSoundBoost: (Int) -> Unit,
    onSelectCategory: (SnvCategorySelection) -> Unit,
    onZapChannel: (Int, SurfaceView?) -> Unit,
    onSelectChannel: (Channel, SurfaceView?) -> Unit,
    onCycleResizeMode: () -> Unit,
    onSetResizeMode: (VideoResizeMode) -> Unit,
    onSetEngine: (PlayerEngineKind, SurfaceView?) -> Unit,
    onToggleTunneling: (SurfaceView?) -> Unit,
    onToggleSoftAudio: (SurfaceView?) -> Unit,
    onToggleInsecureSsl: (SurfaceView?) -> Unit,
    onDohSelect: (DohProvider, SurfaceView?) -> Unit,
    onAudioDelayDelta: (Long) -> Unit,
    onTrackSelect: (PlaybackTrackInfo) -> Unit,
    onResetAutoQuality: () -> Unit = {},
    onRetryPlayback: () -> Unit,
    onSelectProvider: (String) -> Unit,
    onExitFullscreen: () -> Unit,
) {
    val context = LocalContext.current
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    // Immersive sticky fullscreen bars while inside PlayerScreen
    DisposableEffect(context, isInPipMode) {
        val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<ComponentActivity>()
            .firstOrNull()
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (!isInPipMode && controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.apply {
                show(WindowInsetsCompat.Type.statusBars())
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.navigationBars())
            }
        }
    }

    BackHandler(enabled = !isInPipMode) {
        onExitFullscreen()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(
                if (isInPipMode) Modifier
                else Modifier.displayCutoutPadding().systemBarsPadding(),
            ),
    ) {
        SnvVideoPlayerBox(
            channel = channel,
            allChannels = allChannels,
            favoriteIds = favoriteIds,
            epgByChannelId = epgByChannelId,
            nowNextEpg = nowNextEpg,
            activeCategory = activeCategory,
            quickCategories = quickCategories,
            config = config,
            telemetry = telemetry,
            soundBoostPercent = soundBoostPercent,
            isMuted = isMuted,
            theaterMode = false,
            isFullscreen = true,
            isWideScreen = true,
            isInPipMode = isInPipMode,
            nowMs = nowMs,
            providers = providers,
            selectedProviderId = selectedProviderId,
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
            onToggleFavorite = onToggleFavorite,
            onSelectCategory = onSelectCategory,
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
            onToggleTheater = {},
            onToggleFullscreen = onExitFullscreen,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
