package com.snv.ottplayer.player.engine

import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.view.SurfaceView
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLivePlaybackSpeedControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.UnrecognizedInputFormatException
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.video.VideoFrameMetadataListener
import com.snv.ottplayer.domain.model.AudioExtensionMode
import com.snv.ottplayer.domain.model.Channel
import com.snv.ottplayer.domain.model.MediaKind
import com.snv.ottplayer.domain.model.PlaybackTelemetry
import com.snv.ottplayer.domain.model.PlaybackTrackInfo
import com.snv.ottplayer.domain.model.PlayerConfig
import com.snv.ottplayer.domain.model.PlayerEngineKind
import com.snv.ottplayer.domain.model.PlaylistProvider
import com.snv.ottplayer.domain.model.StreamFormat
import com.snv.ottplayer.domain.model.VideoResizeMode
import com.snv.ottplayer.player.codec.AudioDelayProcessor
import com.snv.ottplayer.player.codec.EngineRenderersFactory
import com.snv.ottplayer.player.codec.SlidingFpsTracker
import com.snv.ottplayer.player.config.BufferTiers
import com.snv.ottplayer.player.config.DeviceCapabilityDetector
import com.snv.ottplayer.player.config.DeviceProfile
import com.snv.ottplayer.player.config.NetworkSpeedClass
import com.snv.ottplayer.player.loadcontrol.AdaptiveMemoryLoadControl
import com.snv.ottplayer.player.network.MediaSourceFactoryProvider
import com.snv.ottplayer.player.network.NetworkClients
import com.snv.ottplayer.player.track.OttTrackSelector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.net.ssl.SSLException
import kotlin.math.roundToInt

/**
 * Primary dual-engine (Media3 ExoPlayer + LibVLC) orchestrator with:
 * - Automatic device capability & network adaptation (RAM, CPU, TV/Tablet/Phone, ABR initial bitrate)
 * - Automatic buffer stepping, format fallback (`HLS <-> MPEG_TS -> PROGRESSIVE`), UA rotation, SSL fallback
 * - Silent Auto-Recovery: 3 background retries on drop/error with zero raw technical errors,
 *   followed by minimal `"Stream currently unavailable. Retrying..."` auto-recovery state.
 */
