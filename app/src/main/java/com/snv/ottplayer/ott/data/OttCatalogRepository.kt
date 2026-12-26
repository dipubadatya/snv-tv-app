package com.snv.ottplayer.ott.data

import android.content.Context
import com.snv.ottplayer.data.remote.RemotePlaylistConfigLoader
import com.snv.ottplayer.data.remote.RemotePlaylistConfigParser
import com.snv.ottplayer.ott.dedup.DeduplicationMerger
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import com.snv.ottplayer.ott.model.EpisodeItem
import com.snv.ottplayer.ott.model.ExternalSubtitleSpec
import com.snv.ottplayer.ott.model.MediaSource
import com.snv.ottplayer.ott.model.MediaType
import com.snv.ottplayer.ott.model.NuvioScraperSpec
import com.snv.ottplayer.ott.model.OttCatalogFetchSpec
import com.snv.ottplayer.ott.model.OttDiskCacheSnapshot
import com.snv.ottplayer.ott.model.OttRepositorySpec
import com.snv.ottplayer.ott.model.OttStremioEndpointSpec
import com.snv.ottplayer.ott.model.ResolvedMediaStream
import com.snv.ottplayer.ott.model.UnifiedMedia
import com.snv.ottplayer.player.network.NetworkClients
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class OttCatalogLoadOutcome(
    val items: List<UnifiedMedia>,
    val repositoriesConfigured: Int,
    val repositoriesSucceeded: Int,
    val rawItemCount: Int,
    val errorMessage: String? = null,
)

object OttImageUrlHelper {
    private val TMDB_SIZE_REGEX = Regex("(https?://image\\.tmdb\\.org/t/p/)(original|w\\d+)(/)", RegexOption.IGNORE_CASE)

    fun optimizePoster(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("/")) return "https://image.tmdb.org/t/p/w500$trimmed"
        return TMDB_SIZE_REGEX.replace(trimmed) { mr -> "${mr.groupValues[1]}w500${mr.groupValues[3]}" }
    }

    fun optimizeBackdrop(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("/")) return "https://image.tmdb.org/t/p/w1280$trimmed"
        return TMDB_SIZE_REGEX.replace(trimmed) { mr -> "${mr.groupValues[1]}w1280${mr.groupValues[3]}" }
    }
}

/**
 * Pure relevance matcher & ranker for OTT searches across local and remote catalogs.
 * Prioritizes exact and prefix title hits, filters out unrelated genre-tag matches during text queries,
 * and ranks items with posters and stream sources higher.
 */
object OttSearchMatcher {
    fun filterAndSort(items: List<UnifiedMedia>, rawQuery: String): List<UnifiedMedia> {
        val clean = rawQuery.trim()
        if (clean.isEmpty()) return items
        val expandedQueries = TmdbClient.expandSearchQueries(clean)
        val queryCandidates = expandedQueries.map { q ->
            val qLower = q.lowercase(Locale.US)
            val qNorm = DeduplicationMerger.normalizeTitle(q)
            val qCompact = qNorm.replace(" ", "")
            val tokens = qLower.split(Regex("\\s+")).filter { it.isNotBlank() }
            val wordBoundary = Regex("""\b${Regex.escape(qLower)}\b""")
            val tokenBoundaries = tokens.map { Regex("""\b${Regex.escape(it)}""") }
            QueryVariant(qLower, qNorm, qCompact, tokens, wordBoundary, tokenBoundaries)
        }

        return items
            .asSequence()
            .filter { it.type != MediaType.LIVE_TV && !it.isAdult }
            .mapNotNull { item ->
                val titleLower = item.title.lowercase(Locale.US)
                val normTitle = DeduplicationMerger.normalizeTitle(item.title)
                val titleCompact = normTitle.replace(" ", "")
                val baseScore = queryCandidates.maxOfOrNull { qv ->
                    when {
                        titleLower == qv.qLower ||
                            (qv.qNorm.isNotEmpty() && normTitle == qv.qNorm) ||
                            (qv.qCompact.isNotEmpty() && titleCompact == qv.qCompact) -> 1_200
                        titleLower.startsWith(qv.qLower) ||
                            (qv.qNorm.isNotEmpty() && normTitle.startsWith(qv.qNorm)) ||
                            (qv.qCompact.length >= 3 && titleCompact.startsWith(qv.qCompact)) -> 920
                        qv.wordBoundary.containsMatchIn(titleLower) -> 720
                        qv.tokens.size > 1 && qv.tokenBoundaries.all { rx -> rx.containsMatchIn(titleLower) } -> 540
                        qv.qLower.length >= 4 && titleLower.contains(qv.qLower) -> 280
                        qv.qLower.length >= 4 && item.cast.any { it.lowercase(Locale.US).contains(qv.qLower) } -> 120
                        else -> Int.MIN_VALUE
                    }
                } ?: Int.MIN_VALUE
                if (baseScore == Int.MIN_VALUE) return@mapNotNull null

                val posterBonus = if (item.poster.isNotBlank()) 280 else -600
                val tmdbBonus = if (!item.tmdbId.isNullOrBlank()) 160 else 0
                val votes = item.voteCount ?: 0
                val popularityBonus = when {
                    votes >= 200 -> 140
                    votes >= 30 -> 70
                    votes == 0 && item.tmdbId == null && item.rating <= 0.0 -> -180
                    else -> 0
                }
                val streamBonus = if (item.sources.isNotEmpty()) 40 else 0
                val ratingBonus = (item.rating * 4.0).toInt().coerceIn(0, 40)
                item to (baseScore + posterBonus + tmdbBonus + popularityBonus + streamBonus + ratingBonus)
            }
            .sortedWith(
                compareByDescending<Pair<UnifiedMedia, Int>> { it.second }
                    .thenByDescending { it.first.voteCount ?: 0 }
                    .thenByDescending { it.first.rating }
                    .thenByDescending { it.first.year ?: 0 },
            )
            .map { it.first }
            .toList()
    }

    private data class QueryVariant(
        val qLower: String,
        val qNorm: String,
        val qCompact: String,
        val tokens: List<String>,
        val wordBoundary: Regex,
        val tokenBoundaries: List<Regex>,
    )
}

/**
 * Fetches multi-repository OTT VOD feeds defined under `playlist-config.json > ott.repositories`,
 * parses flexible JSON / M3U schemas into [UnifiedMedia], and merges duplicates via
 * [DeduplicationMerger] so each title renders once with multiple hidden [MediaSource]s.
 */
