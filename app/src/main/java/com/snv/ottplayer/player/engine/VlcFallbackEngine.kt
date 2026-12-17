package com.snv.ottplayer.player.engine

import android.content.Context
import android.net.Uri
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.snv.ottplayer.domain.model.Channel
import com.snv.ottplayer.domain.model.DohProvider
import com.snv.ottplayer.domain.model.PlaybackTrackInfo
import com.snv.ottplayer.domain.model.PlayerConfig
import com.snv.ottplayer.domain.model.VideoResizeMode
import androidx.media3.common.C
import com.snv.ottplayer.player.config.DeviceCapabilityDetector
import com.snv.ottplayer.player.config.DeviceProfile
import com.snv.ottplayer.player.network.NetworkClients
import com.snv.ottplayer.player.network.StreamHeaderParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import java.util.ArrayList
import java.util.concurrent.TimeUnit

data class VlcState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val hasError: Boolean = false,
)

/**
 * Production-hardened LibVLC playback core:
 * - Device-adapted flags: `--drop-late-frames`, `--skip-frames`, `--avcodec-fast`,
 *   `--network-caching=1500..2500`, adaptive bitrate (`--adaptive-logic=rate`)
 * - Resolves HTTP/HTTPS redirects & strict SSL origins via OkHttp before opening media
 * - Automatic Hardware -> Software decoder fallback and User-Agent rotation
 * - Proper `IVLCVout.setWindowSize` + aspect-ratio/scale adaptation for Fit/Fill/16:9/4:3
 * - Never exposes raw technical error strings to the UI
 */