@OptIn(UnstableApi::class)
class OttPlayerController(
    private val context: Context,
    private val networkClients: NetworkClients,
) {
    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mediaSourceProvider = MediaSourceFactoryProvider(context.applicationContext, networkClients)
    private val audioDelayProcessor = AudioDelayProcessor()
    private val fpsTracker = SlidingFpsTracker()
    private val vlcFallback = VlcFallbackEngine(context.applicationContext, networkClients)

    private var exoPlayer: ExoPlayer? = null
    private var trackSelector: OttTrackSelector? = null
    private var currentConfig: PlayerConfig = PlayerConfig()
    private var currentChannel: Channel? = null
    private var currentProvider: PlaylistProvider? = null
    private var currentSurfaceView: SurfaceView? = null
    private var currentProfile: DeviceProfile = DeviceCapabilityDetector.detect(context)
    private var currentSoundBoostPercent: Int = 100
    private var currentMuted: Boolean = false

    private var channelRefreshResolver: (suspend (Channel, PlaylistProvider?) -> Channel)? = null

    fun setChannelRefreshResolver(resolver: suspend (Channel, PlaylistProvider?) -> Channel) {
        channelRefreshResolver = resolver
    }

    // Retry / adaptive state for current channel session
    private var formatCandidates: List<StreamFormat> = emptyList()
    private var formatAttemptIndex: Int = 0
    private var uaAttemptIndex: Int = 0
    private var forceInsecureSslRetry: Boolean = false
    private var activeTierOverride: Int? = null
    private val rebufferTimestampsMs = ArrayDeque<Long>()

    private enum class FailureCategory {
        NONE,
        OFFLINE,
        RESTRICTED,
        TIMEOUT,
        UNSUPPORTED,
        UNREACHABLE,
    }

    private var silentRetryCount: Int = 0
    private var lastFailureCategory: FailureCategory = FailureCategory.NONE
    private var retryJob: Job? = null
    private var startupWatchdogJob: Job? = null
    private var stallWatchdogJob: Job? = null
    private var sessionToken: Long = 0L
    private var userOverrodeAudioThisSession: Boolean = false
    private var appliedDefaultHindiForSession: Boolean = false
    private var tracksDirty: Boolean = true
    private var cachedTracks: List<PlaybackTrackInfo> = emptyList()
    private var lastLayoutSignature: Triple<Int, Int, VideoResizeMode>? = null
    private val frameMetadataListener = VideoFrameMetadataListener { _, releaseTimeNs, _, _ ->
        fpsTracker.onFrame(releaseTimeNs)
    }

    private val _telemetry = MutableStateFlow(PlaybackTelemetry())
    val telemetry: StateFlow<PlaybackTelemetry> = _telemetry.asStateFlow()

    val deviceProfile: DeviceProfile
        get() = currentProfile

    companion object {
        private const val TAG = "OttPlayerController"
        private const val MAX_SILENT_RETRIES = 2
        private const val INITIAL_BUFFER_TIMEOUT_MS = 8_000L
        private const val OFFLINE_NOTICE = "No internet connection"

        private val FALLBACK_USER_AGENTS = listOf(
            "VLC/3.0.21 LibVLC/3.0.21",
            "Lavf/60.3.100",
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/124.0.0.0 Safari/537.36",
        )

        private val REGEX_PAREN_TAG = Regex("""\s*\([^)]*\)\s*""")
        private val REGEX_HI = Regex("""(?i)\b(hi|hin)\b""")
        private val REGEX_TE = Regex("""(?i)\b(te|tel)\b""")
        private val REGEX_TA = Regex("""(?i)\b(ta|tam)\b""")
        private val REGEX_KN = Regex("""(?i)\b(kn|kan)\b""")
        private val REGEX_ML = Regex("""(?i)\b(ml|mal)\b""")
        private val REGEX_BN = Regex("""(?i)\b(bn|ben)\b""")
        private val REGEX_OR = Regex("""(?i)\b(or|ori|od)\b""")
        private val REGEX_MR = Regex("""(?i)\b(mr|mar)\b""")
        private val REGEX_GU = Regex("""(?i)\b(gu|guj)\b""")
        private val REGEX_PA = Regex("""(?i)\b(pa|pan)\b""")
        private val REGEX_AS = Regex("""(?i)\b(as|asm)\b""")
        private val REGEX_UR = Regex("""(?i)\b(ur|urd)\b""")
        private val REGEX_EN = Regex("""(?i)\b(en|eng)\b""")
    }

    /**
     * Immediately halts any active player & network downloads before async URL resolution on channel zap.
     */
    fun prepareForChannelSwitch() {
        retryJob?.cancel()
        retryJob = null
        startupWatchdogJob?.cancel()
        startupWatchdogJob = null
        stallWatchdogJob?.cancel()
        stallWatchdogJob = null
        sessionToken += 1L
        releaseExoPlayer()
        vlcFallback.stop()
    }

    fun play(
        channel: Channel,
        provider: PlaylistProvider?,
        config: PlayerConfig,
        surfaceView: SurfaceView? = null,
    ) {
        retryJob?.cancel()
        retryJob = null
        startupWatchdogJob?.cancel()
        startupWatchdogJob = null
        stallWatchdogJob?.cancel()
        stallWatchdogJob = null
        sessionToken += 1L

        currentChannel = channel
        currentProvider = provider
        currentConfig = config
        currentProfile = DeviceCapabilityDetector.detect(context)
        if (surfaceView != null) {
            currentSurfaceView = surfaceView
        }
        audioDelayProcessor.delayMs = config.audioDelayMs
        audioDelayProcessor.boostPercent = currentSoundBoostPercent
        vlcFallback.setAudioOutput(currentSoundBoostPercent, currentMuted)
        networkClients.setDefaultUserAgentOverride(config.customUserAgent)

        formatCandidates = mediaSourceProvider.buildFormatCandidates(channel.streamUrl, channel.streamFormat)
        formatAttemptIndex = 0
        uaAttemptIndex = 0
        silentRetryCount = 0
        lastFailureCategory = FailureCategory.NONE
        userOverrodeAudioThisSession = false
        appliedDefaultHindiForSession = false
        tracksDirty = true
        cachedTracks = emptyList()
        forceInsecureSslRetry = config.allowInsecureSsl
        activeTierOverride = null
        rebufferTimestampsMs.clear()

        val isOffline = DeviceCapabilityDetector.detectNetworkSpeed(context) == NetworkSpeedClass.OFFLINE
        if (isOffline) {
            releaseExoPlayer()
            vlcFallback.stop()
            lastFailureCategory = FailureCategory.OFFLINE
            _telemetry.value = PlaybackTelemetry(
                isBuffering = false,
                isRetrying = true,
                loadingStage = null,
                statusNotice = OFFLINE_NOTICE,
                statusDetail = "Check your Wi-Fi or mobile data. Retrying automatically...",
            )
            scheduleSilentRecovery(sessionToken)
            return
        }

        _telemetry.value = PlaybackTelemetry(
            isBuffering = true,
            isRetrying = false,
            loadingStage = "Connecting to ${channel.name}...",
            statusNotice = null,
            statusDetail = null,
        )

        if (config.engine == PlayerEngineKind.LIBVLC_FALLBACK && currentSurfaceView != null) {
            startLibVlcAttempt(channel, config, forceSoftware = false)
            return
        }

        vlcFallback.stop()
        prepareCurrentAttempt()
    }

    fun attachSurface(surfaceView: SurfaceView) {
        val sameSurface = currentSurfaceView === surfaceView
        currentSurfaceView = surfaceView
        if (!sameSurface || exoPlayer != null) {
            exoPlayer?.setVideoSurfaceView(surfaceView)
        }
        if (vlcFallback.hasActivePlayer()) {
            vlcFallback.attachSurface(surfaceView)
        }
    }

    fun hasActiveExoPlayer(): Boolean = exoPlayer != null && currentChannel != null

    fun hasActivePlayer(): Boolean = (exoPlayer != null || vlcFallback.hasActivePlayer()) && currentChannel != null

    fun updateSurfaceLayout(width: Int, height: Int, resizeMode: VideoResizeMode) {
        val signature = Triple(width, height, resizeMode)
        if (lastLayoutSignature == signature) return
        lastLayoutSignature = signature
        currentConfig = currentConfig.copy(resizeMode = resizeMode)
        exoPlayer?.videoScalingMode = if (resizeMode == VideoResizeMode.FILL) {
            C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
        } else {
            C.VIDEO_SCALING_MODE_SCALE_TO_FIT
        }
        vlcFallback.updateSurfaceLayout(width, height, resizeMode)
    }

    private fun startLibVlcAttempt(
        channel: Channel,
        config: PlayerConfig,
        forceSoftware: Boolean,
    ) {
        val surface = currentSurfaceView ?: return
        val expectedToken = sessionToken
        releaseExoPlayer()
        startInitialBufferingWatchdog(expectedToken, isLibVlcAttempt = true)

        vlcFallback.setCallbacks(
            onReady = {
                if (expectedToken == sessionToken) {
                    startupWatchdogJob?.cancel()
                    silentRetryCount = 0
                    lastFailureCategory = FailureCategory.NONE
                    retryJob?.cancel()
                    syncVlcTelemetry()
                }
            },
            onFailure = {
                if (expectedToken == sessionToken) {
                    startupWatchdogJob?.cancel()
                    if (lastFailureCategory == FailureCategory.NONE) {
                        lastFailureCategory = FailureCategory.UNREACHABLE
                    }
                    scheduleSilentRecovery(expectedToken)
                }
            },
        )
        vlcFallback.play(
            channel = channel,
            config = config.copy(customUserAgent = resolveAttemptUserAgent(config)),
            surfaceView = surface,
            deviceProfile = currentProfile,
            forceSoftwareDecode = forceSoftware || !currentProfile.preferHardwareDecoder,
        )
    }

    private fun startInitialBufferingWatchdog(expectedToken: Long, isLibVlcAttempt: Boolean) {
        startupWatchdogJob?.cancel()
        startupWatchdogJob = controllerScope.launch {
            delay(2_500L)
            if (expectedToken != sessionToken) return@launch
            if (!_telemetry.value.isPlaying && _telemetry.value.statusNotice == null) {
                _telemetry.value = _telemetry.value.copy(
                    loadingStage = if (isLibVlcAttempt) "Optimizing compatibility mode..." else "Buffering video...",
                )
            }
            delay(INITIAL_BUFFER_TIMEOUT_MS - 2_500L)
            if (expectedToken != sessionToken) return@launch
            if (_telemetry.value.isPlaying || _telemetry.value.statusNotice != null) return@launch

            val channel = currentChannel ?: return@launch
            val config = currentConfig
            Log.w(TAG, "Initial buffering timeout on ${channel.name} (libVlc=$isLibVlcAttempt)")
            lastFailureCategory = FailureCategory.TIMEOUT

            if (!isLibVlcAttempt) {
                if (formatAttemptIndex + 1 < formatCandidates.size) {
                    formatAttemptIndex += 1
                    _telemetry.value = _telemetry.value.copy(loadingStage = "Trying alternate stream...")
                    prepareCurrentAttempt()
                    return@launch
                }
                if (config.engine == PlayerEngineKind.AUTO && currentSurfaceView != null) {
                    _telemetry.value = _telemetry.value.copy(
                        isBuffering = true,
                        loadingStage = "Switching playback engine...",
                    )
                    startLibVlcAttempt(channel, config, forceSoftware = false)
                    return@launch
                }
            }
            scheduleSilentRecovery(expectedToken)
        }
    }

    private fun resolveAutomaticTier(channel: Channel, config: PlayerConfig): Int {
        activeTierOverride?.let { return it }
        return if (channel.kind == MediaKind.VOD || channel.kind == MediaKind.SERIES) {
            config.vodBufferTierIndex.coerceAtLeast(1)
        } else {
            val baseTier = if (config.autoAdaptDevice) {
                currentProfile.recommendedLiveTierIndex
            } else {
                config.liveBufferTierIndex
            }
            baseTier.coerceIn(0, BufferTiers.MIN_MAX_BUFFER_MS.lastIndex)
        }
    }

    private fun resolveAttemptUserAgent(config: PlayerConfig): String? {
        if (uaAttemptIndex == 0) return config.customUserAgent
        return FALLBACK_USER_AGENTS.getOrNull((uaAttemptIndex - 1) % FALLBACK_USER_AGENTS.size)
    }

    private fun prepareCurrentAttempt() {
        val channel = currentChannel ?: return
        val provider = currentProvider
        val config = currentConfig

        releaseExoPlayer()
        fpsTracker.reset()

        val baseClient = networkClients.buildBaseClient(
            dohProvider = config.dohProvider,
            allowInsecureSsl = forceInsecureSslRetry || config.allowInsecureSsl,
            proxyUri = config.proxyUri,
        )
        val streamingClient = networkClients.buildStreamingClient(baseClient)

        val effectiveTier = resolveAutomaticTier(channel, config)
        val rawSpec = BufferTiers.getSpec(effectiveTier)
        // Live streams open fast (~1.5s) while maintaining a stable 20s-30s cushion to prevent constant buffering
        val tunedSpec = if (channel.kind == MediaKind.LIVE && activeTierOverride == null) {
            rawSpec.copy(
                minBufferMs = rawSpec.minBufferMs.coerceIn(18_000, 22_000),
                maxBufferMs = rawSpec.maxBufferMs.coerceIn(28_000, 32_000),
                bufferForPlaybackMs = 1_500,
                bufferForPlaybackAfterRebufferMs = 3_000,
            )
        } else {
            rawSpec
        }
        val loadControl = AdaptiveMemoryLoadControl(
            context = context,
            tierSpec = tunedSpec,
            useFullHeapBudget = config.useFullHeapBudget && !currentProfile.isLowRam,
        )

        val initialBitrate = if (config.autoAdaptDevice) {
            currentProfile.recommendedInitialBitrateBps
        } else {
            2_500_000L
        }
        val bandwidthMeter = DefaultBandwidthMeter.Builder(context.applicationContext)
            .setInitialBitrateEstimate(initialBitrate)
            .build()

        val selector = OttTrackSelector(context).apply {
            val effectiveConfig = config.copy(
                tunnelingEnabled = channel.tunnelingOverride ?: config.tunnelingEnabled,
                audioExtensionMode = if (channel.softAudioOverride == true) {
                    AudioExtensionMode.PREFER_SOFTWARE
                } else {
                    config.audioExtensionMode
                },
            )
            applyConfig(effectiveConfig, if (config.autoAdaptDevice) currentProfile else null)
        }
        trackSelector = selector

        val renderersFactory = EngineRenderersFactory(
            context = context,
            audioExtensionMode = if (channel.softAudioOverride == true) {
                AudioExtensionMode.PREFER_SOFTWARE
            } else {
                config.audioExtensionMode
            },
            amlogicAvcWorkaround = config.amlogicAvcWorkaround,
            audioDelayProcessor = audioDelayProcessor,
        )

        val liveSpeedControl = DefaultLivePlaybackSpeedControl.Builder()
            .setFallbackMinPlaybackSpeed(0.98f)
            .setFallbackMaxPlaybackSpeed(1.02f)
            .build()

        val player = ExoPlayer.Builder(context.applicationContext, renderersFactory)
            .setTrackSelector(selector)
            .setLoadControl(loadControl)
            .setBandwidthMeter(bandwidthMeter)
            .setLivePlaybackSpeedControl(liveSpeedControl)
            .setSeekBackIncrementMs(10_000L)
            .setSeekForwardIncrementMs(10_000L)
            .build()

        player.setSeekParameters(SeekParameters.CLOSEST_SYNC)
        player.volume = if (currentMuted) 0f else 1f

        player.videoScalingMode = if (config.resizeMode == VideoResizeMode.FILL) {
            C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
        } else {
            C.VIDEO_SCALING_MODE_SCALE_TO_FIT
        }

        player.setVideoFrameMetadataListener(frameMetadataListener)

        currentSurfaceView?.let { player.setVideoSurfaceView(it) }

        val expectedToken = sessionToken
        player.addListener(object : Player.Listener {
            private var wasPlaying = false

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (expectedToken != sessionToken) return
                if (playbackState == Player.STATE_READY) {
                    wasPlaying = true
                    startupWatchdogJob?.cancel()
                    stallWatchdogJob?.cancel()
                    silentRetryCount = 0
                    lastFailureCategory = FailureCategory.NONE
                    retryJob?.cancel()
                    maybeApplyDefaultHindiAudio(player, selector)
                    _telemetry.value = _telemetry.value.copy(
                        isRetrying = false,
                        retryAttempt = 0,
                        loadingStage = null,
                        statusNotice = null,
                        statusDetail = null,
                        lastError = null,
                    )
                } else if (playbackState == Player.STATE_BUFFERING && wasPlaying) {
                    _telemetry.value = _telemetry.value.copy(loadingStage = "Buffering...")
                    recordRebufferAndStepUpIfNeeded(player, channel)
                    startMidPlaybackStallWatchdog(expectedToken, player, channel)
                } else if (playbackState == Player.STATE_ENDED && channel.kind == MediaKind.LIVE && wasPlaying) {
                    // Live stream unexpectedly ended -> silently recover
                    stallWatchdogJob?.cancel()
                    lastFailureCategory = FailureCategory.UNREACHABLE
                    scheduleSilentRecovery(expectedToken)
                }
                updateTelemetry(player)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (expectedToken != sessionToken) return
                if (isPlaying) {
                    wasPlaying = true
                    startupWatchdogJob?.cancel()
                    stallWatchdogJob?.cancel()
                    silentRetryCount = 0
                    lastFailureCategory = FailureCategory.NONE
                    _telemetry.value = _telemetry.value.copy(
                        isRetrying = false,
                        retryAttempt = 0,
                        loadingStage = null,
                        statusNotice = null,
                        statusDetail = null,
                        lastError = null,
                    )
                }
                updateTelemetry(player)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (expectedToken == sessionToken) updateTelemetry(player)
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (expectedToken == sessionToken) {
                    tracksDirty = true
                    maybeApplyDefaultHindiAudio(player, selector)
                    updateTelemetry(player)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (expectedToken != sessionToken) return
                startupWatchdogJob?.cancel()
                stallWatchdogJob?.cancel()
                handlePlaybackError(player, selector, channel, provider, config, streamingClient, error)
            }
        })

        exoPlayer = player
        startInitialBufferingWatchdog(expectedToken, isLibVlcAttempt = false)
        prepareSourceOnPlayer(player, channel, provider, config, streamingClient)
    }

    private fun prepareSourceOnPlayer(
        player: ExoPlayer,
        channel: Channel,
        provider: PlaylistProvider?,
        config: PlayerConfig,
        streamingClient: OkHttpClient,
    ) {
        val candidateFormat = formatCandidates.getOrNull(formatAttemptIndex)
        val attemptUa = resolveAttemptUserAgent(config)

        val mediaSource = mediaSourceProvider.createMediaSource(
            channel = channel,
            httpClient = streamingClient,
            extractorQualityMode = config.extractorQualityMode,
            allowNonIdrKeyframes = provider?.allowNonIdrKeyframes ?: true,
            customUserAgent = attemptUa,
            forcedFormatOverride = candidateFormat,
        )
        player.setMediaSource(mediaSource)
        player.playWhenReady = true
        player.prepare()
    }

    private fun handlePlaybackError(
        player: ExoPlayer,
        selector: OttTrackSelector,
        channel: Channel,
        provider: PlaylistProvider?,
        config: PlayerConfig,
        streamingClient: OkHttpClient,
        error: PlaybackException,
    ) {
        Log.w(TAG, "Playback error ${error.errorCodeName} on ${channel.name}, recovering silently")

        // 1. Live window drift recovery
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            player.seekToDefaultPosition()
            player.prepare()
            return
        }

        // 2. DRM NO_KEY variant blacklisting
        if (selector.recordCryptoNoKeyFailure(error.cause ?: error, player.videoFormat)) {
            _telemetry.value = _telemetry.value.copy(
                blacklistedFormats = selector.getBlacklistedFormats(),
                isBuffering = true,
            )
            prepareSourceOnPlayer(player, channel, provider, config, streamingClient)
            return
        }

        // 3. SSL handshake failure -> auto-enable TrustAll SSL retry
        val sslFailure = generateSequence<Throwable>(error) { it.cause }.any { it is SSLException }
        if (sslFailure && !forceInsecureSslRetry) {
            forceInsecureSslRetry = true
            prepareCurrentAttempt()
            return
        }

        // 4. HTTP 401/403/406/458 -> rotate User-Agent
        val httpError = generateSequence<Throwable>(error) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()
        lastFailureCategory = when {
            DeviceCapabilityDetector.detectNetworkSpeed(context) == NetworkSpeedClass.OFFLINE -> FailureCategory.OFFLINE
            httpError?.responseCode in listOf(401, 403, 406, 458) -> FailureCategory.RESTRICTED
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                error.errorCode == PlaybackException.ERROR_CODE_TIMEOUT -> FailureCategory.TIMEOUT
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED -> FailureCategory.UNSUPPORTED
            else -> FailureCategory.UNREACHABLE
        }
        if (httpError != null &&
            httpError.responseCode in listOf(401, 403, 406, 458) &&
            uaAttemptIndex < FALLBACK_USER_AGENTS.size
        ) {
            uaAttemptIndex += 1
            _telemetry.value = _telemetry.value.copy(loadingStage = "Trying alternate route...")
            prepareCurrentAttempt()
            return
        }

        // 5. Format / Parser / Input mismatch -> step through HLS <-> MPEG-TS <-> Progressive
        val isFormatOrParseIssue =
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                generateSequence<Throwable>(error) { it.cause }.any { it is UnrecognizedInputFormatException }
        if ((isFormatOrParseIssue || httpError == null) && formatAttemptIndex + 1 < formatCandidates.size) {
            formatAttemptIndex += 1
            _telemetry.value = _telemetry.value.copy(loadingStage = "Trying alternate stream...")
            prepareCurrentAttempt()
            return
        }

        // 6. Automatic fallback to LibVLC in AUTO mode
        if (config.engine == PlayerEngineKind.AUTO && currentSurfaceView != null) {
            Log.i(TAG, "Auto-switching to LibVLC for ${channel.name}")
            _telemetry.value = _telemetry.value.copy(
                isBuffering = true,
                loadingStage = "Switching playback engine...",
                lastError = null,
            )
            startLibVlcAttempt(channel, config, forceSoftware = false)
            return
        }

        // 7. Silent background recovery (2 fast silent retries, then clear helpful unavailable state)
        scheduleSilentRecovery(sessionToken)
    }

    /**
     * Silently retries playback quickly in the background without exposing raw technical errors.
     * After quick silent attempts (or while offline), displays a clear user-friendly notice with helpful guidance.
     */
    private fun scheduleSilentRecovery(expectedToken: Long) {
        val channel = currentChannel ?: return
        val config = currentConfig

        retryJob?.cancel()
        startupWatchdogJob?.cancel()
        stallWatchdogJob?.cancel()
        silentRetryCount += 1

        val isOffline = DeviceCapabilityDetector.detectNetworkSpeed(context) == NetworkSpeedClass.OFFLINE
        val effectiveCategory = if (isOffline) FailureCategory.OFFLINE else lastFailureCategory
        val showNotice = isOffline || silentRetryCount > MAX_SILENT_RETRIES
        val delayMs = when {
            isOffline -> 4_500L
            silentRetryCount <= MAX_SILENT_RETRIES -> 900L * silentRetryCount
            else -> 6_500L
        }

        val (noticeTitle, noticeDetail) = when (effectiveCategory) {
            FailureCategory.OFFLINE ->
                "No internet connection" to "Check your Wi-Fi or mobile data. We'll reconnect automatically."
            FailureCategory.RESTRICTED ->
                "Stream link unavailable" to "This channel source may have expired. Try another server or next channel."
            FailureCategory.TIMEOUT ->
                "Channel took too long to respond" to "The source server is slow right now. Retrying in the background..."
            FailureCategory.UNSUPPORTED ->
                "Video format unavailable" to "Trying compatibility mode, or you can switch to the next channel."
            else ->
                "Channel temporarily offline" to "This stream isn't responding right now. Retrying automatically..."
        }

        _telemetry.value = _telemetry.value.copy(
            isPlaying = false,
            isBuffering = !showNotice,
            isRetrying = true,
            retryAttempt = silentRetryCount,
            loadingStage = if (!showNotice) "Reconnecting to ${channel.name}..." else null,
            statusNotice = if (showNotice) noticeTitle else null,
            statusDetail = if (showNotice) noticeDetail else null,
            lastError = null,
        )

        retryJob = controllerScope.launch {
            delay(delayMs)
            if (expectedToken != sessionToken || currentChannel?.id != channel.id) return@launch

            if (DeviceCapabilityDetector.detectNetworkSpeed(context) == NetworkSpeedClass.OFFLINE) {
                scheduleSilentRecovery(expectedToken)
                return@launch
            }

            // Reset candidate indices and rotate User-Agent for fresh retry
            formatAttemptIndex = 0
            uaAttemptIndex = (uaAttemptIndex + 1) % (FALLBACK_USER_AGENTS.size + 1)
            forceInsecureSslRetry = true

            val shouldRefreshToken = channelRefreshResolver != null &&
                (effectiveCategory == FailureCategory.RESTRICTED ||
                    silentRetryCount >= 2 ||
                    channel.kind == MediaKind.LIVE)
            val activeChannelForRetry = if (shouldRefreshToken) {
                val refreshed = runCatching {
                    channelRefreshResolver?.invoke(channel, currentProvider)
                }.getOrNull()
                if (refreshed != null && refreshed.streamUrl.isNotBlank() && refreshed.streamUrl != channel.streamUrl) {
                    currentChannel = refreshed
                    formatCandidates = mediaSourceProvider.buildFormatCandidates(refreshed.streamUrl, refreshed.streamFormat)
                    refreshed
                } else {
                    channel
                }
            } else {
                channel
            }
            if (expectedToken != sessionToken) return@launch

            if (config.engine == PlayerEngineKind.LIBVLC_FALLBACK && currentSurfaceView != null) {
                val forceSw = silentRetryCount % 2 == 0
                startLibVlcAttempt(activeChannelForRetry, config, forceSoftware = forceSw)
            } else {
                vlcFallback.stop()
                prepareCurrentAttempt()
            }
        }
    }

    /**
     * Safely nudges or recovers playback if a stream freezes in STATE_BUFFERING mid-playback
     * for >4s despite buffered data ahead, or if the remote socket stalls indefinitely.
     */
    private fun startMidPlaybackStallWatchdog(
        expectedToken: Long,
        player: ExoPlayer,
        channel: Channel,
    ) {
        if (stallWatchdogJob?.isActive == true) return
        stallWatchdogJob = controllerScope.launch {
            delay(4_200L)
            if (expectedToken != sessionToken || exoPlayer !== player) return@launch
            if (player.playbackState != Player.STATE_BUFFERING || !player.playWhenReady) return@launch

            val pos = player.currentPosition.coerceAtLeast(0L)
            val buf = player.bufferedPosition.coerceAtLeast(0L)
            if (buf > pos + 1_200L) {
                if (player.isCurrentMediaItemSeekable) {
                    val nudgeTarget = (pos + 350L).coerceAtMost(buf - 400L)
                    if (nudgeTarget > pos) {
                        player.seekTo(nudgeTarget)
                    }
                }
                player.play()
            }

            delay(4_300L)
            if (expectedToken != sessionToken || exoPlayer !== player) return@launch
            if (player.playbackState == Player.STATE_BUFFERING && player.playWhenReady) {
                Log.w(TAG, "Mid-playback stall recovery triggered for ${channel.name}")
                if (channel.kind == MediaKind.LIVE) {
                    player.seekToDefaultPosition()
                    player.prepare()
                    player.play()
                } else {
                    scheduleSilentRecovery(expectedToken)
                }
            }
        }
    }

    private fun recordRebufferAndStepUpIfNeeded(player: ExoPlayer, channel: Channel) {
        val now = SystemClock.elapsedRealtime()
        rebufferTimestampsMs.addLast(now)
        while (rebufferTimestampsMs.isNotEmpty() && now - rebufferTimestampsMs.first() > 25_000L) {
            rebufferTimestampsMs.removeFirst()
        }
        if (rebufferTimestampsMs.size >= 2) {
            val currentTier = resolveAutomaticTier(channel, currentConfig)
            if (currentTier < 2) {
                activeTierOverride = currentTier + 1
                rebufferTimestampsMs.clear()
                Log.i(TAG, "Stepping up adaptive buffer tier to $activeTierOverride for stability")
                val resumePos = player.currentPosition.coerceAtLeast(0L)
                prepareCurrentAttempt()
                if (channel.kind == MediaKind.VOD && resumePos > 0L) {
                    exoPlayer?.seekTo(resumePos)
                }
            }
        }
    }

    fun updateAudioDelayMs(delayMs: Long) {
        currentConfig = currentConfig.copy(audioDelayMs = delayMs)
        audioDelayProcessor.delayMs = delayMs
    }

    fun togglePause(): Boolean {
        val vlc = vlcFallback.state.value
        if (vlc.isPlaying || currentConfig.engine == PlayerEngineKind.LIBVLC_FALLBACK) {
            val targetPaused = vlc.isPlaying
            vlcFallback.setPaused(targetPaused)
            return !targetPaused
        }
        val player = exoPlayer ?: return false
        val target = !player.playWhenReady
        player.playWhenReady = target
        return target
    }

    fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        if (exoPlayer != null) {
            exoPlayer?.seekTo(target)
        } else {
            vlcFallback.seekTo(target)
        }
    }

    fun seekBy(deltaMs: Long): Boolean {
        val vlc = vlcFallback.state.value
        if (exoPlayer == null && (vlc.isPlaying || vlcFallback.hasActivePlayer() || currentConfig.engine == PlayerEngineKind.LIBVLC_FALLBACK)) {
            return vlcFallback.seekBy(deltaMs)
        }
        val player = exoPlayer ?: return false
        if (!player.isCurrentMediaItemSeekable) return false
        val current = player.currentPosition.coerceAtLeast(0L)
        val rawDuration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
        val upperBound = rawDuration ?: player.bufferedPosition.coerceAtLeast(current)
        val target = (current + deltaMs).coerceIn(0L, upperBound.coerceAtLeast(0L))
        player.seekTo(target)
        _telemetry.value = _telemetry.value.copy(positionMs = target)
        return true
    }

    fun seekToFraction(fraction: Float): Boolean {
        val f = fraction.coerceIn(0f, 1f)
        val vlc = vlcFallback.state.value
        if (exoPlayer == null && (vlc.isPlaying || vlcFallback.hasActivePlayer() || currentConfig.engine == PlayerEngineKind.LIBVLC_FALLBACK)) {
            return vlcFallback.seekToFraction(f)
        }
        val player = exoPlayer ?: return false
        if (!player.isCurrentMediaItemSeekable) return false
        val rawDuration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
            ?: player.bufferedPosition.takeIf { it > 0L }
            ?: return false
        val target = (f * rawDuration).toLong().coerceIn(0L, rawDuration)
        player.seekTo(target)
        _telemetry.value = _telemetry.value.copy(positionMs = target)
        return true
    }

    fun setSoundBoost(percent: Int) {
        val clamped = percent.coerceIn(100, 300)
        currentSoundBoostPercent = clamped
        audioDelayProcessor.boostPercent = clamped
        vlcFallback.setAudioOutput(clamped, currentMuted)
        exoPlayer?.volume = if (currentMuted) 0f else 1f
    }

    fun setMuted(muted: Boolean) {
        currentMuted = muted
        exoPlayer?.volume = if (muted) 0f else 1f
        vlcFallback.setAudioOutput(currentSoundBoostPercent, muted)
    }

    fun selectTrack(track: PlaybackTrackInfo) {
        if (track.type == C.TRACK_TYPE_AUDIO) {
            userOverrodeAudioThisSession = true
        }
        if (track.groupIndex < 0 || exoPlayer == null) {
            vlcFallback.selectTrack(track)
            syncVlcTelemetry()
            return
        }
        val selector = trackSelector ?: return
        val player = exoPlayer ?: return
        val group = player.currentTracks.groups.getOrNull(track.groupIndex) ?: return
        val override = TrackSelectionOverride(group.mediaTrackGroup, listOf(track.trackIndex))
        selector.setParameters(
            selector.buildUponParameters().setOverrideForType(override),
        )
        tracksDirty = true
        updateTelemetry(player)
    }

    fun resetVideoQualityToAuto() {
        val selector = trackSelector ?: return
        val player = exoPlayer ?: return
        selector.setParameters(
            selector.buildUponParameters().clearOverridesOfType(C.TRACK_TYPE_VIDEO),
        )
        tracksDirty = true
        updateTelemetry(player)
    }

    private fun maybeApplyDefaultHindiAudio(player: ExoPlayer, selector: OttTrackSelector) {
        if (userOverrodeAudioThisSession || appliedDefaultHindiForSession) return
        val audioGroups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        if (audioGroups.isEmpty()) return

        // If Hindi is already selected, mark done cleanly
        for (group in audioGroups) {
            for (i in 0 until group.length) {
                if (group.isTrackSelected(i) && isHindiFormat(group.getTrackFormat(i))) {
                    appliedDefaultHindiForSession = true
                    return
                }
            }
        }

        // Otherwise auto-select the first supported Hindi track so Hindi always takes priority
        for (group in audioGroups) {
            for (i in 0 until group.length) {
                if (group.isTrackSupported(i) && isHindiFormat(group.getTrackFormat(i))) {
                    val override = TrackSelectionOverride(group.mediaTrackGroup, listOf(i))
                    selector.setParameters(selector.buildUponParameters().setOverrideForType(override))
                    appliedDefaultHindiForSession = true
                    return
                }
            }
        }
    }

    private fun isHindiFormat(fmt: androidx.media3.common.Format): Boolean {
        val lang = fmt.language?.trim()?.lowercase().orEmpty()
        val label = fmt.label?.trim()?.lowercase().orEmpty()
        return lang == "hi" || lang == "hin" || lang == "hindi" || lang.startsWith("hi-") ||
            "hindi" in label || REGEX_HI.containsMatchIn(label)
    }

    private fun formatAudioTrackLabel(fmt: androidx.media3.common.Format, fallbackIndex: Int): String {
        val rawLabel = fmt.label?.trim().takeIf { !it.isNullOrBlank() }
        val combined = listOfNotNull(fmt.language?.trim()?.lowercase(), rawLabel?.lowercase()).joinToString(" ")
        val base = fmt.language?.trim()?.lowercase().orEmpty().substringBefore('-')
        return when {
            base in setOf("hi", "hin", "hindi") || "hindi" in combined || REGEX_HI.containsMatchIn(combined) -> "Hindi"
            base in setOf("te", "tel", "telugu") || "telugu" in combined || REGEX_TE.containsMatchIn(combined) -> "Telugu"
            base in setOf("ta", "tam", "tamil") || "tamil" in combined || REGEX_TA.containsMatchIn(combined) -> "Tamil"
            base in setOf("kn", "kan", "kannada") || "kannada" in combined || REGEX_KN.containsMatchIn(combined) -> "Kannada"
            base in setOf("ml", "mal", "malayalam") || "malayalam" in combined || REGEX_ML.containsMatchIn(combined) -> "Malayalam"
            base in setOf("bn", "ben", "bengali") || "bengali" in combined || "bangla" in combined || REGEX_BN.containsMatchIn(combined) -> "Bengali"
            base in setOf("or", "ori", "odia", "oriya") || "odia" in combined || "oriya" in combined || REGEX_OR.containsMatchIn(combined) -> "Odia"
            base in setOf("mr", "mar", "marathi") || "marathi" in combined || REGEX_MR.containsMatchIn(combined) -> "Marathi"
            base in setOf("gu", "guj", "gujarati") || "gujarati" in combined || REGEX_GU.containsMatchIn(combined) -> "Gujarati"
            base in setOf("pa", "pan", "punjabi") || "punjabi" in combined || REGEX_PA.containsMatchIn(combined) -> "Punjabi"
            base == "bho" || "bhojpuri" in combined -> "Bhojpuri"
            base in setOf("as", "asm", "assamese") || "assamese" in combined || REGEX_AS.containsMatchIn(combined) -> "Assamese"
            base in setOf("ur", "urd", "urdu") || "urdu" in combined || REGEX_UR.containsMatchIn(combined) -> "Urdu"
            base in setOf("en", "eng", "english") || "english" in combined || REGEX_EN.containsMatchIn(combined) -> "English"
            base.isNotEmpty() && base != "und" -> base.replaceFirstChar { it.uppercase() }
            rawLabel != null -> rawLabel.replace(REGEX_PAREN_TAG, " ").trim().ifEmpty { "Track ${fallbackIndex + 1}" }
            else -> "Audio ${fallbackIndex + 1}"
        }
    }

    fun retryCurrent() {
        val ch = currentChannel ?: return
        play(ch, currentProvider, currentConfig, currentSurfaceView)
    }

    fun refreshTelemetry() {
        if (exoPlayer != null) {
            exoPlayer?.let(::updateTelemetry)
        } else {
            syncVlcTelemetry()
        }
    }

    private fun syncVlcTelemetry() {
        val vlc = vlcFallback.state.value
        val cur = _telemetry.value
        val vlcDuration = vlcFallback.getDurationMs()
        val vlcSeekable = vlcFallback.isSeekableNow()
        val vlcPos = if (vlcSeekable || vlcDuration > 0L) vlcFallback.getPositionMs() else cur.positionMs
        val vlcAudioTracks = if (cur.tracks.isEmpty() || !vlc.isPlaying) {
            vlcFallback.getAudioTracks()
        } else {
            cur.tracks
        }
        if (vlc.isPlaying || vlc.isBuffering || vlc.videoWidth > 0) {
            val next = cur.copy(
                isPlaying = vlc.isPlaying,
                isBuffering = if (cur.statusNotice != null) false else vlc.isBuffering,
                loadingStage = when {
                    vlc.isPlaying -> null
                    vlc.isBuffering && cur.statusNotice == null -> cur.loadingStage ?: "Buffering video..."
                    else -> null
                },
                videoWidth = vlc.videoWidth.takeIf { it > 0 } ?: cur.videoWidth,
                videoHeight = vlc.videoHeight.takeIf { it > 0 } ?: cur.videoHeight,
                positionMs = vlcPos,
                durationMs = vlcDuration,
                isSeekable = vlcSeekable,
                isLiveStream = vlcDuration <= 0L,
                tracks = if (vlcAudioTracks.isNotEmpty()) vlcAudioTracks else cur.tracks,
                statusNotice = if (vlc.isPlaying) null else cur.statusNotice,
                statusDetail = if (vlc.isPlaying) null else cur.statusDetail,
                isRetrying = if (vlc.isPlaying) false else cur.isRetrying,
                lastError = null,
            )
            if (next != cur) {
                _telemetry.value = next
            }
        }
    }

    private fun updateTelemetry(player: ExoPlayer) {
        if (tracksDirty) {
            tracksDirty = false
            val rawTracks = buildList {
                player.currentTracks.groups.forEachIndexed { gIdx, group ->
                    for (tIdx in 0 until group.length) {
                        val fmt = group.getTrackFormat(tIdx)
                        val label = if (group.type == C.TRACK_TYPE_AUDIO) {
                            formatAudioTrackLabel(fmt, tIdx)
                        } else {
                            fmt.label ?: buildString {
                                if (group.type == C.TRACK_TYPE_VIDEO && fmt.height > 0) {
                                    append("${fmt.width}x${fmt.height}")
                                } else if (!fmt.language.isNullOrBlank()) {
                                    append(fmt.language)
                                } else {
                                    append("Track ${tIdx + 1}")
                                }
                                fmt.sampleMimeType?.let { append(" ($it)") }
                            }
                        }
                        add(
                            PlaybackTrackInfo(
                                groupIndex = gIdx,
                                trackIndex = tIdx,
                                type = group.type,
                                label = label,
                                language = fmt.language,
                                bitrate = fmt.bitrate,
                                selected = group.isTrackSelected(tIdx),
                            ),
                        )
                    }
                }
            }
            cachedTracks = rawTracks.sortedWith(
                compareBy<PlaybackTrackInfo>(
                    { it.type },
                    { !(it.type == C.TRACK_TYPE_AUDIO && it.label.startsWith("Hindi", ignoreCase = true)) },
                    { it.label },
                ),
            )
        }

        val vFmt = player.videoFormat
        val aFmt = player.audioFormat
        val hasVideoOverride = trackSelector?.parameters?.overrides?.values?.any {
            it.type == C.TRACK_TYPE_VIDEO
        } == true

        val cur = _telemetry.value
        val isSeekable = player.isCurrentMediaItemSeekable
        val isLive = player.isCurrentMediaItemLive
        val rawDuration = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        // Avoid emitting 1Hz positionMs/bufferedMs recomposition churn during steady-state unseekable Live TV
        val effectivePosMs = if (isSeekable || !isLive || rawDuration > 0L) {
            player.currentPosition.coerceAtLeast(0L)
        } else {
            cur.positionMs
        }
        val effectiveBufferedMs = if (isSeekable || !isLive || rawDuration > 0L) {
            player.bufferedPosition.coerceAtLeast(0L)
        } else {
            cur.bufferedMs
        }
        val quantizedFps = fpsTracker.currentFps.roundToInt().toDouble()

        val next = PlaybackTelemetry(
            isPlaying = player.isPlaying,
            isBuffering = player.playbackState == Player.STATE_BUFFERING && cur.statusNotice == null,
            isRetrying = if (player.isPlaying) false else cur.isRetrying,
            retryAttempt = if (player.isPlaying) 0 else cur.retryAttempt,
            loadingStage = when {
                player.isPlaying -> null
                player.playbackState == Player.STATE_BUFFERING && cur.statusNotice == null ->
                    cur.loadingStage ?: "Buffering..."
                else -> cur.loadingStage
            },
            statusNotice = if (player.isPlaying) null else cur.statusNotice,
            statusDetail = if (player.isPlaying) null else cur.statusDetail,
            videoWidth = vFmt?.width?.takeIf { it > 0 } ?: 0,
            videoHeight = vFmt?.height?.takeIf { it > 0 } ?: 0,
            measuredFps = quantizedFps,
            videoCodec = vFmt?.sampleMimeType,
            audioCodec = aFmt?.sampleMimeType,
            audioChannels = aFmt?.channelCount?.takeIf { it > 0 } ?: 0,
            audioSampleRate = aFmt?.sampleRate?.takeIf { it > 0 } ?: 0,
            bitrateBps = vFmt?.bitrate?.takeIf { it > 0 }?.toLong() ?: 0L,
            bufferedMs = effectiveBufferedMs,
            positionMs = effectivePosMs,
            durationMs = rawDuration,
            isSeekable = isSeekable,
            isLiveStream = isLive,
            tracks = cachedTracks,
            isAutoQuality = !hasVideoOverride,
            blacklistedFormats = trackSelector?.getBlacklistedFormats() ?: emptySet(),
            lastError = null,
        )
        if (next != cur) {
            _telemetry.value = next
        }
    }

    fun release() {
        retryJob?.cancel()
        retryJob = null
        startupWatchdogJob?.cancel()
        startupWatchdogJob = null
        stallWatchdogJob?.cancel()
        stallWatchdogJob = null
        sessionToken += 1L
        releaseExoPlayer()
        vlcFallback.stop()
        currentSurfaceView = null
        currentChannel = null
        lastLayoutSignature = null
        cachedTracks = emptyList()
        tracksDirty = true
        _telemetry.value = PlaybackTelemetry()
    }

    fun destroy() {
        release()
        controllerScope.cancel()
        vlcFallback.destroy()
    }

    private fun releaseExoPlayer() {
        exoPlayer?.let { player ->
            runCatching { player.stop() }
            runCatching { player.clearMediaItems() }
            runCatching { player.clearVideoFrameMetadataListener(frameMetadataListener) }
            runCatching { player.setVideoSurfaceView(null) }
            runCatching { player.release() }
        }
        exoPlayer = null
        trackSelector = null
        lastLayoutSignature = null
        cachedTracks = emptyList()
        tracksDirty = true
    }
}
