package com.snv.ottplayer.player.network

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.drm.ExoMediaDrm
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.HttpMediaDrmCallback
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.exoplayer.smoothstreaming.SsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import com.snv.ottplayer.domain.model.Channel
import com.snv.ottplayer.domain.model.DrmConfig
import com.snv.ottplayer.domain.model.DrmScheme
import com.snv.ottplayer.domain.model.ExtractorQualityMode
import com.snv.ottplayer.domain.model.StreamFormat
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64
import java.util.UUID

/**
 * Constructs Media3 [MediaSource] instances matching `Lg35.b`, `Lg35.c`, `Lsg4`, and `Lqa1`:
 * - Builds prioritized format candidate lists so extensionless or mislabeled IPTV streams automatically try fallback formats
 * - Uses `OkHttpDataSource.Factory` wrapped in `DefaultDataSource.Factory` (http/https/file/content + cookies + redirects)
 * - Supports RTSP, HLS, DASH, SmoothStreaming, MPEG-TS, and Progressive MP4/MKV
 * - Configures Widevine (with optional L3 downgrade), PlayReady, and ClearKey JWK DRM
 */
@OptIn(UnstableApi::class)
class MediaSourceFactoryProvider(
    private val context: Context,
    private val networkClients: NetworkClients,
) {

    fun detectStreamFormat(
        url: String,
        explicitFormat: StreamFormat = StreamFormat.AUTO,
        defaultFallback: StreamFormat = StreamFormat.HLS,
    ): StreamFormat {
        if (explicitFormat != StreamFormat.AUTO) return explicitFormat

        val lower = url.substringBefore('|').trim().lowercase()
        val scheme = lower.substringBefore("://", "")
        when (scheme) {
            "rtsp" -> return StreamFormat.RTSP
            "rtmp", "rtmps", "rtmpe" -> return StreamFormat.RTMP
            "udp", "rtp" -> return StreamFormat.UDP
        }

        val path = lower.substringBefore('?').substringBefore('#')
        return when {
            path.endsWith(".mpd") || "format=mpd-time-csf" in lower -> StreamFormat.DASH
            path.endsWith(".m3u8") || "/hls/" in path || ".m3u8" in lower -> StreamFormat.HLS
            path.endsWith(".ism") || path.endsWith(".isml") || ".ism/manifest" in path -> StreamFormat.SMOOTH_STREAMING
            path.endsWith(".ts") || "output=mpegts" in lower || "type=mpegts" in lower -> StreamFormat.MPEG_TS
            path.endsWith(".mp4") || path.endsWith(".mkv") || path.endsWith(".mov") ||
                path.endsWith(".avi") || path.endsWith(".m4v") || path.endsWith(".flv") -> StreamFormat.PROGRESSIVE
            else -> defaultFallback
        }
    }

    /**
     * Ordered fallback list of [StreamFormat]s to try if primary source fails with parser/format errors.
     */
    fun buildFormatCandidates(
        rawUrl: String,
        explicitFormat: StreamFormat = StreamFormat.AUTO,
    ): List<StreamFormat> {
        val clean = rawUrl.substringBefore('|').trim()
        val primary = detectStreamFormat(clean, explicitFormat, defaultFallback = StreamFormat.HLS)
        return when (primary) {
            StreamFormat.RTSP, StreamFormat.RTMP -> listOf(primary)
            StreamFormat.DASH -> listOf(StreamFormat.DASH, StreamFormat.HLS)
            StreamFormat.SMOOTH_STREAMING -> listOf(StreamFormat.SMOOTH_STREAMING, StreamFormat.HLS)
            StreamFormat.HLS -> listOf(StreamFormat.HLS, StreamFormat.MPEG_TS, StreamFormat.PROGRESSIVE)
            StreamFormat.MPEG_TS -> listOf(StreamFormat.MPEG_TS, StreamFormat.HLS, StreamFormat.PROGRESSIVE)
            StreamFormat.UDP -> listOf(StreamFormat.UDP, StreamFormat.MPEG_TS)
            StreamFormat.PROGRESSIVE -> listOf(StreamFormat.PROGRESSIVE, StreamFormat.HLS, StreamFormat.MPEG_TS)
            StreamFormat.AUTO -> listOf(StreamFormat.HLS, StreamFormat.MPEG_TS, StreamFormat.PROGRESSIVE)
        }
    }

    fun cleanStreamUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val pipeIdx = trimmed.indexOf('|')
        return if (pipeIdx >= 0) trimmed.substring(0, pipeIdx).trim() else trimmed
    }

    fun createHttpDataSourceFactory(
        httpClient: OkHttpClient,
        userAgent: String,
        headers: Map<String, String>,
        usePlatformHttpStack: Boolean = true,
    ): HttpDataSource.Factory {
        val effectiveUa = networkClients.sanitizeHeaderValue(
            userAgent.ifBlank { NetworkClients.DEFAULT_PLAYER_USER_AGENT },
        )
        val filteredHeaders = headers
            .filterKeys { k -> k.isNotBlank() && !k.equals("User-Agent", ignoreCase = true) }
            .mapValues { (_, v) -> networkClients.sanitizeHeaderValue(v) }
            .filterValues { it.isNotEmpty() }

        return if (usePlatformHttpStack) {
            DefaultHttpDataSource.Factory()
                .setUserAgent(effectiveUa)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(NetworkClients.STREAM_CONNECT_TIMEOUT_MS)
                .setReadTimeoutMs(NetworkClients.STREAM_READ_TIMEOUT_MS)
                .setDefaultRequestProperties(filteredHeaders)
        } else {
            OkHttpDataSource.Factory(httpClient)
                .setUserAgent(effectiveUa)
                .setDefaultRequestProperties(filteredHeaders)
        }
    }

    fun createMediaSource(
        channel: Channel,
        httpClient: OkHttpClient,
        extractorQualityMode: ExtractorQualityMode,
        allowNonIdrKeyframes: Boolean,
        customUserAgent: String?,
        forcedFormatOverride: StreamFormat? = null,
        defaultFallbackFormat: StreamFormat = StreamFormat.HLS,
        usePlatformHttpStack: Boolean = true,
    ): MediaSource {
        val parsed = StreamHeaderParser.parse(
            rawUrl = channel.streamUrl,
            channelHeaders = channel.httpHeaders,
            channelUserAgent = customUserAgent ?: channel.userAgent,
            channelReferer = channel.referer,
            channelOrigin = channel.origin,
        )

        val headers = parsed.headers.toMutableMap()
        val effectiveUa = networkClients.sanitizeHeaderValue(
            parsed.userAgent ?: networkClients.defaultUserAgent(),
        )
        headers.keys.removeAll { it.equals("User-Agent", ignoreCase = true) }

        val format = forcedFormatOverride ?: detectStreamFormat(
            url = parsed.cleanUrl,
            explicitFormat = channel.streamFormat,
            defaultFallback = defaultFallbackFormat,
        )

        val httpFactory = createHttpDataSourceFactory(
            httpClient = httpClient,
            userAgent = effectiveUa,
            headers = headers,
            usePlatformHttpStack = usePlatformHttpStack,
        )
        val upstreamFactory: DataSource.Factory = DefaultDataSource.Factory(context, httpFactory)

        val mediaItem = buildMediaItem(parsed.cleanUrl, channel, format)
        val drmProvider = buildDrmSessionManagerProvider(channel.drmConfig, httpClient, effectiveUa, headers)

        val errorPolicy = object : DefaultLoadErrorHandlingPolicy(5) {
            override fun getRetryDelayMsFor(loadErrorInfo: androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo): Long {
                val baseDelay = super.getRetryDelayMsFor(loadErrorInfo)
                return if (baseDelay == C.TIME_UNSET) C.TIME_UNSET else baseDelay.coerceAtLeast(1_000L)
            }
        }

        return when (format) {
            StreamFormat.HLS -> {
                val hlsExtractorFlags = resolveHlsFlags(extractorQualityMode, allowNonIdrKeyframes)
                val hlsExtractorFactory = DefaultHlsExtractorFactory(hlsExtractorFlags, true)
                // Use the exact same HttpDataSource.Factory (DefaultDataSource wraps http/https cleanly)
                // so manifest, AES-128 #EXT-X-KEY fetches, and video chunks share identical UA, timeouts & headers.
                HlsMediaSource.Factory(upstreamFactory)
                    .setExtractorFactory(hlsExtractorFactory)
                    .setAllowChunklessPreparation(true)
                    .setLoadErrorHandlingPolicy(errorPolicy)
                    .apply { drmProvider?.let(::setDrmSessionManagerProvider) }
                    .createMediaSource(mediaItem)
            }

            StreamFormat.DASH -> {
                DashMediaSource.Factory(upstreamFactory)
                    .setLoadErrorHandlingPolicy(errorPolicy)
                    .apply { drmProvider?.let(::setDrmSessionManagerProvider) }
                    .createMediaSource(mediaItem)
            }

            StreamFormat.SMOOTH_STREAMING -> {
                SsMediaSource.Factory(upstreamFactory)
                    .setLoadErrorHandlingPolicy(errorPolicy)
                    .apply { drmProvider?.let(::setDrmSessionManagerProvider) }
                    .createMediaSource(mediaItem)
            }

            StreamFormat.RTSP -> {
                RtspMediaSource.Factory()
                    .setUserAgent(effectiveUa)
                    .createMediaSource(mediaItem)
            }

            StreamFormat.MPEG_TS, StreamFormat.UDP, StreamFormat.PROGRESSIVE -> {
                val extractorsFactory = DefaultExtractorsFactory()
                    .setConstantBitrateSeekingEnabled(true)
                    .setTsExtractorFlags(
                        if (allowNonIdrKeyframes) {
                            DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES
                        } else {
                            0
                        },
                    )
                ProgressiveMediaSource.Factory(upstreamFactory, extractorsFactory)
                    .setLoadErrorHandlingPolicy(errorPolicy)
                    .apply { drmProvider?.let(::setDrmSessionManagerProvider) }
                    .createMediaSource(mediaItem)
            }

            StreamFormat.AUTO, StreamFormat.RTMP -> {
                DefaultMediaSourceFactory(upstreamFactory)
                    .setLoadErrorHandlingPolicy(errorPolicy)
                    .apply { drmProvider?.let(::setDrmSessionManagerProvider) }
                    .createMediaSource(mediaItem)
            }
        }
    }

    private fun resolveHlsFlags(
        mode: ExtractorQualityMode,
        allowNonIdrKeyframes: Boolean,
    ): Int {
        return when (mode) {
            ExtractorQualityMode.COMPAT -> 0
            ExtractorQualityMode.BALANCED ->
                if (allowNonIdrKeyframes) DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES else 0
            ExtractorQualityMode.MAX ->
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
        }
    }

    private fun buildMediaItem(url: String, channel: Channel, format: StreamFormat): MediaItem {
        val cleanBaseUrl = cleanStreamUrl(url)
        val builder = MediaItem.Builder()
            .setMediaId(channel.id)
            .setUri(Uri.parse(cleanBaseUrl))
            .setLiveConfiguration(
                MediaItem.LiveConfiguration.Builder()
                    .setMinOffsetMs(3_500L)
                    .setTargetOffsetMs(8_000L)
                    .setMaxOffsetMs(24_000L)
                    .build(),
            )

        when (format) {
            StreamFormat.HLS, StreamFormat.AUTO -> builder.setMimeType(MimeTypes.APPLICATION_M3U8)
            StreamFormat.DASH -> builder.setMimeType(MimeTypes.APPLICATION_MPD)
            StreamFormat.SMOOTH_STREAMING -> builder.setMimeType(MimeTypes.APPLICATION_SS)
            StreamFormat.RTSP -> builder.setMimeType(MimeTypes.APPLICATION_RTSP)
            else -> Unit
        }

        if (!channel.subtitleUrl.isNullOrBlank()) {
            val subMime = when {
                channel.subtitleUrl.endsWith(".vtt", ignoreCase = true) -> MimeTypes.TEXT_VTT
                channel.subtitleUrl.endsWith(".ttml", ignoreCase = true) ||
                    channel.subtitleUrl.endsWith(".xml", ignoreCase = true) -> MimeTypes.APPLICATION_TTML
                else -> MimeTypes.APPLICATION_SUBRIP
            }
            val subConfig = MediaItem.SubtitleConfiguration.Builder(Uri.parse(channel.subtitleUrl))
                .setMimeType(subMime)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            builder.setSubtitleConfigurations(listOf(subConfig))
        }

        return builder.build()
    }

    private fun buildDrmSessionManagerProvider(
        drm: DrmConfig?,
        httpClient: OkHttpClient,
        userAgent: String,
        streamHeaders: Map<String, String>,
    ): DrmSessionManagerProvider? {
        if (drm == null) return null

        val uuid: UUID = when (drm.scheme) {
            DrmScheme.WIDEVINE -> C.WIDEVINE_UUID
            DrmScheme.PLAYREADY -> C.PLAYREADY_UUID
            DrmScheme.CLEARKEY -> C.CLEARKEY_UUID
        }

        if (drm.scheme == DrmScheme.CLEARKEY && !drm.licenseUrlOrKey.startsWith("http", ignoreCase = true)) {
            val jwkBytes = buildClearKeyJwk(drm.licenseUrlOrKey).toByteArray(Charsets.UTF_8)
            val manager = DefaultDrmSessionManager.Builder()
                .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                .setMultiSession(drm.multiSession)
                .build(LocalMediaDrmCallback(jwkBytes))
            return DrmSessionManagerProvider { manager }
        }

        val httpFactory = OkHttpDataSource.Factory(httpClient).setUserAgent(userAgent)
        val callback = HttpMediaDrmCallback(drm.licenseUrlOrKey, httpFactory)
        streamHeaders.forEach { (k, v) -> callback.setKeyRequestProperty(k, v) }
        drm.licenseHeaders.forEach { (k, v) -> callback.setKeyRequestProperty(k, v) }

        val exoDrmProvider = ExoMediaDrm.Provider { reqUuid ->
            FrameworkMediaDrm.newInstance(reqUuid).also { frameworkDrm ->
                if (reqUuid == C.WIDEVINE_UUID && drm.forceWidevineL3) {
                    runCatching { frameworkDrm.setPropertyString("securityLevel", "L3") }
                }
            }
        }

        val manager = DefaultDrmSessionManager.Builder()
            .setUuidAndExoMediaDrmProvider(uuid, exoDrmProvider)
            .setMultiSession(drm.multiSession)
            .build(callback)

        return DrmSessionManagerProvider { manager }
    }

    /**
     * Converts ClearKey `kid:key,kid2:key2` hex pairs or raw JWK JSON into Media3 `LocalMediaDrmCallback` JWK format.
     */
    fun buildClearKeyJwk(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.startsWith("{")) return trimmed

        val keysArray = JSONArray()
        trimmed.split(',', ';').forEach { pair ->
            val colon = pair.indexOf(':')
            if (colon > 0) {
                val kidHex = pair.substring(0, colon).trim()
                val keyHex = pair.substring(colon + 1).trim()
                val obj = JSONObject()
                    .put("kty", "oct")
                    .put("kid", hexToBase64Url(kidHex))
                    .put("k", hexToBase64Url(keyHex))
                keysArray.put(obj)
            }
        }
        return JSONObject()
            .put("keys", keysArray)
            .put("type", "temporary")
            .toString()
    }

    private fun hexToBase64Url(input: String): String {
        val clean = input.replace("-", "")
        val bytes = if (clean.length % 2 == 0 && clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            ByteArray(clean.length / 2) { idx ->
                clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
        } else {
            input.toByteArray(Charsets.UTF_8)
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}