class OttCatalogRepository(
    context: Context,
    httpClient: OkHttpClient,
) {
    companion object {
        private const val DISK_CACHE_FILE = "ott_catalog_cache_v2.json"
        private const val CATALOG_STALE_MS = 15L * 60_000L
        private const val RESOLVED_STREAM_TTL_MS = 2L * 60_000L
    }

    private val appContext = context.applicationContext
    private val configLoader = RemotePlaylistConfigLoader(appContext, httpClient)
    private val fetchClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(8_000L, TimeUnit.MILLISECONDS)
        .readTimeout(12_000L, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
    private val dynamicCatalogService = DynamicCatalogService(appContext, fetchClient)

    private val diskJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        isLenient = true
    }

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private data class TimedResolvedStreams(
        val streams: List<ResolvedMediaStream>,
        val cachedAtMs: Long,
    )

    private val catalogById = ConcurrentHashMap<String, UnifiedMedia>()
    private val resolvedStreamsCache = ConcurrentHashMap<String, TimedResolvedStreams>()
    private val searchResultsCache = ConcurrentHashMap<String, List<UnifiedMedia>>()

    private val _catalogUpdates = MutableStateFlow<List<UnifiedMedia>>(emptyList())
    val catalogUpdates: StateFlow<List<UnifiedMedia>> = _catalogUpdates.asStateFlow()

    private val _providerLogos = MutableStateFlow<Map<String, String>>(emptyMap())
    val providerLogos: StateFlow<Map<String, String>> = _providerLogos.asStateFlow()

    private val _configVersion = MutableStateFlow(0L)
    val configVersion: StateFlow<Long> = _configVersion.asStateFlow()

    @Volatile
    private var cachedCatalog: List<UnifiedMedia> = emptyList()

    @Volatile
    private var lastLoadedAtMs: Long = 0L

    @Volatile
    private var activeConfigFingerprint: String = ""

    @Volatile
    private var hasSyncedRemoteConfigThisSession: Boolean = false

    @Volatile
    private var backgroundJob: Job? = null

    @Volatile
    private var stremioStreamBases: List<OttStremioEndpointSpec> = emptyList()

    @Volatile
    private var stremioMetaBases: List<OttStremioEndpointSpec> = emptyList()

    @Volatile
    private var stremioSubtitleBases: List<OttStremioEndpointSpec> = emptyList()

    @Volatile
    private var activeReposSnapshot: List<OttRepositorySpec> = emptyList()

    @Volatile
    private var searchableCatalogs: List<OttCatalogFetchSpec> = emptyList()

    @Volatile
    private var paginatableCatalogs: List<OttCatalogFetchSpec> = emptyList()

    @Volatile
    private var nuvioScrapersSnapshot: List<NuvioScraperSpec> = emptyList()

    @Volatile
    var onNuvioScrapersAvailable: (() -> Unit)? = null

    private val paginationMutex = Mutex()
    private val nextSkipByCatalog = ConcurrentHashMap<String, Int>()
    private val exhaustedCatalogKeys = ConcurrentHashMap.newKeySet<String>()

    val tmdbClient: TmdbClient = TmdbClient(httpClient) {
        val remote = configLoader.readCachedConfig()
        TmdbCredentials(
            apiKey = remote?.tmdbApiKey?.takeIf { it.isNotBlank() } ?: com.snv.ottplayer.BuildConfig.TMDB_API_KEY,
            readToken = remote?.tmdbReadToken?.takeIf { it.isNotBlank() } ?: com.snv.ottplayer.BuildConfig.TMDB_READ_TOKEN,
        )
    }

    fun getCachedCatalog(): List<UnifiedMedia> = cachedCatalog

    fun getMediaById(id: String): UnifiedMedia? = catalogById[id]

    private val enrichedAnimeHeroIds = ConcurrentHashMap.newKeySet<String>()

    fun putMediaIfAbsent(media: UnifiedMedia) {
        if (media.id.isNotBlank()) {
            catalogById.putIfAbsent(media.id, media)
        }
    }

    suspend fun enrichAnimeHeroLogos() = withContext(Dispatchers.IO) {
        if (!tmdbClient.isEnabled()) return@withContext
        val targets = cachedCatalog
            .asSequence()
            .filter { it.type == MediaType.ANIME && (it.logoUrl.isBlank() || it.backdrop.isBlank()) }
            .sortedWith(compareByDescending<UnifiedMedia> { it.isTrending }.thenByDescending { it.rating })
            .filter { enrichedAnimeHeroIds.add(it.id) }
            .take(6)
            .toList()
        if (targets.isEmpty()) return@withContext

        val enrichedList = withTimeoutOrNull(4_500L) {
            coroutineScope {
                targets.map { item ->
                    async {
                        runCatching { tmdbClient.enrichMediaDetails(item) }.getOrNull()
                    }
                }.awaitAll().filterNotNull()
            }
        }.orEmpty()
        if (enrichedList.isEmpty()) return@withContext

        val byId = enrichedList.associateBy { it.id }
        var changed = false
        val updatedCatalog = cachedCatalog.map { existing ->
            val upd = byId[existing.id] ?: return@map existing
            val merged = existing.copy(
                tmdbId = upd.tmdbId ?: existing.tmdbId,
                imdbId = upd.imdbId ?: existing.imdbId,
                logoUrl = upd.logoUrl.ifBlank { existing.logoUrl },
                backdrop = upd.backdrop.ifBlank { existing.backdrop },
                synopsis = existing.synopsis.ifBlank { upd.synopsis },
                rating = if (upd.rating > 0.0) upd.rating else existing.rating,
                runtimeMinutes = if (upd.runtimeMinutes > 0) upd.runtimeMinutes else existing.runtimeMinutes,
                certification = existing.certification.ifBlank { upd.certification },
                genres = existing.genres.ifEmpty { upd.genres },
            )
            if (merged != existing) {
                catalogById[merged.id] = merged
                changed = true
            }
            merged
        }
        if (changed) {
            cachedCatalog = updatedCatalog
            _catalogUpdates.value = updatedCatalog
        }
    }

    private fun mergeRepositoriesByNormalizedUrl(rawRepos: List<OttRepositorySpec>): List<OttRepositorySpec> {
        val grouped = LinkedHashMap<String, MutableList<OttRepositorySpec>>()
        rawRepos.forEach { repo ->
            val key = RemotePlaylistConfigParser.normalizeOttUrl(repo.url).trim().trimEnd('/')
            if (key.isNotEmpty()) {
                grouped.getOrPut(key) { mutableListOf() }.add(repo)
            }
        }
        return grouped.values.map { group ->
            if (group.size == 1) {
                group.first()
            } else {
                // Prefer VOD/stream role metadata when a manifest URL appears as both `stream` and `tv`
                // so VOD stream endpoints never get dropped or marked tv-only while TV catalogs still load.
                val preferredVod = group
                    .filterNot {
                        val t = it.type.trim().lowercase(Locale.US)
                        t == "tv" || t == "live" || t == "subtitles" || t == "subtitle"
                    }
                    .minByOrNull { it.priority }
                val primary = preferredVod ?: group.minBy { it.priority }
                val minPriority = group.minOf { it.priority }
                val mergedHeaders = LinkedHashMap<String, String>()
                group.forEach { mergedHeaders.putAll(it.headers) }
                primary.copy(
                    priority = minPriority,
                    headers = mergedHeaders,
                )
            }
        }.sortedWith(compareBy<OttRepositorySpec>({ it.priority }, { it.name.lowercase(Locale.US) }))
    }

    private fun applyConfigFingerprintChangeIfNeeded(newFingerprint: String): Boolean {
        val cleanNew = newFingerprint.trim()
        if (cleanNew.isEmpty()) return false
        val prev = activeConfigFingerprint
        activeConfigFingerprint = cleanNew
        if (prev.isNotBlank() && prev != cleanNew) {
            resolvedStreamsCache.clear()
            searchResultsCache.clear()
            exhaustedCatalogKeys.clear()
            nextSkipByCatalog.clear()
            dynamicCatalogService.invalidateCache()
            lastLoadedAtMs = 0L
            _configVersion.value = _configVersion.value + 1L
            return true
        }
        return false
    }

    fun findMediaByIdOrTitle(mediaId: String, title: String? = null): UnifiedMedia? {
        catalogById[mediaId]?.let { return it }
        val cleanTitle = title?.trim().orEmpty()
        if (cleanTitle.isEmpty()) return null
        val targetNorm = DeduplicationMerger.normalizeTitle(cleanTitle)
        return cachedCatalog.firstOrNull { item ->
            DeduplicationMerger.normalizeTitle(item.title) == targetNorm ||
                item.title.equals(cleanTitle, ignoreCase = true)
        }
    }

    /**
     * Recovers playable deferred/direct sources for Continue Watching items whose catalog entry
     * was evicted from the 1,200-item disk cache, came from remote search, or belongs to a
     * series whose episodes weren't hydrated yet after app restart.
     */
    suspend fun recoverSourcesForPlayback(
        mediaId: String,
        episodeId: String?,
        title: String,
        imdbId: String?,
        tmdbId: String?,
        mediaType: MediaType,
        storedSources: List<MediaSource>,
    ): List<MediaSource> = withContext(Dispatchers.IO) {
        var resolvedMedia = findMediaByIdOrTitle(mediaId, title)
        val isEpisodic = mediaType == MediaType.SERIES ||
            mediaType == MediaType.ANIME ||
            (resolvedMedia != null && OttFeedParser.isEpisodicMedia(resolvedMedia)) ||
            !episodeId.isNullOrBlank()
        val parsedSeasonEp = episodeId?.let { OttWatchProgressStore.extractSeasonEpisode(it) }
            ?.takeIf { it.first > 0 && it.second > 0 }
            ?: (if (isEpisodic) 1 to 1 else 0 to 0)

        if (resolvedMedia != null) {
            if (resolvedMedia.imdbId.isNullOrBlank() || (isEpisodic && resolvedMedia.episodes.isEmpty())) {
                resolvedMedia = enrichMediaDetailsIfNeeded(resolvedMedia.id) ?: resolvedMedia
            }
            if (isEpisodic && parsedSeasonEp.first > 0 &&
                resolvedMedia.episodes.none { it.season == parsedSeasonEp.first && it.episode == parsedSeasonEp.second }
            ) {
                resolvedMedia = loadSeasonEpisodesIfNeeded(resolvedMedia.id, parsedSeasonEp.first) ?: resolvedMedia
            }
        }
        val fromCatalog = resolvedMedia?.sourcesForEpisode(episodeId).orEmpty()
        val usableStored = storedSources.filterNot {
            it.playUrl.contains("series/tmdb%3A1%3A", ignoreCase = true) ||
                it.playUrl.contains("series/tmdb:1:", ignoreCase = true)
        }
        val combinedSeed = (fromCatalog + usableStored).distinctBy { it.playUrl.trim() }
        val nuvioAlreadyAttached = combinedSeed.any { it.playUrl.startsWith("nuvio://", ignoreCase = true) }
        val missingEndpointCount = stremioStreamBases.count { ep ->
            combinedSeed.none { src -> src.playUrl.startsWith(ep.baseUrl, ignoreCase = true) }
        }
        if (combinedSeed.isNotEmpty() &&
            (nuvioScrapersSnapshot.isEmpty() || nuvioAlreadyAttached) &&
            missingEndpointCount == 0
        ) {
            return@withContext combinedSeed
        }

        var imdbClean = DeduplicationMerger.normalizeImdbId(imdbId ?: resolvedMedia?.imdbId)
        var tmdbClean = DeduplicationMerger.normalizeTmdbId(tmdbId ?: resolvedMedia?.tmdbId)
        if (imdbClean == null && tmdbClean != null && tmdbClient.isEnabled()) {
            val seed = resolvedMedia ?: UnifiedMedia(
                id = mediaId.ifBlank { "tmdb_$tmdbClean" },
                title = title,
                tmdbId = tmdbClean,
                type = if (isEpisodic) MediaType.SERIES else mediaType,
            )
            imdbClean = withTimeoutOrNull(4_500L) {
                DeduplicationMerger.normalizeImdbId(tmdbClient.enrichMediaDetails(seed).imdbId)
            }
        }
        if (imdbClean == null && tmdbClean == null && title.isNotBlank() && tmdbClient.isEnabled()) {
            val hit = withTimeoutOrNull(4_000L) {
                tmdbClient.searchMulti(title.trim(), limit = 5)
                    .firstOrNull { cand ->
                        !isEpisodic || cand.type == MediaType.SERIES || cand.type == MediaType.ANIME || cand.type == MediaType.KIDS
                    }
            }
            if (hit != null) {
                tmdbClean = DeduplicationMerger.normalizeTmdbId(hit.tmdbId)
                imdbClean = DeduplicationMerger.normalizeImdbId(hit.imdbId)
                if (imdbClean == null && tmdbClean != null) {
                    imdbClean = withTimeoutOrNull(4_000L) {
                        DeduplicationMerger.normalizeImdbId(tmdbClient.enrichMediaDetails(hit).imdbId)
                    }
                }
            }
        }
        if (imdbClean != null || tmdbClean != null) {
            val stremioType = if (isEpisodic) "series" else "movie"
            val effectiveType = resolvedMedia?.type ?: mediaType
            val isIndianSerial = OttFeedParser.isIndianSerialMedia(
                title = resolvedMedia?.title ?: title,
                originCountry = resolvedMedia?.originCountry.orEmpty(),
                originalLanguage = resolvedMedia?.originalLanguage.orEmpty(),
                collections = resolvedMedia?.collections.orEmpty(),
                genres = resolvedMedia?.genres.orEmpty(),
            )
            val routedEndpoints = OttFeedParser.prioritizeStreamEndpointsForMedia(
                endpoints = stremioStreamBases,
                mediaType = effectiveType,
                isIndianSerial = isIndianSerial,
            )

            val synthesized = buildList {
                if (nuvioScrapersSnapshot.isNotEmpty()) {
                    add(
                        MediaSource(
                            providerName = "Nuvio Multi-Provider",
                            playUrl = OttFeedParser.buildNuvioResolveUri(
                                tmdbId = tmdbClean,
                                imdbId = imdbClean,
                                stremioType = stremioType,
                                isAnime = effectiveType == MediaType.ANIME || effectiveType == MediaType.KIDS,
                                season = parsedSeasonEp.first,
                                episode = parsedSeasonEp.second,
                                year = resolvedMedia?.year,
                            ),
                            priority = 0,
                            isDirectCdn = true,
                            expectedYear = resolvedMedia?.year,
                        ),
                    )
                }
                val streamId = imdbClean ?: tmdbClean?.let { "tmdb:$it" }
                if (streamId != null) {
                    val baseSeriesId = OttFeedParser.stripEpisodeSuffixFromSeriesId(streamId)
                    val epSuffix = when {
                        !isEpisodic -> ""
                        baseSeriesId.startsWith("kitsu:", ignoreCase = true) -> ":${parsedSeasonEp.second}"
                        else -> ":${parsedSeasonEp.first}:${parsedSeasonEp.second}"
                    }
                    val encodedStreamId = OttFeedParser.encodeStremioPathSegment("$baseSeriesId$epSuffix")
                    routedEndpoints
                        .filter { it.matchesQuery(stremioType, baseSeriesId) }
                        .forEachIndexed { idx, ep ->
                            val routedPriority = if (OttFeedParser.isBackupEndpoint(ep)) 95 + idx else idx + 1
                            add(
                                MediaSource(
                                    providerName = ep.name,
                                    playUrl = ep.buildResourceUrl("stream/$stremioType/$encodedStreamId.json"),
                                    priority = routedPriority,
                                    headers = ep.headers,
                                    expectedYear = resolvedMedia?.year,
                                ),
                            )
                        }
                }
            }
            val merged = (combinedSeed + synthesized).distinctBy { it.playUrl.trim() }
            if (merged.isNotEmpty()) return@withContext merged
        }
        if (combinedSeed.isNotEmpty()) return@withContext combinedSeed

        val cleanTitle = title.trim()
        if (cleanTitle.length >= 2) {
            val searchHits = searchRemoteCatalogs(cleanTitle)
            val normTarget = DeduplicationMerger.normalizeTitle(cleanTitle)
            val bestHit = searchHits.firstOrNull { DeduplicationMerger.normalizeTitle(it.title) == normTarget }
                ?: searchHits.firstOrNull()
            if (bestHit != null) {
                val detailed = if (isEpisodic && bestHit.episodes.isEmpty()) {
                    enrichMediaDetailsIfNeeded(bestHit.id) ?: bestHit
                } else {
                    bestHit
                }
                val foundSources = detailed.sourcesForEpisode(episodeId)
                if (foundSources.isNotEmpty()) return@withContext foundSources
            }
        }
        emptyList()
    }

    suspend fun fetchExternalSubtitlesForMedia(
        mediaId: String,
        mediaType: MediaType,
        imdbId: String? = null,
        season: Int? = null,
        episode: Int? = null,
    ): List<ExternalSubtitleSpec> = withContext(Dispatchers.IO) {
        val media = catalogById[mediaId]
        val imdbClean = DeduplicationMerger.normalizeImdbId(imdbId ?: media?.imdbId)
        val tmdbClean = DeduplicationMerger.normalizeTmdbId(media?.tmdbId)
        val rawExternal = media?.externalId?.takeIf { it.isNotBlank() }?.let { OttFeedParser.stripEpisodeSuffixFromSeriesId(it) }
        val baseId = imdbClean ?: tmdbClean?.let { "tmdb:$it" } ?: rawExternal ?: return@withContext emptyList()
        val isEpisodic = (media != null && OttFeedParser.isEpisodicMedia(media)) ||
            (media == null && (mediaType == MediaType.SERIES || mediaType == MediaType.ANIME)) ||
            (season ?: 0) > 0 || (episode ?: 0) > 0
        val stremioType = if (isEpisodic) "series" else "movie"
        val epId = when {
            !isEpisodic -> baseId
            baseId.startsWith("kitsu:", ignoreCase = true) -> "$baseId:${(episode ?: 1).coerceAtLeast(1)}"
            else -> "$baseId:${(season ?: 1).coerceAtLeast(1)}:${(episode ?: 1).coerceAtLeast(1)}"
        }
        val encodedId = OttFeedParser.encodeStremioPathSegment(epId)
        val endpoints = stremioSubtitleBases
            .ifEmpty {
                if (imdbClean != null) {
                    listOf(
                        OttStremioEndpointSpec(
                            name = "OpenSubtitles v3",
                            baseUrl = "https://opensubtitles-v3.strem.io",
                            priority = 12,
                            supportedTypes = listOf("movie", "series"),
                            idPrefixes = listOf("tt"),
                        ),
                    )
                } else {
                    emptyList()
                }
            }
            .filter { it.matchesQuery(stremioType, baseId) }
        if (endpoints.isEmpty()) return@withContext emptyList()

        withTimeoutOrNull(2_800L) {
            coroutineScope {
                endpoints.take(3).map { ep ->
                    async {
                        val subUrl = ep.buildResourceUrl("subtitles/$stremioType/$encodedId.json")
                        val body = executeHttpGetText(subUrl, ep.headers) ?: return@async emptyList()
                        OttFeedParser.parseStremioSubtitlesResponse(body)
                    }
                }.awaitAll().flatten()
            }
        }
            .orEmpty()
            .distinctBy { it.url.trim() }
            .sortedBy { sub ->
                when {
                    sub.language.equals("hi", ignoreCase = true) || sub.name.contains("hindi", ignoreCase = true) -> 0
                    sub.language.equals("en", ignoreCase = true) || sub.name.contains("english", ignoreCase = true) -> 1
                    else -> 2
                }
            }
    }

    fun getNuvioScrapers(): List<NuvioScraperSpec> = nuvioScrapersSnapshot

    fun cacheResolvedStreams(key: String, streams: List<ResolvedMediaStream>) {
        resolvedStreamsCache[key] = TimedResolvedStreams(
            streams = streams,
            cachedAtMs = System.currentTimeMillis(),
        )
    }

    fun getCachedResolvedStreams(key: String): List<ResolvedMediaStream>? {
        val entry = resolvedStreamsCache[key] ?: return null
        if (System.currentTimeMillis() - entry.cachedAtMs > RESOLVED_STREAM_TTL_MS) {
            resolvedStreamsCache.remove(key)
            return null
        }
        return entry.streams
    }

    fun invalidateResolvedStreams(key: String) {
        resolvedStreamsCache.remove(key)
    }

    suspend fun loadDynamicHomeRows(forceRefresh: Boolean = false): List<DynamicCatalogRow> = withContext(Dispatchers.IO) {
        val useDynamic = configLoader.isDynamicCatalogEnabled()
        val repos = activeReposSnapshot.ifEmpty {
            configLoader.readCachedConfig()?.ottRepositories.orEmpty()
        }
        val primaryRepo = dynamicCatalogService.selectPrimaryManifestRepo(repos)
        val rows = dynamicCatalogService.loadHomeRows(
            primaryRepo = primaryRepo,
            useDynamicCatalog = useDynamic,
            forceRefresh = forceRefresh,
            enrichItems = { items -> enrichWithStremioStreams(items) },
            legacyHardcodedRows = {
                val legacy = tmdbClient.legacyHardcodedRows()
                legacy.map { row -> row.copy(items = enrichWithStremioStreams(row.items)) }
            },
        )
        val allDynamicItems = rows.flatMap { it.items }
        allDynamicItems.forEach { item ->
            catalogById.putIfAbsent(item.id, item)
        }
        rows
    }

    suspend fun loadMergedCatalog(forceRefresh: Boolean = false): OttCatalogLoadOutcome =
        syncMutex.withLock {
            val latestLocalFingerprint = configLoader.readConfigFingerprint()
            val localConfigChanged = !forceRefresh &&
                activeConfigFingerprint.isNotBlank() &&
                latestLocalFingerprint.isNotBlank() &&
                activeConfigFingerprint != latestLocalFingerprint
            if (localConfigChanged) {
                applyConfigFingerprintChangeIfNeeded(latestLocalFingerprint)
            }

            if (!forceRefresh && !localConfigChanged && cachedCatalog.isNotEmpty()) {
                val ageMs = System.currentTimeMillis() - lastLoadedAtMs
                if (!hasSyncedRemoteConfigThisSession || ageMs > CATALOG_STALE_MS) {
                    launchSilentBackgroundRevalidate()
                }
                return@withLock OttCatalogLoadOutcome(
                    items = cachedCatalog,
                    repositoriesConfigured = activeReposSnapshot.size.coerceAtLeast(1),
                    repositoriesSucceeded = activeReposSnapshot.size.coerceAtLeast(1),
                    rawItemCount = cachedCatalog.size,
                )
            }

            withContext(Dispatchers.IO) {
                // Fast disk cache hit (<50ms) so reopening Movies & Series after exit never shows a 5-10s loader
                if (!forceRefresh && !localConfigChanged) {
                    val diskSnap = readDiskCacheSnapshot()
                    val diskConfigMismatch = diskSnap != null &&
                        latestLocalFingerprint.isNotBlank() &&
                        diskSnap.configFingerprint.isNotBlank() &&
                        diskSnap.configFingerprint != latestLocalFingerprint
                    if (diskSnap != null && diskSnap.items.isNotEmpty() && !diskConfigMismatch) {
                        applySnapshotToMemory(diskSnap)
                        val ageMs = System.currentTimeMillis() - diskSnap.savedAtMs
                        val missingCollections = diskSnap.items.none { it.collections.isNotEmpty() }
                        if (!hasSyncedRemoteConfigThisSession || ageMs > CATALOG_STALE_MS || diskSnap.nuvioScrapers.isEmpty() || missingCollections || diskSnap.configFingerprint.isBlank()) {
                            launchSilentBackgroundRevalidate()
                        }
                        return@withContext OttCatalogLoadOutcome(
                            items = diskSnap.items,
                            repositoriesConfigured = diskSnap.activeRepos.size.coerceAtLeast(1),
                            repositoriesSucceeded = diskSnap.activeRepos.size.coerceAtLeast(1),
                            rawItemCount = diskSnap.items.size,
                        )
                    }
                }

                val rawRepos = configLoader.loadOttRepositories(forceRefreshConfig = forceRefresh)
                applyConfigFingerprintChangeIfNeeded(configLoader.readConfigFingerprint())
                hasSyncedRemoteConfigThisSession = true
                // Merge duplicate repository URLs cleanly so shared VOD+TV manifests keep both roles intact
                val repos = mergeRepositoriesByNormalizedUrl(rawRepos)
                if (repos.isEmpty()) {
                    return@withContext OttCatalogLoadOutcome(
                        items = emptyList(),
                        repositoriesConfigured = 0,
                        repositoriesSucceeded = 0,
                        rawItemCount = 0,
                        errorMessage = "No OTT repositories configured yet. Add entries under ott.repositories in playlist-config.json.",
                    )
                }

                activeReposSnapshot = repos
                nextSkipByCatalog.clear()
                // Stage 1: fast page-1 fetch (~1.5-2.5s) + parallel TMDB trending & core Home collections
                lateinit var perRepoResults: List<RepoFetchResult?>
                var tmdbTrendingItems: List<UnifiedMedia> = emptyList()
                var tmdbCoreItems: List<UnifiedMedia> = emptyList()
                coroutineScope {
                    val repoDeferred = repos.map { repo ->
                        async {
                            withTimeoutOrNull(9_000L) {
                                fetchRepositoryOutcome(repo, fastInitialPass = true)
                            }
                        }
                    }
                    val tmdbDeferred = async {
                        withTimeoutOrNull(5_000L) {
                            tmdbClient.fetchTrendingCatalog(limit = 20)
                        }.orEmpty()
                    }
                    val coreCollectionsDeferred = async {
                        withTimeoutOrNull(5_000L) {
                            tmdbClient.fetchCoreHomeCollections()
                        }.orEmpty()
                    }
                    perRepoResults = repoDeferred.awaitAll()
                    tmdbTrendingItems = tmdbDeferred.await()
                    tmdbCoreItems = coreCollectionsDeferred.await()
                }

                val rawItems = mutableListOf<UnifiedMedia>()
                val discoveredStreamBases = mutableListOf<OttStremioEndpointSpec>()
                val discoveredMetaBases = mutableListOf<OttStremioEndpointSpec>()
                val discoveredSubtitleBases = mutableListOf<OttStremioEndpointSpec>()
                val discoveredSearchCatalogs = mutableListOf<OttCatalogFetchSpec>()
                val discoveredPageCatalogs = mutableListOf<OttCatalogFetchSpec>()
                val discoveredNuvioScrapers = mutableListOf<NuvioScraperSpec>()
                var successCount = 0
                var detectedCloudStreamBinaryRepo = false
                perRepoResults.forEach { result ->
                    if (result != null) {
                        successCount++
                        rawItems.addAll(result.items)
                        result.streamBase?.let(discoveredStreamBases::add)
                        result.metaBase?.let(discoveredMetaBases::add)
                        result.subtitleBase?.let(discoveredSubtitleBases::add)
                        discoveredSearchCatalogs.addAll(result.searchableCatalogs)
                        discoveredPageCatalogs.addAll(result.paginatableCatalogs)
                        discoveredNuvioScrapers.addAll(result.nuvioScrapers)
                        if (result.isCloudStreamBinaryRepo) {
                            detectedCloudStreamBinaryRepo = true
                        }
                    }
                }
                stremioStreamBases = discoveredStreamBases.distinctBy { it.baseUrl to it.querySuffix }
                stremioMetaBases = discoveredMetaBases.distinctBy { it.baseUrl to it.querySuffix }
                stremioSubtitleBases = discoveredSubtitleBases.distinctBy { it.baseUrl to it.querySuffix }
                searchableCatalogs = discoveredSearchCatalogs.distinctBy { it.uniqueKey }
                paginatableCatalogs = discoveredPageCatalogs.distinctBy { it.uniqueKey }
                nuvioScrapersSnapshot = discoveredNuvioScrapers.distinctBy { it.id.lowercase(Locale.US) }
                if (nuvioScrapersSnapshot.isNotEmpty()) {
                    onNuvioScrapersAvailable?.invoke()
                }
                exhaustedCatalogKeys.clear()

                val enrichedItems = enrichWithStremioStreams(rawItems + tmdbTrendingItems + tmdbCoreItems)
                val merged = DeduplicationMerger.merge(enrichedItems)
                if (merged.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    lastLoadedAtMs = now
                    cachedCatalog = merged
                    catalogById.clear()
                    merged.forEach { catalogById[it.id] = it }
                    _catalogUpdates.value = merged
                    writeDiskCacheSnapshot(now)
                    // Stage 2: silently hydrate deeper pages & remaining Indian Live TV catalogs in background
                    launchSilentStage2Hydration(repos)
                }

                OttCatalogLoadOutcome(
                    items = merged,
                    repositoriesConfigured = repos.size,
                    repositoriesSucceeded = successCount,
                    rawItemCount = enrichedItems.size,
                    errorMessage = when {
                        merged.isNotEmpty() -> null
                        detectedCloudStreamBinaryRepo ->
                            "CloudStream (.cs3) plugin repos require the CloudStream app runtime. Replace them in ott.repositories with JSON, Stremio HTTP, or VOD M3U catalog URLs."
                        successCount == 0 ->
                            "Unable to reach OTT repositories. Check your connection and try again."
                        else ->
                            "No playable movies or series were returned by the configured repositories."
                    },
                )
            }
        }

    private fun launchSilentStage2Hydration(repos: List<OttRepositorySpec>) {
        backgroundJob?.cancel()
        backgroundJob = repoScope.launch {
            runCatching {
                lateinit var fullResults: List<RepoFetchResult?>
                var extendedPair: Pair<List<UnifiedMedia>, Map<String, String>> = emptyList<UnifiedMedia>() to emptyMap()
                coroutineScope {
                    val repoDeferred = repos.map { repo ->
                        async {
                            withTimeoutOrNull(22_000L) {
                                fetchRepositoryOutcome(repo, fastInitialPass = false)
                            }
                        }
                    }
                    val extendedDeferred = async {
                        withTimeoutOrNull(8_500L) {
                            tmdbClient.fetchExtendedHomeCollections()
                        } ?: (emptyList<UnifiedMedia>() to emptyMap())
                    }
                    fullResults = repoDeferred.awaitAll()
                    extendedPair = extendedDeferred.await()
                }
                if (extendedPair.second.isNotEmpty()) {
                    _providerLogos.value = extendedPair.second
                }
                val newRaw = fullResults.filterNotNull().flatMap { it.items } + extendedPair.first
                if (newRaw.isNotEmpty()) {
                    val enrichedNew = enrichWithStremioStreams(newRaw)
                    val merged = DeduplicationMerger.merge(cachedCatalog + enrichedNew)
                    if (merged.size >= cachedCatalog.size) {
                        val now = System.currentTimeMillis()
                        lastLoadedAtMs = now
                        val preserved = merged.map { item ->
                            val existing = catalogById[item.id]
                            if (existing != null) {
                                item.copy(
                                    episodes = if (item.episodes.isEmpty() && existing.episodes.isNotEmpty()) existing.episodes else item.episodes,
                                    tmdbId = item.tmdbId ?: existing.tmdbId,
                                    imdbId = item.imdbId ?: existing.imdbId,
                                    collections = (item.collections + existing.collections).distinct(),
                                    logoUrl = item.logoUrl.ifBlank { existing.logoUrl },
                                    tagline = item.tagline.ifBlank { existing.tagline },
                                    certification = item.certification.ifBlank { existing.certification },
                                    director = item.director.ifBlank { existing.director },
                                    writers = if (item.writers.isEmpty()) existing.writers else item.writers,
                                    productionCompanies = if (item.productionCompanies.isEmpty()) existing.productionCompanies else item.productionCompanies,
                                    productionLogos = if (item.productionLogos.isEmpty()) existing.productionLogos else item.productionLogos,
                                    originCountry = item.originCountry.ifBlank { existing.originCountry },
                                    originalLanguage = item.originalLanguage.ifBlank { existing.originalLanguage },
                                    releaseStatus = item.releaseStatus.ifBlank { existing.releaseStatus },
                                    relatedIds = if (item.relatedIds.isEmpty()) existing.relatedIds else item.relatedIds,
                                    castMembers = item.castMembers.ifEmpty { existing.castMembers },
                                    cast = item.cast.ifEmpty { existing.cast },
                                )
                            } else {
                                item
                            }
                        }
                        cachedCatalog = preserved
                        preserved.forEach { catalogById[it.id] = it }
                        _catalogUpdates.value = preserved
                        writeDiskCacheSnapshot(now)
                    }
                }
            }
        }
    }

    private fun launchSilentBackgroundRevalidate() {
        if (backgroundJob?.isActive == true) return
        backgroundJob = repoScope.launch {
            runCatching {
                val rawRepos = configLoader.loadOttRepositories(forceRefreshConfig = true)
                val repos = mergeRepositoriesByNormalizedUrl(rawRepos)
                val configChanged = applyConfigFingerprintChangeIfNeeded(configLoader.readConfigFingerprint())
                hasSyncedRemoteConfigThisSession = true
                if (repos.isEmpty()) return@runCatching
                if (configChanged) {
                    activeReposSnapshot = repos
                }
                lateinit var results: List<RepoFetchResult?>
                var tmdbTrending: List<UnifiedMedia> = emptyList()
                var tmdbCore: List<UnifiedMedia> = emptyList()
                var tmdbExtended: Pair<List<UnifiedMedia>, Map<String, String>> = emptyList<UnifiedMedia>() to emptyMap()
                coroutineScope {
                    val repoDef = repos.map { repo ->
                        async {
                            withTimeoutOrNull(22_000L) {
                                fetchRepositoryOutcome(repo, fastInitialPass = false)
                            }
                        }
                    }
                    val trendDef = async { withTimeoutOrNull(5_000L) { tmdbClient.fetchTrendingCatalog(limit = 20) }.orEmpty() }
                    val coreDef = async { withTimeoutOrNull(5_000L) { tmdbClient.fetchCoreHomeCollections() }.orEmpty() }
                    val extDef = async {
                        withTimeoutOrNull(8_500L) { tmdbClient.fetchExtendedHomeCollections() }
                            ?: (emptyList<UnifiedMedia>() to emptyMap())
                    }
                    results = repoDef.awaitAll()
                    tmdbTrending = trendDef.await()
                    tmdbCore = coreDef.await()
                    tmdbExtended = extDef.await()
                }
                if (tmdbExtended.second.isNotEmpty()) {
                    _providerLogos.value = tmdbExtended.second
                }
                val valid = results.filterNotNull()
                if (valid.isEmpty() && tmdbCore.isEmpty() && tmdbExtended.first.isEmpty()) return@runCatching
                if (valid.isNotEmpty()) {
                    stremioStreamBases = valid.mapNotNull { it.streamBase }.distinctBy { it.baseUrl to it.querySuffix }
                    stremioMetaBases = valid.mapNotNull { it.metaBase }.distinctBy { it.baseUrl to it.querySuffix }
                    stremioSubtitleBases = valid.mapNotNull { it.subtitleBase }.distinctBy { it.baseUrl to it.querySuffix }
                    searchableCatalogs = valid.flatMap { it.searchableCatalogs }.distinctBy { it.uniqueKey }
                    paginatableCatalogs = valid.flatMap { it.paginatableCatalogs }.distinctBy { it.uniqueKey }
                    nuvioScrapersSnapshot = valid.flatMap { it.nuvioScrapers }.distinctBy { it.id.lowercase(Locale.US) }
                    if (nuvioScrapersSnapshot.isNotEmpty()) {
                        onNuvioScrapersAvailable?.invoke()
                    }
                }
                activeReposSnapshot = repos
                val enriched = enrichWithStremioStreams(valid.flatMap { it.items } + tmdbTrending + tmdbCore + tmdbExtended.first)
                val merged = DeduplicationMerger.merge(enriched)
                if (merged.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    lastLoadedAtMs = now
                    cachedCatalog = merged
                    catalogById.clear()
                    merged.forEach { catalogById[it.id] = it }
                    _catalogUpdates.value = merged
                    writeDiskCacheSnapshot(now)
                }
            }
        }
    }

    private fun readDiskCacheSnapshot(): OttDiskCacheSnapshot? = runCatching {
        val file = File(appContext.filesDir, DISK_CACHE_FILE)
        if (!file.exists() || file.length() <= 0L) return null
        diskJson.decodeFromString(OttDiskCacheSnapshot.serializer(), file.readText(Charsets.UTF_8))
    }.getOrNull()

    private fun writeDiskCacheSnapshot(savedAtMs: Long) {
        runCatching {
            val snap = OttDiskCacheSnapshot(
                savedAtMs = savedAtMs,
                items = cachedCatalog.take(1_200),
                streamBases = stremioStreamBases,
                metaBases = stremioMetaBases,
                subtitleBases = stremioSubtitleBases,
                searchableCatalogs = searchableCatalogs,
                paginatableCatalogs = paginatableCatalogs,
                activeRepos = activeReposSnapshot,
                nextSkipByCatalog = HashMap(nextSkipByCatalog),
                nuvioScrapers = nuvioScrapersSnapshot,
                providerLogos = _providerLogos.value,
                configFingerprint = activeConfigFingerprint,
            )
            val file = File(appContext.filesDir, DISK_CACHE_FILE)
            file.writeText(diskJson.encodeToString(OttDiskCacheSnapshot.serializer(), snap), Charsets.UTF_8)
        }
    }

    private fun applySnapshotToMemory(snap: OttDiskCacheSnapshot) {
        lastLoadedAtMs = snap.savedAtMs
        if (snap.configFingerprint.isNotBlank()) {
            activeConfigFingerprint = snap.configFingerprint
        }
        cachedCatalog = snap.items
        catalogById.clear()
        snap.items.forEach { catalogById[it.id] = it }
        if (snap.streamBases.isNotEmpty()) stremioStreamBases = snap.streamBases
        if (snap.metaBases.isNotEmpty()) stremioMetaBases = snap.metaBases
        if (snap.subtitleBases.isNotEmpty()) stremioSubtitleBases = snap.subtitleBases
        if (snap.searchableCatalogs.isNotEmpty()) searchableCatalogs = snap.searchableCatalogs
        if (snap.paginatableCatalogs.isNotEmpty()) paginatableCatalogs = snap.paginatableCatalogs
        if (snap.activeRepos.isNotEmpty()) activeReposSnapshot = snap.activeRepos
        if (snap.nuvioScrapers.isNotEmpty()) {
            nuvioScrapersSnapshot = snap.nuvioScrapers
            onNuvioScrapersAvailable?.invoke()
        }
        if (snap.nextSkipByCatalog.isNotEmpty()) {
            nextSkipByCatalog.clear()
            nextSkipByCatalog.putAll(snap.nextSkipByCatalog)
        }
        if (snap.providerLogos.isNotEmpty()) {
            _providerLogos.value = snap.providerLogos
        }
        _catalogUpdates.value = snap.items
    }

    /**
     * Lazy on-demand Stremio `/meta/{type}/{id}.json` + TMDB v3 enrichment when opening Series/Movie/Anime detail:
     * runs Stremio `/meta` (for episode lists & IMDb bridging) and TMDB `credits,images,recommendations`
     * IN PARALLEL so Cast photos, Crew, Production, Details table, Marquee logo, and Episodes populate reliably.
     */
    suspend fun enrichMediaDetailsIfNeeded(mediaId: String): UnifiedMedia? = withContext(Dispatchers.IO) {
        val initial = catalogById[mediaId] ?: return@withContext null
        val imdbLookup = DeduplicationMerger.normalizeImdbId(initial.imdbId)
        val isKitsuItem = initial.externalId?.startsWith("kitsu:", ignoreCase = true) == true
        val needsEpisodes = initial.type == MediaType.SERIES || initial.type == MediaType.ANIME || initial.type == MediaType.KIDS
        val shouldFetchStremioMeta = (imdbLookup != null || !initial.externalId.isNullOrBlank()) &&
            ((needsEpisodes && initial.episodes.isEmpty()) || initial.synopsis.isBlank() || (isKitsuItem && imdbLookup == null))
        val needsTmdbPolish = initial.type != MediaType.LIVE_TV &&
            (initial.castMembers.isEmpty() ||
                initial.director.isBlank() ||
                initial.releaseStatus.isBlank() ||
                initial.logoUrl.isBlank() ||
                initial.imdbId.isNullOrBlank() ||
                initial.tmdbId.isNullOrBlank())

        var stremioUpdated: UnifiedMedia? = null
        var tmdbUpdated: UnifiedMedia? = null

        suspend fun fetchStremioMeta(): UnifiedMedia? {
            if (!shouldFetchStremioMeta) return null
            return withTimeoutOrNull(7_500L) {
                val stremioType = when {
                    isKitsuItem -> "anime"
                    needsEpisodes -> "series"
                    else -> "movie"
                }
                val encodedExt = initial.externalId?.takeIf { it.isNotBlank() }?.let { OttFeedParser.encodeStremioPathSegment(it) }
                val encodedImdb = imdbLookup?.let { OttFeedParser.encodeStremioPathSegment(it) }

                val candidateEndpoints = stremioMetaBases.toMutableList()
                if (isKitsuItem && candidateEndpoints.none { it.baseUrl.contains("anime-kitsu", ignoreCase = true) }) {
                    candidateEndpoints.add(
                        0,
                        OttStremioEndpointSpec(
                            name = "Anime Kitsu",
                            baseUrl = "https://anime-kitsu.strem.fun",
                            priority = 1,
                            headers = emptyMap(),
                        ),
                    )
                }
                if (imdbLookup != null && candidateEndpoints.none { it.baseUrl.contains("v3-cinemeta.strem.io", ignoreCase = true) }) {
                    candidateEndpoints.add(
                        OttStremioEndpointSpec(
                            name = "Cinemeta",
                            baseUrl = "https://v3-cinemeta.strem.io",
                            priority = 99,
                            headers = emptyMap(),
                        ),
                    )
                }

                val isIndianSerial = OttFeedParser.isIndianSerialMedia(
                    title = initial.title,
                    originCountry = initial.originCountry,
                    originalLanguage = initial.originalLanguage,
                    collections = initial.collections,
                    genres = initial.genres,
                )
                val routedStreamBases = OttFeedParser.prioritizeStreamEndpointsForMedia(
                    endpoints = stremioStreamBases,
                    mediaType = initial.type,
                    isIndianSerial = isIndianSerial,
                )
                var best: UnifiedMedia? = null
                for (metaEndpoint in candidateEndpoints) {
                    val isCinemeta = metaEndpoint.baseUrl.contains("v3-cinemeta.strem.io", ignoreCase = true)
                    val idToFetch = if (isCinemeta) encodedImdb else (encodedExt ?: encodedImdb)
                    val rawLookup = if (isCinemeta) imdbLookup else (initial.externalId?.takeIf { it.isNotBlank() } ?: imdbLookup)
                    if (idToFetch.isNullOrBlank() || rawLookup.isNullOrBlank()) continue
                    val targetType = if (isCinemeta && stremioType == "anime") "series" else stremioType
                    if (!metaEndpoint.matchesQuery(targetType, rawLookup)) continue
                    val metaUrl = metaEndpoint.buildResourceUrl("meta/$targetType/$idToFetch.json")
                    val metaBody = executeHttpGetText(metaUrl, metaEndpoint.headers)
                        ?: continue
                    val parsed = OttFeedParser.parseStremioMetaOverlayWithEndpoints(
                        rawJson = metaBody,
                        baseMedia = initial,
                        streamEndpoints = routedStreamBases,
                        includeNuvioSources = nuvioScrapersSnapshot.isNotEmpty(),
                    )
                    if (parsed != null && (!needsEpisodes || parsed.episodes.isNotEmpty() || parsed.synopsis.isNotBlank() || !parsed.imdbId.isNullOrBlank())) {
                        best = parsed
                        if (!needsEpisodes || parsed.episodes.isNotEmpty()) break
                    }
                }
                best
            }
        }

        if (isKitsuItem && imdbLookup == null) {
            // For Kitsu anime without IMDb ID, resolve Kitsu metadata first so tt0388629 (e.g. 1999 One Piece)
            // maps accurately in TMDB instead of colliding with 2023 Live Action
            stremioUpdated = fetchStremioMeta()
            val tmdbInput = stremioUpdated?.imdbId?.let { initial.copy(imdbId = it) } ?: initial
            if (needsTmdbPolish && tmdbClient.isEnabled()) {
                tmdbUpdated = runCatching {
                    withTimeoutOrNull(10_500L) { tmdbClient.enrichMediaDetails(tmdbInput) }
                }.getOrNull()
            }
        } else {
            val pair = coroutineScope {
                val stremioJob = async { fetchStremioMeta() }
                val tmdbJob = async {
                    if (!needsTmdbPolish || !tmdbClient.isEnabled()) return@async null
                    runCatching {
                        withTimeoutOrNull(10_500L) { tmdbClient.enrichMediaDetails(initial) }
                    }.getOrNull()
                }
                stremioJob.await() to tmdbJob.await()
            }
            stremioUpdated = pair.first
            tmdbUpdated = pair.second
        }

        // Merge Stremio (episodes/IMDb sources) with TMDB (HD art/logo/cast photos/crew/details/recommendations)
        val mergedEpisodes = when {
            stremioUpdated != null && stremioUpdated.episodes.isNotEmpty() -> stremioUpdated.episodes
            tmdbUpdated != null && tmdbUpdated.episodes.isNotEmpty() -> tmdbUpdated.episodes
            else -> initial.episodes
        }
        val combinedBase = (tmdbUpdated ?: stremioUpdated ?: initial).let { base ->
            val srcPool = buildList {
                addAll(initial.sources)
                stremioUpdated?.sources?.let(::addAll)
                tmdbUpdated?.sources?.let(::addAll)
            }.distinctBy { it.playUrl.trim() }.toMutableList()
            base.copy(
                tmdbId = tmdbUpdated?.tmdbId ?: stremioUpdated?.tmdbId ?: initial.tmdbId,
                imdbId = initial.imdbId ?: stremioUpdated?.imdbId ?: tmdbUpdated?.imdbId,
                seasonsMeta = tmdbUpdated?.seasonsMeta?.takeIf { it.isNotEmpty() } ?: initial.seasonsMeta,
                episodes = mergedEpisodes,
                sources = srcPool,
                cast = base.cast.ifEmpty { stremioUpdated?.cast.orEmpty() }.ifEmpty { initial.cast },
            )
        }

        val withEpisodeSources = attachEpisodeSourcesForMedia(combinedBase)
        val finalEnriched = enrichWithStremioStreams(listOf(withEpisodeSources)).firstOrNull() ?: withEpisodeSources
        catalogById[mediaId] = finalEnriched
        cachedCatalog = cachedCatalog.map { if (it.id == mediaId) finalEnriched else it }

        if (tmdbUpdated != null) {
            val recs = tmdbClient.getCachedRecommendations(mediaId)
            if (recs.isNotEmpty()) {
                enrichWithStremioStreams(recs).forEach { rec ->
                    catalogById.putIfAbsent(rec.id, rec)
                }
            }
        }
        catalogById[mediaId] ?: finalEnriched
    }

    /**
     * Lazy on-demand loader when user taps a Season tab/poster on Series/Anime detail.
     * Fetches TMDB episode stills, titles, synopses, and air dates for only that season and
     * wires playable Nuvio/Stremio sources onto every episode cleanly without stalling large shows.
     */
    suspend fun loadSeasonEpisodesIfNeeded(mediaId: String, seasonNumber: Int): UnifiedMedia? = withContext(Dispatchers.IO) {
        val current = catalogById[mediaId] ?: return@withContext null
        val existingForSeason = current.episodes.filter { it.season == seasonNumber }
        val expectedCount = current.seasonsMeta.firstOrNull { it.seasonNumber == seasonNumber }?.episodeCount ?: 0
        val alreadyHydrated = existingForSeason.isNotEmpty() &&
            existingForSeason.any { it.stillUrl.isNotBlank() || it.airDate.isNotBlank() } &&
            (expectedCount <= 0 || existingForSeason.size >= expectedCount)
        if (alreadyHydrated) {
            val baseHydrated = if (current.imdbId.isNullOrBlank() && current.tmdbId != null && tmdbClient.isEnabled()) {
                withTimeoutOrNull(4_500L) { tmdbClient.enrichMediaDetails(current) } ?: current
            } else {
                current
            }
            val missingImdbOnEps = DeduplicationMerger.normalizeImdbId(baseHydrated.imdbId)?.let { imdb ->
                existingForSeason.any { ep -> ep.sources.none { it.playUrl.contains(imdb, ignoreCase = true) } }
            } ?: false
            if (existingForSeason.any { it.sources.isEmpty() } || missingImdbOnEps) {
                val updated = attachEpisodeSourcesForMedia(baseHydrated)
                catalogById[mediaId] = updated
                cachedCatalog = cachedCatalog.map { if (it.id == mediaId) updated else it }
                return@withContext updated
            }
            return@withContext baseHydrated
        }
        val tmdbId = DeduplicationMerger.normalizeTmdbId(current.tmdbId) ?: return@withContext current
        val baseWithImdb = if (current.imdbId.isNullOrBlank() && tmdbClient.isEnabled()) {
            withTimeoutOrNull(4_500L) { tmdbClient.enrichMediaDetails(current) } ?: current
        } else {
            current
        }
        val tmdbEps = withTimeoutOrNull(5_000L) {
            tmdbClient.fetchSeasonEpisodes(tmdbId, seasonNumber)
        }.orEmpty()
        if (tmdbEps.isEmpty()) return@withContext baseWithImdb

        val mergedEpisodes = tmdbClient.mergeSeasonEpisodesWithExisting(baseWithImdb.episodes, tmdbEps, seasonNumber)
        val updated = attachEpisodeSourcesForMedia(baseWithImdb.copy(episodes = mergedEpisodes))
        catalogById[mediaId] = updated
        cachedCatalog = cachedCatalog.map { if (it.id == mediaId) updated else it }
        updated
    }

    private fun attachEpisodeSourcesForMedia(media: UnifiedMedia): UnifiedMedia {
        if (media.episodes.isEmpty()) return media
        val imdbLookup = DeduplicationMerger.normalizeImdbId(media.imdbId)
        val tmdbClean = DeduplicationMerger.normalizeTmdbId(media.tmdbId)
        val rawExternalSeries = media.externalId
            ?.takeIf { it.isNotBlank() }
            ?.let { OttFeedParser.stripEpisodeSuffixFromSeriesId(it) }
        val streamLookupId = imdbLookup
            ?: tmdbClean?.let { "tmdb:$it" }
            ?: rawExternalSeries
        val baseSeriesId = streamLookupId?.let { OttFeedParser.stripEpisodeSuffixFromSeriesId(it) }
        val isAnime = media.type == MediaType.ANIME || media.type == MediaType.KIDS
        val isIndianSerial = OttFeedParser.isIndianSerialMedia(
            title = media.title,
            originCountry = media.originCountry,
            originalLanguage = media.originalLanguage,
            collections = media.collections,
            genres = media.genres,
        )
        val routedStreamBases = OttFeedParser.prioritizeStreamEndpointsForMedia(
            endpoints = stremioStreamBases,
            mediaType = media.type,
            isIndianSerial = isIndianSerial,
        )

        val updatedEps = media.episodes.map { ep ->
            val hasBrokenTmdbOne = ep.sources.any {
                it.playUrl.contains("series/tmdb%3A1%3A", ignoreCase = true) ||
                    it.playUrl.contains("series/tmdb:1:", ignoreCase = true)
            }
            val missingResolvedImdb = imdbLookup != null &&
                ep.sources.none { it.playUrl.contains(imdbLookup, ignoreCase = true) }
            val needsRebuild = ep.sources.isEmpty() || hasBrokenTmdbOne || missingResolvedImdb
            if (!needsRebuild) {
                ep
            } else {
                val built = buildList {
                    if (nuvioScrapersSnapshot.isNotEmpty() && (tmdbClean != null || imdbLookup != null)) {
                        add(
                            MediaSource(
                                providerName = "Nuvio Multi-Provider",
                                playUrl = OttFeedParser.buildNuvioResolveUri(
                                    tmdbId = tmdbClean,
                                    imdbId = imdbLookup,
                                    stremioType = "series",
                                    isAnime = isAnime,
                                    season = ep.season,
                                    episode = ep.episode,
                                    year = media.year,
                                ),
                                priority = 0,
                                isDirectCdn = true,
                                expectedYear = media.year,
                            ),
                        )
                    }
                    if (baseSeriesId != null && routedStreamBases.isNotEmpty()) {
                        val primaryEpStr = if (baseSeriesId.startsWith("kitsu:", ignoreCase = true)) {
                            "$baseSeriesId:${ep.episode}"
                        } else {
                            "$baseSeriesId:${ep.season}:${ep.episode}"
                        }
                        val epKey = OttFeedParser.encodeStremioPathSegment(primaryEpStr)
                        routedStreamBases
                            .filter { it.matchesQuery("series", baseSeriesId) }
                            .forEachIndexed { idx, endpoint ->
                                val routedPrio = if (OttFeedParser.isBackupEndpoint(endpoint)) 95 + idx else idx + 1
                                add(
                                    MediaSource(
                                        providerName = endpoint.name,
                                        playUrl = endpoint.buildResourceUrl("stream/series/$epKey.json"),
                                        priority = routedPrio,
                                        headers = endpoint.headers,
                                        expectedYear = media.year,
                                    ),
                                )
                            }
                    }
                    // Preserve any original addon-specific direct episode ID source when not broken
                    ep.sources
                        .filterNot {
                            it.playUrl.startsWith("nuvio://", ignoreCase = true) ||
                                it.playUrl.contains("series/tmdb%3A1%3A", ignoreCase = true) ||
                                it.playUrl.contains("series/tmdb:1:", ignoreCase = true)
                        }
                        .forEach(::add)
                }.distinctBy { it.playUrl.trim() }.toMutableList()
                ep.copy(sources = built)
            }
        }.toMutableList()
        return media.copy(episodes = updatedEps)
    }

    fun getRecommendedForMedia(media: UnifiedMedia): List<UnifiedMedia> {
        val tmdbRecs = media.relatedIds.mapNotNull { catalogById[it] }
        if (tmdbRecs.isNotEmpty()) return tmdbRecs.take(12)
        return cachedCatalog
            .asSequence()
            .filter { it.id != media.id && (it.type == media.type || it.genres.any { g -> g in media.genres }) }
            .take(10)
            .toList()
    }

    suspend fun discoverCatalogPage(
        category: String,
        countryCode: String,
        genreName: String,
        sortKey: String,
        page: Int,
    ): TmdbProviderCatalogResult = withContext(Dispatchers.IO) {
        val tmdbRes = withTimeoutOrNull(6_000L) {
            tmdbClient.discoverCatalogPage(
                category = category,
                countryCode = countryCode,
                genreName = genreName,
                sortKey = sortKey,
                page = page,
            )
        }
        val enriched = if (tmdbRes != null && tmdbRes.items.isNotEmpty()) {
            enrichWithStremioStreams(tmdbRes.items)
        } else {
            emptyList()
        }
        enriched.forEach { item ->
            val existing = catalogById[item.id]
            if (existing == null) {
                catalogById[item.id] = item
            } else {
                catalogById[item.id] = existing.copy(
                    originCountry = existing.originCountry.ifBlank { item.originCountry },
                    collections = (existing.collections + item.collections).distinct(),
                    sources = if (existing.sources.isNotEmpty()) existing.sources else item.sources,
                )
            }
        }
        TmdbProviderCatalogResult(
            items = enriched,
            totalPages = tmdbRes?.totalPages ?: 1,
            effectiveRegion = tmdbRes?.effectiveRegion ?: countryCode,
        )
    }

    /**
     * Fetches a full paginated platform catalog (Movies or Series, Popular / Top rated / Newest)
     * from TMDB and enriches every item with playable Nuvio + Stremio streams so clicking
     * any poster opens Detail & plays smoothly. Falls back to matching local items if offline.
     */
    suspend fun loadProviderCatalogPage(
        providerKey: String,
        mediaKind: String,
        sortKey: String,
        page: Int,
    ): TmdbProviderCatalogResult = withContext(Dispatchers.IO) {
        val tmdbRes = withTimeoutOrNull(6_000L) {
            tmdbClient.fetchProviderCatalogPage(
                providerKey = providerKey,
                mediaKind = mediaKind,
                sortKey = sortKey,
                page = page,
            )
        }
        val enriched = if (tmdbRes != null && tmdbRes.items.isNotEmpty()) {
            enrichWithStremioStreams(tmdbRes.items)
        } else if (page == 1) {
            // Offline fallback from cached collection items
            cachedCatalog.filter { item ->
                providerKey in item.collections &&
                    if (mediaKind == "tv") {
                        item.type == MediaType.SERIES || item.type == MediaType.ANIME
                    } else {
                        item.type == MediaType.MOVIE || item.type == MediaType.KIDS
                    }
            }
        } else {
            emptyList()
        }
        enriched.forEach { item ->
            val existing = catalogById[item.id]
            if (existing == null) {
                catalogById[item.id] = item
            } else {
                catalogById[item.id] = existing.copy(
                    collections = (existing.collections + item.collections).distinct(),
                    sources = if (existing.sources.isNotEmpty()) existing.sources else item.sources,
                )
            }
        }
        TmdbProviderCatalogResult(
            items = enriched,
            totalPages = tmdbRes?.totalPages ?: 1,
            effectiveRegion = tmdbRes?.effectiveRegion ?: "IN",
        )
    }

    /**
     * Fetches the next pagination wave for Movies, Series, Anime, or Kids catalogs (`skip=...`),
     * enriches new items with stream resolvers, merges them via [DeduplicationMerger], and returns
     * the expanded catalog.
     */
    suspend fun loadMoreCatalogForTypes(targetTypes: Set<MediaType>): List<UnifiedMedia> = paginationMutex.withLock {
        withContext(Dispatchers.IO) {
            val matchingSpecs = paginatableCatalogs.filter { spec ->
                spec.uniqueKey !in exhaustedCatalogKeys &&
                    when {
                        spec.forcedType != null -> spec.forcedType in targetTypes
                        spec.repo.type.contains("anime", true) -> MediaType.ANIME in targetTypes
                        spec.repo.type.contains("kids", true) -> MediaType.KIDS in targetTypes
                        spec.catType.equals("anime", true) -> MediaType.ANIME in targetTypes
                        spec.catType.equals("series", true) -> MediaType.SERIES in targetTypes
                        spec.catType.equals("movie", true) -> MediaType.MOVIE in targetTypes || MediaType.KIDS in targetTypes
                        else -> MediaType.MOVIE in targetTypes || MediaType.SERIES in targetTypes
                    }
            }
            if (matchingSpecs.isEmpty()) return@withContext cachedCatalog

            val perSpecFetched = coroutineScope {
                matchingSpecs.take(4).map { spec ->
                    val defaultSkip = when {
                        spec.baseUrl.contains("kitsu", true) && spec.catId.contains("popular", true) -> 120
                        spec.baseUrl.contains("kitsu", true) -> 60
                        spec.baseUrl.contains("cinemeta", true) && spec.catId.equals("top", true) -> 200
                        spec.baseUrl.contains("cinemeta", true) -> 100
                        else -> spec.pageSize
                    }
                    val startSkip = nextSkipByCatalog[spec.uniqueKey] ?: defaultSkip
                    val nextOffset = startSkip + spec.pageSize
                    nextSkipByCatalog[spec.uniqueKey] = nextOffset + spec.pageSize
                    async {
                        val pages = listOf(startSkip, nextOffset).map { offset ->
                            async {
                                withTimeoutOrNull(9_000L) {
                                    val catUrl = buildPagedCatalogUrl(spec, offset)
                                    val catBody = executeHttpGetText(catUrl, spec.repo.headers)?.trim().orEmpty()
                                    if (catBody.isEmpty()) {
                                        emptyList()
                                    } else {
                                        OttFeedParser.parseJsonCatalog(
                                            rawJson = catBody,
                                            repo = spec.repo,
                                            stremioStreamBaseUrl = if (spec.supportsStreams) spec.baseUrl else null,
                                            allowDeferredSources = true,
                                            forcedType = spec.forcedType,
                                            defaultLiveGroup = spec.defaultLiveGroup,
                                        )
                                    }
                                }.orEmpty()
                            }
                        }.awaitAll().flatten()
                        spec to pages
                    }
                }.awaitAll()
            }
            perSpecFetched.forEach { (spec, itemsForSpec) ->
                if (itemsForSpec.isEmpty()) {
                    exhaustedCatalogKeys.add(spec.uniqueKey)
                }
            }
            val fetched = perSpecFetched.flatMap { it.second }
            if (fetched.isEmpty()) return@withContext cachedCatalog
            val enrichedNew = enrichWithStremioStreams(fetched)
            val merged = DeduplicationMerger.merge(cachedCatalog + enrichedNew)
            cachedCatalog = merged
            merged.forEach { catalogById[it.id] = it }
            writeDiskCacheSnapshot(System.currentTimeMillis())
            merged
        }
    }

    private fun enrichWithStremioStreams(rawItems: List<UnifiedMedia>): List<UnifiedMedia> =
        rawItems.mapNotNull { item ->
            if (item.type == MediaType.UNKNOWN) return@mapNotNull null
            if (item.type == MediaType.LIVE_TV && OttFeedParser.isNonIndianLiveChannel(item.title, item.channelGroup)) {
                return@mapNotNull null
            }
            val imdbLookup = DeduplicationMerger.normalizeImdbId(item.imdbId)
            val tmdbClean = DeduplicationMerger.normalizeTmdbId(item.tmdbId)
            val streamLookupId = imdbLookup
                ?: tmdbClean?.let { "tmdb:$it" }
                ?: item.externalId?.takeIf { it.isNotBlank() }
            val isEpisodicType = OttFeedParser.isEpisodicMedia(item)
            val stremioType = if (isEpisodicType) "series" else "movie"
            val isIndianSerial = OttFeedParser.isIndianSerialMedia(
                title = item.title,
                originCountry = item.originCountry,
                originalLanguage = item.originalLanguage,
                collections = item.collections,
                genres = item.genres,
            )

            val nuvioSources = if (nuvioScrapersSnapshot.isNotEmpty() &&
                item.type != MediaType.LIVE_TV &&
                (tmdbClean != null || imdbLookup != null)
            ) {
                listOf(
                    MediaSource(
                        providerName = "Nuvio Multi-Provider",
                        playUrl = OttFeedParser.buildNuvioResolveUri(
                            tmdbId = tmdbClean,
                            imdbId = imdbLookup,
                            stremioType = stremioType,
                            isAnime = item.type == MediaType.ANIME || item.type == MediaType.KIDS,
                            season = if (isEpisodicType) 1 else 0,
                            episode = if (isEpisodicType) 1 else 0,
                            year = item.year,
                        ),
                        priority = 0,
                        isDirectCdn = true,
                        expectedYear = item.year,
                    ),
                )
            } else {
                emptyList()
            }

            val routedEndpoints = OttFeedParser.prioritizeStreamEndpointsForMedia(
                endpoints = stremioStreamBases,
                mediaType = item.type,
                isIndianSerial = isIndianSerial,
            )
            val stremioSources = if (streamLookupId != null && routedEndpoints.isNotEmpty() && item.type != MediaType.LIVE_TV) {
                val baseSeriesId = OttFeedParser.stripEpisodeSuffixFromSeriesId(streamLookupId)
                val targetLookup = if (isEpisodicType) {
                    if (baseSeriesId.startsWith("kitsu:", ignoreCase = true)) {
                        "$baseSeriesId:1"
                    } else {
                        "$baseSeriesId:1:1"
                    }
                } else {
                    streamLookupId
                }
                val encodedLookupId = OttFeedParser.encodeStremioPathSegment(targetLookup)
                routedEndpoints
                    .filter { it.matchesQuery(stremioType, baseSeriesId) }
                    .mapIndexed { idx, endpoint ->
                        val routedPrio = if (OttFeedParser.isBackupEndpoint(endpoint)) 95 + idx else idx + 1
                        MediaSource(
                            providerName = endpoint.name,
                            playUrl = endpoint.buildResourceUrl("stream/$stremioType/$encodedLookupId.json"),
                            priority = routedPrio,
                            headers = endpoint.headers,
                            expectedYear = item.year,
                        )
                    }
            } else {
                emptyList()
            }

            val extraAll = nuvioSources + stremioSources
            val updatedItem = if (extraAll.isNotEmpty()) {
                val combinedSources = (item.sources + extraAll)
                    .distinctBy { it.playUrl.trim() }
                    .toMutableList()
                item.copy(sources = combinedSources)
            } else {
                item
            }
            if (updatedItem.sources.isNotEmpty() || updatedItem.episodes.isNotEmpty()) {
                updatedItem
            } else {
                null
            }
        }

    private fun buildPagedCatalogUrl(spec: OttCatalogFetchSpec, skip: Int): String {
        val querySuffix = RemotePlaylistConfigParser.splitStremioBaseAndQuery(spec.repo.url).second
        val rawPath = spec.catalogPathOverride
            ?: "${spec.baseUrl}/catalog/${OttFeedParser.encodeStremioPathSegment(spec.catType)}/${OttFeedParser.encodeStremioPathSegment(spec.catId)}.json"
        val pagedPath = if (skip <= 0) {
            rawPath
        } else if (rawPath.endsWith(".json", ignoreCase = true)) {
            rawPath.removeSuffix(".json") + "/skip=$skip.json"
        } else {
            "$rawPath/skip=$skip.json"
        }
        return if (querySuffix.isBlank() || pagedPath.contains('?')) {
            pagedPath
        } else {
            "$pagedPath$querySuffix"
        }
    }

    /**
     * Queries Archive.org / Stremio search-enabled catalogs remotely (including Cinemeta/Kitsu/HdHub)
     * and attaches active Stremio stream resolvers so all search results are immediately playable.
     */
    suspend fun searchRemoteCatalogs(query: String): List<UnifiedMedia> =
        searchRemoteCatalogsProgressive(query) {}

    /**
     * Two-phase ultra-fast remote search:
     * 1) Immediately queries TMDB (`<400ms`) and invokes [onFastResults] so UI renders results right away.
     * 2) Races top 3 fastest Stremio search specs (`cinemeta` movie/series + first addon catalog) under a tight 2.4s cap.
     */
    suspend fun searchRemoteCatalogsProgressive(
        query: String,
        onFastResults: suspend (List<UnifiedMedia>) -> Unit,
    ): List<UnifiedMedia> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()
        val cacheKey = clean.lowercase(Locale.US)
        searchResultsCache[cacheKey]?.let { cached ->
            if (cached.isNotEmpty()) {
                onFastResults(cached)
                return@withContext cached
            }
        }
        val encoded = java.net.URLEncoder.encode(TmdbClient.expandSearchQueries(clean).lastOrNull() ?: clean, "UTF-8").replace("+", "%20")

        val stremioWave = mutableListOf<UnifiedMedia>()
        val tmdbWave = mutableListOf<UnifiedMedia>()

        coroutineScope {
            val defaultCinemetaSpecs = listOf(
                OttCatalogFetchSpec(
                    repo = OttRepositorySpec("cinemeta", "Cinemeta", "https://v3-cinemeta.strem.io/manifest.json"),
                    baseUrl = "https://v3-cinemeta.strem.io",
                    catType = "movie",
                    catId = "top",
                    supportsStreams = false,
                    supportsSkip = true,
                    supportsSearch = true,
                    pageSize = 50,
                    forcedType = null,
                ),
                OttCatalogFetchSpec(
                    repo = OttRepositorySpec("cinemeta", "Cinemeta", "https://v3-cinemeta.strem.io/manifest.json"),
                    baseUrl = "https://v3-cinemeta.strem.io",
                    catType = "series",
                    catId = "top",
                    supportsStreams = false,
                    supportsSkip = true,
                    supportsSearch = true,
                    pageSize = 50,
                    forcedType = null,
                ),
            )
            // Keep only top 3 fastest Stremio specs (Cinemeta movie/series + first responsive addon catalog)
            val specsToSearch = (defaultCinemetaSpecs + searchableCatalogs)
                .distinctBy { Triple(it.baseUrl.lowercase(Locale.US), it.catType.lowercase(Locale.US), it.catId.lowercase(Locale.US)) }
                .take(3)

            val tmdbTask = async {
                withTimeoutOrNull(2_800L) {
                    tmdbClient.searchMulti(clean, limit = 24)
                }.orEmpty()
            }

            val stremioTasks = specsToSearch.map { spec ->
                async {
                    withTimeoutOrNull(2_400L) {
                        val querySuffix = RemotePlaylistConfigParser.splitStremioBaseAndQuery(spec.repo.url).second
                        val encodedType = OttFeedParser.encodeStremioPathSegment(spec.catType)
                        val encodedId = OttFeedParser.encodeStremioPathSegment(spec.catId)
                        val rawSearchUrl = "${spec.baseUrl}/catalog/$encodedType/$encodedId/search=$encoded.json"
                        val searchUrl = if (querySuffix.isBlank()) rawSearchUrl else "$rawSearchUrl$querySuffix"
                        val body = executeHttpGetText(searchUrl, spec.repo.headers) ?: return@withTimeoutOrNull emptyList()
                        OttFeedParser.parseJsonCatalog(
                            rawJson = body,
                            repo = spec.repo,
                            stremioStreamBaseUrl = if (spec.supportsStreams) spec.baseUrl else null,
                            allowDeferredSources = true,
                            forcedType = spec.forcedType,
                        )
                    }.orEmpty()
                }
            }

            // Phase 1: emit TMDB results right away without blocking on Stremio
            val tmdbHits = tmdbTask.await()
            if (tmdbHits.isNotEmpty()) {
                val enrichedTmdb = enrichWithStremioStreams(tmdbHits.take(24))
                if (enrichedTmdb.isNotEmpty()) {
                    tmdbWave.addAll(enrichedTmdb)
                    enrichedTmdb.forEach { catalogById.putIfAbsent(it.id, it) }
                    onFastResults(enrichedTmdb)
                }
            }

            // Phase 2: collect remaining Stremio hits within budget
            stremioWave.addAll(stremioTasks.awaitAll().flatten())
        }

        val allRaw = (tmdbWave + stremioWave)
        if (allRaw.isEmpty()) return@withContext emptyList()
        val relevantExtra = OttSearchMatcher.filterAndSort(allRaw, clean)
        if (relevantExtra.isNotEmpty()) {
            val enrichedExtra = enrichWithStremioStreams(relevantExtra.take(36))
            val merged = DeduplicationMerger.merge(cachedCatalog + enrichedExtra)
            cachedCatalog = merged
            merged.forEach { catalogById[it.id] = it }
        }
        val matched = OttSearchMatcher.filterAndSort(cachedCatalog.filter { it.type != MediaType.LIVE_TV }, clean)
        if (matched.isNotEmpty()) {
            searchResultsCache[cacheKey] = matched
        }
        matched
    }

    private data class RepoFetchResult(
        val items: List<UnifiedMedia>,
        val isCloudStreamBinaryRepo: Boolean = false,
        val streamBase: OttStremioEndpointSpec? = null,
        val metaBase: OttStremioEndpointSpec? = null,
        val subtitleBase: OttStremioEndpointSpec? = null,
        val searchableCatalogs: List<OttCatalogFetchSpec> = emptyList(),
        val paginatableCatalogs: List<OttCatalogFetchSpec> = emptyList(),
        val nuvioScrapers: List<NuvioScraperSpec> = emptyList(),
    )

    private fun classifyIndianCncLiveCatalog(catId: String, catName: String): Pair<Boolean, String> {
        val lowerId = catId.lowercase(Locale.US)
        val lowerName = catName.lowercase(Locale.US)
        // Exclude non-Indian, foreign, and HTML-only web scrapers from OTT Live TV
        val blocked = listOf(
            "footballia", "bdix", "iptvorg", "unitedstates", "usalive", "_uk_", "uk ",
            "pakistan", "tapmad", "pluto", "roku", "plex", "tvgarden", "clowniptv",
            "highlights", "embedtv", "raw", "smackdown", "radioindia", "sportsworld",
            "liveeventssd", "sportzx", "livxowliveevents", "sktechliveevents",
        )
        // Allow TVGarden & ClownIPTV only via their India-specific genre endpoints
        if (lowerId == "cnc_tvgarden_tv" || lowerId == "cnc_clowniptv_tv") {
            return true to "General"
        }
        if (blocked.any { lowerId.contains(it) || lowerName.contains(it) }) {
            return false to ""
        }
        return when {
            lowerId.contains("kidstv") || lowerName.contains("kids") -> true to "Kids"
            lowerId.contains("fancodeind") || lowerId.contains("fclive") || lowerId.contains("sportsevent") ||
                lowerName.contains("fancode") || lowerName.contains("sport") -> true to "Sports"
            lowerId.contains("movies") || lowerName.contains("movies") -> true to "Movies"
            lowerId.contains("news") || lowerName.contains("news") -> true to "News"
            lowerId.contains("india") || lowerId.contains("kapil") || lowerId.contains("mxplayer") ||
                lowerId.contains("yupptv") || lowerId.contains("jiotv") -> true to "Entertainment"
            lowerId.contains("tamil") || lowerId.contains("sktechprovider") ||
                lowerName.contains("ਪੰਜਾਬੀ") || lowerName.contains("हिंदी") -> true to "Regional"
            else -> false to ""
        }
    }

    private suspend fun fetchRepositoryOutcome(
        repo: OttRepositorySpec,
        fastInitialPass: Boolean = false,
    ): RepoFetchResult? {
        val candidates = RemotePlaylistConfigParser.toManifestFetchCandidates(repo.url)
        var resolvedUrl = ""
        var body: String? = null
        for (candidate in candidates) {
            if (candidate.toHttpUrlOrNull() == null) continue
            val text = executeHttpGetText(candidate, repo.headers)?.trim().orEmpty()
            if (text.isEmpty()) continue
            val looksValid = text.startsWith("{") ||
                text.startsWith("[") ||
                text.startsWith("#EXTM3U", true) ||
                candidate.substringBefore('?').endsWith(".js", true) ||
                (text.contains("getStreams", true) && (text.contains("module.exports", true) || text.contains("exports.", true)))
            if (looksValid) {
                resolvedUrl = candidate
                body = text
                break
            }
        }
        val trimmed = body ?: return null
        val normalizedUrl = resolvedUrl
        val httpUrl = normalizedUrl.toHttpUrlOrNull() ?: return null
        if (trimmed.isEmpty()) return RepoFetchResult(emptyList())

        // Direct single-file Nuvio JS scraper URL (`*.js` exporting `getStreams` or `module.exports`)
        val normalizedPath = normalizedUrl.substringBefore('?')
        val looksLikeJsScraper = !trimmed.startsWith("{") && !trimmed.startsWith("[") && !trimmed.startsWith("#EXTM3U", true) &&
            (normalizedPath.endsWith(".js", true) ||
                (trimmed.contains("getStreams", true) && (trimmed.contains("module.exports", true) || trimmed.contains("exports.", true))))
        if (looksLikeJsScraper) {
            val singleSpec = NuvioScraperSpec(
                id = repo.id.ifBlank { normalizedPath.substringAfterLast('/').removeSuffix(".js") },
                name = repo.name.ifBlank { repo.id },
                scriptUrl = normalizedUrl,
                supportedTypes = listOf("movie", "series", "tv"),
                priority = repo.priority,
                sourceRepoCategory = repo.category,
                repoId = repo.id,
            )
            return RepoFetchResult(
                items = emptyList(),
                nuvioScrapers = listOf(singleSpec),
            )
        }

        // Handle CloudStream repo.json (`pluginLists`), Nuvio Plugin repos, and Stremio Addon `manifest.json` cleanly
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val rootArr = if (trimmed.startsWith("[")) runCatching { JSONArray(trimmed) }.getOrNull() else null
            val rootObj = if (trimmed.startsWith("{")) runCatching { JSONObject(trimmed) }.getOrNull() else null
            val pluginLists = rootObj?.optJSONArray("pluginLists")
            if (pluginLists != null && pluginLists.length() > 0) {
                val collected = mutableListOf<UnifiedMedia>()
                var binaryPluginsSeen = true
                for (i in 0 until pluginLists.length()) {
                    val listUrl = RemotePlaylistConfigParser.normalizeOttUrl(pluginLists.optString(i, ""))
                    if (listUrl.toHttpUrlOrNull() == null) continue
                    val listBody = executeHttpGetText(listUrl, repo.headers)?.trim().orEmpty()
                    if (listBody.isEmpty()) continue
                    if (listBody.contains(".cs3", ignoreCase = true)) {
                        binaryPluginsSeen = true
                    } else if (listBody.startsWith("#EXTM3U", true)) {
                        collected.addAll(OttFeedParser.parseVodM3u(listBody, repo))
                    } else {
                        collected.addAll(OttFeedParser.parseJsonCatalog(listBody, repo))
                    }
                }
                return RepoFetchResult(
                    items = collected,
                    isCloudStreamBinaryRepo = collected.isEmpty() && binaryPluginsSeen,
                )
            }

            // Nuvio Plugin Repository manifest support (`scrapers` / `providers` / `plugins` / JSON array)
            val nuvioScrapersArr = rootObj?.optJSONArray("scrapers")
                ?: rootObj?.optJSONArray("providers")
                ?: rootObj?.optJSONArray("plugins")
                ?: rootArr?.takeIf { arr ->
                    val first = arr.optJSONObject(0)
                    first != null && (first.has("filename") || first.has("script") || first.has("main") ||
                        first.optString("url", "").endsWith(".js", true))
                }
            if (nuvioScrapersArr != null && nuvioScrapersArr.length() > 0) {
                val repoQuerySuffix = RemotePlaylistConfigParser.splitStremioBaseAndQuery(normalizedUrl).second
                val repoBase = normalizedPath.substringBeforeLast('/').trimEnd('/')
                val parsedScrapers = mutableListOf<NuvioScraperSpec>()
                for (i in 0 until nuvioScrapersArr.length()) {
                    val sObj = nuvioScrapersArr.optJSONObject(i) ?: continue
                    if (!sObj.optBoolean("enabled", true) || sObj.optBoolean("disabled", false)) continue
                    val filename = listOf("filename", "script", "url", "main", "src")
                        .firstNotNullOfOrNull { key ->
                            sObj.optString(key, "").trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                        }
                        ?.trimStart('/')
                        .orEmpty()
                    val id = sObj.optString("id", "").trim()
                        .ifBlank { filename.substringAfterLast('/').removeSuffix(".js") }
                    val name = sObj.optString("name", "").trim().ifBlank { id }
                    if (id.isBlank() || filename.isBlank()) continue
                    val normalizedScriptRef = RemotePlaylistConfigParser.normalizeOttUrl(filename)
                    val scriptUrl = if (normalizedScriptRef.startsWith("http", ignoreCase = true)) {
                        normalizedScriptRef
                    } else {
                        val rawJoined = "$repoBase/$filename"
                        if (repoQuerySuffix.isBlank() || rawJoined.contains('?')) rawJoined else "$rawJoined$repoQuerySuffix"
                    }
                    val supportedTypes = mutableListOf<String>()
                    (sObj.optJSONArray("supportedTypes") ?: sObj.optJSONArray("types"))?.let { tArr ->
                        for (t in 0 until tArr.length()) {
                            tArr.optString(t, "").trim().takeIf { it.isNotEmpty() }?.let(supportedTypes::add)
                        }
                    }
                    val formats = mutableListOf<String>()
                    sObj.optJSONArray("formats")?.let { fArr ->
                        for (f in 0 until fArr.length()) {
                            fArr.optString(f, "").trim().takeIf { it.isNotEmpty() }?.let(formats::add)
                        }
                    }
                    val langs = mutableListOf<String>()
                    (sObj.optJSONArray("contentLanguage") ?: sObj.optJSONArray("languages"))?.let { lArr ->
                        for (l in 0 until lArr.length()) {
                            lArr.optString(l, "").trim().takeIf { it.isNotEmpty() }?.let(langs::add)
                        }
                    }
                    parsedScrapers.add(
                        NuvioScraperSpec(
                            id = id,
                            name = name,
                            scriptUrl = scriptUrl,
                            supportedTypes = supportedTypes.ifEmpty { listOf("movie", "series", "tv") },
                            formats = formats,
                            contentLanguage = langs,
                            priority = repo.priority + i,
                            sourceRepoCategory = repo.category,
                            repoId = repo.id,
                        ),
                    )
                }
                if (parsedScrapers.isNotEmpty()) {
                    return RepoFetchResult(
                        items = emptyList(),
                        nuvioScrapers = parsedScrapers,
                    )
                }
            }

            // Stremio Addon manifest.json support (`catalogs` + `/catalog/{type}/{id}.json` + `stream`/`meta`/`subtitles`)
            val isStremioManifest = rootObj != null &&
                (rootObj.has("catalogs") || rootObj.has("resources")) &&
                rootObj.has("id") &&
                !rootObj.has("metas") &&
                !rootObj.has("items") &&
                !rootObj.has("response")
            if (isStremioManifest) {
                val cleanManifestObj = rootObj!!
                val (baseUrl, querySuffix) = RemotePlaylistConfigParser.splitStremioBaseAndQuery(normalizedUrl)
                val streamCap = stremioResourceSpec(cleanManifestObj, "stream")
                val metaCap = stremioResourceSpec(cleanManifestObj, "meta")
                val subtitleCap = stremioResourceSpec(cleanManifestObj, "subtitles")
                val supportsStreams = streamCap.supported
                val supportsMeta = metaCap.supported
                val repoTypeLower = repo.type.trim().lowercase(Locale.US)
                val repoCategoryLower = repo.category.trim().lowercase(Locale.US)
                val isSubtitlesOnlyRepo = repoTypeLower == "subtitles" ||
                    repoTypeLower == "subtitle" ||
                    repoCategoryLower == "subtitles"
                val isLiveTvRepo = repoTypeLower == "tv" ||
                    repoTypeLower == "live" ||
                    repoCategoryLower == "live tv"
                val supportsVodStreams = supportsStreams && !isSubtitlesOnlyRepo && !isLiveTvRepo
                val streamEndpoint = OttStremioEndpointSpec(
                    name = repo.name,
                    baseUrl = baseUrl,
                    priority = repo.priority,
                    headers = repo.headers,
                    category = repo.category,
                    querySuffix = querySuffix,
                    supportedTypes = streamCap.types,
                    idPrefixes = streamCap.idPrefixes,
                )
                val metaEndpoint = streamEndpoint.copy(
                    supportedTypes = metaCap.types,
                    idPrefixes = metaCap.idPrefixes,
                )
                val subtitleEndpoint = if (subtitleCap.supported) {
                    streamEndpoint.copy(
                        supportedTypes = subtitleCap.types,
                        idPrefixes = subtitleCap.idPrefixes,
                    )
                } else {
                    null
                }
                val stremioCatalogs = rootObj.optJSONArray("catalogs")
                val collected = mutableListOf<UnifiedMedia>()
                val foundSearchable = mutableListOf<OttCatalogFetchSpec>()
                val foundPaginatable = mutableListOf<OttCatalogFetchSpec>()
                if (stremioCatalogs != null) {
                    val isCncVerse = baseUrl.contains("cncverse", ignoreCase = true)
                    val initialSpecs = mutableListOf<OttCatalogFetchSpec>()
                    for (i in 0 until stremioCatalogs.length()) {
                        val cat = stremioCatalogs.optJSONObject(i) ?: continue
                        val catType = cat.optString("type", "").trim()
                        val catId = cat.optString("id", "").trim()
                        val catName = cat.optString("name", "").trim()
                        if (catType.isEmpty() || catId.isEmpty()) continue
                        val lowerId = catId.lowercase(Locale.US)
                        if (lowerId.contains("last-videos") || lowerId.contains("calendar-videos")) continue

                        var hasRequiredSearch = false
                        var supportsSearch = false
                        var supportsSkip = false
                        cat.optJSONArray("extra")?.let { exArr ->
                            for (idx in 0 until exArr.length()) {
                                val ex = exArr.optJSONObject(idx) ?: continue
                                val exName = ex.optString("name", "")
                                if (exName.equals("search", true)) {
                                    supportsSearch = true
                                    if (ex.optBoolean("isRequired", false)) hasRequiredSearch = true
                                }
                                if (exName.equals("skip", true)) supportsSkip = true
                            }
                        }
                        if (!supportsSearch) {
                            cat.optJSONArray("extraSupported")?.let { supArr ->
                                for (idx in 0 until supArr.length()) {
                                    val tok = supArr.optString(idx, "")
                                    if (tok.equals("search", true)) supportsSearch = true
                                    if (tok.equals("skip", true)) supportsSkip = true
                                }
                            }
                        }

                        val forcedType = if (catType.equals("tv", true) || catType.equals("live", true)) {
                            MediaType.LIVE_TV
                        } else {
                            null
                        }

                        if (supportsSearch && forcedType != MediaType.LIVE_TV) {
                            foundSearchable.add(
                                OttCatalogFetchSpec(
                                    repo = repo,
                                    baseUrl = baseUrl,
                                    catType = catType,
                                    catId = catId,
                                    supportsStreams = supportsStreams,
                                    supportsSkip = supportsSkip,
                                    supportsSearch = true,
                                    pageSize = if (baseUrl.contains("kitsu", true)) 20 else 50,
                                    forcedType = forcedType,
                                ),
                            )
                        }

                        if (hasRequiredSearch) continue

                        if (forcedType == MediaType.LIVE_TV && isCncVerse) {
                            val (allowedIndian, defaultGroup) = classifyIndianCncLiveCatalog(catId, catName)
                            if (!allowedIndian) continue
                            val overrideUrl = when (lowerId) {
                                "cnc_tvgarden_tv" -> "$baseUrl/catalog/tv/cnc_TVGarden_tv/genre=IN.json"
                                "cnc_clowniptv_tv" -> "$baseUrl/catalog/tv/cnc_ClownIPTV_tv/genre=India.json"
                                else -> null
                            }
                            initialSpecs.add(
                                OttCatalogFetchSpec(
                                    repo = repo,
                                    baseUrl = baseUrl,
                                    catType = catType,
                                    catId = catId,
                                    supportsStreams = supportsStreams,
                                    supportsSkip = supportsSkip,
                                    supportsSearch = supportsSearch,
                                    pageSize = 100,
                                    forcedType = MediaType.LIVE_TV,
                                    defaultLiveGroup = defaultGroup,
                                    catalogPathOverride = overrideUrl,
                                ),
                            )
                        } else {
                            val pageSize = if (baseUrl.contains("kitsu", true)) 20 else 50
                            val spec = OttCatalogFetchSpec(
                                repo = repo,
                                baseUrl = baseUrl,
                                catType = catType,
                                catId = catId,
                                supportsStreams = supportsStreams,
                                supportsSkip = supportsSkip,
                                supportsSearch = supportsSearch,
                                pageSize = pageSize,
                                forcedType = forcedType,
                            )
                            initialSpecs.add(spec)
                            if (supportsSkip && forcedType != MediaType.LIVE_TV) {
                                foundPaginatable.add(spec)
                            }
                        }
                    }

                    // Stage 1 loads offset=0 of top catalogs fast (<2s); Stage 2 silently expands deeper pages
                    val selectedSpecs = if (fastInitialPass) initialSpecs.take(6) else initialSpecs.take(14)
                    val fetchJobs = selectedSpecs.flatMap { spec ->
                        val offsets = if (fastInitialPass) {
                            listOf(0)
                        } else if (!spec.supportsSkip || spec.forcedType == MediaType.LIVE_TV) {
                            listOf(0)
                        } else if (spec.baseUrl.contains("kitsu", true)) {
                            if (spec.catId.contains("popular", true)) listOf(20, 40, 60, 80, 100) else listOf(20, 40)
                        } else if (spec.baseUrl.contains("cinemeta", true)) {
                            if (spec.catId.equals("top", true)) listOf(50, 100, 150) else listOf(50)
                        } else {
                            listOf(0)
                        }
                        if (spec.supportsSkip && spec.forcedType != MediaType.LIVE_TV) {
                            nextSkipByCatalog[spec.uniqueKey] = (offsets.maxOrNull() ?: 0) + spec.pageSize
                        }
                        offsets.map { offset -> spec to offset }
                    }

                    val catalogBatches = coroutineScope {
                        fetchJobs.map { (spec, offset) ->
                            async {
                                withTimeoutOrNull(9_000L) {
                                    val catUrl = buildPagedCatalogUrl(spec, offset)
                                    val catBody = executeHttpGetText(catUrl, repo.headers)?.trim().orEmpty()
                                    if (catBody.isEmpty()) {
                                        emptyList()
                                    } else {
                                        OttFeedParser.parseJsonCatalog(
                                            rawJson = catBody,
                                            repo = repo,
                                            stremioStreamBaseUrl = if (supportsStreams) baseUrl else null,
                                            allowDeferredSources = true,
                                            forcedType = spec.forcedType,
                                            defaultLiveGroup = spec.defaultLiveGroup,
                                        )
                                    }
                                }.orEmpty()
                            }
                        }.awaitAll().flatten()
                    }
                    collected.addAll(catalogBatches)
                }
                return RepoFetchResult(
                    items = collected,
                    isCloudStreamBinaryRepo = false,
                    streamBase = if (supportsVodStreams) streamEndpoint else null,
                    metaBase = if (supportsMeta) metaEndpoint else null,
                    subtitleBase = subtitleEndpoint,
                    searchableCatalogs = foundSearchable,
                    paginatableCatalogs = foundPaginatable,
                )
            }
        }

        val items = if (repo.type.equals("m3u", ignoreCase = true) || trimmed.startsWith("#EXTM3U", true)) {
            OttFeedParser.parseVodM3u(trimmed, repo)
        } else {
            val isPagedCatalogUrl = normalizedUrl.contains("/catalog/", true) && normalizedUrl.endsWith(".json", true)
            if (isPagedCatalogUrl) {
                val baseSpec = OttCatalogFetchSpec(
                    repo = repo,
                    baseUrl = normalizedUrl.substringBefore("/catalog/"),
                    catType = "movie",
                    catId = "custom",
                    supportsStreams = false,
                    supportsSkip = true,
                    supportsSearch = false,
                    pageSize = 50,
                    forcedType = if (repo.type.contains("kids", true)) MediaType.KIDS else null,
                    catalogPathOverride = normalizedUrl,
                )
                nextSkipByCatalog[baseSpec.uniqueKey] = 100
                val p1 = OttFeedParser.parseJsonCatalog(trimmed, repo, allowDeferredSources = true, forcedType = baseSpec.forcedType)
                val p2 = if (!fastInitialPass) {
                    val extraBody = executeHttpGetText(buildPagedCatalogUrl(baseSpec, 50), repo.headers)?.trim().orEmpty()
                    if (extraBody.isNotEmpty()) OttFeedParser.parseJsonCatalog(extraBody, repo, allowDeferredSources = true, forcedType = baseSpec.forcedType) else emptyList()
                } else {
                    emptyList()
                }
                return RepoFetchResult(items = p1 + p2, isCloudStreamBinaryRepo = false, paginatableCatalogs = listOf(baseSpec))
            } else {
                OttFeedParser.parseJsonCatalog(trimmed, repo, allowDeferredSources = true)
            }
        }
        return RepoFetchResult(items = items, isCloudStreamBinaryRepo = false)
    }

    private data class StremioResourceSpec(
        val supported: Boolean,
        val types: List<String> = emptyList(),
        val idPrefixes: List<String> = emptyList(),
    )

    private fun jsonArrayToStringList(arr: JSONArray?): List<String> {
        if (arr == null || arr.length() == 0) return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            arr.optString(i, "").trim().takeIf { it.isNotEmpty() }?.let(out::add)
        }
        return out
    }

    private fun stremioResourceSpec(manifest: JSONObject, resourceName: String): StremioResourceSpec {
        val topTypes = jsonArrayToStringList(manifest.optJSONArray("types"))
        val topPrefixes = jsonArrayToStringList(manifest.optJSONArray("idPrefixes"))
        val arr = manifest.optJSONArray("resources") ?: return StremioResourceSpec(false)
        for (i in 0 until arr.length()) {
            val str = arr.optString(i, "")
            if (str.equals(resourceName, ignoreCase = true)) {
                return StremioResourceSpec(true, topTypes, topPrefixes)
            }
            val obj = arr.optJSONObject(i)
            if (obj?.optString("name", "").equals(resourceName, ignoreCase = true)) {
                val resTypes = jsonArrayToStringList(obj.optJSONArray("types")).ifEmpty { topTypes }
                val resPrefixes = jsonArrayToStringList(obj.optJSONArray("idPrefixes")).ifEmpty { topPrefixes }
                return StremioResourceSpec(true, resTypes, resPrefixes)
            }
        }
        return StremioResourceSpec(false)
    }

    private fun stremioSupportsResource(manifest: JSONObject, resourceName: String): Boolean =
        stremioResourceSpec(manifest, resourceName).supported

    private fun executeHttpGetText(url: String, headers: Map<String, String>): String? {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", NetworkClients.DEFAULT_PLAYER_USER_AGENT)
            .get()
        headers.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) reqBuilder.header(k, v)
        }
        return runCatching {
            fetchClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                resp.body?.string()
            }
        }.getOrNull()
    }
}

