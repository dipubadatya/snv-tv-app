package com.snv.ottplayer.ott.resolver

import com.snv.ottplayer.ott.model.MediaType
import java.util.Locale

enum class ContentIdSource {
    TMDB,
    IMDB,
    KITSU,
    UNKNOWN,
}

enum class ResolvedContentKind {
    MOVIE,
    SERIES,
}

data class ParsedContentId(
    val source: ContentIdSource,
    val id: String,
    val rawId: String,
    val type: ResolvedContentKind,
    val season: Int = 0,
    val episode: Int = 0,
    val isAnime: Boolean = false,
)

/**
 * Safe Content ID parser & TMDB URL builder preventing TMDB `/movie/{id}` vs `/tv/{id}` vs `/person/{id}`
 * collisions across Cinemeta, AIOMetadata, Kitsu, and TMDB feeds.
 */
object IdResolver {
    private val TMDB_PREFIX_REGEX = Regex("""^tmdb:(\d+)(?::(\d+):(\d+))?$""", RegexOption.IGNORE_CASE)
    private val KITSU_PREFIX_REGEX = Regex("""^kitsu:(\d+)(?::(\d+))?$""", RegexOption.IGNORE_CASE)
    private val IMDB_REGEX = Regex("""^(tt\d{5,10})(?::(\d+):(\d+))?$""", RegexOption.IGNORE_CASE)
    private val NUMERIC_ID_REGEX = Regex("""^(\d+)$""")

    fun parseContentId(
        rawId: String?,
        rawType: String? = null,
        mediaType: MediaType = MediaType.UNKNOWN,
        hasEpisodes: Boolean = false,
        tmdbIdHint: String? = null,
        imdbIdHint: String? = null,
    ): ParsedContentId {
        val cleanRaw = rawId?.trim().orEmpty()
        val typeLower = rawType?.trim()?.lowercase(Locale.US).orEmpty()
        val isAnime = typeLower == "anime" ||
            mediaType == MediaType.ANIME ||
            cleanRaw.startsWith("kitsu:", ignoreCase = true)

        val resolvedKind = when {
            typeLower in setOf("tv", "series", "show", "anime") -> ResolvedContentKind.SERIES
            typeLower == "movie" -> ResolvedContentKind.MOVIE
            hasEpisodes -> ResolvedContentKind.SERIES
            mediaType == MediaType.SERIES || mediaType == MediaType.ANIME -> ResolvedContentKind.SERIES
            mediaType == MediaType.KIDS -> ResolvedContentKind.SERIES
            else -> ResolvedContentKind.MOVIE
        }

        TMDB_PREFIX_REGEX.matchEntire(cleanRaw)?.let { m ->
            val numericId = m.groupValues[1]
            val s = m.groupValues[2].toIntOrNull() ?: 0
            val e = m.groupValues[3].toIntOrNull() ?: 0
            val kind = if (s > 0 || e > 0) ResolvedContentKind.SERIES else resolvedKind
            return ParsedContentId(
                source = ContentIdSource.TMDB,
                id = numericId,
                rawId = cleanRaw,
                type = kind,
                season = s,
                episode = e,
                isAnime = isAnime,
            )
        }

        KITSU_PREFIX_REGEX.matchEntire(cleanRaw)?.let { m ->
            val kitsuNum = m.groupValues[1]
            val e = m.groupValues[2].toIntOrNull() ?: 0
            return ParsedContentId(
                source = ContentIdSource.KITSU,
                id = kitsuNum,
                rawId = cleanRaw,
                type = ResolvedContentKind.SERIES,
                season = if (e > 0) 1 else 0,
                episode = e,
                isAnime = true,
            )
        }

        IMDB_REGEX.matchEntire(cleanRaw)?.let { m ->
            val imdb = m.groupValues[1].lowercase(Locale.US)
            val s = m.groupValues[2].toIntOrNull() ?: 0
            val e = m.groupValues[3].toIntOrNull() ?: 0
            val kind = if (s > 0 || e > 0) ResolvedContentKind.SERIES else resolvedKind
            return ParsedContentId(
                source = ContentIdSource.IMDB,
                id = imdb,
                rawId = cleanRaw,
                type = kind,
                season = s,
                episode = e,
                isAnime = isAnime,
            )
        }

        val normalizedTmdbHint = tmdbIdHint?.trim()?.removePrefix("tmdb:")?.takeIf { NUMERIC_ID_REGEX.matches(it) }
        if (normalizedTmdbHint != null) {
            return ParsedContentId(
                source = ContentIdSource.TMDB,
                id = normalizedTmdbHint,
                rawId = "tmdb:$normalizedTmdbHint",
                type = resolvedKind,
                isAnime = isAnime,
            )
        }

        val normalizedImdbHint = imdbIdHint?.trim()?.lowercase(Locale.US)?.takeIf { IMDB_REGEX.matches(it) }
        if (normalizedImdbHint != null) {
            return ParsedContentId(
                source = ContentIdSource.IMDB,
                id = normalizedImdbHint,
                rawId = normalizedImdbHint,
                type = resolvedKind,
                isAnime = isAnime,
            )
        }

        val plainNumeric = cleanRaw.removePrefix("tmdb_").removePrefix("tmdb_tv_").removePrefix("tmdb_movie_")
        if (NUMERIC_ID_REGEX.matches(plainNumeric)) {
            return ParsedContentId(
                source = ContentIdSource.TMDB,
                id = plainNumeric,
                rawId = cleanRaw,
                type = resolvedKind,
                isAnime = isAnime,
            )
        }

        return ParsedContentId(
            source = ContentIdSource.UNKNOWN,
            id = cleanRaw,
            rawId = cleanRaw,
            type = resolvedKind,
            isAnime = isAnime,
        )
    }

    /**
     * Builds the strict typed TMDB v3 details URL (`/tv/{id}` or `/movie/{id}`).
     * Never constructs `/person/{id}` or `/search/multi`.
     */
    fun getTmdbDetailsUrl(parsed: ParsedContentId, apiKey: String = ""): String? {
        if (parsed.source != ContentIdSource.TMDB || !parsed.id.all(Char::isDigit) || parsed.id.isBlank()) {
            return null
        }
        val endpoint = if (parsed.type == ResolvedContentKind.SERIES) "tv" else "movie"
        val append = if (endpoint == "tv") {
            "credits,images,videos,external_ids,content_ratings,recommendations"
        } else {
            "credits,images,videos,external_ids,release_dates,recommendations"
        }
        val keyParam = if (apiKey.isNotBlank()) "api_key=${apiKey.trim()}&" else ""
        return "https://api.themoviedb.org/3/$endpoint/${parsed.id}?${keyParam}append_to_response=$append&include_image_language=en,hi,null"
    }
}
