package com.snv.ottplayer.ott.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.snv.ottplayer.ott.model.ResolvedMediaStream
import com.snv.ottplayer.ott.model.VodResizeMode
import com.snv.ottplayer.ott.model.VodTrackKind
import com.snv.ottplayer.ott.model.VodTrackOption
import com.snv.ottplayer.ott.resolver.SourceResolver
import com.snv.ottplayer.player.config.BufferTiers
import com.snv.ottplayer.player.config.DeviceCapabilityDetector
import com.snv.ottplayer.player.config.NetworkSpeedClass
import com.snv.ottplayer.player.network.StreamHeaderParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.OkHttpClient
import java.util.Locale
import java.util.concurrent.TimeUnit

data class VodPlayerTelemetry(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val bufferingPercent: Int = 0,
    val hasFirstFrame: Boolean = false,
    val usingSoftwareDecoder: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val audioTracks: List<VodTrackOption> = emptyList(),
    val subtitleTracks: List<VodTrackOption> = emptyList(),
    val videoQualities: List<VodTrackOption> = emptyList(),
    val resizeMode: VodResizeMode = VodResizeMode.FIT,
    val playbackSpeed: Float = 1.0f,
    val isMuted: Boolean = false,
    val errorMessage: String? = null,
) {
    val activeAudioLabel: String
        get() = audioTracks.firstOrNull { it.isSelected }?.label ?: "Default"

    val activeSubtitleLabel: String
        get() = subtitleTracks.firstOrNull { it.isSelected }?.label ?: "Off"

    val activeQualityLabel: String
        get() = videoQualities.firstOrNull { it.isSelected }?.label
            ?: if (videoHeight > 0) "${videoHeight}p" else "Auto"
}

/**
 * Tuned Media3 ExoPlayer controller for Movies, Series, Anime, Kids, and OTT Live TV:
 * - DefaultMediaSourceFactory auto-detects HLS, DASH, MP4, MKV cleanly
 * - DefaultLoadControl: min=15s, max=50s, playback=2.5s, rebuffer=5s
 * - Hardware decode first; automatically switches to software MediaCodec decoders on decoder error
 * - Per-source Referer/Origin/User-Agent headers, allowCrossProtocolRedirects=true, 15s timeouts
 * - Live buffering %, Audio/Subtitle/Quality switching, and clean release in onStop
 */
