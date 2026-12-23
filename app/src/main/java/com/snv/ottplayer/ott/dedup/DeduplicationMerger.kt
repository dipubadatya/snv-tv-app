package com.snv.ottplayer.ott.dedup

import com.snv.ottplayer.ott.model.EpisodeItem
import com.snv.ottplayer.ott.model.MediaSource
import com.snv.ottplayer.ott.model.MediaType
import com.snv.ottplayer.ott.model.SeasonMeta
import com.snv.ottplayer.ott.model.UnifiedMedia
import java.util.Locale

/**
 * Smart De-duplication Engine for merging movies, series, and anime from multiple
 * remote OTT repositories into single unified cards with hidden multi-source lists.
 *
 * Matching priority:
 * 1) Exact TMDB ID or IMDB ID match (strongest)
 * 2) Normalized title match (lowercased, stripped of punctuation/year/quality tags)
 * 3) Title + Release Year match as fallback
 */
object DeduplicationMerger {

    private val BRACKET_TAG_REGEX = Regex("\\[[^\\]]*]|\\([^)]*\\)|\\{[^}]*\\}")
    private val RELEASE_NOISE_REGEX = Regex(
        "\\b(" +
            "2160p|4k|uhd|1080p|1080i|fhd|720p|hd|480p|360p|sd|" +
            "web[-.\\s]?dl|web[-.\\s]?rip|bluray|blu[-.\\s]?ray|brrip|bdrip|hdrip|dvdrip|hdts|cam|hdcam|" +
            "x264|x265|h\\.?264|h\\.?265|hevc|avc|10bit|8bit|aac|ac3|ddp\\d*(?:\\.\\d)?|atmos|dts|" +
            "dual[-.\\s]?audio|multi[-.\\s]?audio|hindi|english|tamil|telugu|dubbed|subbed|esub|hc|" +
            "extended|uncut|unrated|remastered|proper|repack|complete|season\\s*\\d+" +
            ")\\b",
        RegexOption.IGNORE_CASE,
    )
    private val YEAR_REGEX = Regex("\\b(19\\d{2}|20\\d{2})\\b")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9\\s]+")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    fun normalizeTmdbId(raw: String?): String? {
        val cleaned = raw?.trim()?.replace(Regex("[^0-9]"), "").orEmpty()
        return cleaned.takeIf { it.isNotEmpty() && it != "0" }
    }

    fun normalizeImdbId(raw: String?): String? {
        val lower = raw?.trim()?.lowercase(Locale.US).orEmpty()
        if (lower.isEmpty()) return null
        val match = Regex("(tt\\d{5,10})").find(lower) ?: return null
        return match.groupValues[1]
    }

    fun extractYearFromTitle(rawTitle: String): Int? {
        val matches = YEAR_REGEX.findAll(rawTitle).toList()
        return matches.lastOrNull()?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    /**
     * Normalizes a title so variants like "Avengers Endgame 2019 1080p" and
     * "Avengers: Endgame" both reduce to "avengers endgame".
     */
    fun normalizeTitle(rawTitle: String): String {
        var working = rawTitle.trim().lowercase(Locale.US)
        if (working.isEmpty()) return ""

        // Replace separators with spaces first so camel/dot-separated tags detach cleanly
        working = working.replace('.', ' ').replace('_', ' ')
        // Strip parenthetical / bracketed quality or year annotations like (2019) [1080p]
        working = BRACKET_TAG_REGEX.replace(working, " ")
        // Strip known release/quality/codec tags
        working = RELEASE_NOISE_REGEX.replace(working, " ")
        // Strip trailing or embedded release years only if tokens remain outside the year
        val withoutYears = YEAR_REGEX.replace(working, " ").trim()
        val hasTitleWordsOutsideYear = NON_ALNUM_REGEX.replace(withoutYears, " ").trim().isNotEmpty()
        if (hasTitleWordsOutsideYear) {
            working = withoutYears
        }
        working = working.replace("&", " and ")
        working = NON_ALNUM_REGEX.replace(working, " ")
        working = MULTI_SPACE_REGEX.replace(working, " ").trim()
        return working
    }

    private fun simpleLowerTitle(rawTitle: String): String {
        val lowered = NON_ALNUM_REGEX.replace(rawTitle.lowercase(Locale.US), " ")
        return MULTI_SPACE_REGEX.replace(lowered, " ").trim()
    }

    fun merge(items: List<UnifiedMedia>): List<UnifiedMedia> {
        if (items.isEmpty()) return emptyList()

        val unifiedList = ArrayList<UnifiedMedia>(items.size)
        val tmdbIndex = HashMap<String, Int>()
        val imdbIndex = HashMap<String, Int>()
        val normalizedTitleIndex = HashMap<String, MutableList<Int>>()
        val titleYearIndex = HashMap<String, Int>()

        items.forEach { incoming ->
            val cleanTmdb = normalizeTmdbId(incoming.tmdbId)
            val cleanImdb = normalizeImdbId(incoming.imdbId)
            val effectiveYear = incoming.year ?: extractYearFromTitle(incoming.title)
            val normTitle = normalizeTitle(incoming.title)
            val simpleTitle = simpleLowerTitle(incoming.title)

            // 1) Exact TMDB / IMDB ID match scoped by media bucket (prevents TMDB Movie vs TV numeric ID collision)
            val isEpisodic = incoming.type != MediaType.MOVIE
            val scopedTmdbKey = cleanTmdb?.let { "${if (isEpisodic) "tv" else "movie"}:$it" }
            val scopedImdbKey = cleanImdb?.let { "${if (isEpisodic) "tv" else "movie"}:$it" }
            val idMatchIdx = scopedTmdbKey?.let { tmdbIndex[it] } ?: scopedImdbKey?.let { imdbIndex[it] }

            // 2) Normalized title match (respecting non-conflicting years & compatible media bucket)
            val titleMatchIdx = if (idMatchIdx != null) {
                idMatchIdx
            } else if (normTitle.isNotEmpty()) {
                findCompatibleCandidateIndex(
                    candidates = normalizedTitleIndex[normTitle],
                    unifiedList = unifiedList,
                    incomingType = incoming.type,
                    incomingYear = effectiveYear,
                )
            } else {
                null
            }

            // 3) Fallback: Title + Release Year match
            val titleYearKey = if (simpleTitle.isNotEmpty() && effectiveYear != null) {
                "$simpleTitle::$effectiveYear::${bucketType(incoming.type)}"
            } else {
                null
            }
            val finalMatchIdx = titleMatchIdx ?: titleYearKey?.let { titleYearIndex[it] }

            if (finalMatchIdx != null) {
                val target = unifiedList[finalMatchIdx]
                val merged = mergeTwo(target, incoming.copy(year = effectiveYear))
                unifiedList[finalMatchIdx] = merged
                registerIndices(
                    idx = finalMatchIdx,
                    media = merged,
                    tmdbIndex = tmdbIndex,
                    imdbIndex = imdbIndex,
                    normalizedTitleIndex = normalizedTitleIndex,
                    titleYearIndex = titleYearIndex,
                )
            } else {
                val initialSources = deduplicateAndSortSources(incoming.sources)
                val cleanIncoming = incoming.copy(
                    id = incoming.id.ifBlank { buildStableId(cleanTmdb, cleanImdb, normTitle, effectiveYear, incoming.type) },
                    year = effectiveYear,
                    tmdbId = cleanTmdb,
                    imdbId = cleanImdb,
                    sources = initialSources.toMutableList(),
                    episodes = mergeEpisodeLists(emptyList(), incoming.episodes),
                )
                val newIdx = unifiedList.size
                unifiedList.add(cleanIncoming)
                registerIndices(
                    idx = newIdx,
                    media = cleanIncoming,
                    tmdbIndex = tmdbIndex,
                    imdbIndex = imdbIndex,
                    normalizedTitleIndex = normalizedTitleIndex,
                    titleYearIndex = titleYearIndex,
                )
            }
        }

        return unifiedList
    }

    private fun bucketType(type: MediaType): String = type.name

    private fun areTypesCompatible(a: MediaType, b: MediaType): Boolean = a == b

    private fun findCompatibleCandidateIndex(
        candidates: List<Int>?,
        unifiedList: List<UnifiedMedia>,
        incomingType: MediaType,
        incomingYear: Int?,
    ): Int? {
        if (candidates.isNullOrEmpty()) return null
        return candidates.firstOrNull { idx ->
            val existing = unifiedList[idx]
            if (!areTypesCompatible(existing.type, incomingType)) return@firstOrNull false
            val existingYear = existing.year
            when {
                existingYear == null || incomingYear == null -> true
                kotlin.math.abs(existingYear - incomingYear) <= 1 -> true
                else -> false
            }
        }
    }

    private fun registerIndices(
        idx: Int,
        media: UnifiedMedia,
        tmdbIndex: MutableMap<String, Int>,
        imdbIndex: MutableMap<String, Int>,
        normalizedTitleIndex: MutableMap<String, MutableList<Int>>,
        titleYearIndex: MutableMap<String, Int>,
    ) {
        val prefix = if (media.type != MediaType.MOVIE) "tv" else "movie"
        normalizeTmdbId(media.tmdbId)?.let { tmdbIndex.putIfAbsent("$prefix:$it", idx) }
        normalizeImdbId(media.imdbId)?.let { imdbIndex.putIfAbsent("$prefix:$it", idx) }
        val normTitle = normalizeTitle(media.title)
        if (normTitle.isNotEmpty()) {
            val bucket = normalizedTitleIndex.getOrPut(normTitle) { mutableListOf() }
            if (idx !in bucket) bucket.add(idx)
        }
        val simple = simpleLowerTitle(media.title)
        val yr = media.year
        if (simple.isNotEmpty() && yr != null) {
            titleYearIndex.putIfAbsent("$simple::$yr::${bucketType(media.type)}", idx)
        }
    }

    private fun mergeTwo(primary: UnifiedMedia, secondary: UnifiedMedia): UnifiedMedia {
        val mergedSources = deduplicateAndSortSources(primary.sources + secondary.sources)
        val mergedEpisodes = mergeEpisodeLists(primary.episodes, secondary.episodes)

        // Prefer cleaner display title without noisy resolution suffixes
        val cleanTitle = if (primary.title.length <= secondary.title.length &&
            normalizeTitle(primary.title) == normalizeTitle(secondary.title)
        ) {
            primary.title
        } else if (RELEASE_NOISE_REGEX.containsMatchIn(primary.title) &&
            !RELEASE_NOISE_REGEX.containsMatchIn(secondary.title)
        ) {
            secondary.title
        } else {
            primary.title
        }

        val mergedGenres = (primary.genres + secondary.genres)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase(Locale.US) }

        val mergedCollections = (primary.collections + secondary.collections)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        val mergedCast = (primary.cast + secondary.cast)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase(Locale.US) }

        val mergedCastMembers = (primary.castMembers + secondary.castMembers)
            .filter { it.name.isNotBlank() }
            .distinctBy { it.name.trim().lowercase(Locale.US) }

        return primary.copy(
            title = cleanTitle,
            year = primary.year ?: secondary.year,
            poster = primary.poster.ifBlank { secondary.poster },
            backdrop = primary.backdrop.ifBlank { secondary.backdrop.ifBlank { primary.poster } },
            rating = if (primary.rating > 0.0) primary.rating else secondary.rating,
            synopsis = if (primary.synopsis.length >= secondary.synopsis.length) primary.synopsis else secondary.synopsis,
            tmdbId = primary.tmdbId ?: normalizeTmdbId(secondary.tmdbId),
            imdbId = primary.imdbId ?: normalizeImdbId(secondary.imdbId),
            externalId = primary.externalId ?: secondary.externalId,
            genres = mergedGenres,
            collections = mergedCollections,
            cast = mergedCast,
            castMembers = mergedCastMembers,
            logoUrl = primary.logoUrl.ifBlank { secondary.logoUrl },
            tagline = primary.tagline.ifBlank { secondary.tagline },
            certification = primary.certification.ifBlank { secondary.certification },
            director = primary.director.ifBlank { secondary.director },
            writers = if (primary.writers.isNotEmpty()) primary.writers else secondary.writers,
            productionCompanies = if (primary.productionCompanies.isNotEmpty()) primary.productionCompanies else secondary.productionCompanies,
            productionLogos = if (primary.productionLogos.isNotEmpty()) primary.productionLogos else secondary.productionLogos,
            originCountry = primary.originCountry.ifBlank { secondary.originCountry },
            originalLanguage = primary.originalLanguage.ifBlank { secondary.originalLanguage },
            releaseStatus = primary.releaseStatus.ifBlank { secondary.releaseStatus },
            relatedIds = (primary.relatedIds + secondary.relatedIds).distinct(),
            seasonsMeta = mergeSeasonsMeta(primary.seasonsMeta, secondary.seasonsMeta),
            isTrending = primary.isTrending || secondary.isTrending,
            runtimeMinutes = if (primary.runtimeMinutes > 0) primary.runtimeMinutes else secondary.runtimeMinutes,
            voteCount = listOfNotNull(primary.voteCount, secondary.voteCount).maxOrNull(),
            isAdult = primary.isAdult || secondary.isAdult,
            channelGroup = primary.channelGroup.ifBlank { secondary.channelGroup },
            fallbackPoster = primary.fallbackPoster.ifBlank { secondary.fallbackPoster },
            sources = mergedSources.toMutableList(),
            episodes = mergedEpisodes,
        )
    }

    private fun deduplicateAndSortSources(sources: List<MediaSource>): List<MediaSource> {
        val seenKeys = HashSet<String>(sources.size)
        return sources
            .asSequence()
            .filter { it.playUrl.isNotBlank() }
            .filter { src ->
                val key = "${src.providerName.trim().lowercase(Locale.US)}|${src.playUrl.trim()}"
                seenKeys.add(key)
            }
            .sortedWith(
                compareBy<MediaSource>(
                    { it.priority },
                    { it.providerName.lowercase(Locale.US) },
                ),
            )
            .toList()
    }

    private fun mergeEpisodeLists(
        primary: List<EpisodeItem>,
        secondary: List<EpisodeItem>,
    ): MutableList<EpisodeItem> {
        if (primary.isEmpty() && secondary.isEmpty()) return mutableListOf()
        val byKey = LinkedHashMap<String, EpisodeItem>()
        (primary + secondary).forEach { ep ->
            val key = "${ep.season}_${ep.episode}"
            val existing = byKey[key]
            if (existing == null) {
                byKey[key] = ep.copy(sources = deduplicateAndSortSources(ep.sources).toMutableList())
            } else {
                byKey[key] = existing.copy(
                    title = existing.title.ifBlank { ep.title },
                    synopsis = if (existing.synopsis.length >= ep.synopsis.length) existing.synopsis else ep.synopsis,
                    stillUrl = existing.stillUrl.ifBlank { ep.stillUrl },
                    durationMinutes = if (existing.durationMinutes > 0) existing.durationMinutes else ep.durationMinutes,
                    airDate = existing.airDate.ifBlank { ep.airDate },
                    sources = deduplicateAndSortSources(existing.sources + ep.sources).toMutableList(),
                )
            }
        }
        return byKey.values
            .sortedWith(compareBy<EpisodeItem>({ it.season }, { it.episode }))
            .toMutableList()
    }

    private fun mergeSeasonsMeta(
        primary: List<SeasonMeta>,
        secondary: List<SeasonMeta>,
    ): List<SeasonMeta> {
        if (primary.isEmpty() && secondary.isEmpty()) return emptyList()
        val byNum = LinkedHashMap<Int, SeasonMeta>()
        (primary + secondary).forEach { s ->
            val prev = byNum[s.seasonNumber]
            byNum[s.seasonNumber] = if (prev == null) {
                s
            } else {
                prev.copy(
                    name = prev.name.ifBlank { s.name },
                    posterUrl = prev.posterUrl.ifBlank { s.posterUrl },
                    episodeCount = maxOf(prev.episodeCount, s.episodeCount),
                    airDate = prev.airDate.ifBlank { s.airDate },
                )
            }
        }
        return byNum.values.sortedWith(compareBy<SeasonMeta> { if (it.seasonNumber == 0) Int.MAX_VALUE else it.seasonNumber })
    }

    private fun buildStableId(
        tmdbId: String?,
        imdbId: String?,
        normTitle: String,
        year: Int?,
        type: MediaType,
    ): String {
        if (tmdbId != null) return "tmdb_$tmdbId"
        if (imdbId != null) return "imdb_$imdbId"
        val slug = normTitle.replace(' ', '_').ifEmpty { "media" }
        return "${type.name.lowercase(Locale.US)}_${slug}_${year ?: 0}"
    }
}