class VlcFallbackEngine(
    private val context: Context,
    private val networkClients: NetworkClients,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var playJob: Job? = null

    private var libVlc: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private var attachedSurface: SurfaceView? = null
    private var surfaceCallback: SurfaceHolder.Callback? = null

    private var currentWidth: Int = 0
    private var currentHeight: Int = 0
    private var currentResizeMode: VideoResizeMode = VideoResizeMode.FIT
    private var currentVolumeBoostPercent: Int = 100
    private var currentMuted: Boolean = false
    private var userOverrodeAudioThisSession: Boolean = false
    private var appliedDefaultHindiForSession: Boolean = false

    private val _state = MutableStateFlow(VlcState())
    val state: StateFlow<VlcState> = _state.asStateFlow()

    private var onPlaybackReady: (() -> Unit)? = null
    private var onPlaybackFailure: (() -> Unit)? = null

    companion object {
        private val LANG_HI_REGEX = Regex("""(?i)\b(hi|hin)\b""")
        private val LANG_TE_REGEX = Regex("""(?i)\b(te|tel)\b""")
        private val LANG_TA_REGEX = Regex("""(?i)\b(ta|tam)\b""")
        private val LANG_KN_REGEX = Regex("""(?i)\b(kn|kan)\b""")
        private val LANG_ML_REGEX = Regex("""(?i)\b(ml|mal)\b""")
        private val LANG_BN_REGEX = Regex("""(?i)\b(bn|ben)\b""")
        private val LANG_OR_REGEX = Regex("""(?i)\b(or|ori|od)\b""")
        private val LANG_MR_REGEX = Regex("""(?i)\b(mr|mar)\b""")
        private val LANG_GU_REGEX = Regex("""(?i)\b(gu|guj)\b""")
        private val LANG_PA_REGEX = Regex("""(?i)\b(pa|pan)\b""")
        private val LANG_EN_REGEX = Regex("""(?i)\b(en|eng)\b""")

        private val VLC_FALLBACK_UAS = listOf(
            "VLC/3.0.21 LibVLC/3.0.21",
            "Lavf/60.3.100",
            "ExoPlayerLib/2.15.1",
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/124.0.0.0 Mobile Safari/537.36",
        )
    }

    fun setCallbacks(
        onReady: () -> Unit,
        onFailure: () -> Unit,
    ) {
        onPlaybackReady = onReady
        onPlaybackFailure = onFailure
    }

    fun play(
        channel: Channel,
        config: PlayerConfig,
        surfaceView: SurfaceView,
        deviceProfile: DeviceProfile = DeviceCapabilityDetector.detect(context),
        forceSoftwareDecode: Boolean = !deviceProfile.preferHardwareDecoder,
        userAgentOverride: String? = null,
    ) {
        stopInternal(clearCallbacks = false)
        currentResizeMode = config.resizeMode
        userOverrodeAudioThisSession = false
        appliedDefaultHindiForSession = false
        _state.value = VlcState(isBuffering = true)

        playJob = scope.launch {
            val parsed = StreamHeaderParser.parse(
                rawUrl = channel.streamUrl,
                channelHeaders = channel.httpHeaders,
                channelUserAgent = userAgentOverride ?: channel.userAgent ?: config.customUserAgent,
                channelReferer = channel.referer,
                channelOrigin = channel.origin,
            )

            val effectiveUa = networkClients.sanitizeHeaderValue(
                parsed.userAgent ?: VLC_FALLBACK_UAS.first(),
            )

            val resolvedUrl = resolveRedirectedUrlIfHttp(
                rawUrl = parsed.cleanUrl,
                headers = parsed.headers,
                userAgent = effectiveUa,
                dohProvider = config.dohProvider,
                allowInsecureSsl = config.allowInsecureSsl,
                proxyUri = config.proxyUri,
            )

            startLibVlcInstance(
                channel = channel,
                resolvedUrl = resolvedUrl,
                parsedHeaders = parsed.headers,
                userAgent = effectiveUa,
                referer = parsed.referer,
                config = config,
                surfaceView = surfaceView,
                profile = deviceProfile,
                useSoftwareDecode = forceSoftwareDecode,
                allowInternalSwFallback = !forceSoftwareDecode,
            )
        }
    }

    private suspend fun resolveRedirectedUrlIfHttp(
        rawUrl: String,
        headers: Map<String, String>,
        userAgent: String,
        dohProvider: DohProvider,
        allowInsecureSsl: Boolean,
        proxyUri: String?,
    ): String = withContext(Dispatchers.IO) {
        val lower = rawUrl.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return@withContext rawUrl
        }
        runCatching {
            val base = networkClients.buildBaseClient(
                dohProvider = dohProvider,
                allowInsecureSsl = allowInsecureSsl,
                proxyUri = proxyUri,
            )
            // Reuse pooled fast probe client directly (4s connect / 8s read) without rebuilding a client per play
            val probeClient = networkClients.buildFastProbeClient(base)

            val req = Request.Builder()
                .url(rawUrl)
                .header("User-Agent", userAgent)
                .header("Range", "bytes=0-1023")
                .apply {
                    headers.forEach { (k, v) ->
                        if (!k.equals("User-Agent", ignoreCase = true)) {
                            header(k, networkClients.sanitizeHeaderValue(v))
                        }
                    }
                }
                .get()
                .build()

            probeClient.newCall(req).execute().use { resp ->
                resp.request.url.toString()
            }
        }.getOrDefault(rawUrl)
    }

    private fun startLibVlcInstance(
        channel: Channel,
        resolvedUrl: String,
        parsedHeaders: Map<String, String>,
        userAgent: String,
        referer: String?,
        config: PlayerConfig,
        surfaceView: SurfaceView,
        profile: DeviceProfile,
        useSoftwareDecode: Boolean,
        allowInternalSwFallback: Boolean,
    ) {
        val cachingMs = profile.recommendedVlcCachingMs.coerceIn(1500, 2500)
        val args = ArrayList<String>().apply {
            add("--http-reconnect")
            add("--audio-time-stretch")
            add("--drop-late-frames")
            add("--skip-frames")
            add("--network-caching=$cachingMs")
            add("--live-caching=$cachingMs")
            add("--file-caching=$cachingMs")
            add("--avcodec-fast")
            add("--avcodec-threads=${profile.vlcAvcodecThreads}")
            add("--clock-jitter=0")
            add("--clock-synchro=0")
            add("--adaptive-logic=rate")
            add("--adaptive-maxwidth=${profile.maxRecommendedVideoWidth}")
            add("--adaptive-maxheight=${profile.maxRecommendedVideoHeight}")
            add("--audio-language=hin,hi,hindi")
            add("--no-stats")
            if (useSoftwareDecode) {
                add("--codec=avcodec,all")
            }
            if (!config.proxyUri.isNullOrBlank()) {
                add("--http-proxy=${config.proxyUri}")
            }
        }

        val vlc = LibVLC(context.applicationContext, args)
        val player = MediaPlayer(vlc).apply {
            setEventListener { event ->
                when (event.type) {
                    MediaPlayer.Event.Opening -> {
                        runCatching { setVolume(if (currentMuted) 0 else currentVolumeBoostPercent.coerceIn(0, 300)) }
                        _state.value = _state.value.copy(isBuffering = true, hasError = false)
                    }

                    MediaPlayer.Event.Buffering -> {
                        val pct = event.buffering
                        _state.value = _state.value.copy(
                            isBuffering = pct < 98f && !_state.value.isPlaying,
                        )
                    }

                    MediaPlayer.Event.Playing -> {
                        val vTrack = currentVideoTrack
                        val vw = vTrack?.width?.takeIf { it > 0 } ?: _state.value.videoWidth
                        val vh = vTrack?.height?.takeIf { it > 0 } ?: _state.value.videoHeight
                        _state.value = _state.value.copy(
                            isPlaying = true,
                            isBuffering = false,
                            videoWidth = vw,
                            videoHeight = vh,
                            hasError = false,
                        )
                        runCatching { setVolume(if (currentMuted) 0 else currentVolumeBoostPercent.coerceIn(0, 300)) }
                        maybeSelectDefaultHindiAudio(this)
                        applyResizeMode(currentResizeMode)
                        onPlaybackReady?.invoke()
                    }

                    MediaPlayer.Event.Vout -> {
                        val vTrack = currentVideoTrack
                        if (vTrack != null && vTrack.width > 0 && vTrack.height > 0) {
                            _state.value = _state.value.copy(
                                videoWidth = vTrack.width,
                                videoHeight = vTrack.height,
                            )
                        }
                        applyResizeMode(currentResizeMode)
                    }

                    MediaPlayer.Event.Paused, MediaPlayer.Event.Stopped -> {
                        _state.value = _state.value.copy(isPlaying = false, isBuffering = false)
                    }

                    MediaPlayer.Event.EndReached -> {
                        _state.value = _state.value.copy(isPlaying = false, isBuffering = false, hasError = true)
                        onPlaybackFailure?.invoke()
                    }

                    MediaPlayer.Event.EncounteredError -> {
                        if (allowInternalSwFallback && !useSoftwareDecode) {
                            stopLibVlcOnly()
                            startLibVlcInstance(
                                channel = channel,
                                resolvedUrl = resolvedUrl,
                                parsedHeaders = parsedHeaders,
                                userAgent = userAgent,
                                referer = referer,
                                config = config,
                                surfaceView = surfaceView,
                                profile = profile,
                                useSoftwareDecode = true,
                                allowInternalSwFallback = false,
                            )
                        } else {
                            _state.value = _state.value.copy(
                                isPlaying = false,
                                isBuffering = false,
                                hasError = true,
                            )
                            onPlaybackFailure?.invoke()
                        }
                    }
                }
            }

            attachSurfaceInternal(this, surfaceView)
        }

        val media = Media(vlc, Uri.parse(resolvedUrl)).apply {
            if (useSoftwareDecode) {
                setHWDecoderEnabled(false, false)
            } else {
                setHWDecoderEnabled(true, false)
                addOption(":mediacodec-dr")
            }
            addOption(":http-reconnect")
            addOption(":network-caching=$cachingMs")
            addOption(":http-user-agent=$userAgent")
            referer?.let { addOption(":http-referrer=${networkClients.sanitizeHeaderValue(it)}") }
            parsedHeaders["Cookie"]?.let { addOption(":http-cookie=${networkClients.sanitizeHeaderValue(it)}") }
        }

        player.media = media
        media.release()

        libVlc = vlc
        mediaPlayer = player
        applyResizeMode(config.resizeMode)
        player.play()
    }

    private fun attachSurfaceInternal(player: MediaPlayer, surfaceView: SurfaceView) {
        attachedSurface = surfaceView
        currentWidth = surfaceView.width
        currentHeight = surfaceView.height

        player.vlcVout.setVideoView(surfaceView)
        if (currentWidth > 0 && currentHeight > 0) {
            player.vlcVout.setWindowSize(currentWidth, currentHeight)
        }
        player.vlcVout.attachViews()

        val cb = object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) = Unit
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                currentWidth = width
                currentHeight = height
                runCatching {
                    player.vlcVout.setWindowSize(width, height)
                    applyResizeMode(currentResizeMode)
                }
            }

            override fun surfaceDestroyed(holder: SurfaceHolder) = Unit
        }
        surfaceCallback = cb
        surfaceView.holder.addCallback(cb)
    }

    fun hasActivePlayer(): Boolean = mediaPlayer != null || playJob?.isActive == true

    fun attachSurface(surfaceView: SurfaceView) {
        val player = mediaPlayer ?: return
        if (attachedSurface === surfaceView) {
            updateSurfaceLayout(surfaceView.width, surfaceView.height, currentResizeMode)
            return
        }
        surfaceCallback?.let { cb ->
            attachedSurface?.holder?.removeCallback(cb)
        }
        surfaceCallback = null
        runCatching { player.vlcVout.detachViews() }
        attachSurfaceInternal(player, surfaceView)
    }

    fun updateSurfaceLayout(width: Int, height: Int, resizeMode: VideoResizeMode) {
        currentResizeMode = resizeMode
        if (width > 0 && height > 0) {
            currentWidth = width
            currentHeight = height
            runCatching { mediaPlayer?.vlcVout?.setWindowSize(width, height) }
        }
        applyResizeMode(resizeMode)
    }

    fun applyResizeMode(resizeMode: VideoResizeMode) {
        currentResizeMode = resizeMode
        val player = mediaPlayer ?: return
        runCatching {
            when (resizeMode) {
                VideoResizeMode.FIT -> {
                    player.scale = 0f
                    player.aspectRatio = null
                }

                VideoResizeMode.FILL -> {
                    player.aspectRatio = null
                    val sw = currentWidth
                    val sh = currentHeight
                    val vw = _state.value.videoWidth
                    val vh = _state.value.videoHeight
                    if (sw > 0 && sh > 0 && vw > 0 && vh > 0) {
                        val screenAr = sw.toFloat() / sh.toFloat()
                        val videoAr = vw.toFloat() / vh.toFloat()
                        val fillScale = if (videoAr > screenAr) {
                            sh.toFloat() / vh.toFloat()
                        } else {
                            sw.toFloat() / vw.toFloat()
                        }
                        player.scale = fillScale
                    } else {
                        player.scale = 0f
                    }
                }

                VideoResizeMode.RATIO_16_9 -> {
                    player.scale = 0f
                    player.aspectRatio = if (currentWidth > 0 && currentHeight > 0) {
                        "${currentWidth}:${currentHeight}"
                    } else {
                        "16:9"
                    }
                }

                VideoResizeMode.RATIO_4_3 -> {
                    player.scale = 0f
                    player.aspectRatio = "4:3"
                }
            }
        }
    }

    fun setPaused(paused: Boolean) {
        val player = mediaPlayer ?: return
        if (paused) player.pause() else player.play()
    }

    fun setAudioOutput(boostPercent: Int, muted: Boolean) {
        currentVolumeBoostPercent = boostPercent.coerceIn(100, 300)
        currentMuted = muted
        runCatching {
            mediaPlayer?.setVolume(if (muted) 0 else currentVolumeBoostPercent.coerceIn(0, 300))
        }
    }

    fun seekTo(positionMs: Long) {
        val player = mediaPlayer ?: return
        runCatching {
            if (player.isSeekable) {
                val len = player.length
                val target = if (len > 0L) positionMs.coerceIn(0L, len) else positionMs.coerceAtLeast(0L)
                player.time = target
            }
        }
    }

    fun seekBy(deltaMs: Long): Boolean {
        val player = mediaPlayer ?: return false
        return runCatching {
            if (!player.isSeekable) return@runCatching false
            val cur = player.time.coerceAtLeast(0L)
            val len = player.length
            val target = if (len > 0L) {
                (cur + deltaMs).coerceIn(0L, len)
            } else {
                (cur + deltaMs).coerceAtLeast(0L)
            }
            player.time = target
            true
        }.getOrDefault(false)
    }

    fun seekToFraction(fraction: Float): Boolean {
        val player = mediaPlayer ?: return false
        return runCatching {
            if (!player.isSeekable) return@runCatching false
            val f = fraction.coerceIn(0f, 1f)
            val len = player.length
            if (len > 0L) {
                player.time = (f * len).toLong().coerceIn(0L, len)
            } else {
                player.position = f
            }
            true
        }.getOrDefault(false)
    }

    fun getPositionMs(): Long = runCatching { mediaPlayer?.time?.coerceAtLeast(0L) ?: 0L }.getOrDefault(0L)

    fun getDurationMs(): Long = runCatching { mediaPlayer?.length?.takeIf { it > 0L } ?: 0L }.getOrDefault(0L)

    fun isSeekableNow(): Boolean = runCatching { mediaPlayer?.isSeekable == true }.getOrDefault(false)

    private fun maybeSelectDefaultHindiAudio(player: MediaPlayer) {
        if (userOverrodeAudioThisSession || appliedDefaultHindiForSession) return
        val tracks = runCatching { player.audioTracks }.getOrNull() ?: return
        val activeId = runCatching { player.audioTrack }.getOrDefault(-1)
        val hindiTrack = tracks.firstOrNull { tr ->
            tr.id >= 0 && isHindiTrackName(tr.name)
        }
        if (hindiTrack != null && hindiTrack.id != activeId) {
            runCatching { player.setAudioTrack(hindiTrack.id) }
            appliedDefaultHindiForSession = true
        } else if (hindiTrack != null) {
            appliedDefaultHindiForSession = true
        }
    }

    fun getAudioTracks(): List<PlaybackTrackInfo> {
        val player = mediaPlayer ?: return emptyList()
        val tracks = runCatching { player.audioTracks }.getOrNull() ?: return emptyList()
        val activeId = runCatching { player.audioTrack }.getOrDefault(-1)
        return tracks.filter { it.id >= 0 }.map { tr ->
            PlaybackTrackInfo(
                groupIndex = -1,
                trackIndex = tr.id,
                type = C.TRACK_TYPE_AUDIO,
                label = formatAudioTrackName(tr.name ?: "Audio ${tr.id}"),
                language = tr.name,
                bitrate = 0,
                selected = tr.id == activeId,
            )
        }.sortedByDescending { isHindiTrackName(it.label) }
    }

    fun selectTrack(track: PlaybackTrackInfo) {
        if (track.type != C.TRACK_TYPE_AUDIO) return
        userOverrodeAudioThisSession = true
        runCatching { mediaPlayer?.setAudioTrack(track.trackIndex) }
    }

    private fun isHindiTrackName(raw: String?): Boolean {
        val lower = raw?.lowercase().orEmpty()
        return "hindi" in lower || LANG_HI_REGEX.containsMatchIn(lower)
    }

    private fun formatAudioTrackName(raw: String): String {
        val lower = raw.lowercase()
        return when {
            "hindi" in lower || LANG_HI_REGEX.containsMatchIn(lower) -> "Hindi"
            "telugu" in lower || LANG_TE_REGEX.containsMatchIn(lower) -> "Telugu"
            "tamil" in lower || LANG_TA_REGEX.containsMatchIn(lower) -> "Tamil"
            "kannada" in lower || LANG_KN_REGEX.containsMatchIn(lower) -> "Kannada"
            "malayalam" in lower || LANG_ML_REGEX.containsMatchIn(lower) -> "Malayalam"
            "bengali" in lower || "bangla" in lower || LANG_BN_REGEX.containsMatchIn(lower) -> "Bengali"
            "odia" in lower || "oriya" in lower || LANG_OR_REGEX.containsMatchIn(lower) -> "Odia"
            "marathi" in lower || LANG_MR_REGEX.containsMatchIn(lower) -> "Marathi"
            "gujarati" in lower || LANG_GU_REGEX.containsMatchIn(lower) -> "Gujarati"
            "punjabi" in lower || LANG_PA_REGEX.containsMatchIn(lower) -> "Punjabi"
            "english" in lower || LANG_EN_REGEX.containsMatchIn(lower) -> "English"
            else -> raw
        }
    }

    fun stop() {
        stopInternal(clearCallbacks = true)
    }

    fun destroy() {
        stop()
        scope.cancel()
    }

    private fun stopInternal(clearCallbacks: Boolean) {
        playJob?.cancel()
        playJob = null
        if (clearCallbacks) {
            onPlaybackReady = null
            onPlaybackFailure = null
        }
        stopLibVlcOnly()
        _state.value = VlcState()
    }

    private fun stopLibVlcOnly() {
        surfaceCallback?.let { cb ->
            attachedSurface?.holder?.removeCallback(cb)
        }
        surfaceCallback = null
        attachedSurface = null

        mediaPlayer?.let { player ->
            runCatching { player.setEventListener(null) }
            runCatching { player.stop() }
            runCatching { player.vlcVout.detachViews() }
            runCatching { player.release() }
        }
        mediaPlayer = null
        libVlc?.let { runCatching { it.release() } }
        libVlc = null
    }
}
