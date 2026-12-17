package com.snv.ottplayer.domain.model

import kotlinx.serialization.Serializable

enum class DrmScheme {
    WIDEVINE,
    PLAYREADY,
    CLEARKEY,
}

data class DrmConfig(
    val scheme: DrmScheme,
    val licenseUrlOrKey: String,
    val licenseHeaders: Map<String, String> = emptyMap(),
    val multiSession: Boolean = false,
    val forceWidevineL3: Boolean = false,
)

enum class ExtractorQualityMode(val hlsFlags: Int) {
    /** "compat": compat mode without extra non-IDR flags */
    COMPAT(0),
    /** Default OTT mode: FLAG_ALLOW_NON_IDR_KEYFRAMES (1) */
    BALANCED(1),
    /** "max": FLAG_ALLOW_NON_IDR_KEYFRAMES (1) | FLAG_DETECT_ACCESS_UNITS (8) = 9 */
    MAX(9),
}

enum class AudioExtensionMode {
    AUTO,
    PREFER_SOFTWARE,
    FORCE_PASSTHROUGH,
}

enum class BitratePreference {
    AUTO,
    LOWEST,
    HIGHEST,
}

enum class PlayerEngineKind {
    AUTO,
    MEDIA3_EXOPLAYER,
    LIBVLC_FALLBACK,
}

enum class VideoResizeMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    RATIO_16_9("16:9"),
    RATIO_4_3("4:3"),
}

enum class DohProvider(
    val id: String,
    val dohUrl: String,
    val bootstrapIps: List<String>,
) {
    NONE("none", "", emptyList()),
    CLOUDFLARE(
        id = "cloudflare",
        dohUrl = "https://cloudflare-dns.com/dns-query",
        bootstrapIps = listOf("1.1.1.1", "1.0.0.1", "2606:4700:4700::1111", "2606:4700:4700::1001"),
    ),
    GOOGLE(
        id = "google",
        dohUrl = "https://dns.google/dns-query",
        bootstrapIps = listOf("8.8.8.8", "8.8.4.4", "2001:4860:4860::8888", "2001:4860:4860::8844"),
    ),
    QUAD9(
        id = "quad9",
        dohUrl = "https://dns10.quad9.net/dns-query",
        bootstrapIps = listOf("9.9.9.10", "149.112.112.10", "2620:fe::10", "2620:fe::fe:10"),
    ),
    ADGUARD_UNFILTERED(
        id = "adguard",
        dohUrl = "https://unfiltered.adguard-dns.com/dns-query",
        bootstrapIps = listOf("94.140.14.140", "94.140.14.141", "2a10:50c0::1:ff", "2a10:50c0::2:ff"),
    ),
    NEXTDNS(
        id = "nextdns",
        dohUrl = "https://dns.nextdns.io/dns-query",
        bootstrapIps = listOf("45.90.28.0", "45.90.30.0", "2a07:a8c0::", "2a07:a8c1::"),
    ),
    CONTROLD(
        id = "controld",
        dohUrl = "https://freedns.controld.com/p0",
        bootstrapIps = listOf("76.76.2.0", "76.76.10.0", "2606:1a40::", "2606:1a40:1::"),
    ),
}

data class PlayerConfig(
    val engine: PlayerEngineKind = PlayerEngineKind.AUTO,
    val autoAdaptDevice: Boolean = true,
    val liveBufferTierIndex: Int = 0,
    val vodBufferTierIndex: Int = 1,
    val useFullHeapBudget: Boolean = false,
    val tunnelingEnabled: Boolean = false,
    val amlogicAvcWorkaround: Boolean = true,
    val audioExtensionMode: AudioExtensionMode = AudioExtensionMode.AUTO,
    val bitratePreference: BitratePreference = BitratePreference.AUTO,
    val extractorQualityMode: ExtractorQualityMode = ExtractorQualityMode.BALANCED,
    val subtitlesEnabled: Boolean = true,
    val preferredAudioLanguages: List<String> = listOf("hi", "hin", "hindi", "Hindi"),
    val preferredSubtitleLanguages: List<String> = emptyList(),
    val audioDelayMs: Long = 0L,
    val resizeMode: VideoResizeMode = VideoResizeMode.FIT,
    val dohProvider: DohProvider = DohProvider.NONE,
    val allowInsecureSsl: Boolean = true,
    val proxyUri: String? = null,
    val customUserAgent: String? = null,
)

@Serializable
data class XtreamServerInfo(
    val url: String? = null,
    val port: String? = null,
    val https_port: String? = null,
    val server_protocol: String? = null,
    val timezone: String? = null,
)

@Serializable
data class XtreamUserInfo(
    val username: String? = null,
    val password: String? = null,
    val status: String? = null,
    val exp_date: String? = null,
    val is_trial: String? = null,
    val active_cons: String? = null,
    val max_connections: String? = null,
)

@Serializable
data class XtreamAuthResponse(
    val user_info: XtreamUserInfo? = null,
    val server_info: XtreamServerInfo? = null,
)

@Serializable
data class XtreamCategoryDto(
    val category_id: String,
    val category_name: String,
    val parent_id: Int = 0,
)

@Serializable
data class XtreamStreamDto(
    val num: Int? = null,
    val name: String = "",
    val stream_type: String? = null,
    val stream_id: Long? = null,
    val series_id: Long? = null,
    val stream_icon: String? = null,
    val cover: String? = null,
    val epg_channel_id: String? = null,
    val category_id: String? = null,
    val container_extension: String? = null,
    val tv_archive: Int = 0,
    val tv_archive_duration: Int = 0,
    val direct_source: String? = null,
)

data class StalkerSession(
    val normalizedBaseUrl: String,
    val portalPhpUrl: String,
    val macAddress: String,
    val serialNumber: String,
    val token: String,
    val random: String? = null,
    val deviceId: String,
)

data class PlaybackTrackInfo(
    val groupIndex: Int,
    val trackIndex: Int,
    val type: Int,
    val label: String,
    val language: String?,
    val bitrate: Int,
    val selected: Boolean,
)

data class PlaybackTelemetry(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isRetrying: Boolean = false,
    val retryAttempt: Int = 0,
    val loadingStage: String? = null,
    val statusNotice: String? = null,
    val statusDetail: String? = null,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val measuredFps: Double = 0.0,
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val audioChannels: Int = 0,
    val audioSampleRate: Int = 0,
    val bitrateBps: Long = 0L,
    val bufferedMs: Long = 0L,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isSeekable: Boolean = false,
    val isLiveStream: Boolean = true,
    val tracks: List<PlaybackTrackInfo> = emptyList(),
    val isAutoQuality: Boolean = true,
    val blacklistedFormats: Set<String> = emptySet(),
    val lastError: String? = null,
)
