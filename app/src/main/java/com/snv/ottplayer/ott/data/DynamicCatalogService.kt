package com.snv.ottplayer.ott.data

import android.content.Context
import android.util.Log
import com.snv.ottplayer.data.remote.RemotePlaylistConfigParser
import com.snv.ottplayer.ott.dedup.DeduplicationMerger
import com.snv.ottplayer.ott.model.MediaType
import com.snv.ottplayer.ott.model.OttRepositorySpec
import com.snv.ottplayer.ott.model.UnifiedMedia
import com.snv.ottplayer.ott.resolver.ContentIdSource
import com.snv.ottplayer.ott.resolver.IdResolver
import com.snv.ottplayer.ott.resolver.ResolvedContentKind
import com.snv.ottplayer.player.network.NetworkClients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

@Serializable
data class DynamicCatalogRow(
    val rowId: String,
    val title: String,
    val catalogType: String,
    val items: List<UnifiedMedia>,
)

@Serializable
private data class DynamicCatalogDiskCache(
    val savedAtMs: Long,
    val manifestUrl: String,
    val rows: List<DynamicCatalogRow>,
)

/**
 * Dynamic AIOMetadata / Stremio manifest catalog service (Phase 2):
 * - Gated cleanly by remote flag `features.use_dynamic_catalog`
 * - Uses strict 8s timeout, 6-hour local cache, try-catch, and never blocks or blanks the UI
 * - Always falls back seamlessly to `legacyHardcodedRows` on disabled flag, offline, 404, or empty manifest
 */
