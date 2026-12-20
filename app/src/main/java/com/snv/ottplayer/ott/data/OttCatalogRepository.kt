package com.snv.ottplayer.ott.data

import android.content.Context
import com.snv.ottplayer.data.remote.RemotePlaylistConfigLoader
import com.snv.ottplayer.data.remote.RemotePlaylistConfigParser
import com.snv.ottplayer.ott.dedup.DeduplicationMerger
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import com.snv.ottplayer.ott.model.EpisodeItem
import com.snv.ottplayer.ott.model.MediaSource
import com.snv.ottplayer.ott.model.MediaType
import com.snv.ottplayer.ott.model.OttRepositorySpec
import com.snv.ottplayer.ott.model.ResolvedMediaStream
import com.snv.ottplayer.ott.model.UnifiedMedia
import com.snv.ottplayer.player.network.NetworkClients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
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
        if (trimmed.startsWith("/")) return "https://image.tmdb.org/t/p/w342$trimmed"
        return TMDB_SIZE_REGEX.replace(trimmed) { mr -> "${mr.groupValues[1]}w342${mr.groupValues[3]}" }
    }

    fun optimizeBackdrop(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("/")) return "https://image.tmdb.org/t/p/w780$trimmed"
        return TMDB_SIZE_REGEX.replace(trimmed) { mr -> "${mr.groupValues[1]}w780${mr.groupValues[3]}" }
    }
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
    private val configLoader = RemotePlaylistConfigLoader(context, httpClient)
    private val fetchClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(10_000L, TimeUnit.MILLISECONDS)
        .readTimeout(15_000L, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val syncMutex = Mutex()
    private val catalogById = ConcurrentHashMap<String, UnifiedMedia>()
    private val resolvedStreamsCache = ConcurrentHashMap<String, List<ResolvedMediaStream>>()

    @Volatile
    private var cachedCatalog: List<UnifiedMedia> = emptyList()

    @Volatile
    private var stremioStreamBases: List<StremioEndpointSpec> = emptyList()

    @Volatile
    private var stremioMetaBases: List<StremioEndpointSpec> = emptyList()

    @Volatile
    private var activeReposSnapshot: List<OttRepositorySpec> = emptyList()

    private data class StremioEndpointSpec(
        val name: String,
        val baseUrl: String,
        val priority: Int,
        val headers: Map<String, String>,
    )

    fun getCachedCatalog(): List<UnifiedMedia> = cachedCatalog

    fun getMediaById(id: String): UnifiedMedia? = catalogById[id]

    fun cacheResolvedStreams(key: String, streams: List<ResolvedMediaStream>) {
        resolvedStreamsCache[key] = streams
    }

    fun getCachedResolvedStreams(key: String): List<ResolvedMediaStream>? = resolvedStreamsCache[key]

    suspend fun loadMergedCatalog(forceRefresh: Boolean = false): OttCatalogLoadOutcome =
        syncMutex.withLock {
            if (!forceRefresh && cachedCatalog.isNotEmpty()) {
                return@withLock OttCatalogLoadOutcome(
                    items = cachedCatalog,
                    repositoriesConfigured = 1,
                    repositoriesSucceeded = 1,
                    rawItemCount = cachedCatalog.size,
                )
            }

            withContext(Dispatchers.IO) {
                val rawRepos = configLoader.loadOttRepositories(forceRefreshConfig = forceRefresh)
                // Deduplicate identical repository endpoints (e.g. same manifest URL listed under multiple sections)
                val repos = rawRepos.distinctBy { RemotePlaylistConfigParser.normalizeOttUrl(it.url).trim().trimEnd('/') }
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
                val perRepoResults = coroutineScope {
                    repos.map { repo ->
                        async {
                            withTimeoutOrNull(20_000L) {
                                fetchRepositoryOutcome(repo)
                            }
                        }
                    }.awaitAll()
                }

                val rawItems = mutableListOf<UnifiedMedia>()
                val discoveredStreamBases = mutableListOf<StremioEndpointSpec>()
                val discoveredMetaBases = mutableListOf<StremioEndpointSpec>()
                var successCount = 0
                var detectedCloudStreamBinaryRepo = false
                perRepoResults.forEach { result ->
                    if (result != null) {
                        successCount++
                        rawItems.addAll(result.items)
                        result.streamBase?.let(discoveredStreamBases::add)
                        result.metaBase?.let(discoveredMetaBases::add)
                        if (result.isCloudStreamBinaryRepo) {
                            detectedCloudStreamBinaryRepo = true
                        }
                    }
                }
                stremioStreamBases = discoveredStreamBases.distinctBy { it.baseUrl }
                stremioMetaBases = discoveredMetaBases.distinctBy { it.baseUrl }

                // Attach discovered Stremio stream addons & strictly filter out UNKNOWN / unplayable items
                val enrichedItems = rawItems.mapNotNull { item ->
                    if (item.type == MediaType.UNKNOWN) return@mapNotNull null
                    val imdbLookup = DeduplicationMerger.normalizeImdbId(item.imdbId)
                    val streamLookupId = imdbLookup
                        ?: DeduplicationMerger.normalizeTmdbId(item.tmdbId)?.let { "tmdb:$it" }
                        ?: item.externalId?.takeIf { it.isNotBlank() }
                    val updatedItem = if (streamLookupId != null && stremioStreamBases.isNotEmpty() && item.type != MediaType.LIVE_TV) {
                        val isEpisodicType = item.type == MediaType.SERIES || item.type == MediaType.ANIME
                        val stremioType = if (isEpisodicType) "series" else "movie"
                        val encodedLookupId = OttFeedParser.encodeStremioPathSegment(streamLookupId)
                        val extraSources = stremioStreamBases.flatMap { endpoint ->
                            buildList {
                                if (isEpisodicType && !streamLookupId.contains(':')) {
                                    add(
                                        MediaSource(
                                            providerName = endpoint.name,
                                            playUrl = "${endpoint.baseUrl}/stream/series/$encodedLookupId:1:1.json",
                                            priority = endpoint.priority,
                                            headers = endpoint.headers,
                                        ),
                                    )
                                }
                                add(
                                    MediaSource(
                                        providerName = endpoint.name,
                                        playUrl = "${endpoint.baseUrl}/stream/$stremioType/$encodedLookupId.json",
                                        priority = if (isEpisodicType) endpoint.priority + 1 else endpoint.priority,
                                        headers = endpoint.headers,
                                    ),
                                )
                            }
                        }
                        val combinedSources = (item.sources + extraSources)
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

                val merged = DeduplicationMerger.merge(enrichedItems)
                cachedCatalog = merged
                catalogById.clear()
                merged.forEach { catalogById[it.id] = it }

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

    /**
     * Lazy on-demand Stremio `/meta/{type}/{id}.json` enrichment when opening Series/Movie detail:
     * tries configured Stremio meta addons first, then falls back to public Cinemeta for IMDb IDs
     * so all series/anime populate full seasons, episodes (`tt...:season:episode`), and cast/synopsis.
     */
    suspend fun enrichMediaDetailsIfNeeded(mediaId: String): UnifiedMedia? = withContext(Dispatchers.IO) {
        val existing = catalogById[mediaId] ?: return@withContext null
        val imdbLookup = DeduplicationMerger.normalizeImdbId(existing.imdbId)
        val lookupId = imdbLookup
            ?: existing.externalId?.takeIf { it.isNotBlank() }
            ?: return@withContext existing
        val needsEpisodes = existing.type == MediaType.SERIES || existing.type == MediaType.ANIME
        val shouldFetchStremioMeta = (needsEpisodes && existing.episodes.isEmpty()) || existing.synopsis.isBlank()

        if (!shouldFetchStremioMeta) return@withContext existing

        val stremioType = if (existing.type == MediaType.SERIES || existing.type == MediaType.ANIME) "series" else "movie"
        val encodedExt = existing.externalId?.takeIf { it.isNotBlank() }?.let { OttFeedParser.encodeStremioPathSegment(it) }
        val encodedImdb = imdbLookup?.let { OttFeedParser.encodeStremioPathSegment(it) }

        val candidateEndpoints = stremioMetaBases.toMutableList()
        if (imdbLookup != null && candidateEndpoints.none { it.baseUrl.contains("v3-cinemeta.strem.io", ignoreCase = true) }) {
            candidateEndpoints.add(
                StremioEndpointSpec(
                    name = "Cinemeta",
                    baseUrl = "https://v3-cinemeta.strem.io",
                    priority = 99,
                    headers = emptyMap(),
                ),
            )
        }

        val streamPairs = stremioStreamBases.map { Triple(it.name, it.baseUrl, it.priority to it.headers) }
        for (metaEndpoint in candidateEndpoints) {
            val isCinemeta = metaEndpoint.baseUrl.contains("v3-cinemeta.strem.io", ignoreCase = true)
            val idToFetch = if (isCinemeta) encodedImdb else (encodedExt ?: encodedImdb)
            if (idToFetch.isNullOrBlank()) continue
            val metaBody = executeHttpGetText("${metaEndpoint.baseUrl}/meta/$stremioType/$idToFetch.json", metaEndpoint.headers)
                ?: continue
            val updated = OttFeedParser.parseStremioMetaOverlay(
                rawJson = metaBody,
                baseMedia = existing,
                streamBases = streamPairs,
            )
            if (updated != null && (!needsEpisodes || updated.episodes.isNotEmpty() || updated.synopsis.isNotBlank())) {
                catalogById[mediaId] = updated
                if (!needsEpisodes || updated.episodes.isNotEmpty()) {
                    return@withContext updated
                }
            }
        }
        catalogById[mediaId] ?: existing
    }

    /**
     * Queries Archive.org / Stremio search-enabled catalogs remotely and merges with local catalog.
     */
    suspend fun searchRemoteCatalogs(query: String): List<UnifiedMedia> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 3 || activeReposSnapshot.isEmpty()) return@withContext emptyList()
        val encoded = java.net.URLEncoder.encode(clean, "UTF-8").replace("+", "%20")

        val extraResults = coroutineScope {
            activeReposSnapshot.map { repo ->
                async {
                    withTimeoutOrNull(7_000L) {
                        val normUrl = RemotePlaylistConfigParser.normalizeOttUrl(repo.url)
                        when {
                            normUrl.contains("archive.org/advancedsearch.php", ignoreCase = true) -> {
                                val searchUrl = "https://archive.org/advancedsearch.php?q=title:($encoded)+AND+mediatype:(movies)&fl[]=identifier,title,year,description,subject&sort[]=downloads+desc&rows=18&page=1&output=json"
                                val body = executeHttpGetText(searchUrl, repo.headers) ?: return@withTimeoutOrNull emptyList()
                                OttFeedParser.parseJsonCatalog(body, repo)
                            }
                            normUrl.endsWith("/manifest.json", ignoreCase = true) -> {
                                val base = normUrl.substringBeforeLast("/manifest.json").trimEnd('/')
                                val collected = mutableListOf<UnifiedMedia>()
                                listOf("movie", "series").forEach { mType ->
                                    val body = executeHttpGetText("$base/catalog/$mType/top/search=$encoded.json", repo.headers)
                                    if (!body.isNullOrBlank()) {
                                        collected.addAll(OttFeedParser.parseJsonCatalog(body, repo))
                                    }
                                }
                                collected
                            }
                            else -> emptyList()
                        }
                    }.orEmpty()
                }
            }.awaitAll().flatten()
        }

        if (extraResults.isEmpty()) return@withContext emptyList()
        val merged = DeduplicationMerger.merge(cachedCatalog + extraResults)
        merged.forEach { catalogById.putIfAbsent(it.id, it) }
        merged.filter { item ->
            item.title.contains(clean, ignoreCase = true) ||
                item.genres.any { it.contains(clean, ignoreCase = true) } ||
                item.cast.any { it.contains(clean, ignoreCase = true) }
        }
    }

    private data class RepoFetchResult(
        val items: List<UnifiedMedia>,
        val isCloudStreamBinaryRepo: Boolean = false,
        val streamBase: StremioEndpointSpec? = null,
        val metaBase: StremioEndpointSpec? = null,
    )

    private suspend fun fetchRepositoryOutcome(repo: OttRepositorySpec): RepoFetchResult? {
        val normalizedUrl = RemotePlaylistConfigParser.normalizeOttUrl(repo.url)
        val httpUrl = normalizedUrl.toHttpUrlOrNull() ?: return null
        val body = executeHttpGetText(httpUrl.toString(), repo.headers) ?: return null
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return RepoFetchResult(emptyList())

        // Handle CloudStream repo.json (`pluginLists`) and Stremio Addon `manifest.json` cleanly
        if (trimmed.startsWith("{")) {
            val rootObj = runCatching { JSONObject(trimmed) }.getOrNull()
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

            // Stremio Addon manifest.json support (`catalogs` + `/catalog/{type}/{id}.json` + `meta`/`stream` detection)
            val isStremioManifest = rootObj != null &&
                (rootObj.has("catalogs") || rootObj.has("resources")) &&
                rootObj.has("id") &&
                !rootObj.has("metas") &&
                !rootObj.has("items") &&
                !rootObj.has("response")
            if (isStremioManifest) {
                val cleanManifestObj = rootObj!!
                val baseUrl = httpUrl.toString().substringBeforeLast("/manifest.json").trimEnd('/')
                val supportsStreams = stremioSupportsResource(cleanManifestObj, "stream")
                val supportsMeta = stremioSupportsResource(cleanManifestObj, "meta")
                val endpoint = StremioEndpointSpec(
                    name = repo.name,
                    baseUrl = baseUrl,
                    priority = repo.priority,
                    headers = repo.headers,
                )
                val stremioCatalogs = rootObj.optJSONArray("catalogs")
                val collected = mutableListOf<UnifiedMedia>()
                if (stremioCatalogs != null) {
                    val prioritizedCatalogs = buildList {
                        for (i in 0 until stremioCatalogs.length()) {
                            val cat = stremioCatalogs.optJSONObject(i) ?: continue
                            val catType = cat.optString("type", "").trim()
                            val catId = cat.optString("id", "").trim()
                            if (catType.isEmpty() || catId.isEmpty()) continue
                            val hasRequiredSearch = cat.optJSONArray("extra")?.let { exArr ->
                                (0 until exArr.length()).any { idx ->
                                    val ex = exArr.optJSONObject(idx)
                                    ex?.optString("name", "").equals("search", true) && ex?.optBoolean("isRequired", false) == true
                                }
                            } == true
                            if (hasRequiredSearch) continue
                            val lowerId = catId.lowercase(Locale.US)
                            val lowerName = cat.optString("name", "").lowercase(Locale.US)
                            if (lowerId.contains("last-videos") || lowerId.contains("calendar-videos")) continue
                            // Skip web-page-only scrapers like Footballia when real video catalogs exist
                            val htmlPagePenalty = if (lowerId.contains("footballia") || lowerName.contains("highlights")) 100 else 0
                            val priorityScore = when {
                                catType.equals("movie", true) || catType.equals("series", true) || catType.equals("anime", true) -> 0
                                lowerId.contains("india") || lowerId.contains("hindi") -> 5
                                lowerId.contains("kids") || lowerId.contains("news") || lowerId.contains("movies") -> 10
                                lowerId.contains("bdix") || lowerId.contains("iptvorg") || lowerId.contains("tvgarden") || lowerId.contains("clown") -> 15
                                else -> 30
                            } + htmlPagePenalty
                            add(priorityScore to (catType to catId))
                        }
                    }
                        .sortedBy { it.first }
                        .take(14)
                        .map { it.second }

                    val catalogBatches = coroutineScope {
                        prioritizedCatalogs.map { (catType, catId) ->
                            async {
                                withTimeoutOrNull(8_000L) {
                                    val catUrl = "$baseUrl/catalog/$catType/$catId.json"
                                    val catBody = executeHttpGetText(catUrl, repo.headers)?.trim().orEmpty()
                                    if (catBody.isEmpty()) {
                                        emptyList()
                                    } else {
                                        val forcedLiveType = if (catType.equals("tv", true) || catType.equals("live", true)) {
                                            MediaType.LIVE_TV
                                        } else {
                                            null
                                        }
                                        OttFeedParser.parseJsonCatalog(
                                            rawJson = catBody,
                                            repo = repo,
                                            stremioStreamBaseUrl = if (supportsStreams) baseUrl else null,
                                            allowDeferredSources = true,
                                            forcedType = forcedLiveType,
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
                    streamBase = if (supportsStreams) endpoint else null,
                    metaBase = if (supportsMeta) endpoint else null,
                )
            }
        }

        val items = if (repo.type.equals("m3u", ignoreCase = true) || trimmed.startsWith("#EXTM3U", true)) {
            OttFeedParser.parseVodM3u(trimmed, repo)
        } else {
            OttFeedParser.parseJsonCatalog(trimmed, repo, allowDeferredSources = true)
        }
        return RepoFetchResult(items = items, isCloudStreamBinaryRepo = false)
    }

    private fun stremioSupportsResource(manifest: JSONObject, resourceName: String): Boolean {
        val arr = manifest.optJSONArray("resources") ?: return false
        for (i in 0 until arr.length()) {
            val str = arr.optString(i, "")
            if (str.equals(resourceName, ignoreCase = true)) return true
            val obj = arr.optJSONObject(i)
            if (obj?.optString("name", "").equals(resourceName, ignoreCase = true)) return true
        }
        return false
    }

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

    fun parseJsonCatalog(
        rawJson: String,
        repo: OttRepositorySpec,
        stremioStreamBaseUrl: String? = null,
        allowDeferredSources: Boolean = false,
        forcedType: MediaType? = null,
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
                )?.let(out::add)
            }
            return out
        }

        val array = if (trimmed.startsWith("[")) JSONArray(trimmed) else return emptyList()
        val out = ArrayList<UnifiedMedia>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            parseJsonMediaItem(obj, repo, i, stremioStreamBaseUrl, allowDeferredSources, forcedType)?.let(out::add)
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

    fun parseStremioMetaOverlay(
        rawJson: String,
        baseMedia: UnifiedMedia,
        streamBases: List<Triple<String, String, Pair<Int, Map<String, String>>>>,
    ): UnifiedMedia? = runCatching {
        val meta = JSONObject(rawJson).optJSONObject("meta") ?: return null
        val synopsis = firstNonBlank(meta, "description", "overview") ?: baseMedia.synopsis
        val backdrop = firstNonBlank(meta, "background", "poster") ?: baseMedia.backdrop
        val cast = parseStringList(meta.optJSONArray("cast"), meta.optString("cast", ""))
            .ifEmpty { baseMedia.cast }
        val genres = parseStringList(meta.optJSONArray("genres"), meta.optString("genre", ""))
            .ifEmpty { baseMedia.genres }

        val episodes = mutableListOf<EpisodeItem>()
        val imdbLookup = DeduplicationMerger.normalizeImdbId(baseMedia.imdbId)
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
                val epSources = streamBases.flatMap { (name, baseUrl, prioHeaders) ->
                    buildList {
                        if (epId.isNotEmpty()) {
                            val encodedEp = encodeStremioPathSegment(epId)
                            add(
                                MediaSource(
                                    providerName = name,
                                    playUrl = "$baseUrl/stream/series/$encodedEp.json",
                                    priority = prioHeaders.first,
                                    headers = prioHeaders.second,
                                ),
                            )
                        }
                        if (imdbEpId != null && imdbEpId != epId) {
                            add(
                                MediaSource(
                                    providerName = "$name (IMDb)",
                                    playUrl = "$baseUrl/stream/series/$imdbEpId.json",
                                    priority = prioHeaders.first + 1,
                                    headers = prioHeaders.second,
                                ),
                            )
                        }
                    }
                }.distinctBy { it.playUrl }.toMutableList()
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
            synopsis = synopsis,
            backdrop = backdrop,
            cast = cast,
            genres = genres,
            episodes = if (episodes.isNotEmpty()) episodes else baseMedia.episodes,
        )
    }.getOrNull()

    private fun parseJsonMediaItem(
        obj: JSONObject,
        repo: OttRepositorySpec,
        index: Int,
        stremioStreamBaseUrl: String? = null,
        allowDeferredSources: Boolean = false,
        forcedType: MediaType? = null,
        isTmdbTrendingFeed: Boolean = false,
    ): UnifiedMedia? {
        val title = firstNonBlank(obj, "title", "name", "original_title", "originalTitle") ?: return null
        val isAdult = obj.optBoolean("adult", false)
        if (isAdult) return null

        val voteCount = if (obj.has("vote_count") && !obj.isNull("vote_count")) {
            obj.optInt("vote_count", -1).takeIf { it >= 0 }
        } else {
            null
        }
        val tmdbId = firstNonBlank(obj, "tmdbId", "tmdb_id")
            ?: obj.optInt("id", 0).takeIf { it > 0 && (isTmdbTrendingFeed || obj.has("poster_path") || obj.has("backdrop_path")) }?.toString()
        val imdbId = firstNonBlank(obj, "imdbId", "imdb_id", "imdb")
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
        if (rawItemId?.startsWith("cnc:", ignoreCase = true) == true) {
            extractCncEmbeddedSource(rawItemId, repo, itemHeaders)?.let { directCncSource ->
                sources.add(directCncSource)
            }
        }
        if (episodes.isEmpty() && !stremioStreamBaseUrl.isNullOrBlank() && !rawItemId.isNullOrBlank()) {
            val stremioType = when {
                type == MediaType.LIVE_TV -> rawTypeStr.ifBlank { "tv" }
                type == MediaType.SERIES || type == MediaType.ANIME -> "series"
                rawTypeStr.isNotBlank() && !rawTypeStr.equals("HdHub", ignoreCase = true) -> rawTypeStr
                else -> "movie"
            }
            val encodedId = encodeStremioPathSegment(rawItemId)
            val isEpisodic = type == MediaType.SERIES || type == MediaType.ANIME
            if (isEpisodic && !rawItemId.contains(':')) {
                sources.add(
                    MediaSource(
                        providerName = repo.name,
                        playUrl = "$stremioStreamBaseUrl/stream/series/$encodedId:1:1.json",
                        priority = repo.priority,
                        headers = itemHeaders,
                    ),
                )
            }
            sources.add(
                MediaSource(
                    providerName = repo.name,
                    playUrl = "$stremioStreamBaseUrl/stream/$stremioType/$encodedId.json",
                    priority = if (isEpisodic) repo.priority + 1 else repo.priority,
                    headers = itemHeaders,
                ),
            )
        }

        if (sources.isEmpty() && episodes.isEmpty() && !(allowDeferredSources && (!imdbId.isNullOrBlank() || !tmdbId.isNullOrBlank() || !rawItemId.isNullOrBlank()))) {
            return null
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
            channelGroup = if (type == MediaType.LIVE_TV) channelGroup.ifBlank { "Live TV" } else "",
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

                val normalizedGroup = if (type == MediaType.LIVE_TV) normalizeLiveChannelGroup(group) else ""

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

    private fun normalizeLiveChannelGroup(raw: String): String {
        val lower = raw.trim().lowercase(Locale.US)
        return when {
            lower.isEmpty() -> "General"
            lower.contains("news") -> "News"
            lower.contains("sport") || lower.contains("cricket") -> "Sports"
            lower.contains("kid") || lower.contains("cartoon") -> "Kids"
            lower.contains("movie") || lower.contains("cinema") -> "Movies"
            lower.contains("music") -> "Music"
            lower.contains("doc") || lower.contains("info") -> "Infotainment"
            lower.contains("devot") || lower.contains("spiritual") -> "Devotional"
            else -> raw.trim().replaceFirstChar { it.uppercase(Locale.US) }
        }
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
    ): MediaSource? = runCatching {
        if (!rawId.startsWith("cnc:", ignoreCase = true)) return null
        val b64 = rawId.substringAfter("cnc:").trim()
        if (b64.isEmpty()) return null
        val decoded = String(decodeBase64Lenient(b64), Charsets.UTF_8)
        val jsonStart = decoded.indexOf('{')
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
        MediaSource(
            providerName = repo.name,
            playUrl = streamUrl,
            priority = repo.priority,
            headers = merged,
            isDirectCdn = streamUrl.contains(".m3u8", true) || streamUrl.contains(".mp4", true),
        )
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
