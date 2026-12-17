package com.snv.ottplayer.domain.model

enum class StreamFormat(val wireName: String) {
    AUTO("auto"),
    HLS("hls"),
    DASH("dash"),
    SMOOTH_STREAMING("ss"),
    RTSP("rtsp"),
    RTMP("rtmp"),
    UDP("udp"),
    MPEG_TS("ts"),
    PROGRESSIVE("progressive"),
}

enum class CatchupType(val wireName: String) {
    NONE("none"),
    DEFAULT("default"),
    APPEND("append"),
    SHIFT("shift"),
    FLUSSONIC("flussonic"),
    FS("fs"),
    XC("xc"),
}

data class CatchupSpec(
    val type: CatchupType = CatchupType.NONE,
    val days: Int = 0,
    val sourceTemplate: String? = null,
)

data class Category(
    val id: String,
    val name: String,
    val kind: MediaKind = MediaKind.LIVE,
    val sortOrder: Int = 0,
)

enum class MediaKind {
    LIVE,
    VOD,
    SERIES,
}

data class Channel(
    val id: String,
    val providerId: String,
    val name: String,
    val streamUrl: String,
    val kind: MediaKind = MediaKind.LIVE,
    val categoryId: String? = null,
    val categoryName: String = "Entertainment",
    val language: String = "Hindi",
    val genre: String = "Entertainment",
    val isHd: Boolean = false,
    val tvgCountry: String? = null,
    val tvgLanguage: String? = null,
    val tvgId: String? = null,
    val tvgName: String? = null,
    val tvgShiftHours: Double = 0.0,
    val logoUrl: String? = null,
    val number: Int? = null,
    val userAgent: String? = null,
    val referer: String? = null,
    val origin: String? = null,
    val subtitleUrl: String? = null,
    val httpHeaders: Map<String, String> = emptyMap(),
    val kodiProps: Map<String, String> = emptyMap(),
    val drmConfig: DrmConfig? = null,
    val streamFormat: StreamFormat = StreamFormat.AUTO,
    val catchup: CatchupSpec = CatchupSpec(),
    val tunnelingOverride: Boolean? = null,
    val softAudioOverride: Boolean? = null,
    val isAdult: Boolean = false,
)
