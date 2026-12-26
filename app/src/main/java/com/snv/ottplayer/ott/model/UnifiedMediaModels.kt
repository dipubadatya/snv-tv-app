package com.snv.ottplayer.ott.model

import kotlinx.serialization.Serializable

@Serializable
enum class MediaType {
    MOVIE,
    SERIES,
    ANIME,
    KIDS,
    LIVE_TV,
    UNKNOWN,
}

@Serializable
enum class StreamFormat {
    HLS,
    DASH,
    MP4,
    MKV,
    RTSP,
    UNKNOWN,
}

@Serializable
data class MediaSource(
    val providerName: String,
    val playUrl: String,
    val priority: Int = 0,
    val headers: Map<String, String> = emptyMap(),
    val qualityHint: String = "",
    val isDirectCdn: Boolean = false,
    val expectedYear: Int? = null,
)

@Serializable
data class EpisodeItem(
    val id: String,
    val season: Int,
    val episode: Int,
    val title: String,
    val synopsis: String = "",
    val stillUrl: String = "",
    val durationMinutes: Int = 0,
    val airDate: String = "",
    val sources: MutableList<MediaSource> = mutableListOf(),
)

@Serializable
data class SeasonMeta(
    val seasonNumber: Int,
    val name: String = "",
    val posterUrl: String = "",
    val episodeCount: Int = 0,
    val airDate: String = "",
)

@Serializable
data class CastMember(
    val name: String,
    val character: String = "",
    val profileUrl: String = "",
)

@Serializable
data class UnifiedMedia(
    val id: String,
    val title: String,
    val year: Int? = null,
    val poster: String = "",
    val backdrop: String = "",
    val rating: Double = 0.0,
    val synopsis: String = "",
    val type: MediaType = MediaType.MOVIE,
    val sources: MutableList<MediaSource> = mutableListOf(),
    val tmdbId: String? = null,
    val imdbId: String? = null,
    val externalId: String? = null,
    val genres: List<String> = emptyList(),
    val collections: List<String> = emptyList(),
    val cast: List<String> = emptyList(),
    val castMembers: List<CastMember> = emptyList(),
    val logoUrl: String = "",
    val tagline: String = "",
    val certification: String = "",
    val director: String = "",
    val writers: List<String> = emptyList(),
    val productionCompanies: List<String> = emptyList(),
    val productionLogos: List<String> = emptyList(),
    val originCountry: String = "",
    val originalLanguage: String = "",
    val releaseStatus: String = "",
    val relatedIds: List<String> = emptyList(),
    val seasonsMeta: List<SeasonMeta> = emptyList(),
    val episodes: MutableList<EpisodeItem> = mutableListOf(),
    val isTrending: Boolean = false,
    val runtimeMinutes: Int = 0,
    val voteCount: Int? = null,
    val isAdult: Boolean = false,
    val channelGroup: String = "",
    val fallbackPoster: String = "",
) {
    fun sourcesForEpisode(episodeId: String?): List<MediaSource> {
        if (episodeId.isNullOrBlank()) return sources.toList()
        val exact = episodes.firstOrNull { it.id == episodeId }
        if (exact != null && exact.sources.isNotEmpty()) {
            return exact.sources.toList()
        }
        val seasonEpMatch = Regex("""(?:_s(\d+)_e(\d+)|:(\d+):(\d+))$""", RegexOption.IGNORE_CASE).find(episodeId.trim())
        val reqS = seasonEpMatch?.let { m -> (m.groupValues[1].ifBlank { m.groupValues[3] }).toIntOrNull() ?: 0 } ?: 0
        val reqE = seasonEpMatch?.let { m -> (m.groupValues[2].ifBlank { m.groupValues[4] }).toIntOrNull() ?: 0 } ?: 0
        if (reqS > 0 && reqE > 0) {
            val byNum = episodes.firstOrNull { it.season == reqS && it.episode == reqE }
            if (byNum != null && byNum.sources.isNotEmpty()) {
                return byNum.sources.toList()
            }
            // Never silently return S1E1 root sources for an explicit Season/Episode request;
            // returning empty triggers exact per-episode source synthesis for (reqS, reqE).
            return emptyList()
        }
        return sources.toList()
    }
}

@Serializable
data class OttRepositorySpec(
    val id: String,
    val name: String,
    val url: String,
    val enabled: Boolean = true,
    val priority: Int = 0,
    val type: String = "json",
    val headers: Map<String, String> = emptyMap(),
    val isPremium: Boolean = false,
    val category: String = "",
)

@Serializable
data class ExternalSubtitleSpec(
    val url: String,
    val language: String = "en",
    val name: String = "Subtitle",
    val headers: Map<String, String> = emptyMap(),
)

@Serializable
data class ResolvedMediaStream(
    val source: MediaSource,
    val resolvedUrl: String,
    val headers: Map<String, String> = emptyMap(),
    val streamFormat: StreamFormat = StreamFormat.UNKNOWN,
    val qualityScore: Int = 0,
    val qualityLabel: String = "Auto",
    val latencyMs: Long = 0L,
    val score: Int = 0,
    val isReachable: Boolean = true,
    val statusNote: String = "",
    val sizeLabel: String = "",
    val description: String = "",
    val languages: List<String> = emptyList(),
    val codecTags: List<String> = emptyList(),
    val subtitles: List<ExternalSubtitleSpec> = emptyList(),
)