@OptIn(UnstableApi::class)
class OttVodPlayerManager(
    context: Context,
    private val sharedHttpClient: OkHttpClient? = null,
) {
    companion object {
        private const val TAG = "OttVodPlayer"

        data class AudioTrackCandidate(
            val groupIndex: Int,
            val trackIndex: Int,
            val language: String,
            val label: String,
            val channelCount: Int,
            val isSelected: Boolean,
        )

        private val HINDI_TRACK_REGEX = Regex("""hindi|hindub|हिंदी|\b(hi|hin|hin-in|hi-in)\b""", RegexOption.IGNORE_CASE)
        private val ENGLISH_TRACK_REGEX = Regex("""english|\b(en|eng)\b""", RegexOption.IGNORE_CASE)
        private val COMMENTARY_REGEX = Regex("""\b(commentary|description|descriptive)\b""", RegexOption.IGNORE_CASE)

        internal fun expandOfficialLanguageCodes(rawOriginalLang: String): List<String> {
            val clean = rawOriginalLang.trim().lowercase(Locale.US)
            if (clean.isEmpty() || clean == "und") return emptyList()
            return when (clean) {
                "hi", "hin", "hindi" -> listOf("hi", "hin", "hindi")
                "en", "eng", "english" -> listOf("en", "eng", "english")
                "ja", "jpn", "japanese" -> listOf("ja", "jpn", "japanese")
                "ko", "kor", "korean" -> listOf("ko", "kor", "korean")
                "ta", "tam", "tamil" -> listOf("ta", "tam", "tamil")
                "te", "tel", "telugu" -> listOf("te", "tel", "telugu")
                "ml", "mal", "malayalam" -> listOf("ml", "mal", "malayalam")
                "kn", "kan", "kannada" -> listOf("kn", "kan", "kannada")
                "bn", "ben", "bengali" -> listOf("bn", "ben", "bengali")
                "mr", "mar", "marathi" -> listOf("mr", "mar", "marathi")
                "pa", "pan", "punjabi" -> listOf("pa", "pan", "punjabi")
                else -> listOf(clean)
            }
        }

        internal fun preferredAudioCodesForLanguage(
            preferredLanguage: String,
            originalLanguage: String = "",
        ): Array<String> {
            val base = when (preferredLanguage.trim().lowercase(Locale.US)) {
                "english", "en", "eng" -> listOf("en", "eng", "hi", "hin")
                "tamil", "ta", "tam" -> listOf("ta", "tam", "hi", "hin", "en", "eng")
                "telugu", "te", "tel" -> listOf("te", "tel", "hi", "hin", "en", "eng")
                "malayalam", "ml", "mal" -> listOf("ml", "mal", "hi", "hin", "en", "eng")
                "kannada", "kn", "kan" -> listOf("kn", "kan", "hi", "hin", "en", "eng")
                "bengali", "bn", "ben" -> listOf("bn", "ben", "hi", "hin", "en", "eng")
                "marathi", "mr", "mar" -> listOf("mr", "mar", "hi", "hin", "en", "eng")
                "punjabi", "pa", "pan" -> listOf("pa", "pan", "hi", "hin", "en", "eng")
                "japanese", "ja", "jpn" -> listOf("ja", "jpn", "hi", "hin", "en", "eng")
                "korean", "ko", "kor" -> listOf("ko", "kor", "hi", "hin", "en", "eng")
                else -> listOf("hi", "hin") + expandOfficialLanguageCodes(originalLanguage).take(2) + listOf("en", "eng")
            }
            return base.distinct().toTypedArray()
        }

        /**
         * Picks the best default audio track on stream load according to [preferredLanguage]:
         * Defaults to Hindi ("hi", "hin", "Hindi", "हिंदी"), falling back cleanly to the title's
         * official/original language ([originalLanguage]) and then English when Hindi is unavailable.
         */
        fun pickPreferredAudioCandidate(
            candidates: List<AudioTrackCandidate>,
            preferredLanguage: String = "Hindi",
            originalLanguage: String = "",
        ): AudioTrackCandidate? {
            if (candidates.size <= 1) return candidates.firstOrNull()
            val cleanPref = preferredLanguage.trim().ifBlank { "Hindi" }
            val prefCodes = preferredAudioCodesForLanguage(cleanPref, originalLanguage).take(2)
            val prefRegex = Regex(
                """\b(${(listOf(Regex.escape(cleanPref)) + prefCodes.map { Regex.escape(it) }).distinct().joinToString("|")})\b""",
                RegexOption.IGNORE_CASE,
            )
            val origCodes = expandOfficialLanguageCodes(originalLanguage)
            val origRegex = if (origCodes.isNotEmpty()) {
                Regex("""\b(${origCodes.joinToString("|") { Regex.escape(it) }})\b""", RegexOption.IGNORE_CASE)
            } else {
                null
            }
            val preferHindiDefault = cleanPref.equals("Hindi", ignoreCase = true) ||
                cleanPref.equals("hi", ignoreCase = true) ||
                cleanPref.equals("hin", ignoreCase = true)

            fun scoreCandidate(c: AudioTrackCandidate): Int {
                val combined = "${c.language} ${c.label}".trim()
                val matchesExplicitPref = prefRegex.containsMatchIn(combined)
                val isHindi = HINDI_TRACK_REGEX.containsMatchIn(combined)
                val matchesOfficial = origRegex?.containsMatchIn(combined) == true
                val isEnglish = !isHindi && ENGLISH_TRACK_REGEX.containsMatchIn(combined)
                val isCommentary = COMMENTARY_REGEX.containsMatchIn(combined)
                val langBase = when {
                    preferHindiDefault && isHindi -> 1_200
                    preferHindiDefault && matchesOfficial -> 760
                    preferHindiDefault && isEnglish -> 500
                    !preferHindiDefault && matchesExplicitPref -> 1_200
                    !preferHindiDefault && isHindi -> 700
                    !preferHindiDefault && matchesOfficial -> 550
                    !preferHindiDefault && isEnglish -> 450
                    else -> 100
                }
                val commentaryPenalty = if (isCommentary) -300 else 0
                val stereoBonus = if (c.channelCount in 1..2) 20 else 0
                return langBase + commentaryPenalty + stereoBonus
            }
            val ranked = candidates.sortedWith(
                compareByDescending<AudioTrackCandidate> { scoreCandidate(it) }
                    .thenBy { it.groupIndex }
                    .thenBy { it.trackIndex },
            )
            return ranked.firstOrNull()
        }
    }

    private val appContext = context.applicationContext
    private val isTvDevice: Boolean = DeviceCapabilityDetector.detect(appContext).isTv
    private val tunedSharedHttpClient: OkHttpClient? by lazy {
        sharedHttpClient?.newBuilder()
            ?.connectTimeout(7_500L, TimeUnit.MILLISECONDS)
            ?.readTimeout(12_000L, TimeUnit.MILLISECONDS)
            ?.followRedirects(true)
            ?.followSslRedirects(true)
            ?.retryOnConnectionFailure(true)
            ?.build()
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private var exoPlayer: ExoPlayer? = null
    private var trackSelector: DefaultTrackSelector? = null
    private var currentTracks: Tracks = Tracks.EMPTY
    private var boundPlayerView: PlayerView? = null
    private var onFatalOrHttpError: ((PlaybackException, String) -> Unit)? = null
    private var onProgressCheckpoint: ((Long, Long) -> Unit)? = null
    private var activeStream: ResolvedMediaStream? = null
    private var lastCheckpointMs: Long = 0L
    private var useSoftwareDecoderFallback: Boolean = false
    private var useSoftwareAudioFallback: Boolean = false
    private var hasUserManuallySelectedAudio: Boolean = false
    private var hasUserEnabledSubtitles: Boolean = false
    private var preferredAudioLanguage: String = "Hindi"
    private var activeOriginalLanguage: String = ""
    private var stallTickCount: Int = 0
    private var lastStallCheckedPos: Long = -1L
    private var lastStallCheckedBuf: Long = -1L

    private val _telemetry = MutableStateFlow(VodPlayerTelemetry())
    val telemetry: StateFlow<VodPlayerTelemetry> = _telemetry.asStateFlow()

    @Volatile
    var lastSavedPositionMs: Long = 0L
        private set

    private var pendingSeekTargetMs: Long? = null
    private var pendingSeekExpiresAtMs: Long = 0L
    private var pendingInitialResumeMs: Long = 0L
    private var isAwaitingBufferingDebounce: Boolean = false
    private val bufferingDebounceRunnable = Runnable {
        isAwaitingBufferingDebounce = false
        val p = exoPlayer
        if (p != null && p.playbackState == Player.STATE_BUFFERING) {
            _telemetry.update { it.copy(isBuffering = true) }
        }
    }

    private val stereoAudioAndSoftwareSelector = MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
        val defaultList = MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
        val isSurroundAudioMime = mimeType.startsWith("audio/", ignoreCase = true) &&
            (mimeType.contains("ac3", true) ||
                mimeType.contains("eac3", true) ||
                mimeType.contains("dts", true) ||
                mimeType.contains("true-hd", true) ||
                mimeType.contains("mlp", true))
        if (useSoftwareDecoderFallback || (useSoftwareAudioFallback && mimeType.startsWith("audio/", true)) || (isSurroundAudioMime && !isTvDevice)) {
            val sorted = ArrayList<MediaCodecInfo>(defaultList.size)
            defaultList.filter { it.softwareOnly }.forEach { sorted.add(it) }
            defaultList.filterNot { it.softwareOnly }.forEach { sorted.add(it) }
            sorted
        } else {
            defaultList
        }
    }

    private val progressPoller = object : Runnable {
        override fun run() {
            val player = exoPlayer
            if (player != null) {
                val rawPos = player.currentPosition.coerceAtLeast(0L)
                val dur = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
                val buf = player.bufferedPosition.coerceAtLeast(0L)
                val nowMs = System.currentTimeMillis()
                val seekPending = pendingSeekTargetMs
                val pos = if (seekPending != null && nowMs < pendingSeekExpiresAtMs) {
                    if (rawPos > 0L &&
                        player.playbackState == Player.STATE_READY &&
                        kotlin.math.abs(rawPos - seekPending) <= 4_000L
                    ) {
                        pendingSeekTargetMs = null
                        pendingSeekExpiresAtMs = 0L
                        rawPos
                    } else {
                        seekPending
                    }
                } else {
                    pendingSeekTargetMs = null
                    rawPos
                }
                val aheadMs = (buf - pos).coerceAtLeast(0L)
                val computedBufPct = when {
                    player.playbackState != Player.STATE_BUFFERING -> 100
                    dur > 0L -> ((aheadMs * 100f) / 2_500f).toInt().coerceIn(8, 99)
                    else -> player.bufferedPercentage.coerceIn(8, 99)
                }
                if (pos > 0L && pendingSeekTargetMs == null && pendingInitialResumeMs <= 0L) {
                    lastSavedPositionMs = pos
                    if (kotlin.math.abs(pos - lastCheckpointMs) >= 5_000L) {
                        lastCheckpointMs = pos
                        onProgressCheckpoint?.invoke(pos, dur)
                    }
                }
                // Gentle stall nudge: only nudge play() when buffer already exists ahead; never call prepare() mid-seek
                if (player.playWhenReady &&
                    player.playbackState == Player.STATE_BUFFERING &&
                    rawPos == lastStallCheckedPos &&
                    pendingSeekTargetMs == null
                ) {
                    stallTickCount++
                    if (stallTickCount >= 18) {
                        stallTickCount = 0
                        if (aheadMs > 300L) {
                            runCatching {
                                player.seekTo((rawPos + 250L).coerceAtMost(if (dur > 0L) (dur - 500L).coerceAtLeast(0L) else Long.MAX_VALUE))
                                player.play()
                            }
                        }
                    }
                } else {
                    stallTickCount = 0
                }
                lastStallCheckedPos = rawPos
                lastStallCheckedBuf = buf
                _telemetry.update { cur ->
                    if (cur.positionMs == pos && cur.durationMs == dur && cur.bufferedPositionMs == buf && cur.bufferingPercent == computedBufPct) {
                        cur
                    } else {
                        cur.copy(
                            positionMs = pos,
                            durationMs = dur,
                            bufferedPositionMs = buf,
                            bufferingPercent = computedBufPct,
                        )
                    }
                }
                mainHandler.postDelayed(this, 450L)
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = exoPlayer ?: return
            if (playbackState == Player.STATE_READY && pendingInitialResumeMs > 2_000L) {
                val targetResume = pendingInitialResumeMs
                pendingInitialResumeMs = 0L
                val cur = player.currentPosition.coerceAtLeast(0L)
                val dur = player.duration.takeIf { d -> d > 0L && d != C.TIME_UNSET }
                val safeTarget = if (dur != null && dur > 2_000L) targetResume.coerceIn(0L, dur - 1_500L) else targetResume
                if (cur < safeTarget - 3_000L) {
                    pendingSeekTargetMs = safeTarget
                    pendingSeekExpiresAtMs = System.currentTimeMillis() + 3_500L
                    lastSavedPositionMs = safeTarget
                    player.seekTo(safeTarget)
                }
            }
            val buffering = playbackState == Player.STATE_BUFFERING
            if (buffering) {
                val hasStarted = _telemetry.value.hasFirstFrame
                if (!hasStarted) {
                    mainHandler.removeCallbacks(bufferingDebounceRunnable)
                    isAwaitingBufferingDebounce = false
                    _telemetry.update {
                        it.copy(
                            isBuffering = true,
                            bufferingPercent = it.bufferingPercent.coerceIn(5, 99),
                            isPlaying = player.isPlaying,
                            durationMs = player.duration.takeIf { d -> d > 0L && d != C.TIME_UNSET } ?: it.durationMs,
                        )
                    }
                } else if (!isAwaitingBufferingDebounce) {
                    // Keyframe seeks within memory backBuffer/aheadBuffer settle in <180ms without showing spinner
                    isAwaitingBufferingDebounce = true
                    mainHandler.removeCallbacks(bufferingDebounceRunnable)
                    mainHandler.postDelayed(bufferingDebounceRunnable, 180L)
                }
            } else {
                mainHandler.removeCallbacks(bufferingDebounceRunnable)
                isAwaitingBufferingDebounce = false
                _telemetry.update {
                    it.copy(
                        isBuffering = false,
                        bufferingPercent = 100,
                        isPlaying = player.isPlaying,
                        durationMs = player.duration.takeIf { d -> d > 0L && d != C.TIME_UNSET } ?: it.durationMs,
                    )
                }
            }
            boundPlayerView?.keepScreenOn = player.playWhenReady && playbackState != Player.STATE_IDLE && playbackState != Player.STATE_ENDED
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                mainHandler.removeCallbacks(bufferingDebounceRunnable)
                isAwaitingBufferingDebounce = false
            }
            _telemetry.update {
                it.copy(
                    isPlaying = isPlaying,
                    isBuffering = if (isPlaying) false else it.isBuffering,
                )
            }
            boundPlayerView?.keepScreenOn = isPlaying
        }

        override fun onRenderedFirstFrame() {
            mainHandler.removeCallbacks(bufferingDebounceRunnable)
            isAwaitingBufferingDebounce = false
            _telemetry.update { it.copy(hasFirstFrame = true, isBuffering = false, bufferingPercent = 100, errorMessage = null) }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            _telemetry.update {
                it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            currentTracks = tracks
            val audio = mutableListOf<VodTrackOption>()
            val audioCandidates = mutableListOf<AudioTrackCandidate>()
            val text = mutableListOf<VodTrackOption>()
            val video = mutableListOf<VodTrackOption>()

            tracks.groups.forEachIndexed { gIdx, group ->
                val fmtTrackGroup = group.mediaTrackGroup
                when (group.type) {
                    C.TRACK_TYPE_AUDIO -> {
                        for (tIdx in 0 until group.length) {
                            if (!group.isTrackSupported(tIdx)) continue
                            val fmt = fmtTrackGroup.getFormat(tIdx)
                            val langName = formatLanguageLabel(fmt.language, fmt.label, "Audio ${audio.size + 1}")
                            val ch = when (fmt.channelCount) {
                                6 -> "5.1"
                                8 -> "7.1"
                                2 -> "Stereo"
                                1 -> "Mono"
                                else -> ""
                            }
                            val codec = fmt.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US).orEmpty()
                            val detail = listOf(ch, codec).filter { it.isNotEmpty() }.joinToString(" · ")
                            val selected = group.isTrackSelected(tIdx)
                            audio.add(
                                VodTrackOption(
                                    id = "a_${gIdx}_$tIdx",
                                    groupIndex = gIdx,
                                    trackIndex = tIdx,
                                    kind = VodTrackKind.AUDIO,
                                    label = langName,
                                    language = fmt.language.orEmpty(),
                                    detail = detail,
                                    isSelected = selected,
                                ),
                            )
                            audioCandidates.add(
                                AudioTrackCandidate(
                                    groupIndex = gIdx,
                                    trackIndex = tIdx,
                                    language = fmt.language.orEmpty(),
                                    label = fmt.label.orEmpty(),
                                    channelCount = fmt.channelCount,
                                    isSelected = selected,
                                ),
                            )
                        }
                    }
                    C.TRACK_TYPE_TEXT -> {
                        for (tIdx in 0 until group.length) {
                            if (!group.isTrackSupported(tIdx)) continue
                            val fmt = fmtTrackGroup.getFormat(tIdx)
                            val langName = formatLanguageLabel(fmt.language, fmt.label, "Subtitles ${text.size + 1}")
                            text.add(
                                VodTrackOption(
                                    id = "t_${gIdx}_$tIdx",
                                    groupIndex = gIdx,
                                    trackIndex = tIdx,
                                    kind = VodTrackKind.TEXT,
                                    label = langName,
                                    language = fmt.language.orEmpty(),
                                    detail = fmt.sampleMimeType?.substringAfter('/').orEmpty(),
                                    isSelected = hasUserEnabledSubtitles && group.isTrackSelected(tIdx),
                                ),
                            )
                        }
                    }
                    C.TRACK_TYPE_VIDEO -> {
                        for (tIdx in 0 until group.length) {
                            if (!group.isTrackSupported(tIdx)) continue
                            val fmt = fmtTrackGroup.getFormat(tIdx)
                            if (fmt.height <= 0) continue
                            val kbps = if (fmt.bitrate > 0) "${fmt.bitrate / 1000} kbps" else ""
                            video.add(
                                VodTrackOption(
                                    id = "v_${gIdx}_${tIdx}_${fmt.height}",
                                    groupIndex = gIdx,
                                    trackIndex = tIdx,
                                    kind = VodTrackKind.VIDEO,
                                    label = "${fmt.height}p",
                                    language = "",
                                    detail = kbps,
                                    isSelected = group.isTrackSelected(tIdx),
                                ),
                            )
                        }
                    }
                }
            }

            _telemetry.update {
                it.copy(
                    audioTracks = audio,
                    subtitleTracks = text,
                    videoQualities = video.distinctBy { q -> q.label }.sortedByDescending { q ->
                        q.label.removeSuffix("p").toIntOrNull() ?: 0
                    },
                )
            }

            // Guarantee subtitles remain OFF unless user explicitly enabled a subtitle track
            if (!hasUserEnabledSubtitles) {
                val hasActiveTextGroup = tracks.groups.any { g ->
                    g.type == C.TRACK_TYPE_TEXT && (0 until g.length).any { idx -> g.isTrackSelected(idx) }
                }
                if (hasActiveTextGroup) {
                    trackSelector?.let { selector ->
                        selector.parameters = selector.buildUponParameters()
                            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                            .setSelectUndeterminedTextLanguage(false)
                            .build()
                    }
                }
            }

            // Auto-select saved Continue Watching / default Hindi track, falling back to official original language
            if (!hasUserManuallySelectedAudio && audioCandidates.size > 1) {
                val best = pickPreferredAudioCandidate(audioCandidates, preferredAudioLanguage, activeOriginalLanguage)
                if (best != null && !best.isSelected) {
                    val selector = trackSelector
                    val bestGroup = tracks.groups.getOrNull(best.groupIndex)
                    if (selector != null && bestGroup != null) {
                        selector.parameters = selector.buildUponParameters()
                            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                            .setOverrideForType(TrackSelectionOverride(bestGroup.mediaTrackGroup, best.trackIndex))
                            .build()
                    }
                }
            } else if (audioCandidates.isEmpty() && tracks.groups.any { it.type == C.TRACK_TYPE_AUDIO }) {
                // Multi-channel audio codec rejected by hardware constraints: fall back to software stereo PCM
                val streamToRecover = activeStream
                if (!useSoftwareAudioFallback && streamToRecover != null) {
                    Log.w(TAG, "No hardware-supported audio track found — switching to stereo software audio decode")
                    useSoftwareAudioFallback = true
                    rebuildPlayerForSoftwareFallback(streamToRecover, exoPlayer?.currentPosition ?: lastSavedPositionMs)
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val pos = exoPlayer?.currentPosition?.takeIf { it > 0L } ?: lastSavedPositionMs
            lastSavedPositionMs = pos

            val streamToRecover = activeStream
            if (isAudioFailure(error) && !useSoftwareAudioFallback && streamToRecover != null) {
                Log.w(TAG, "Surround/Audio sink error detected — switching to stereo software audio downmix")
                useSoftwareAudioFallback = true
                _telemetry.update { it.copy(usingSoftwareDecoder = true) }
                rebuildPlayerForSoftwareFallback(streamToRecover, pos)
                return
            }
            if (!useSoftwareDecoderFallback && isDecoderFailure(error) && streamToRecover != null) {
                Log.w(TAG, "Hardware decoder error detected — falling back to software decoder silently")
                useSoftwareDecoderFallback = true
                useSoftwareAudioFallback = true
                _telemetry.update { it.copy(usingSoftwareDecoder = true) }
                rebuildPlayerForSoftwareFallback(streamToRecover, pos)
                return
            }

            val reason = describePlaybackException(error)
            Log.w(TAG, "VOD playback error ($reason): ${error.message}")
            _telemetry.update {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = reason,
                )
            }
            onFatalOrHttpError?.invoke(error, reason)
        }
    }

    private fun isAudioFailure(error: PlaybackException): Boolean {
        if (error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED
        ) {
            return true
        }
        var cause: Throwable? = error.cause
        while (cause != null) {
            if (cause is AudioSink.InitializationException ||
                cause is AudioSink.WriteException ||
                cause is AudioSink.ConfigurationException
            ) {
                return true
            }
            cause = cause.cause
        }
        return false
    }

    private fun isDecoderFailure(error: PlaybackException): Boolean {
        if (error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED
        ) {
            return true
        }
        var cause: Throwable? = error.cause
        while (cause != null) {
            if (cause is MediaCodecRenderer.DecoderInitializationException ||
                cause is MediaCodecUtil.DecoderQueryException
            ) {
                return true
            }
            cause = cause.cause
        }
        return false
    }

    private fun rebuildPlayerForSoftwareFallback(stream: ResolvedMediaStream, resumePosMs: Long) {
        mainHandler.post {
            savePositionAndRelease(preservePosition = true)
            ensureInitialized()
            playStream(stream, resumePositionMs = resumePosMs)
        }
    }

    fun attachPlayerView(playerView: PlayerView?) {
        boundPlayerView = playerView
        playerView?.player = exoPlayer
        applyResizeModeToView(_telemetry.value.resizeMode)
        playerView?.keepScreenOn = exoPlayer?.isPlaying == true
    }

    fun setCallbacks(
        onError: (PlaybackException, String) -> Unit,
        onCheckpoint: (Long, Long) -> Unit,
    ) {
        onFatalOrHttpError = onError
        onProgressCheckpoint = onCheckpoint
    }

    fun ensureInitialized(): ExoPlayer {
        exoPlayer?.let { return it }

        val deviceProfile = DeviceCapabilityDetector.detect(appContext)
        val netSpeed = DeviceCapabilityDetector.detectNetworkSpeed(appContext)
        val isSlowNet = netSpeed == NetworkSpeedClass.SLOW_CELLULAR || netSpeed == NetworkSpeedClass.OFFLINE
        val minBufMs = if (isSlowNet) 30_000 else 28_000
        val maxBufMs = if (deviceProfile.isLowRam) 60_000 else 80_000
        val targetBufferBytes = if (deviceProfile.isLowRam) {
            BufferTiers.computeHeapBufferBudgetBytes(appContext).coerceAtLeast(32 * 1024 * 1024)
        } else {
            C.LENGTH_UNSET
        }

        val loadControl = DefaultLoadControl.Builder()
            .setAllocator(DefaultAllocator(true, BufferTiers.DEFAULT_ALLOCATION_SIZE_BYTES))
            .setBufferDurationsMs(
                /* minBufferMs = */ minBufMs,
                /* maxBufferMs = */ maxBufMs,
                /* bufferForPlaybackMs = */ 1_200,
                /* bufferForPlaybackAfterRebufferMs = */ 2_000,
            )
            .setTargetBufferBytes(targetBufferBytes)
            .setBackBuffer(/* backBufferDurationMs = */ 30_000, /* retainBackBufferFromKeyframe = */ true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val renderersFactory = DefaultRenderersFactory(appContext)
            .setEnableDecoderFallback(true)
            .setEnableAudioFloatOutput(false)
            .setMediaCodecSelector(stereoAudioAndSoftwareSelector)
            .apply {
                if (useSoftwareDecoderFallback || useSoftwareAudioFallback) {
                    setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
                } else {
                    setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
                }
            }

        val offloadDisabled = TrackSelectionParameters.AudioOffloadPreferences.Builder()
            .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED)
            .build()

        val abrFactory = AdaptiveTrackSelection.Factory(
            /* minDurationForQualityIncreaseMs = */ if (isSlowNet) 18_000 else 12_000,
            /* maxDurationForQualityDecreaseMs = */ if (isSlowNet) 4_000 else 5_000,
            /* minDurationToRetainAfterDiscardMs = */ 15_000,
            /* bandwidthFraction = */ if (isSlowNet) 0.65f else 0.72f,
        )
        val bandwidthMeter = DefaultBandwidthMeter.Builder(appContext)
            .setInitialBitrateEstimate(deviceProfile.recommendedInitialBitrateBps)
            .build()

        val selector = DefaultTrackSelector(appContext, abrFactory).apply {
            parameters = buildUponParameters()
                .setPreferredAudioLanguages(*preferredAudioCodesForLanguage(preferredAudioLanguage, activeOriginalLanguage))
                .setPreferredAudioRoleFlags(C.ROLE_FLAG_MAIN)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !hasUserEnabledSubtitles)
                .setSelectUndeterminedTextLanguage(false)
                .apply {
                    if (!hasUserEnabledSubtitles) {
                        clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    }
                    if (deviceProfile.isLowRam) {
                        setMaxVideoSize(deviceProfile.maxRecommendedVideoWidth, deviceProfile.maxRecommendedVideoHeight)
                    }
                }
                .setAudioOffloadPreferences(offloadDisabled)
                .setExceedAudioConstraintsIfNecessary(true)
                .setAllowAudioMixedDecoderSupportAdaptiveness(true)
                .setAllowAudioMixedMimeTypeAdaptiveness(true)
                .setAllowAudioMixedChannelCountAdaptiveness(true)
                .setAllowInvalidateSelectionsOnRendererCapabilitiesChange(true)
                .apply {
                    if (!isTvDevice || useSoftwareAudioFallback) {
                        setMaxAudioChannelCount(2)
                    }
                }
                .build()
        }
        trackSelector = selector

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val created = ExoPlayer.Builder(appContext, renderersFactory)
            .setTrackSelector(selector)
            .setLoadControl(loadControl)
            .setBandwidthMeter(bandwidthMeter)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .apply {
                setAudioAttributes(audioAttributes, true)
                setSeekParameters(SeekParameters.CLOSEST_SYNC)
                addListener(playerListener)
            }

        exoPlayer = created
        boundPlayerView?.player = created
        mainHandler.removeCallbacks(progressPoller)
        mainHandler.post(progressPoller)
        return created
    }

    fun playStream(
        stream: ResolvedMediaStream,
        resumePositionMs: Long = lastSavedPositionMs,
        preferredAudioLanguage: String = this.preferredAudioLanguage,
        originalLanguage: String = this.activeOriginalLanguage,
    ) {
        activeStream = stream
        this.preferredAudioLanguage = preferredAudioLanguage.ifBlank { "Hindi" }
        this.activeOriginalLanguage = originalLanguage.trim()
        hasUserManuallySelectedAudio = false
        val safeResume = resumePositionMs.coerceAtLeast(0L)
        lastSavedPositionMs = safeResume
        pendingInitialResumeMs = safeResume
        val player = ensureInitialized()
        trackSelector?.let { selector ->
            selector.parameters = selector.buildUponParameters()
                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                .setPreferredAudioLanguages(*preferredAudioCodesForLanguage(this.preferredAudioLanguage, this.activeOriginalLanguage))
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !hasUserEnabledSubtitles)
                .setSelectUndeterminedTextLanguage(false)
                .apply {
                    if (!hasUserEnabledSubtitles) {
                        clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    }
                }
                .build()
        }
        val parsed = StreamHeaderParser.parse(stream.resolvedUrl, stream.headers)
        val cleanUrl = parsed.cleanUrl.ifBlank { stream.resolvedUrl }

        val allHeaders = buildMap {
            putAll(stream.headers)
            putAll(parsed.headers)
        }
        val userAgent = allHeaders.entries
            .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
            ?.value
            ?.takeIf { it.isNotBlank() }
            ?: SourceResolver.VOD_USER_AGENT

        val extraHeaders = allHeaders.filterKeys { !it.equals("User-Agent", ignoreCase = true) }

        val dataSourceFactory = if (tunedSharedHttpClient != null) {
            OkHttpDataSource.Factory(tunedSharedHttpClient!!)
                .setUserAgent(userAgent)
                .apply {
                    if (extraHeaders.isNotEmpty()) {
                        setDefaultRequestProperties(extraHeaders)
                    }
                }
        } else {
            DefaultHttpDataSource.Factory()
                .setUserAgent(userAgent)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(7_500)
                .setReadTimeoutMs(12_000)
                .apply {
                    if (extraHeaders.isNotEmpty()) {
                        setDefaultRequestProperties(extraHeaders)
                    }
                }
        }

        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)

        // DefaultMediaSourceFactory auto-detects HLS (.m3u8), DASH (.mpd), RTSP (rtsp://), MP4, WebM, and MKV cleanly
        val explicitMime = when {
            cleanUrl.startsWith("rtsp://", ignoreCase = true) -> MimeTypes.APPLICATION_RTSP
            cleanUrl.contains(".m3u8", ignoreCase = true) -> MimeTypes.APPLICATION_M3U8
            cleanUrl.contains(".mpd", ignoreCase = true) -> MimeTypes.APPLICATION_MPD
            else -> null
        }

        val subConfigs = stream.subtitles.mapNotNull { sub ->
            val subUri = runCatching { Uri.parse(sub.url) }.getOrNull() ?: return@mapNotNull null
            val subMime = when {
                sub.url.contains(".vtt", ignoreCase = true) -> MimeTypes.TEXT_VTT
                sub.url.contains(".ass", ignoreCase = true) || sub.url.contains(".ssa", ignoreCase = true) -> MimeTypes.TEXT_SSA
                else -> MimeTypes.APPLICATION_SUBRIP
            }
            MediaItem.SubtitleConfiguration.Builder(subUri)
                .setMimeType(subMime)
                .setLanguage(sub.language.ifBlank { "en" })
                .setLabel(sub.name.ifBlank { sub.language.uppercase(Locale.US) })
                .setSelectionFlags(0)
                .build()
        }

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(cleanUrl))
            .apply {
                if (explicitMime != null) setMimeType(explicitMime)
                if (subConfigs.isNotEmpty()) setSubtitleConfigurations(subConfigs)
            }
            .build()

        val mediaSource = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(2))
            .createMediaSource(mediaItem)

        _telemetry.update {
            it.copy(
                isBuffering = true,
                bufferingPercent = 10,
                hasFirstFrame = false,
                errorMessage = null,
            )
        }

        player.setMediaSource(mediaSource)
        if (resumePositionMs > 0L) {
            pendingSeekTargetMs = resumePositionMs
            pendingSeekExpiresAtMs = System.currentTimeMillis() + 4_000L
            player.seekTo(resumePositionMs)
        } else {
            pendingSeekTargetMs = null
            pendingSeekExpiresAtMs = 0L
        }
        player.playWhenReady = true
        player.prepare()
    }

    fun selectAudioTrack(option: VodTrackOption) {
        hasUserManuallySelectedAudio = true
        val normalizedLabel = option.label.substringBefore(" (").trim()
        if (normalizedLabel.isNotBlank() && !normalizedLabel.startsWith("Audio ", ignoreCase = true)) {
            preferredAudioLanguage = normalizedLabel
        }
        val selector = trackSelector ?: return
        val group = currentTracks.groups.getOrNull(option.groupIndex) ?: return
        selector.parameters = selector.buildUponParameters()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
    }

    fun selectSubtitleTrack(option: VodTrackOption?) {
        val selector = trackSelector ?: return
        val builder = selector.buildUponParameters()
        if (option == null) {
            hasUserEnabledSubtitles = false
            selector.parameters = builder
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        } else {
            val group = currentTracks.groups.getOrNull(option.groupIndex) ?: return
            hasUserEnabledSubtitles = true
            selector.parameters = builder
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
                .build()
        }
    }

    fun selectVideoQuality(option: VodTrackOption?) {
        val selector = trackSelector ?: return
        val builder = selector.buildUponParameters()
        if (option == null) {
            selector.parameters = builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO).build()
        } else {
            val group = currentTracks.groups.getOrNull(option.groupIndex) ?: return
            selector.parameters = builder
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
                .build()
        }
    }

    fun cycleResizeMode(): VodResizeMode {
        val next = when (_telemetry.value.resizeMode) {
            VodResizeMode.FIT -> VodResizeMode.FILL
            VodResizeMode.FILL -> VodResizeMode.ZOOM
            VodResizeMode.ZOOM -> VodResizeMode.FIT
        }
        setResizeMode(next)
        return next
    }

    fun setResizeMode(mode: VodResizeMode) {
        _telemetry.update { it.copy(resizeMode = mode) }
        applyResizeModeToView(mode)
    }

    fun cyclePlaybackSpeed(): Float {
        val next = when (_telemetry.value.playbackSpeed) {
            1.0f -> 1.25f
            1.25f -> 1.5f
            1.5f -> 2.0f
            2.0f -> 0.75f
            else -> 1.0f
        }
        setPlaybackSpeed(next)
        return next
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        _telemetry.update { it.copy(playbackSpeed = clamped) }
        exoPlayer?.setPlaybackSpeed(clamped)
    }

    private fun applyResizeModeToView(mode: VodResizeMode) {
        boundPlayerView?.resizeMode = when (mode) {
            VodResizeMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            VodResizeMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            VodResizeMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        }
    }

    fun toggleMute(): Boolean {
        val player = exoPlayer ?: return false
        val nextMuted = !_telemetry.value.isMuted
        player.volume = if (nextMuted) 0f else 1f
        _telemetry.update { it.copy(isMuted = nextMuted) }
        return nextMuted
    }

    fun togglePlayPause(): Boolean {
        val player = exoPlayer ?: return false
        val target = !player.playWhenReady
        player.playWhenReady = target
        return target
    }

    fun seekBy(deltaMs: Long) {
        val player = exoPlayer ?: return
        val dur = player.duration.takeIf { it > 0L && it != C.TIME_UNSET }
        if (dur == null && !player.isCurrentMediaItemSeekable) return
        val nowMs = System.currentTimeMillis()
        val basePos = if (nowMs < pendingSeekExpiresAtMs && pendingSeekTargetMs != null) {
            pendingSeekTargetMs!!
        } else {
            player.currentPosition.coerceAtLeast(0L)
        }
        val maxTarget = if (dur != null && dur > 1_000L) dur - 500L else Long.MAX_VALUE
        val target = (basePos + deltaMs).coerceIn(0L, maxTarget)
        pendingSeekTargetMs = target
        pendingSeekExpiresAtMs = nowMs + 3_500L
        lastSavedPositionMs = target
        player.setSeekParameters(SeekParameters.CLOSEST_SYNC)
        _telemetry.update { it.copy(positionMs = target) }
        player.seekTo(target)
    }

    fun seekTo(positionMs: Long) {
        val player = exoPlayer ?: return
        val dur = player.duration.takeIf { it > 0L && it != C.TIME_UNSET }
        if (dur == null && !player.isCurrentMediaItemSeekable) return
        val maxTarget = if (dur != null && dur > 1_000L) dur - 500L else Long.MAX_VALUE
        val target = positionMs.coerceIn(0L, maxTarget)
        pendingSeekTargetMs = target
        pendingSeekExpiresAtMs = System.currentTimeMillis() + 3_500L
        lastSavedPositionMs = target
        player.setSeekParameters(SeekParameters.CLOSEST_SYNC)
        _telemetry.update { it.copy(positionMs = target) }
        player.seekTo(target)
    }

    fun savePositionAndRelease(preservePosition: Boolean = true) {
        mainHandler.removeCallbacks(progressPoller)
        mainHandler.removeCallbacks(bufferingDebounceRunnable)
        isAwaitingBufferingDebounce = false
        exoPlayer?.let { player ->
            val rawPos = player.currentPosition.coerceAtLeast(0L)
            val effectivePos = if (rawPos < 2_000L && pendingInitialResumeMs > 2_000L) {
                pendingInitialResumeMs
            } else {
                rawPos
            }
            val dur = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
            if (preservePosition && effectivePos > 0L) {
                lastSavedPositionMs = effectivePos
                onProgressCheckpoint?.invoke(effectivePos, dur)
            }
            runCatching {
                player.removeListener(playerListener)
                player.stop()
                player.clearMediaItems()
                player.setVideoSurfaceView(null)
                player.release()
            }
        }
        boundPlayerView?.keepScreenOn = false
        boundPlayerView?.player = null
        currentTracks = Tracks.EMPTY
        trackSelector = null
        exoPlayer = null
    }

    private fun formatLanguageLabel(langCode: String?, rawLabel: String?, fallback: String): String {
        val cleanLabel = rawLabel?.trim().orEmpty()
        val cleanLang = langCode?.trim()?.lowercase(Locale.US).orEmpty()
        val mappedLang = when (cleanLang) {
            "hi", "hin" -> "Hindi"
            "en", "eng" -> "English"
            "ta", "tam" -> "Tamil"
            "te", "tel" -> "Telugu"
            "ml", "mal" -> "Malayalam"
            "kn", "kan" -> "Kannada"
            "bn", "ben" -> "Bengali"
            "mr", "mar" -> "Marathi"
            "pa", "pan" -> "Punjabi"
            "ja", "jpn" -> "Japanese"
            "ko", "kor" -> "Korean"
            "es", "spa" -> "Spanish"
            "fr", "fre", "fra" -> "French"
            "", "und" -> ""
            else -> Locale(cleanLang).displayLanguage.replaceFirstChar { it.uppercase(Locale.US) }
        }
        return when {
            mappedLang.isNotEmpty() && cleanLabel.isNotEmpty() && !cleanLabel.equals(mappedLang, true) ->
                "$mappedLang ($cleanLabel)"
            mappedLang.isNotEmpty() -> mappedLang
            cleanLabel.isNotEmpty() -> cleanLabel
            else -> fallback
        }
    }

    private fun describePlaybackException(error: PlaybackException): String {
        var cause: Throwable? = error.cause
        while (cause != null) {
            when (cause) {
                is HttpDataSource.InvalidResponseCodeException -> {
                    return when (cause.responseCode) {
                        403 -> "HTTP 403 Forbidden (CDN blocked link or expired token)"
                        404, 410 -> "HTTP ${cause.responseCode} Stream not found / expired"
                        429 -> "HTTP 429 Too many requests to server"
                        in 500..599 -> "Server error HTTP ${cause.responseCode}"
                        else -> "Server returned HTTP ${cause.responseCode}"
                    }
                }
                is androidx.media3.exoplayer.source.UnrecognizedInputFormatException ->
                    return "Invalid video stream format (addon returned non-video response)"
                is MediaCodecRenderer.DecoderInitializationException ->
                    return "Device codec error on this stream"
            }
            cause = cause.cause
        }
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                -> "Network connection timed out"
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ->
                "Unable to connect to stream server"
            else -> error.localizedMessage ?: error.errorCodeName
        }
    }
}