object OttFeedParser {
    private val SEASON_EP_REGEX = Regex("\\bS(\\d{1,2})[\\s._-]*E(\\d{1,3})\\b", RegexOption.IGNORE_CASE)
    private val ATTR_REGEX = Regex("""([a-zA-Z0-9_-]+)="([^"]*)"""")

    /**
     * Strips trailing `:season:episode` or `:episode` suffixes from Stremio/Kitsu/TMDB series IDs
     * without corrupting prefix colons such as `tmdb:93405` or `kitsu:43806`.
     */
    fun stripEpisodeSuffixFromSeriesId(rawId: String): String {
        val trimmed = rawId.trim()
        if (trimmed.isEmpty()) return ""
        val parts = trimmed.split(':').filter { it.isNotEmpty() }
        if (parts.isEmpty()) return trimmed
        val first = parts.first().lowercase(Locale.US)
        return when {
            (first == "tmdb" || first == "kitsu") && parts.size >= 2 -> "${parts[0]}:${parts[1]}"
            parts.size >= 2 && first != "tmdb" && first != "kitsu" -> parts[0]
            else -> trimmed
        }
    }

    fun parseJsonCatalog(
        rawJson: String,
        repo: OttRepositorySpec,
        stremioStreamBaseUrl: String? = null,
        allowDeferredSources: Boolean = false,
        forcedType: MediaType? = null,
        defaultLiveGroup: String = "",
    ): List<UnifiedMedia> = runCatching {
        val trimmed = rawJson.trim()
        if (trimmed.startsWith("{")) {
            val root = JSONObject(trimmed)
            val archiveResponse = root.optJSONObject("response")
            val archiveDocs = archiveResponse?.optJSONArray("docs")
            if (archiveDocs != null) {
                return parseArchiveOrgDocs(archiveDocs, repo)
            }
            val arrayKey = listOf("items", "catalog", "movies", "series", "anime", "metas", "data", "results")
                .firstOrNull { key -> root.optJSONArray(key) != null }
                ?: return emptyList()
            val array = root.getJSONArray(arrayKey)
            val isTmdbTrendingFeed = arrayKey == "results" &&
                (repo.url.contains("/trending", ignoreCase = true) || repo.type.equals("tmdb_trending", ignoreCase = true))
            val out = ArrayList<UnifiedMedia>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                parseJsonMediaItem(
                    obj = obj,
                    repo = repo,
                    index = i,
                    stremioStreamBaseUrl = stremioStreamBaseUrl,
                    allowDeferredSources = allowDeferredSources || isTmdbTrendingFeed,
                    forcedType = forcedType,
                    isTmdbTrendingFeed = isTmdbTrendingFeed,
                    defaultLiveGroup = defaultLiveGroup,
                )?.let(out::add)
            }
            return out
        }

        val array = if (trimmed.startsWith("[")) JSONArray(trimmed) else return emptyList()
        val out = ArrayList<UnifiedMedia>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            parseJsonMediaItem(obj, repo, i, stremioStreamBaseUrl, allowDeferredSources, forcedType, false, defaultLiveGroup)?.let(out::add)
        }
        out
    }.getOrDefault(emptyList())

    fun parseArchiveOrgDocs(docs: JSONArray, repo: OttRepositorySpec): List<UnifiedMedia> {
        val htmlTagRegex = Regex("<[^>]*>")
        val out = ArrayList<UnifiedMedia>(docs.length())
        val repoTypeLower = repo.type.lowercase(Locale.US)
        val defaultType = when {
            repoTypeLower.contains("anime") -> MediaType.ANIME
            repoTypeLower.contains("kids") || repoTypeLower.contains("family") || repoTypeLower.contains("cartoon") -> MediaType.KIDS
            repoTypeLower.contains("series") -> MediaType.SERIES
            else -> MediaType.MOVIE
        }
        for (i in 0 until docs.length()) {
            val doc = docs.optJSONObject(i) ?: continue
            val identifier = doc.optString("identifier", "").trim()
            val rawTitle = firstNonBlank(doc, "title") ?: continue
            if (identifier.isEmpty()) continue
            val rawDesc = firstNonBlank(doc, "description").orEmpty()
            val cleanDesc = htmlTagRegex.replace(rawDesc, " ").replace(Regex("\\s+"), " ").trim()
            val rawYear = doc.optInt("year", 0).takeIf { it in 1900..2100 }
                ?: firstNonBlank(doc, "year")?.let { DeduplicationMerger.extractYearFromTitle(it) }
                ?: DeduplicationMerger.extractYearFromTitle(rawTitle)
            val posterUrl = "https://archive.org/services/img/$identifier"
            val subjects = mutableListOf<String>()
            doc.optJSONArray("subject")?.let { sArr ->
                for (k in 0 until sArr.length()) {
                    val v = sArr.optString(k, "").trim()
                    if (v.isNotEmpty()) subjects.add(v)
                }
            } ?: run {
                firstNonBlank(doc, "subject")?.split(',', ';')?.forEach { s ->
                    val v = s.trim()
                    if (v.isNotEmpty()) subjects.add(v)
                }
            }

            out.add(
                UnifiedMedia(
                    id = "ia_$identifier",
                    title = rawTitle,
                    year = rawYear,
                    poster = posterUrl,
                    backdrop = posterUrl,
                    rating = 0.0,
                    synopsis = cleanDesc,
                    type = defaultType,
                    sources = mutableListOf(
                        MediaSource(
                            providerName = repo.name,
                            playUrl = "https://archive.org/metadata/$identifier",
                            priority = repo.priority,
                            headers = repo.headers,
                        ),
                    ),
                    genres = subjects.take(3),
                    isTrending = i < 6,
                ),
            )
        }
        return out
    }

    private val INDIAN_SERIAL_TOKENS = listOf(
        "c i d",
        "cid",
        "taarak mehta",
        "tmkoc",
        "baalveer",
        "balveer",
        "bhabiji",
        "anupama",
        "kapil sharma",
        "crime patrol",
        "adaalat",
        "shaktimaan",
        "hatim",
        "son pari",
        "sarabhai",
        "khichdi",
        "bigg boss",
        "indian idol",
        "kaun banega crorepati",
    )

    fun isEpisodicMedia(item: UnifiedMedia): Boolean {
        if (item.type == MediaType.SERIES || item.type == MediaType.ANIME) return true
        if (item.type == MediaType.MOVIE || item.type == MediaType.LIVE_TV || item.type == MediaType.UNKNOWN) return false
        if (item.episodes.isNotEmpty()) return true
        if (item.id.startsWith("tmdb_tv_", ignoreCase = true)) return true
        if (item.externalId?.startsWith("kitsu:", ignoreCase = true) == true) return true
        return item.sources.any {
            it.playUrl.contains("/stream/series/", ignoreCase = true) ||
                it.playUrl.contains("type=series", ignoreCase = true)
        }
    }

    fun isIndianSerialMedia(
        title: String,
        originCountry: String = "",
        originalLanguage: String = "",
        collections: List<String> = emptyList(),
        genres: List<String> = emptyList(),
    ): Boolean {
        if (collections.any { it.contains("indian_tv_shows", ignoreCase = true) || it.contains("indian serial", ignoreCase = true) }) {
            return true
        }
        val normTitle = DeduplicationMerger.normalizeTitle(title)
        if (INDIAN_SERIAL_TOKENS.any { tok -> normTitle == tok || normTitle.startsWith("$tok ") || normTitle.contains(" $tok") }) {
            return true
        }
        val isIndianOrigin = originCountry.contains("IN", ignoreCase = true) || originalLanguage.equals("hi", ignoreCase = true)
        if (!isIndianOrigin) return false
        return genres.any { g ->
            g.equals("Soap", ignoreCase = true) ||
                g.equals("Drama", ignoreCase = true) ||
                g.equals("Comedy", ignoreCase = true) ||
                g.equals("Family", ignoreCase = true) ||
                g.equals("Reality", ignoreCase = true)
        }
    }

    fun isBackupEndpoint(endpoint: OttStremioEndpointSpec): Boolean {
        val cat = endpoint.category.lowercase(Locale.US)
        val name = endpoint.name.lowercase(Locale.US)
        val url = endpoint.baseUrl.lowercase(Locale.US)
        return endpoint.priority >= 90 ||
            cat.contains("backup") ||
            name.contains("torrentio") ||
            url.contains("torrentio")
    }

    /**
     * Category-smart fast routing: orders endpoints dynamically by media category so Anime/Kids
     * fast-track Anime & Cartoons hubs first, Indian TV Serials fast-track DesiFlix first, Movies &
     * Web Series fast-track VIP Cloud + Bollywood Hindi first, and Torrentio stays strictly last-resort.
     */
    fun prioritizeStreamEndpointsForMedia(
        endpoints: List<OttStremioEndpointSpec>,
        mediaType: MediaType,
        isIndianSerial: Boolean = false,
    ): List<OttStremioEndpointSpec> {
        if (endpoints.size <= 1) return endpoints
        fun rankFor(ep: OttStremioEndpointSpec): Int {
            if (isBackupEndpoint(ep)) return 9_000 + ep.priority
            val cat = ep.category.lowercase(Locale.US)
            val name = ep.name.lowercase(Locale.US)
            val url = ep.baseUrl.lowercase(Locale.US)
            val isAnimeHub = cat.contains("anime") || cat.contains("cartoon") || cat.contains("kids") ||
                url.contains("cncverse") || name.contains("anime")
            val isVipCloud = cat.contains("vip") || url.contains("pengu") || url.contains("plavio")
            val isHindiMovies = cat.contains("bollywood") || cat.contains("hindi") ||
                url.contains("nuvio-providers") || url.contains("masoko") || name.contains("moviesdrive")
            val isIndianSerialHub = cat.contains("indian tv serial") || url.contains("desitvhub") || name.contains("desiflix")

            return when {
                mediaType == MediaType.ANIME || mediaType == MediaType.KIDS -> when {
                    isAnimeHub -> 0 + ep.priority
                    isVipCloud -> 100 + ep.priority
                    isHindiMovies -> 200 + ep.priority
                    isIndianSerialHub -> 600 + ep.priority
                    else -> 350 + ep.priority
                }
                isIndianSerial -> when {
                    isIndianSerialHub -> 0 + ep.priority
                    isVipCloud -> 60 + ep.priority
                    isHindiMovies -> 140 + ep.priority
                    isAnimeHub -> 700 + ep.priority
                    else -> 350 + ep.priority
                }
                else -> when {
                    isVipCloud -> 0 + ep.priority
                    isHindiMovies -> 60 + ep.priority
                    isIndianSerialHub -> 240 + ep.priority
                    isAnimeHub -> 600 + ep.priority
                    else -> 320 + ep.priority
                }
            }
        }
        return endpoints.sortedWith(compareBy<OttStremioEndpointSpec>({ rankFor(it) }, { it.priority }))
    }

    fun buildNuvioResolveUri(
        tmdbId: String?,
        imdbId: String?,
        stremioType: String,
        isAnime: Boolean,
        season: Int,
        episode: Int,
        year: Int? = null,
    ): String {
        return buildString {
            append("nuvio://resolve?tmdb=")
            append(tmdbId.orEmpty())
            append("&imdb=")
            append(imdbId.orEmpty())
            append("&type=")
            append(stremioType)
            append("&anime=")
            append(if (isAnime) "1" else "0")
            append("&s=")
            append(season)
            append("&e=")
            append(episode)
            if (year != null && year in 1900..2100) {
                append("&y=").append(year)
            }
        }
    }

    fun parseStremioMetaOverlay(
        rawJson: String,
        baseMedia: UnifiedMedia,
        streamBases: List<Triple<String, String, Pair<Int, Map<String, String>>>>,
        includeNuvioSources: Boolean = false,
    ): UnifiedMedia? {
        val endpoints = streamBases.map { (name, baseUrl, prioHeaders) ->
            val (cleanBase, qSuffix) = RemotePlaylistConfigParser.splitStremioBaseAndQuery(baseUrl)
            OttStremioEndpointSpec(
                name = name,
                baseUrl = cleanBase,
                priority = prioHeaders.first,
                headers = prioHeaders.second,
                querySuffix = qSuffix,
            )
        }
        return parseStremioMetaOverlayWithEndpoints(
            rawJson = rawJson,
            baseMedia = baseMedia,
            streamEndpoints = endpoints,
            includeNuvioSources = includeNuvioSources,
        )
    }

    fun parseStremioMetaOverlayWithEndpoints(
        rawJson: String,
        baseMedia: UnifiedMedia,
        streamEndpoints: List<OttStremioEndpointSpec>,
        includeNuvioSources: Boolean = false,
    ): UnifiedMedia? = runCatching {
        val meta = JSONObject(rawJson).optJSONObject("meta") ?: return null
        val synopsis = firstNonBlank(meta, "description", "overview") ?: baseMedia.synopsis
        val backdrop = firstNonBlank(meta, "background", "poster") ?: baseMedia.backdrop
        val metaTmdbId = firstNonBlank(meta, "moviedb_id", "tmdbId", "tmdb_id")
            ?.takeIf { it.all(Char::isDigit) }
            ?: DeduplicationMerger.normalizeTmdbId(baseMedia.tmdbId)
        val metaImdbId = firstNonBlank(meta, "imdb_id", "imdbId", "imdb")
            ?.let { DeduplicationMerger.normalizeImdbId(it) }
            ?: DeduplicationMerger.normalizeImdbId(baseMedia.imdbId)
        val cast = parseStringList(meta.optJSONArray("cast"), meta.optString("cast", ""))
            .ifEmpty { baseMedia.cast }
        val genres = parseStringList(meta.optJSONArray("genres"), meta.optString("genre", ""))
            .ifEmpty { baseMedia.genres }

        val episodes = mutableListOf<EpisodeItem>()
        val imdbLookup = metaImdbId
        val isAnime = baseMedia.type == MediaType.ANIME || baseMedia.type == MediaType.KIDS
        meta.optJSONArray("videos")?.let { vidArr ->
            for (i in 0 until vidArr.length()) {
                val v = vidArr.optJSONObject(i) ?: continue
                val epId = v.optString("id", "").trim()
                val season = v.optInt("season", 1).coerceAtLeast(1)
                val episode = v.optInt("episode", i + 1).coerceAtLeast(1)
                val epTitle = firstNonBlank(v, "title", "name") ?: "Episode $episode"
                val epOverview = firstNonBlank(v, "overview", "description").orEmpty()
                val still = firstNonBlank(v, "thumbnail").orEmpty()
                val imdbEpId = imdbLookup?.let { "$it:$season:$episode" }
                val nuvioEpSource = if (includeNuvioSources && (metaTmdbId != null || imdbLookup != null)) {
                    listOf(
                        MediaSource(
                            providerName = "Nuvio Multi-Provider",
                            playUrl = buildNuvioResolveUri(
                                tmdbId = metaTmdbId,
                                imdbId = imdbLookup,
                                stremioType = "series",
                                isAnime = isAnime,
                                season = season,
                                episode = episode,
                                year = baseMedia.year,
                            ),
                            priority = 0,
                            isDirectCdn = true,
                            expectedYear = baseMedia.year,
                        ),
                    )
                } else {
                    emptyList()
                }
                val stremioEpSources = streamEndpoints.flatMapIndexed { idx, ep ->
                    val routedPrio = if (isBackupEndpoint(ep)) 95 + idx else idx * 2
                    buildList {
                        if (epId.isNotEmpty() && ep.matchesQuery("series", epId)) {
                            val encodedEp = encodeStremioPathSegment(epId)
                            add(
                                MediaSource(
                                    providerName = ep.name,
                                    playUrl = ep.buildResourceUrl("stream/series/$encodedEp.json"),
                                    priority = routedPrio + 1,
                                    headers = ep.headers,
                                    expectedYear = baseMedia.year,
                                ),
                            )
                        }
                        if (imdbEpId != null && imdbEpId != epId && ep.matchesQuery("series", imdbEpId)) {
                            add(
                                MediaSource(
                                    providerName = "${ep.name} (IMDb)",
                                    playUrl = ep.buildResourceUrl("stream/series/$imdbEpId.json"),
                                    priority = routedPrio + 2,
                                    headers = ep.headers,
                                    expectedYear = baseMedia.year,
                                ),
                            )
                        }
                    }
                }
                val epSources = (nuvioEpSource + stremioEpSources).distinctBy { it.playUrl }.toMutableList()
                episodes.add(
                    EpisodeItem(
                        id = epId.ifEmpty { imdbEpId ?: "${baseMedia.id}_s${season}e$episode" },
                        season = season,
                        episode = episode,
                        title = epTitle,
                        synopsis = epOverview,
                        stillUrl = still,
                        sources = epSources,
                    ),
                )
            }
        }

        baseMedia.copy(
            tmdbId = metaTmdbId ?: baseMedia.tmdbId,
            imdbId = metaImdbId ?: baseMedia.imdbId,
            synopsis = synopsis,
            backdrop = backdrop,
            cast = cast,
            genres = genres,
            episodes = if (episodes.isNotEmpty()) episodes else baseMedia.episodes,
        )
    }.getOrNull()

    fun parseStremioSubtitlesResponse(rawJson: String): List<ExternalSubtitleSpec> = runCatching {
        val arr = JSONObject(rawJson).optJSONArray("subtitles") ?: return emptyList()
        val out = mutableListOf<ExternalSubtitleSpec>()
        for (i in 0 until arr.length()) {
            val s = arr.optJSONObject(i) ?: continue
            val url = firstNonBlank(s, "url", "uri")?.trim().orEmpty()
            if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
                continue
            }
            val rawLang = firstNonBlank(s, "lang", "language", "iso639").orEmpty().trim()
            val normalizedLang = when (rawLang.lowercase(Locale.US)) {
                "hin", "hi", "hindi" -> "hi"
                "eng", "en", "english" -> "en"
                else -> rawLang.lowercase(Locale.US)
            }
            val displayLabel = firstNonBlank(s, "label", "name", "title")
                ?: when (normalizedLang) {
                    "hi" -> "Hindi"
                    "en" -> "English"
                    else -> rawLang.uppercase(Locale.US).ifBlank { "Subtitle" }
                }
            out.add(
                ExternalSubtitleSpec(
                    url = url,
                    language = normalizedLang,
                    name = displayLabel,
                ),
            )
        }
        out.distinctBy { it.url }
    }.getOrDefault(emptyList())

    private fun parseJsonMediaItem(
        obj: JSONObject,
        repo: OttRepositorySpec,
        index: Int,
        stremioStreamBaseUrl: String? = null,
        allowDeferredSources: Boolean = false,
        forcedType: MediaType? = null,
        isTmdbTrendingFeed: Boolean = false,
        defaultLiveGroup: String = "",
    ): UnifiedMedia? {
        val title = firstNonBlank(obj, "title", "name", "original_title", "originalTitle") ?: return null
        val isAdult = obj.optBoolean("adult", false)
        if (isAdult) return null

        val voteCount = if (obj.has("vote_count") && !obj.isNull("vote_count")) {
            obj.optInt("vote_count", -1).takeIf { it >= 0 }
        } else {
            null
        }
        val rawItemIdForIds = firstNonBlank(obj, "id")
        val parsedItemId = com.snv.ottplayer.ott.resolver.IdResolver.parseContentId(
            rawId = rawItemIdForIds,
            rawType = firstNonBlank(obj, "type", "mediaType", "media_type", "category"),
        )
        val tmdbId = firstNonBlank(obj, "tmdbId", "tmdb_id", "moviedb_id")
            ?: (if (parsedItemId.source == com.snv.ottplayer.ott.resolver.ContentIdSource.TMDB) parsedItemId.id else null)
            ?: obj.optInt("id", 0).takeIf { it > 0 && (isTmdbTrendingFeed || obj.has("poster_path") || obj.has("backdrop_path")) }?.toString()
        val imdbId = firstNonBlank(obj, "imdbId", "imdb_id", "imdb")
            ?: (if (parsedItemId.source == com.snv.ottplayer.ott.resolver.ContentIdSource.IMDB) parsedItemId.id else null)
            ?: firstNonBlank(obj, "id")?.takeIf { it.startsWith("tt", ignoreCase = true) }
        val rawYear = obj.optInt("year", 0).takeIf { it in 1900..2100 }
            ?: firstNonBlank(obj, "releaseDate", "release_date", "first_air_date", "releaseInfo", "year")
                ?.let { DeduplicationMerger.extractYearFromTitle(it) }
            ?: DeduplicationMerger.extractYearFromTitle(title)
        val rawTypeStr = firstNonBlank(obj, "type", "mediaType", "media_type", "category").orEmpty()
        val genres = parseStringList(obj.optJSONArray("genres"), obj.optString("genre", ""))
        val hasJsonEpisodes = (obj.optJSONArray("episodes")?.length() ?: 0) > 0 || (obj.optJSONArray("seasons")?.length() ?: 0) > 0
        val type = forcedType ?: parseMediaType(
            rawType = rawTypeStr,
            genres = genres,
            hasEpisodes = hasJsonEpisodes,
            repoType = repo.type,
        )
        if (type == MediaType.UNKNOWN) return null

        val rawPosterPath = firstNonBlank(obj, "poster_path")?.let {
            if (it.startsWith("/")) "https://image.tmdb.org/t/p/w342$it" else it
        }
        val rawBackdropPath = firstNonBlank(obj, "backdrop_path")?.let {
            if (it.startsWith("/")) "https://image.tmdb.org/t/p/w780$it" else it
        }
        val poster = OttImageUrlHelper.optimizePoster(
            firstNonBlank(obj, "poster", "poster_url", "posterUrl", "cover", "logo", "image")
                ?: rawPosterPath
                ?: "",
        )
        val backdrop = OttImageUrlHelper.optimizeBackdrop(
            firstNonBlank(obj, "backdrop", "backdrop_url", "backdropUrl", "background", "banner")
                ?: rawBackdropPath
                ?: poster,
        )
        val rating = obj.optDouble("rating", obj.optDouble("vote_average", obj.optDouble("imdbRating", 0.0)))
            .takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
        val synopsis = firstNonBlank(obj, "synopsis", "overview", "description", "plot") ?: ""

        // Strict TMDB /trending/movie/week quality gate: no poster, no synopsis, vote_count < 50, adult excluded
        if (isTmdbTrendingFeed) {
            if (poster.isBlank() || synopsis.isBlank()) return null
            if (voteCount != null && voteCount < 50) return null
        }

        val cast = parseStringList(obj.optJSONArray("cast"), obj.optString("actors", ""))
        val trending = isTmdbTrendingFeed || obj.optBoolean("trending", false) || obj.optBoolean("isTrending", false)
        val runtime = obj.optInt("runtime", obj.optInt("durationMinutes", 0)).coerceAtLeast(0)
        val channelGroup = firstNonBlank(obj, "group", "groupTitle", "group_title", "category")
            ?.let(::normalizeLiveChannelGroup)
            ?: genres.firstOrNull().orEmpty()

        val itemHeaders = parseHeadersMap(obj.optJSONObject("headers")) + repo.headers
        val sources = mutableListOf<MediaSource>()

        val directPlayUrl = firstNonBlank(obj, "playUrl", "play_url", "streamUrl", "stream_url", "url", "stream")
        if (!directPlayUrl.isNullOrBlank()) {
            sources.add(
                MediaSource(
                    providerName = repo.name,
                    playUrl = directPlayUrl,
                    priority = repo.priority,
                    headers = itemHeaders,
                    qualityHint = firstNonBlank(obj, "quality", "resolution").orEmpty(),
                ),
            )
        }

        obj.optJSONArray("sources")?.let { arr ->
            for (j in 0 until arr.length()) {
                val srcObj = arr.optJSONObject(j) ?: continue
                val srcUrl = firstNonBlank(srcObj, "playUrl", "play_url", "url", "stream", "file") ?: continue
                val srcHeaders = itemHeaders + parseHeadersMap(srcObj.optJSONObject("headers"))
                sources.add(
                    MediaSource(
                        providerName = firstNonBlank(srcObj, "providerName", "provider", "name") ?: repo.name,
                        playUrl = srcUrl,
                        priority = srcObj.optInt("priority", repo.priority + j),
                        headers = srcHeaders,
                        qualityHint = firstNonBlank(srcObj, "quality", "resolution").orEmpty(),
                        isDirectCdn = srcObj.optBoolean("isDirectCdn", false),
                    ),
                )
            }
        }

        val episodes = mutableListOf<EpisodeItem>()
        obj.optJSONArray("episodes")?.let { epArr ->
            for (k in 0 until epArr.length()) {
                val epObj = epArr.optJSONObject(k) ?: continue
                val seasonNum = epObj.optInt("season", 1).coerceAtLeast(1)
                val epNum = epObj.optInt("episode", k + 1).coerceAtLeast(1)
                val epTitle = firstNonBlank(epObj, "title", "name") ?: "Episode $epNum"
                val epHeaders = itemHeaders + parseHeadersMap(epObj.optJSONObject("headers"))
                val epSources = mutableListOf<MediaSource>()

                val epDirectUrl = firstNonBlank(epObj, "playUrl", "play_url", "url", "stream")
                if (!epDirectUrl.isNullOrBlank()) {
                    epSources.add(
                        MediaSource(
                            providerName = repo.name,
                            playUrl = epDirectUrl,
                            priority = repo.priority,
                            headers = epHeaders,
                            qualityHint = firstNonBlank(epObj, "quality", "resolution").orEmpty(),
                        ),
                    )
                }
                epObj.optJSONArray("sources")?.let { srcArr ->
                    for (m in 0 until srcArr.length()) {
                        val sObj = srcArr.optJSONObject(m) ?: continue
                        val sUrl = firstNonBlank(sObj, "playUrl", "play_url", "url", "stream", "file") ?: continue
                        epSources.add(
                            MediaSource(
                                providerName = firstNonBlank(sObj, "providerName", "provider", "name") ?: repo.name,
                                playUrl = sUrl,
                                priority = sObj.optInt("priority", repo.priority + m),
                                headers = epHeaders + parseHeadersMap(sObj.optJSONObject("headers")),
                                qualityHint = firstNonBlank(sObj, "quality", "resolution").orEmpty(),
                            ),
                        )
                    }
                }

                if (epSources.isNotEmpty()) {
                    episodes.add(
                        EpisodeItem(
                            id = firstNonBlank(epObj, "id") ?: "${repo.id}_ep_${index}_${seasonNum}_$epNum",
                            season = seasonNum,
                            episode = epNum,
                            title = epTitle,
                            synopsis = firstNonBlank(epObj, "synopsis", "overview", "description").orEmpty(),
                            stillUrl = firstNonBlank(epObj, "stillUrl", "still", "thumbnail", "image").orEmpty(),
                            durationMinutes = epObj.optInt("durationMinutes", epObj.optInt("runtime", 0)),
                            sources = epSources,
                        ),
                    )
                }
            }
        }

        obj.optJSONArray("seasons")?.let { seasonsArr ->
            for (sIdx in 0 until seasonsArr.length()) {
                val seasonObj = seasonsArr.optJSONObject(sIdx) ?: continue
                val seasonNum = seasonObj.optInt("season", seasonObj.optInt("seasonNumber", sIdx + 1)).coerceAtLeast(1)
                seasonObj.optJSONArray("episodes")?.let { epArr ->
                    for (k in 0 until epArr.length()) {
                        val epObj = epArr.optJSONObject(k) ?: continue
                        val epNum = epObj.optInt("episode", epObj.optInt("episodeNumber", k + 1)).coerceAtLeast(1)
                        val epTitle = firstNonBlank(epObj, "title", "name") ?: "Episode $epNum"
                        val epHeaders = itemHeaders + parseHeadersMap(epObj.optJSONObject("headers"))
                        val epSources = mutableListOf<MediaSource>()
                        firstNonBlank(epObj, "playUrl", "play_url", "url", "stream")?.let { u ->
                            epSources.add(MediaSource(repo.name, u, repo.priority, epHeaders))
                        }
                        epObj.optJSONArray("sources")?.let { srcArr ->
                            for (m in 0 until srcArr.length()) {
                                val sObj = srcArr.optJSONObject(m) ?: continue
                                val sUrl = firstNonBlank(sObj, "playUrl", "play_url", "url", "stream", "file") ?: continue
                                epSources.add(
                                    MediaSource(
                                        providerName = firstNonBlank(sObj, "providerName", "provider", "name") ?: repo.name,
                                        playUrl = sUrl,
                                        priority = sObj.optInt("priority", repo.priority + m),
                                        headers = epHeaders + parseHeadersMap(sObj.optJSONObject("headers")),
                                    ),
                                )
                            }
                        }
                        if (epSources.isNotEmpty()) {
                            episodes.add(
                                EpisodeItem(
                                    id = firstNonBlank(epObj, "id") ?: "${repo.id}_ep_${index}_${seasonNum}_$epNum",
                                    season = seasonNum,
                                    episode = epNum,
                                    title = epTitle,
                                    synopsis = firstNonBlank(epObj, "synopsis", "overview", "description").orEmpty(),
                                    stillUrl = firstNonBlank(epObj, "stillUrl", "still", "thumbnail", "image").orEmpty(),
                                    durationMinutes = epObj.optInt("durationMinutes", epObj.optInt("runtime", 0)),
                                    sources = epSources,
                                ),
                            )
                        }
                    }
                }
            }
        }

        val rawItemId = firstNonBlank(obj, "id")
        val cncEmbedded = if (rawItemId?.startsWith("cnc:", ignoreCase = true) == true) {
            extractCncEmbeddedData(rawItemId, repo, itemHeaders)
        } else {
            null
        }
        if (cncEmbedded != null) {
            sources.add(cncEmbedded.first)
        }
        if (episodes.isEmpty() && !stremioStreamBaseUrl.isNullOrBlank() && !rawItemId.isNullOrBlank()) {
            val isEpisodic = type == MediaType.SERIES ||
                type == MediaType.ANIME ||
                (type == MediaType.KIDS && (rawTypeStr.equals("series", true) || rawTypeStr.equals("tv", true) || rawItemId.startsWith("kitsu:", true)))
            val stremioType = when {
                type == MediaType.LIVE_TV -> rawTypeStr.ifBlank { "tv" }
                isEpisodic -> "series"
                rawTypeStr.isNotBlank() && !rawTypeStr.equals("HdHub", ignoreCase = true) -> rawTypeStr
                else -> "movie"
            }
            val streamLookupRaw = if (isEpisodic && rawItemId.startsWith("kitsu:", true) && rawItemId.count { it == ':' } == 1) {
                "$rawItemId:1"
            } else if (isEpisodic && !rawItemId.contains(':')) {
                "$rawItemId:1:1"
            } else if (isEpisodic && rawItemId.startsWith("tmdb:", true) && rawItemId.count { it == ':' } == 1) {
                "$rawItemId:1:1"
            } else {
                rawItemId
            }
            val encodedId = encodeStremioPathSegment(streamLookupRaw)
            sources.add(
                MediaSource(
                    providerName = repo.name,
                    playUrl = "$stremioStreamBaseUrl/stream/$stremioType/$encodedId.json",
                    priority = repo.priority,
                    headers = itemHeaders,
                    expectedYear = rawYear,
                ),
            )
        }

        if (sources.isEmpty() && episodes.isEmpty() && !(allowDeferredSources && (!imdbId.isNullOrBlank() || !tmdbId.isNullOrBlank() || !rawItemId.isNullOrBlank()))) {
            return null
        }

        val finalLiveGroup = if (type == MediaType.LIVE_TV) {
            val bestRawGroup = listOfNotNull(
                cncEmbedded?.second?.takeIf { it.isNotBlank() },
                channelGroup.takeIf { it.isNotBlank() && !it.equals("General", true) && !it.equals("India", true) },
                defaultLiveGroup.takeIf { it.isNotBlank() },
                channelGroup.takeIf { it.isNotBlank() },
            ).firstOrNull().orEmpty()
            normalizeLiveChannelGroup(bestRawGroup, title)
        } else {
            ""
        }

        return UnifiedMedia(
            id = rawItemId ?: "${repo.id}_${index}_${DeduplicationMerger.normalizeTitle(title).replace(' ', '_')}",
            title = title,
            year = rawYear,
            poster = poster,
            backdrop = backdrop,
            rating = rating,
            synopsis = synopsis,
            type = type,
            sources = sources,
            tmdbId = tmdbId,
            imdbId = imdbId,
            externalId = rawItemId,
            genres = genres,
            cast = cast,
            episodes = episodes,
            isTrending = trending,
            runtimeMinutes = runtime,
            voteCount = voteCount,
            isAdult = isAdult,
            channelGroup = finalLiveGroup,
            fallbackPoster = backdrop,
        )
    }

    fun parseVodM3u(rawM3u: String, repo: OttRepositorySpec): List<UnifiedMedia> {
        val out = mutableListOf<UnifiedMedia>()
        var pendingMeta: Map<String, String>? = null
        var pendingTitle = ""
        var counter = 0
        val repoIsExplicitM3uLive = repo.type.equals("m3u", ignoreCase = true) ||
            repo.type.equals("live", ignoreCase = true) ||
            repo.type.equals("tv", ignoreCase = true)

        rawM3u.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val attrs = mutableMapOf<String, String>()
                ATTR_REGEX.findAll(line).forEach { m ->
                    attrs[m.groupValues[1].lowercase(Locale.US)] = m.groupValues[2].trim()
                }
                pendingTitle = line.substringAfterLast(',', "").trim()
                pendingMeta = attrs
            } else if (!line.startsWith("#")) {
                val attrs = pendingMeta ?: emptyMap()
                val rawTitle = pendingTitle.ifBlank { attrs["tvg-name"].orEmpty() }.ifBlank { "Channel ${++counter}" }
                val group = attrs["group-title"].orEmpty()
                val logo = OttImageUrlHelper.optimizePoster(attrs["tvg-logo"].orEmpty())
                val tmdb = attrs["tmdb-id"] ?: attrs["tvg-tmdb"]
                val imdb = attrs["imdb-id"] ?: attrs["tvg-imdb"]
                val epMatch = SEASON_EP_REGEX.find(rawTitle)
                val looksVodFile = epMatch != null ||
                    line.contains(".mp4", ignoreCase = true) ||
                    line.contains(".mkv", ignoreCase = true) ||
                    line.contains("/movie/", ignoreCase = true) ||
                    line.contains("/series/", ignoreCase = true)

                val cleanTitle = if (epMatch != null) {
                    rawTitle.substring(0, epMatch.range.first).trim(' ', '-', ':', '|')
                } else {
                    rawTitle
                }
                val type = when {
                    repoIsExplicitM3uLive && !looksVodFile -> MediaType.LIVE_TV
                    epMatch != null -> parseMediaType(rawType = "series", genres = listOf(group), hasEpisodes = true, repoType = repo.type)
                    else -> parseMediaType(rawType = group, genres = listOf(group), hasEpisodes = false, repoType = repo.type)
                }
                if (type == MediaType.UNKNOWN) {
                    pendingMeta = null
                    pendingTitle = ""
                    return@forEach
                }

                val source = MediaSource(
                    providerName = repo.name,
                    playUrl = line,
                    priority = repo.priority,
                    headers = repo.headers,
                )

                val episodes = if (epMatch != null) {
                    val s = epMatch.groupValues[1].toIntOrNull() ?: 1
                    val e = epMatch.groupValues[2].toIntOrNull() ?: 1
                    mutableListOf(
                        EpisodeItem(
                            id = "${repo.id}_s${s}e${e}_${counter++}",
                            season = s,
                            episode = e,
                            title = "Episode $e",
                            sources = mutableListOf(source),
                        ),
                    )
                } else {
                    mutableListOf()
                }

                val normalizedGroup = if (type == MediaType.LIVE_TV) normalizeLiveChannelGroup(group, rawTitle) else ""

                out.add(
                    UnifiedMedia(
                        id = "${repo.id}_m3u_${counter++}",
                        title = cleanTitle.ifBlank { rawTitle },
                        year = if (type == MediaType.LIVE_TV) null else DeduplicationMerger.extractYearFromTitle(rawTitle),
                        poster = logo,
                        backdrop = logo,
                        rating = 0.0,
                        synopsis = group,
                        type = type,
                        sources = if (episodes.isEmpty()) mutableListOf(source) else mutableListOf(),
                        tmdbId = tmdb,
                        imdbId = imdb,
                        genres = listOfNotNull(group.takeIf { it.isNotBlank() }),
                        episodes = episodes,
                        channelGroup = normalizedGroup,
                        fallbackPoster = logo,
                    ),
                )
                pendingMeta = null
                pendingTitle = ""
            }
        }
        return out
    }

    fun normalizeLiveChannelGroup(raw: String, channelTitle: String = ""): String {
        val lower = raw.trim().lowercase(Locale.US)
        val titleLower = channelTitle.trim().lowercase(Locale.US)
        val rawMapped = when {
            lower.contains("kid") || lower.contains("cartoon") || lower.contains("animat") -> "Kids"
            lower.contains("sport") || lower.contains("cricket") || lower.contains("fancode") || lower.contains("football") -> "Sports"
            lower.contains("movie") || lower.contains("cinema") || lower.contains("film") -> "Movies"
            lower.contains("news") -> "News"
            lower.contains("music") -> "Music"
            lower.contains("devot") || lower.contains("spiritual") || lower.contains("relig") -> "Devotional"
            lower.contains("doc") || lower.contains("info") || lower.contains("science") -> "Infotainment"
            lower.contains("entertain") || lower.contains("gec") || lower.contains("comedy") -> "Entertainment"
            lower.contains("regional") || lower.contains("tamil") || lower.contains("telugu") ||
                lower.contains("odia") || lower.contains("punjabi") || lower.contains("bangla") ||
                lower.contains("marathi") || lower.contains("malayalam") || lower.contains("kannada") ||
                lower.contains("bhojpuri") || lower.contains("gujarati") -> "Regional"
            else -> ""
        }
        if (rawMapped.isNotEmpty() && rawMapped != "Regional") return rawMapped

        // Classify Indian channels accurately by channel name when upstream metadata omits category
        val inferredFromTitle = when {
            listOf(
                "kids", "cartoon", "pogo", "nick", "sonic", "disney", "hungama", "chutti",
                "kochu", "sony yay", "yay!", "discovery kids", "angry birds", "pokemon", "pokémon",
                "mattel", "gubbare", "bal bharat", "baby tv", "rongeen", "cartoon network", "etv bal",
            ).any { titleLower.contains(it) } -> "Kids"

            listOf(
                "sport", "cricket", "fancode", "star sports", "sony ten", "sony sports", "dd sports",
                "ten 1", "ten 2", "ten 3", "ten 5", "ten cricket", "eurosport", "jio events",
                "ipl", "kabaddi", " vs ", "match", "willow",
            ).any { titleLower.contains(it) } -> "Sports"

            listOf(
                "movie", "cinema", "cineplex", "star gold", "sony max", "sony wah", "zee cinema",
                "zee classic", "zee action", "zee bollywood", "zee anmol cinema", "&pictures", "&xplor",
                "b4u movies", "b4u kadak", "utv", "goldmines", "dhinchaak", "manoranjan", "filmy",
                "colors cineplex", "rishtey cineplex", "shemaroo", "star utsav movies", "maha movie",
                "movies now", "mnx", "mn+", "romedy", "hbo", "pix",
            ).any { titleLower.contains(it) } -> "Movies"

            listOf(
                "news", "aaj tak", "abp", "ndtv", "republic", "india tv", "tv9", "news18", "news 18",
                "dd news", "sansad", "cnbc", "et now", "mirror now", "times now", "wion", "zee news",
                "otv", "kanak", "kalinga", "argus", "sun news", "puthiya", "asianet news",
                "mathrubhumi", "manorama", "polimer", "tv5", "ntv", "abn", "sakshi", "ptc news",
                "bharat24", "good news today", "news nation", "news24", "news 24", "sudarshan",
            ).any { titleLower.contains(it) } -> "News"

            listOf(
                "music", "9xm", "9x ", "mtv", "7x ", "mastiii", "zing", "b4u music", "showbox",
                "sangeet", "mh1", "pitaara", "isai", "yrf", "7s music",
            ).any { titleLower.contains(it) } -> "Music"

            listOf(
                "aastha", "sanskar", "bhakti", "satsang", "sharnam", "ishwar", "dharma", "divya",
                "sadhna", "svbc", "hare krishna", "spiritual", "vedic", "peace tv", "madani",
            ).any { titleLower.contains(it) } -> "Devotional"

            listOf(
                "discovery", "nat geo", "national geographic", "animal planet", "history tv",
                "sony bbc earth", "travelxp", "food food", "epic tv", "epic ",
            ).any { titleLower.contains(it) } -> "Infotainment"

            listOf(
                "star plus", "star bharat", "colors", "sony tv", "sony sab", "sab tv", "zee tv",
                "zee anmol", "&tv", "dd national", "dd bharati", "dangal", "kapil", "big magic",
                "sun tv", "star vijay", "zee tamil", "star maa", "gemini tv", "etv", "asianet",
                "star jalsha", "zee bangla", "tarang", "zee sarthak", "sidharth", "ptc punjabi",
            ).any { titleLower.contains(it) } -> "Entertainment"

            else -> ""
        }
        return when {
            inferredFromTitle.isNotEmpty() -> inferredFromTitle
            rawMapped.isNotEmpty() -> rawMapped
            lower.isEmpty() || lower == "general" || lower == "india" || lower == "live tv" -> "General"
            else -> raw.trim().replaceFirstChar { it.uppercase(Locale.US) }
        }
    }

    fun isNonIndianLiveChannel(title: String, channelGroup: String): Boolean {
        val t = title.trim().lowercase(Locale.US)
        val g = channelGroup.trim().lowercase(Locale.US)
        val foreignPrefixes = listOf(
            "us|", "us:", "usa|", "usa:", "uk|", "uk:", "de|", "de:", "fr|", "fr:",
            "es|", "es:", "it|", "it:", "ru|", "ru:", "pk|", "pk:", "pak|", "pak:",
            "bd|", "bd:", "tr|", "tr:", "ar|", "ar:", "br|", "br:", "nl|", "nl:",
            "pl|", "pl:", "pt|", "pt:", "ca|", "ca:", "au|", "au:", "asia-pk", "asia-bd",
            "idn|", "id|",
        )
        if (foreignPrefixes.any { t.startsWith(it) || t.contains(" $it") }) return true
        val foreignGroups = listOf("pakistan", "united states", "united kingdom", "germany", "france", "bangladesh", "indonesia")
        if (foreignGroups.any { g == it }) return true
        return false
    }

    fun parseMediaType(
        rawType: String,
        genres: List<String>,
        hasEpisodes: Boolean = false,
        repoType: String = "",
    ): MediaType {
        val typeToken = rawType.trim().lowercase(Locale.US)
        val genreJoined = genres.joinToString(" ").lowercase(Locale.US)
        val combined = "$typeToken $genreJoined ${repoType.lowercase(Locale.US)}"

        return when {
            typeToken == "tv" || typeToken == "live" || typeToken == "livetv" || typeToken == "channel" ||
                repoType.equals("tv", ignoreCase = true) || repoType.equals("live", ignoreCase = true) -> MediaType.LIVE_TV
            combined.contains("anime") || combined.contains("donghua") -> MediaType.ANIME
            typeToken == "kids" || typeToken == "family" || typeToken == "children" ||
                genreJoined.contains("kids") || genreJoined.contains("family") || genreJoined.contains("children") ||
                genreJoined.contains("animation") || genreJoined.contains("cartoon") ||
                repoType.contains("kids", ignoreCase = true) || repoType.contains("cartoon", ignoreCase = true) -> MediaType.KIDS
            hasEpisodes || typeToken == "series" || typeToken == "tvseries" || typeToken == "tv_series" ||
                typeToken == "show" || typeToken == "tvshow" || typeToken == "kdrama" || typeToken == "webseries" ||
                repoType.contains("series", ignoreCase = true) -> MediaType.SERIES
            typeToken == "movie" || typeToken == "movies" || typeToken == "film" || typeToken == "cinema" ||
                typeToken == "feature" || repoType.contains("movie", ignoreCase = true) -> MediaType.MOVIE
            else -> MediaType.UNKNOWN
        }
    }

    fun encodeStremioPathSegment(rawId: String): String =
        runCatching {
            java.net.URLEncoder.encode(rawId.trim(), "UTF-8")
                .replace("+", "%20")
                .replace("%3A", ":")
                .replace("%3a", ":")
        }.getOrDefault(rawId.trim())

    internal fun extractCncEmbeddedSource(
        rawId: String,
        repo: OttRepositorySpec,
        baseHeaders: Map<String, String>,
    ): MediaSource? = extractCncEmbeddedData(rawId, repo, baseHeaders)?.first

    internal fun extractCncEmbeddedData(
        rawId: String,
        repo: OttRepositorySpec,
        baseHeaders: Map<String, String>,
    ): Pair<MediaSource, String>? = runCatching {
        if (!rawId.startsWith("cnc:", ignoreCase = true)) return null
        val b64 = rawId.substringAfter("cnc:").trim()
        if (b64.isEmpty()) return null
        val decoded = String(decodeBase64Lenient(b64), Charsets.UTF_8)

        // Format 1: `Provider::https://stream.url/master.m3u8` (used by TVGarden India etc.)
        val directIdx = decoded.indexOf("::http", ignoreCase = true)
        val jsonStart = decoded.indexOf('{')
        if (directIdx >= 0 && (jsonStart < 0 || directIdx < jsonStart)) {
            val directUrl = decoded.substring(directIdx + 2).trim()
            if (directUrl.startsWith("http://", true) || directUrl.startsWith("https://", true)) {
                return MediaSource(
                    providerName = repo.name,
                    playUrl = directUrl,
                    priority = repo.priority,
                    headers = baseHeaders,
                    isDirectCdn = directUrl.contains(".m3u8", true) || directUrl.contains(".mp4", true),
                ) to ""
            }
        }

        // Format 2: `PREFIX:{...json...}`
        if (jsonStart < 0) return null
        val jsonObj = JSONObject(decoded.substring(jsonStart))
        val streamUrl = jsonObj.optString("url", "").trim()
        if (!streamUrl.startsWith("http://", true) && !streamUrl.startsWith("https://", true)) {
            return null
        }
        val merged = LinkedHashMap<String, String>(baseHeaders)
        jsonObj.optString("userAgent", "").trim().takeIf { it.isNotEmpty() }?.let {
            merged["User-Agent"] = it
        }
        jsonObj.optString("cookie", "").trim().takeIf { it.isNotEmpty() }?.let {
            merged["Cookie"] = it
        }
        jsonObj.optJSONObject("headers")?.let { hObj ->
            val keys = hObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = hObj.optString(k, "").trim()
                if (k.isNotBlank() && v.isNotBlank()) merged[k] = v
            }
        }
        val embeddedGroup = firstNonBlank(jsonObj, "nation", "section", "group", "category").orEmpty()
        MediaSource(
            providerName = repo.name,
            playUrl = streamUrl,
            priority = repo.priority,
            headers = merged,
            isDirectCdn = streamUrl.contains(".m3u8", true) || streamUrl.contains(".mp4", true),
        ) to embeddedGroup
    }.getOrNull()

    private fun decodeBase64Lenient(input: String): ByteArray {
        val clean = input.replace('-', '+').replace('_', '/').filter { !it.isWhitespace() }
        val table = IntArray(256) { -1 }
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        alphabet.forEachIndexed { idx, ch -> table[ch.code] = idx }
        val out = java.io.ByteArrayOutputStream((clean.length * 3) / 4 + 4)
        var buf = 0
        var bits = 0
        for (ch in clean) {
            if (ch == '=') break
            val v = table.getOrElse(ch.code) { -1 }
            if (v < 0) continue
            buf = (buf shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buf shr bits) and 0xFF)
            }
        }
        return out.toByteArray()
    }

    private fun firstNonBlank(obj: JSONObject, vararg keys: String): String? {
        keys.forEach { key ->
            if (obj.has(key) && !obj.isNull(key)) {
                val valStr = obj.optString(key, "").trim()
                if (valStr.isNotEmpty() && !valStr.equals("null", ignoreCase = true)) {
                    return valStr
                }
            }
        }
        return null
    }

    private fun parseStringList(arr: JSONArray?, fallbackCsv: String): List<String> {
        if (arr != null && arr.length() > 0) {
            return buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "").trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }
        if (fallbackCsv.isBlank()) return emptyList()
        return fallbackCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun parseHeadersMap(obj: JSONObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val map = linkedMapOf<String, String>()
        val iter = obj.keys()
        while (iter.hasNext()) {
            val k = iter.next()
            val v = obj.optString(k, "").trim()
            if (k.isNotBlank() && v.isNotBlank()) map[k] = v
        }
        return map
    }
}