@Serializable
data class VodWatchProgressItem(
    val mediaId: String,
    val episodeId: String? = null,
    val season: Int = 0,
    val episode: Int = 0,
    val title: String,
    val subtitle: String = "",
    val backdrop: String = "",
    val poster: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val mediaType: MediaType = MediaType.UNKNOWN,
    val imdbId: String? = null,
    val tmdbId: String? = null,
    val year: Int? = null,
    val fallbackSources: List<MediaSource> = emptyList(),
    val preferredAudioLanguage: String = "",
    val preferredProviderHint: String = "",
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0.02f, 1f) else 0f

    val remainingLabel: String
        get() {
            val remSec = ((durationMs - positionMs).coerceAtLeast(0L)) / 1000L
            if (remSec <= 60L) return "1m left"
            val hours = remSec / 3600L
            val mins = (remSec % 3600L) / 60L
            return if (hours > 0L) "${hours}h ${mins}m left" else "${mins}m left"
        }
}

@Serializable
data class UserWatchlist(
    val id: String,
    val name: String,
    val mediaIds: List<String> = emptyList(),
    val createdAtMs: Long = 0L,
)

enum class VodTrackKind {
    AUDIO,
    TEXT,
    VIDEO,
}

data class VodTrackOption(
    val id: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val kind: VodTrackKind,
    val label: String,
    val language: String,
    val detail: String,
    val isSelected: Boolean,
)

enum class VodResizeMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    ZOOM("Zoom"),
}

data class OttPlayerLaunchPayload(
    val mediaId: String,
    val title: String,
    val subtitle: String,
    val episodeId: String? = null,
    val resumePositionMs: Long = 0L,
    val rankedStreams: List<ResolvedMediaStream> = emptyList(),
    val rawSources: List<MediaSource> = emptyList(),
)

@Serializable
data class OttStremioEndpointSpec(
    val name: String,
    val baseUrl: String,
    val priority: Int,
    val headers: Map<String, String> = emptyMap(),
    val category: String = "",
    val querySuffix: String = "",
    val supportedTypes: List<String> = emptyList(),
    val idPrefixes: List<String> = emptyList(),
) {
    fun buildResourceUrl(resourcePath: String): String {
        val cleanBase = baseUrl.trimEnd('/')
        val cleanPath = resourcePath.trimStart('/')
        return if (querySuffix.isBlank()) {
            "$cleanBase/$cleanPath"
        } else {
            val separator = if (cleanPath.contains('?')) "&" else "?"
            "$cleanBase/$cleanPath$separator${querySuffix.trimStart('?', '&')}"
        }
    }

    fun matchesQuery(stremioType: String, lookupId: String): Boolean {
        val normalizedType = stremioType.trim().lowercase()
        if (supportedTypes.isNotEmpty()) {
            val matchedType = supportedTypes.any { t ->
                val clean = t.trim().lowercase()
                clean == normalizedType ||
                    ((clean == "tv" || clean == "anime") && normalizedType == "series") ||
                    (clean == "series" && (normalizedType == "tv" || normalizedType == "anime"))
            }
            if (!matchedType) return false
        }
        val cleanId = lookupId.trim()
        if (idPrefixes.isNotEmpty() && cleanId.isNotEmpty()) {
            val matchedPrefix = idPrefixes.any { prefix ->
                val p = prefix.trim()
                p.isEmpty() || cleanId.startsWith(p, ignoreCase = true)
            }
            if (!matchedPrefix) return false
        }
        return true
    }
}

@Serializable
data class OttCatalogFetchSpec(
    val repo: OttRepositorySpec,
    val baseUrl: String,
    val catType: String,
    val catId: String,
    val supportsStreams: Boolean,
    val supportsSkip: Boolean,
    val supportsSearch: Boolean,
    val pageSize: Int,
    val forcedType: MediaType? = null,
    val defaultLiveGroup: String = "",
    val catalogPathOverride: String? = null,
) {
    val uniqueKey: String get() = "$baseUrl|$catType|$catId|${catalogPathOverride.orEmpty()}"
}

@Serializable
data class NuvioScraperSpec(
    val id: String,
    val name: String,
    val scriptUrl: String,
    val supportedTypes: List<String> = listOf("movie", "tv"),
    val formats: List<String> = emptyList(),
    val contentLanguage: List<String> = emptyList(),
    val priority: Int = 0,
    val sourceRepoCategory: String = "",
    val repoId: String = "",
)

@Serializable
data class OttDiskCacheSnapshot(
    val savedAtMs: Long,
    val items: List<UnifiedMedia>,
    val streamBases: List<OttStremioEndpointSpec> = emptyList(),
    val metaBases: List<OttStremioEndpointSpec> = emptyList(),
    val subtitleBases: List<OttStremioEndpointSpec> = emptyList(),
    val searchableCatalogs: List<OttCatalogFetchSpec> = emptyList(),
    val paginatableCatalogs: List<OttCatalogFetchSpec> = emptyList(),
    val activeRepos: List<OttRepositorySpec> = emptyList(),
    val nextSkipByCatalog: Map<String, Int> = emptyMap(),
    val nuvioScrapers: List<NuvioScraperSpec> = emptyList(),
    val providerLogos: Map<String, String> = emptyMap(),
    val configFingerprint: String = "",
)