class DynamicCatalogService(
    context: Context,
    httpClient: OkHttpClient,
) {
    companion object {
        private const val TAG = "DynamicCatalogService"
        private const val CACHE_FILE_NAME = "ott_dynamic_catalog_rows_v1.json"
        const val REQUEST_TIMEOUT_MS = 8_000L
        const val CACHE_TTL_MS = 6L * 60L * 60L * 1000L
        private const val MAX_CATALOGS_PER_MANIFEST = 14
    }

    private val appContext = context.applicationContext
    private val client: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .writeTimeout(REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        isLenient = true
    }

    @Volatile
    private var memoryCache: DynamicCatalogDiskCache? = null

    fun selectPrimaryManifestRepo(repositories: List<OttRepositorySpec>): OttRepositorySpec? {
        val eligible = repositories
            .filter { it.enabled && it.url.isNotBlank() && !it.type.equals("tv", true) && !it.type.equals("nuvio", true) }
            .sortedBy { it.priority }
        return eligible.firstOrNull { it.type.equals("catalog", true) }
            ?: eligible.firstOrNull { it.priority == 1 }
            ?: eligible.firstOrNull()
    }

    suspend fun loadHomeRows(
        primaryRepo: OttRepositorySpec?,
        useDynamicCatalog: Boolean,
        forceRefresh: Boolean = false,
        enrichItems: (List<UnifiedMedia>) -> List<UnifiedMedia> = { it },
        legacyHardcodedRows: suspend () -> List<DynamicCatalogRow>,
    ): List<DynamicCatalogRow> = withContext(Dispatchers.IO) {
        if (!useDynamicCatalog || primaryRepo == null) {
            return@withContext legacyHardcodedRows()
        }

        val normalizedManifestUrl = RemotePlaylistConfigParser.normalizeOttUrl(primaryRepo.url)
        val now = System.currentTimeMillis()

        if (!forceRefresh) {
            val cached = readValidCache(normalizedManifestUrl, now)
            if (cached != null && cached.rows.isNotEmpty()) {
                return@withContext cached.rows.map { r -> r.copy(items = enrichItems(r.items)) }
            }
        }

        return@withContext try {
            val fetchedRows = withTimeoutOrNull(REQUEST_TIMEOUT_MS * 2L) {
                fetchRowsFromManifest(primaryRepo, normalizedManifestUrl, enrichItems)
            }.orEmpty()

            if (fetchedRows.isEmpty()) {
                Log.w(TAG, "Dynamic manifest returned 0 rows for $normalizedManifestUrl — falling back to legacy rows")
                legacyHardcodedRows()
            } else {
                writeCache(
                    DynamicCatalogDiskCache(
                        savedAtMs = now,
                        manifestUrl = normalizedManifestUrl,
                        rows = fetchedRows,
                    ),
                )
                fetchedRows
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Dynamic catalog load failed (${t.message}) — falling back to legacy rows")
            legacyHardcodedRows()
        }
    }

    internal suspend fun fetchRowsFromManifest(
        repo: OttRepositorySpec,
        manifestUrl: String,
        enrichItems: (List<UnifiedMedia>) -> List<UnifiedMedia>,
    ): List<DynamicCatalogRow> {
        var resolvedManifestUrl: String? = null
        var manifestBody: String? = null
        for (candidate in RemotePlaylistConfigParser.toManifestFetchCandidates(manifestUrl)) {
            if (candidate.toHttpUrlOrNull() == null) continue
            val body = withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
                executeGetText(candidate, repo.headers)
            }
            if (!body.isNullOrBlank() && body.trimStart().startsWith("{")) {
                resolvedManifestUrl = candidate
                manifestBody = body
                break
            }
        }
        val bodyText = manifestBody ?: return emptyList()

        val root = runCatching { JSONObject(bodyText) }.getOrNull() ?: return emptyList()
        val catalogsArr = root.optJSONArray("catalogs") ?: return emptyList()
        val (baseUrl, querySuffix) = RemotePlaylistConfigParser.splitStremioBaseAndQuery(
            resolvedManifestUrl ?: manifestUrl,
        )
        val endpointBuilder = com.snv.ottplayer.ott.model.OttStremioEndpointSpec(
            name = repo.name,
            baseUrl = baseUrl,
            priority = repo.priority,
            headers = repo.headers,
            category = repo.category,
            querySuffix = querySuffix,
        )

        val specs = mutableListOf<Triple<String, String, String>>() // (type, id, originalName)
        for (i in 0 until catalogsArr.length()) {
            val cat = catalogsArr.optJSONObject(i) ?: continue
            val catType = cat.optString("type", "").trim()
            val catId = cat.optString("id", "").trim()
            val catName = cat.optString("name", "").trim().ifEmpty { catId }
            if (catType.isEmpty() || catId.isEmpty()) continue
            val lowerType = catType.lowercase(Locale.US)
            if (lowerType == "tv" || lowerType == "live") continue

            var requiresSearch = false
            cat.optJSONArray("extra")?.let { extraArr ->
                for (j in 0 until extraArr.length()) {
                    val ex = extraArr.optJSONObject(j) ?: continue
                    if (ex.optString("name", "").equals("search", true) && ex.optBoolean("isRequired", false)) {
                        requiresSearch = true
                    }
                }
            }
            if (requiresSearch) continue

            specs.add(Triple(catType, catId, catName))
            if (specs.size >= MAX_CATALOGS_PER_MANIFEST) break
        }

        if (specs.isEmpty()) return emptyList()

        val fetched = coroutineScope {
            specs.mapIndexed { idx, (catType, catId, catName) ->
                async {
                    val encodedType = OttFeedParser.encodeStremioPathSegment(catType)
                    val encodedId = OttFeedParser.encodeStremioPathSegment(catId)
                    val catalogUrl = endpointBuilder.buildResourceUrl("catalog/$encodedType/$encodedId.json")
                    val body = withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
                        executeGetText(catalogUrl, repo.headers)
                    } ?: return@async null

                    val parsedItems = parseManifestCatalogMetas(body, repo, catType)
                    if (parsedItems.isEmpty()) return@async null
                    val enriched = enrichItems(parsedItems)
                    DynamicCatalogRow(
                        rowId = "dyn_${idx}_${catType.lowercase(Locale.US)}_${catId.lowercase(Locale.US)}",
                        title = catName, // Preserve original manifest catalog name without renaming
                        catalogType = catType.lowercase(Locale.US),
                        items = enriched,
                    )
                }
            }.awaitAll().filterNotNull()
        }

        return fetched
    }

    internal fun parseManifestCatalogMetas(
        rawJson: String,
        repo: OttRepositorySpec,
        catalogType: String,
    ): List<UnifiedMedia> = runCatching {
        val root = JSONObject(rawJson)
        val metas = root.optJSONArray("metas") ?: root.optJSONArray("items") ?: JSONArray()
        val typeLower = catalogType.trim().lowercase(Locale.US)
        val strictMediaType = when (typeLower) {
            "anime" -> MediaType.ANIME
            "series", "show" -> MediaType.SERIES
            "movie" -> MediaType.MOVIE
            else -> MediaType.UNKNOWN
        }
        if (strictMediaType == MediaType.UNKNOWN) return emptyList()

        buildList {
            for (i in 0 until metas.length()) {
                val obj = metas.optJSONObject(i) ?: continue
                val title = obj.optString("name", "").trim()
                    .ifEmpty { obj.optString("title", "").trim() }
                if (title.isEmpty()) continue

                val rawItemId = obj.optString("id", "").trim()
                val rawPoster = obj.optString("poster", "").trim()
                val rawBg = obj.optString("background", "").trim().ifEmpty { rawPoster }
                if (rawPoster.isEmpty()) continue

                val explicitTmdb = obj.optString("tmdbId", "").trim()
                    .ifEmpty { obj.optString("tmdb_id", "").trim() }
                    .ifEmpty { obj.optString("moviedb_id", "").trim() }
                val explicitImdb = obj.optString("imdbId", "").trim()
                    .ifEmpty { obj.optString("imdb_id", "").trim() }

                val parsedId = IdResolver.parseContentId(
                    rawId = rawItemId.ifEmpty { explicitTmdb },
                    rawType = typeLower,
                    mediaType = strictMediaType,
                    tmdbIdHint = explicitTmdb.takeIf { it.isNotEmpty() },
                    imdbIdHint = explicitImdb.takeIf { it.isNotEmpty() },
                )

                val resolvedTmdbId = if (parsedId.source == ContentIdSource.TMDB) parsedId.id else explicitTmdb.takeIf { it.all(Char::isDigit) && it.isNotEmpty() }
                val resolvedImdbId = if (parsedId.source == ContentIdSource.IMDB) parsedId.id else DeduplicationMerger.normalizeImdbId(explicitImdb)

                // Avoid TMDB movie vs tv numeric ID collision in item map keys
                val canonicalId = when {
                    rawItemId.isNotEmpty() && (rawItemId.contains(':') || rawItemId.startsWith("tt", true)) -> rawItemId
                    resolvedTmdbId != null -> {
                        val kindTag = if (parsedId.type == ResolvedContentKind.SERIES) "tv" else "movie"
                        "tmdb_${kindTag}_$resolvedTmdbId"
                    }
                    resolvedImdbId != null -> resolvedImdbId
                    else -> "${repo.id}_${typeLower}_$i"
                }

                val year = obj.optInt("year", 0).takeIf { it in 1900..2100 }
                    ?: DeduplicationMerger.extractYearFromTitle(obj.optString("releaseInfo", ""))
                    ?: DeduplicationMerger.extractYearFromTitle(title)
                val rating = obj.optDouble("imdbRating", obj.optDouble("vote_average", 0.0))
                    .takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
                val overview = obj.optString("description", "").trim()
                    .ifEmpty { obj.optString("overview", "").trim() }

                val genres = mutableListOf<String>()
                obj.optJSONArray("genres")?.let { gArr ->
                    for (g in 0 until gArr.length()) {
                        gArr.optString(g, "").trim().takeIf { it.isNotEmpty() }?.let(genres::add)
                    }
                }

                add(
                    UnifiedMedia(
                        id = canonicalId,
                        title = title,
                        year = year,
                        poster = OttImageUrlHelper.optimizePoster(rawPoster),
                        backdrop = OttImageUrlHelper.optimizeBackdrop(rawBg),
                        rating = rating,
                        synopsis = overview,
                        type = if (parsedId.isAnime) MediaType.ANIME else strictMediaType,
                        tmdbId = resolvedTmdbId,
                        imdbId = resolvedImdbId,
                        externalId = rawItemId.ifEmpty { canonicalId },
                        genres = genres,
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())

    fun invalidateCache() {
        memoryCache = null
        runCatching {
            val file = File(appContext.filesDir, CACHE_FILE_NAME)
            if (file.exists()) file.delete()
        }
    }

    private fun readValidCache(manifestUrl: String, nowMs: Long): DynamicCatalogDiskCache? {
        val mem = memoryCache
        if (mem != null && mem.manifestUrl == manifestUrl && (nowMs - mem.savedAtMs) < CACHE_TTL_MS) {
            return mem
        }
        val file = File(appContext.filesDir, CACHE_FILE_NAME)
        if (!file.exists()) return null
        return runCatching {
            val loaded = json.decodeFromString(DynamicCatalogDiskCache.serializer(), file.readText(Charsets.UTF_8))
            if (loaded.manifestUrl == manifestUrl && (nowMs - loaded.savedAtMs) < CACHE_TTL_MS && loaded.rows.isNotEmpty()) {
                memoryCache = loaded
                loaded
            } else {
                null
            }
        }.getOrNull()
    }

    private fun writeCache(snapshot: DynamicCatalogDiskCache) {
        memoryCache = snapshot
        runCatching {
            val file = File(appContext.filesDir, CACHE_FILE_NAME)
            file.writeText(json.encodeToString(snapshot), Charsets.UTF_8)
        }
    }

    private fun executeGetText(url: String, headers: Map<String, String>): String? {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", NetworkClients.DEFAULT_PLAYER_USER_AGENT)
            .get()
        headers.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) reqBuilder.header(k, v)
        }
        return runCatching {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                resp.body?.string()
            }
        }.getOrNull()
    }
}
