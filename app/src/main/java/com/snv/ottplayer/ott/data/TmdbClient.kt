package com.snv.ottplayer.ott.data

import com.snv.ottplayer.BuildConfig
import com.snv.ottplayer.ott.dedup.DeduplicationMerger
import com.snv.ottplayer.ott.model.CastMember
import com.snv.ottplayer.ott.model.EpisodeItem
import com.snv.ottplayer.ott.model.MediaType
import com.snv.ottplayer.ott.model.SeasonMeta
import com.snv.ottplayer.ott.model.UnifiedMedia
import com.snv.ottplayer.ott.resolver.ContentIdSource
import com.snv.ottplayer.ott.resolver.IdResolver
import com.snv.ottplayer.ott.resolver.ResolvedContentKind
import com.snv.ottplayer.ott.resolver.SourceResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object OttCollections {
    const val FEATURED_MOVIES = "featured_movies"
    const val FEATURED_SERIES = "featured_series"
    const val POPULAR_MOVIES = "popular_movies"
    const val POPULAR_SERIES = "popular_series"
    const val NEW_MOVIES_2026 = "new_movies_2026"
    const val NEW_SERIES_2026 = "new_series_2026"
    const val BOLLYWOOD_HINDI = "bollywood_hindi"
    const val SOUTH_INDIAN = "south_indian"
    const val INDIAN_TV_SHOWS = "indian_tv_shows"
    const val KDRAMA = "kdrama"
    const val INDIAN_KIDS_CARTOONS = "indian_kids_cartoons"
    const val TOP_DRAMAS = "top_dramas"
    const val ACTION_MOVIES = "action_movies"
    const val ACTION_SERIES = "action_series"
    const val COMEDY_SERIES = "comedy_series"
    const val HORROR_SERIES = "horror_series"
    const val SCIFI_MOVIES = "scifi_movies"
    const val ANIMATION_MOVIES = "animation_movies"
    const val ANIMATION_SERIES = "animation_series"

    const val PROV_NETFLIX = "prov_netflix"
    const val PROV_PRIME = "prov_prime"
    const val PROV_HOTSTAR = "prov_hotstar"
    const val PROV_APPLE_TV = "prov_appletv"
    const val PROV_SONYLIV = "prov_sonyliv"
    const val PROV_CRUNCHYROLL = "prov_crunchyroll"
}

data class TmdbProviderCatalogResult(
    val items: List<UnifiedMedia>,
    val totalPages: Int,
    val effectiveRegion: String,
)

data class TmdbCredentials(
    val apiKey: String = BuildConfig.TMDB_API_KEY,
    val readToken: String = BuildConfig.TMDB_READ_TOKEN,
) {
    val isConfigured: Boolean
        get() = readToken.isNotBlank() || apiKey.isNotBlank()
}

/**
 * Full TMDB v3 metadata, marquee logo, cast profile, season/episode, trending, and multi-search client.
 * Uses Bearer read token (with api_key fallback), caches responses in memory, and degrades
 * gracefully to `null` / empty lists on network failures so existing Cinemeta/Kitsu/Nuvio data stays intact.
 */
class TmdbClient(
    baseHttpClient: OkHttpClient,
    private val credentialsProvider: () -> TmdbCredentials = { TmdbCredentials() },
) {
    companion object {
        private const val API_BASE = "https://api.themoviedb.org/3"
        private const val IMG_POSTER_HD = "https://image.tmdb.org/t/p/w500"
        private const val IMG_BACKDROP_HD = "https://image.tmdb.org/t/p/w1280"
        private const val IMG_LOGO_HD = "https://image.tmdb.org/t/p/w500"
        private const val IMG_PROFILE = "https://image.tmdb.org/t/p/w185"
        private const val IMG_STILL = "https://image.tmdb.org/t/p/w500"

        private val MOVIE_GENRES = mapOf(
            28 to "Action",
            12 to "Adventure",
            16 to "Animation",
            35 to "Comedy",
            80 to "Crime",
            99 to "Documentary",
            18 to "Drama",
            10751 to "Family",
            14 to "Fantasy",
            36 to "History",
            27 to "Horror",
            10402 to "Music",
            9648 to "Mystery",
            10749 to "Romance",
            878 to "Sci-Fi",
            53 to "Thriller",
            10752 to "War",
            37 to "Western",
        )

        private val TV_GENRES = mapOf(
            10759 to "Action & Adventure",
            16 to "Animation",
            35 to "Comedy",
            80 to "Crime",
            99 to "Documentary",
            18 to "Drama",
            10751 to "Family",
            10762 to "Kids",
            9648 to "Mystery",
            10765 to "Sci-Fi & Fantasy",
            10768 to "War & Politics",
            37 to "Western",
        )

        private val SEARCH_ALIASES = mapOf(
            "tmkoc" to listOf("Taarak Mehta Ka Ooltah Chashmah"),
            "cid" to listOf("C.I.D."),
            "c i d" to listOf("C.I.D."),
            "bgph" to listOf("Bhabi Ji Ghar Par Hain"),
            "bhabiji" to listOf("Bhabi Ji Ghar Par Hain"),
            "svs" to listOf("Sarabhai vs Sarabhai"),
            "kbc" to listOf("Kaun Banega Crorepati"),
            "kapil" to listOf("The Kapil Sharma Show"),
            "kapil sharma" to listOf("The Kapil Sharma Show"),
            "ksbkbt" to listOf("Kyunki Saas Bhi Kabhi Bahu Thi"),
            "aot" to listOf("Attack on Titan"),
            "jjk" to listOf("Jujutsu Kaisen"),
            "mha" to listOf("My Hero Academia"),
            "kny" to listOf("Demon Slayer"),
            "csm" to listOf("Chainsaw Man"),
            "got" to listOf("Game of Thrones"),
            "bb" to listOf("Breaking Bad"),
            "dbz" to listOf("Dragon Ball Z"),
        )

        fun expandSearchQueries(rawQuery: String): List<String> {
            val clean = rawQuery.trim()
            if (clean.isEmpty()) return emptyList()
            val collapsed = clean.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), " ").trim()
            val strictCollapsed = collapsed.replace(" ", "")
            val expanded = SEARCH_ALIASES[collapsed] ?: SEARCH_ALIASES[strictCollapsed] ?: emptyList()
            return (listOf(clean) + expanded).distinctBy { it.lowercase(Locale.US) }
        }
    }

    private val client: OkHttpClient = baseHttpClient.newBuilder()
        .connectTimeout(5_500L, TimeUnit.MILLISECONDS)
        .readTimeout(6_500L, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val imdbFindCache = ConcurrentHashMap<String, Pair<String, String>>() // imdb -> (tmdbId, "movie"|"tv")
    private val logoCache = ConcurrentHashMap<String, String>() // "movie:123" -> logoUrl
    private val enrichedDetailCache = ConcurrentHashMap<String, UnifiedMedia>()
    private val recommendationsCache = ConcurrentHashMap<String, List<UnifiedMedia>>()
    private val seasonEpisodesCache = ConcurrentHashMap<String, List<EpisodeItem>>() // "tmdbId:season" -> episodes
    private val providerPageCache = ConcurrentHashMap<String, TmdbProviderCatalogResult>()

    fun getCachedRecommendations(mediaId: String): List<UnifiedMedia> = recommendationsCache[mediaId].orEmpty()

    fun isEnabled(): Boolean = credentialsProvider().isConfigured

    /**
     * Preserves legacy hardcoded TMDB trending & core rows verbatim so fallback / offline mode
     * works identically whenever `features.use_dynamic_catalog` is false or manifest fetch fails.
     */
    suspend fun legacyHardcodedRows(): List<DynamicCatalogRow> = withContext(Dispatchers.IO) {
        if (!isEnabled()) return@withContext emptyList()
        coroutineScope {
            val trendDef = async { withTimeoutOrNull(5_000L) { fetchTrendingCatalog(limit = 20) }.orEmpty() }
            val coreDef = async { withTimeoutOrNull(5_000L) { fetchCoreHomeCollections() }.orEmpty() }
            val trending = trendDef.await()
            val core = coreDef.await()
            buildList {
                if (trending.isNotEmpty()) {
                    add(DynamicCatalogRow("legacy_trending", "Trending Now", "all", trending))
                }
                val byTag = listOf(
                    Triple(OttCollections.FEATURED_MOVIES, "Featured Movies", "movie"),
                    Triple(OttCollections.FEATURED_SERIES, "Featured Series", "series"),
                    Triple(OttCollections.POPULAR_MOVIES, "Popular Movies", "movie"),
                    Triple(OttCollections.POPULAR_SERIES, "Popular Series", "series"),
                )
                byTag.forEach { (tag, title, cType) ->
                    val list = core.filter { tag in it.collections }
                    if (list.isNotEmpty()) {
                        add(DynamicCatalogRow("legacy_$tag", title, cType, list))
                    }
                }
            }
        }
    }

    suspend fun fetchTrendingCatalog(limit: Int = 24): List<UnifiedMedia> = withContext(Dispatchers.IO) {
        if (!isEnabled()) return@withContext emptyList()
        val raw = getJson("$API_BASE/trending/all/week?language=en-US") ?: return@withContext emptyList()
        val results = raw.optJSONArray("results") ?: return@withContext emptyList()
        val parsed = buildList {
            for (i in 0 until results.length()) {
                val obj = results.optJSONObject(i) ?: continue
                val mediaType = obj.optString("media_type", "").lowercase(Locale.US)
                if (mediaType != "movie" && mediaType != "tv") continue
                parseTmdbListItem(obj, tmdbMediaType = mediaType, isTrending = true)?.let(::add)
            }
        }.take(limit)

        // Pre-fetch marquee logos for the top hero items in parallel so Home Hero renders crisp logos right away
        val withLogos = coroutineScope {
            parsed.take(8).map { item ->
                async {
                    val tId = item.tmdbId ?: return@async item
                    val kind = if (item.type == MediaType.SERIES || item.type == MediaType.ANIME) "tv" else "movie"
                    val logo = fetchLogoUrl(kind, tId).orEmpty()
                    if (logo.isNotEmpty()) item.copy(logoUrl = logo) else item
                }
            }.awaitAll()
        }
        withLogos + parsed.drop(8)
    }

    /**
     * Stage-1 curated collections (Featured, Popular, New 2026, Bollywood Hindi, South Indian)
     * fetched in parallel with tight timeouts so the Home Screen looks rich on first paint.
     */
    suspend fun fetchCoreHomeCollections(): List<UnifiedMedia> = withContext(Dispatchers.IO) {
        if (!isEnabled()) return@withContext emptyList()
        val specs = listOf(
            Triple("$API_BASE/movie/now_playing?language=en-US&region=IN&page=1", "movie", OttCollections.FEATURED_MOVIES),
            Triple("$API_BASE/tv/on_the_air?language=en-US&page=1", "tv", OttCollections.FEATURED_SERIES),
            Triple("$API_BASE/movie/popular?language=en-US&region=IN&page=1", "movie", OttCollections.POPULAR_MOVIES),
            Triple("$API_BASE/tv/popular?language=en-US&page=1", "tv", OttCollections.POPULAR_SERIES),
            Triple("$API_BASE/discover/movie?sort_by=popularity.desc&primary_release_year=2026&include_adult=false&page=1", "movie", OttCollections.NEW_MOVIES_2026),
            Triple("$API_BASE/discover/tv?sort_by=popularity.desc&first_air_date_year=2026&include_adult=false&page=1", "tv", OttCollections.NEW_SERIES_2026),
            Triple("$API_BASE/discover/movie?sort_by=popularity.desc&with_original_language=hi&include_adult=false&page=1", "movie", OttCollections.BOLLYWOOD_HINDI),
            Triple("$API_BASE/discover/movie?sort_by=popularity.desc&with_original_language=ta|te|ml|kn&include_adult=false&page=1", "movie", OttCollections.SOUTH_INDIAN),
            Triple("$API_BASE/discover/tv?sort_by=popularity.desc&with_origin_country=IN&include_adult=false&page=1", "tv", OttCollections.INDIAN_TV_SHOWS),
            Triple("$API_BASE/discover/tv?sort_by=popularity.desc&with_origin_country=KR&with_original_language=ko&include_adult=false&page=1", "tv", OttCollections.KDRAMA),
        )
        fetchDiscoverBatch(specs, perCallTimeoutMs = 3_500L, perFeedLimit = 18)
    }

    /**
     * Stage-2 curated genre & streaming-provider collections + official TMDB watch-provider icons.
     */
    suspend fun fetchExtendedHomeCollections(): Pair<List<UnifiedMedia>, Map<String, String>> = withContext(Dispatchers.IO) {
        if (!isEnabled()) return@withContext emptyList<UnifiedMedia>() to emptyMap()
        val specs = listOf(
            Triple("$API_BASE/discover/tv?sort_by=vote_average.desc&vote_count.gte=180&with_genres=18&include_adult=false&page=1", "tv", OttCollections.TOP_DRAMAS),
            Triple("$API_BASE/discover/movie?sort_by=popularity.desc&with_genres=28&include_adult=false&page=1", "movie", OttCollections.ACTION_MOVIES),
            Triple("$API_BASE/discover/tv?sort_by=popularity.desc&with_genres=10759&include_adult=false&page=1", "tv", OttCollections.ACTION_SERIES),
            Triple("$API_BASE/discover/tv?sort_by=popularity.desc&with_genres=35&include_adult=false&page=1", "tv", OttCollections.COMEDY_SERIES),
            Triple("$API_BASE/discover/tv?sort_by=popularity.desc&with_genres=9648|27&include_adult=false&page=1", "tv", OttCollections.HORROR_SERIES),
            Triple("$API_BASE/discover/movie?sort_by=popularity.desc&with_genres=878&include_adult=false&page=1", "movie", OttCollections.SCIFI_MOVIES),
            Triple("$API_BASE/discover/movie?sort_by=popularity.desc&with_genres=16&include_adult=false&page=1", "movie", OttCollections.ANIMATION_MOVIES),
            Triple("$API_BASE/discover/tv?sort_by=popularity.desc&with_genres=16&include_adult=false&page=1", "tv", OttCollections.ANIMATION_SERIES),
            Triple("$API_BASE/discover/tv?sort_by=popularity.desc&with_origin_country=IN&page=2&include_adult=false", "tv", OttCollections.INDIAN_TV_SHOWS),
            Triple("$API_BASE/discover/tv?sort_by=popularity.desc&with_origin_country=IN&with_genres=35&include_adult=false&page=1", "tv", OttCollections.INDIAN_TV_SHOWS),
            Triple("$API_BASE/discover/tv?sort_by=popularity.desc&with_origin_country=IN&with_genres=80|9648&include_adult=false&page=1", "tv", OttCollections.INDIAN_TV_SHOWS),
            Triple("$API_BASE/discover/tv?sort_by=popularity.desc&with_genres=16&with_origin_country=IN&include_adult=false&page=1", "tv", OttCollections.INDIAN_KIDS_CARTOONS),
            Triple("$API_BASE/discover/tv?sort_by=popularity.desc&with_origin_country=KR&with_original_language=ko&include_adult=false&page=2", "tv", OttCollections.KDRAMA),
            Triple("$API_BASE/discover/tv?sort_by=vote_average.desc&vote_count.gte=100&with_origin_country=KR&with_original_language=ko&include_adult=false&page=1", "tv", OttCollections.KDRAMA),
            // Streaming Providers (watch_region=IN)
            Triple("$API_BASE/discover/movie?sort_by=popularity.desc&with_watch_providers=8&watch_region=IN&include_adult=false&page=1", "movie", OttCollections.PROV_NETFLIX),
            Triple("$API_BASE/discover/tv?sort_by=popularity.desc&with_watch_providers=8&watch_region=IN&include_adult=false&page=1", "tv", OttCollections.PROV_NETFLIX),
            Triple("$API_BASE/discover/movie?sort_by=popularity.desc&with_watch_providers=119&watch_region=IN&include_adult=false&page=1", "movie", OttCollections.PROV_PRIME),
            Triple("$API_BASE/discover/tv?sort_by=popularity.desc&with_watch_providers=119&watch_region=IN&include_adult=false&page=1", "tv", OttCollections.PROV_PRIME),
            Triple("$API_BASE/discover/movie?sort_by=popularity.desc&with_watch_providers=122|337|2336&watch_region=IN&include_adult=false&page=1", "movie", OttCollections.PROV_HOTSTAR),
            Triple("$API_BASE/discover/tv?sort_by=popularity.desc&with_watch_providers=122|337|2336&watch_region=IN&include_adult=false&page=1", "tv", OttCollections.PROV_HOTSTAR),
            Triple("$API_BASE/discover/movie?sort_by=popularity.desc&with_watch_providers=350&watch_region=IN&include_adult=false&page=1", "movie", OttCollections.PROV_APPLE_TV),
            Triple("$API_BASE/discover/tv?sort_by=popularity.desc&with_watch_providers=350&watch_region=IN&include_adult=false&page=1", "tv", OttCollections.PROV_APPLE_TV),
            Triple("$API_BASE/discover/tv?sort_by=popularity.desc&with_watch_providers=237&watch_region=IN&include_adult=false&page=1", "tv", OttCollections.PROV_SONYLIV),
            Triple("$API_BASE/discover/tv?sort_by=popularity.desc&with_watch_providers=283&watch_region=IN&include_adult=false&page=1", "tv", OttCollections.PROV_CRUNCHYROLL),
        )
        coroutineScope {
            val itemsDeferred = async { fetchDiscoverBatch(specs, perCallTimeoutMs = 4_200L, perFeedLimit = 16) }
            val logosDeferred = async { withTimeoutOrNull(3_500L) { fetchStreamingProviderLogos() }.orEmpty() }
            itemsDeferred.await() to logosDeferred.await()
        }
    }

    private suspend fun fetchDiscoverBatch(
        specs: List<Triple<String, String, String>>,
        perCallTimeoutMs: Long,
        perFeedLimit: Int,
    ): List<UnifiedMedia> = coroutineScope {
        specs.map { (url, mediaKind, tag) ->
            async {
                withTimeoutOrNull(perCallTimeoutMs) {
                    val raw = getJson(url) ?: return@withTimeoutOrNull emptyList()
                    val results = raw.optJSONArray("results") ?: return@withTimeoutOrNull emptyList()
                    buildList {
                        for (i in 0 until results.length()) {
                            val obj = results.optJSONObject(i) ?: continue
                            parseTmdbListItem(
                                obj = obj,
                                tmdbMediaType = mediaKind,
                                isTrending = tag == OttCollections.FEATURED_MOVIES || tag == OttCollections.FEATURED_SERIES,
                                collectionTags = listOf(tag),
                            )?.let(::add)
                        }
                    }.take(perFeedLimit)
                }.orEmpty()
            }
        }.awaitAll().flatten()
    }

    suspend fun fetchStreamingProviderLogos(): Map<String, String> = withContext(Dispatchers.IO) {
        if (!isEnabled()) return@withContext emptyMap()
        val movieIn = getJson("$API_BASE/watch/providers/movie?language=en-US&watch_region=IN")
        val tvIn = getJson("$API_BASE/watch/providers/tv?language=en-US&watch_region=IN")
        val movieUs = getJson("$API_BASE/watch/providers/movie?language=en-US&watch_region=US")
        val idToKey = mapOf(
            8 to OttCollections.PROV_NETFLIX,
            119 to OttCollections.PROV_PRIME,
            122 to OttCollections.PROV_HOTSTAR,
            2336 to OttCollections.PROV_HOTSTAR,
            337 to OttCollections.PROV_HOTSTAR,
            350 to OttCollections.PROV_APPLE_TV,
            237 to OttCollections.PROV_SONYLIV,
            283 to OttCollections.PROV_CRUNCHYROLL,
        )
        val out = LinkedHashMap<String, String>()
        listOfNotNull(movieIn, tvIn, movieUs).forEach { json ->
            val results = json.optJSONArray("results") ?: return@forEach
            for (i in 0 until results.length()) {
                val obj = results.optJSONObject(i) ?: continue
                val pid = obj.optInt("provider_id", -1)
                val key = idToKey[pid] ?: continue
                val path = obj.optString("logo_path", "").trim()
                if (path.startsWith("/") && !out.containsKey(key)) {
                    out[key] = "$IMG_PROFILE$path"
                }
            }
        }
        out
    }

    /**
     * Fetches full paginated TMDB platform catalog for Netflix / Prime Video / JioHotstar /
     * Apple TV+ / SonyLIV / Crunchyroll, filtered strictly by Movies or Series and sorted by
     * Popular, Top rated, or Newest. Automatically falls back from IN <-> US when a region's catalog is empty.
     */
    suspend fun fetchProviderCatalogPage(
        providerKey: String,
        mediaKind: String,
        sortKey: String,
        page: Int,
    ): TmdbProviderCatalogResult = withContext(Dispatchers.IO) {
        if (!isEnabled()) return@withContext TmdbProviderCatalogResult(emptyList(), 1, "IN")
        val cacheKey = "$providerKey|$mediaKind|$sortKey|$page"
        providerPageCache[cacheKey]?.let { return@withContext it }

        val (providerIds, primaryRegion, fallbackRegion) = when (providerKey) {
            OttCollections.PROV_NETFLIX -> Triple("8", "IN", "US")
            OttCollections.PROV_PRIME -> Triple("119", "IN", "US")
            OttCollections.PROV_HOTSTAR -> Triple("122|337|2336", "IN", "US")
            OttCollections.PROV_APPLE_TV -> Triple("350|2", "US", "IN")
            OttCollections.PROV_SONYLIV -> Triple("237", "IN", "US")
            OttCollections.PROV_CRUNCHYROLL -> Triple("283", "US", "IN")
            else -> Triple("8", "IN", "US")
        }

        val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
        val sortParams = when (sortKey) {
            "top_rated" -> "sort_by=vote_average.desc&vote_count.gte=80"
            "newest" -> if (mediaKind == "tv") {
                "sort_by=first_air_date.desc&first_air_date.lte=$todayStr&vote_count.gte=5"
            } else {
                "sort_by=primary_release_date.desc&primary_release_date.lte=$todayStr&vote_count.gte=5"
            }
            else -> "sort_by=popularity.desc"
        }

        suspend fun queryRegion(region: String): TmdbProviderCatalogResult {
            val url = "$API_BASE/discover/$mediaKind?$sortParams&with_watch_providers=$providerIds&watch_region=$region&include_adult=false&language=en-US&page=$page"
            val json = getJson(url) ?: return TmdbProviderCatalogResult(emptyList(), 1, region)
            val totalPages = json.optInt("total_pages", 1).coerceAtLeast(1)
            val arr = json.optJSONArray("results") ?: return TmdbProviderCatalogResult(emptyList(), totalPages, region)
            val parsed = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    parseTmdbListItem(
                        obj = obj,
                        tmdbMediaType = mediaKind,
                        isTrending = sortKey == "popular" && page == 1,
                        collectionTags = listOf(providerKey),
                    )?.let(::add)
                }
            }
            return TmdbProviderCatalogResult(parsed, totalPages, region)
        }

        val firstTry = queryRegion(primaryRegion)
        val finalResult = if (firstTry.items.isEmpty() && page == 1) {
            val alt = queryRegion(fallbackRegion)
            if (alt.items.isNotEmpty()) alt else firstTry
        } else {
            firstTry
        }
        if (finalResult.items.isNotEmpty()) {
            providerPageCache[cacheKey] = finalResult
        }
        finalResult
    }

    suspend fun discoverCatalogPage(
        category: String,
        countryCode: String,
        genreName: String,
        sortKey: String,
        page: Int,
    ): TmdbProviderCatalogResult = withContext(Dispatchers.IO) {
        if (!isEnabled()) return@withContext TmdbProviderCatalogResult(emptyList(), 1, countryCode)
        val normCat = category.trim().lowercase(Locale.US)
        val normCountry = countryCode.trim().uppercase(Locale.US).let { if (it == "ALL") "" else it }
        val normGenre = genreName.trim()
        val normSort = sortKey.trim().lowercase(Locale.US)
        val cacheKey = "disc|$normCat|$normCountry|$normGenre|$normSort|$page"
        providerPageCache[cacheKey]?.let { return@withContext it }

        val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
        val minVotesForTop = if (normCountry == "IN") 5 else 60
        fun buildSort(kind: String): String = when (normSort) {
            "top_rated" -> "sort_by=vote_average.desc&vote_count.gte=$minVotesForTop"
            "newest" -> if (kind == "tv") {
                "sort_by=first_air_date.desc&first_air_date.lte=$todayStr"
            } else {
                "sort_by=primary_release_date.desc&primary_release_date.lte=$todayStr"
            }
            else -> "sort_by=popularity.desc"
        }

        fun mapGenreId(kind: String): String {
            val gLower = normGenre.lowercase(Locale.US)
            return when {
                gLower == "all" || gLower.isBlank() || gLower == "indian tv" || gLower == "k-dramas" || gLower == "kdramas" -> ""
                gLower.contains("action") -> if (kind == "tv") "10759" else "28"
                gLower.contains("comedy") -> "35"
                gLower.contains("crime") -> "80"
                gLower.contains("drama") -> "18"
                gLower.contains("animation") -> "16"
                gLower.contains("horror") || gLower.contains("mystery") -> if (kind == "tv") "9648" else "27"
                gLower.contains("sci") -> if (kind == "tv") "10765" else "878"
                gLower.contains("family") || gLower.contains("kids") -> if (kind == "tv") "10751,10762" else "10751"
                gLower.contains("thriller") -> "53"
                else -> ""
            }
        }

        suspend fun queryKind(
            kind: String,
            forcedGenres: String? = null,
            forcedOrigLang: String? = null,
            forcedCountry: String? = null,
        ): Pair<List<UnifiedMedia>, Int> {
            val effCountry = forcedCountry ?: normCountry
            val sortParams = buildSort(kind)
            val genrePart = forcedGenres ?: mapGenreId(kind)
            val countryParam = if (effCountry.isNotEmpty()) "&with_origin_country=$effCountry" else ""
            val genreParam = if (genrePart.isNotEmpty()) "&with_genres=$genrePart" else ""
            val langParam = if (!forcedOrigLang.isNullOrEmpty()) "&with_original_language=$forcedOrigLang" else ""
            val url = "$API_BASE/discover/$kind?$sortParams$countryParam$genreParam$langParam&include_adult=false&language=en-US&page=$page"
            val json = getJson(url) ?: return emptyList<UnifiedMedia>() to 1
            val totalPages = json.optInt("total_pages", 1).coerceAtLeast(1)
            val arr = json.optJSONArray("results") ?: return emptyList<UnifiedMedia>() to totalPages
            val extraTag = when {
                effCountry == "IN" && kind == "tv" -> listOf(OttCollections.INDIAN_TV_SHOWS)
                effCountry == "KR" && kind == "tv" -> listOf(OttCollections.KDRAMA)
                normGenre.equals("Animation", true) && kind == "tv" -> listOf(OttCollections.ANIMATION_SERIES)
                normGenre.equals("Animation", true) && kind == "movie" -> listOf(OttCollections.ANIMATION_MOVIES)
                else -> emptyList()
            }
            val parsed = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    parseTmdbListItem(
                        obj = obj,
                        tmdbMediaType = kind,
                        isTrending = page == 1 && normSort == "popular",
                        collectionTags = extraTag,
                    )?.let { item ->
                        val tagged = if (effCountry.isNotEmpty() && item.originCountry.isBlank()) {
                            item.copy(originCountry = effCountry)
                        } else {
                            item
                        }
                        add(tagged)
                    }
                }
            }
            return parsed to totalPages
        }

        val (items, totalPages) = when (normCat) {
            "movie", "movies" -> queryKind("movie")
            "series" -> queryKind("tv")
            "kdrama", "k-drama", "kdramas" -> queryKind("tv", forcedOrigLang = "ko", forcedCountry = "KR")
            "anime" -> {
                val baseGenre = mapGenreId("tv").let { g -> if (g.isNotEmpty()) "16,$g" else "16" }
                val lang = if (normCountry == "IN") "hi" else if (normCountry.isEmpty() || normCountry == "JP") "ja" else ""
                queryKind("tv", forcedGenres = baseGenre, forcedOrigLang = lang)
            }
            "kids" -> {
                val tvTask = queryKind("tv", forcedGenres = "16|10762")
                val movTask = queryKind("movie", forcedGenres = "16,10751")
                val combined = (tvTask.first + movTask.first).distinctBy { it.id }
                combined to maxOf(tvTask.second, movTask.second)
            }
            else -> coroutineScope {
                val m = async { queryKind("movie") }
                val t = async { queryKind("tv") }
                val (mItems, mPages) = m.await()
                val (tItems, tPages) = t.await()
                val interleaved = buildList {
                    val maxSz = maxOf(mItems.size, tItems.size)
                    for (idx in 0 until maxSz) {
                        if (idx < tItems.size) add(tItems[idx])
                        if (idx < mItems.size) add(mItems[idx])
                    }
                }.distinctBy { it.id }
                interleaved to maxOf(mPages, tPages)
            }
        }

        val result = TmdbProviderCatalogResult(
            items = items,
            totalPages = totalPages,
            effectiveRegion = normCountry.ifEmpty { "ALL" },
        )
        if (items.isNotEmpty()) {
            providerPageCache[cacheKey] = result
        }
        result
    }

    suspend fun searchMulti(query: String, limit: Int = 24): List<UnifiedMedia> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (!isEnabled() || clean.length < 2) return@withContext emptyList()
        val queries = expandSearchQueries(clean).take(2)
        val rawLists = coroutineScope {
            queries.flatMap { q ->
                val encoded = URLEncoder.encode(q, "UTF-8").replace("+", "%20")
                listOf(
                    async {
                        val raw = getJson("$API_BASE/search/multi?query=$encoded&include_adult=false&language=en-US&page=1")
                            ?: return@async emptyList()
                        val results = raw.optJSONArray("results") ?: return@async emptyList()
                        buildList {
                            for (i in 0 until results.length()) {
                                val obj = results.optJSONObject(i) ?: continue
                                val mediaType = obj.optString("media_type", "").lowercase(Locale.US)
                                if (mediaType != "movie" && mediaType != "tv") continue
                                parseTmdbListItem(obj, tmdbMediaType = mediaType, isTrending = false)?.let(::add)
                            }
                        }
                    },
                    async {
                        val rawTv = getJson("$API_BASE/search/tv?query=$encoded&include_adult=false&language=en-US&page=1")
                            ?: return@async emptyList()
                        val results = rawTv.optJSONArray("results") ?: return@async emptyList()
                        buildList {
                            for (i in 0 until results.length()) {
                                val obj = results.optJSONObject(i) ?: continue
                                parseTmdbListItem(obj, tmdbMediaType = "tv", isTrending = false)?.let(::add)
                            }
                        }
                    },
                )
            }.awaitAll().flatten()
        }
        rawLists.distinctBy { it.id }.take(limit)
    }

    suspend fun findTmdbIdAndType(
        imdbId: String?,
        title: String,
        mediaType: MediaType,
        year: Int?,
    ): Pair<String, String>? = withContext(Dispatchers.IO) {
        if (!isEnabled()) return@withContext null
        val imdbClean = DeduplicationMerger.normalizeImdbId(imdbId)
        if (imdbClean != null) {
            imdbFindCache[imdbClean]?.let { return@withContext it }
            val findJson = getJson("$API_BASE/find/$imdbClean?external_source=imdb_id")
            if (findJson != null) {
                val preferTv = mediaType == MediaType.SERIES || mediaType == MediaType.ANIME || mediaType == MediaType.KIDS
                val movieArr = findJson.optJSONArray("movie_results")
                val tvArr = findJson.optJSONArray("tv_results")
                val picked = if (preferTv) {
                    tvArr?.optJSONObject(0)?.let { it.optInt("id", 0) to "tv" }
                        ?: movieArr?.optJSONObject(0)?.let { it.optInt("id", 0) to "movie" }
                } else {
                    movieArr?.optJSONObject(0)?.let { it.optInt("id", 0) to "movie" }
                        ?: tvArr?.optJSONObject(0)?.let { it.optInt("id", 0) to "tv" }
                }
                if (picked != null && picked.first > 0) {
                    val res = picked.first.toString() to picked.second
                    imdbFindCache[imdbClean] = res
                    return@withContext res
                }
            }
        }

        val cleanTitle = title.trim()
        if (cleanTitle.length < 2) return@withContext null
        val preferTv = mediaType == MediaType.SERIES || mediaType == MediaType.ANIME || mediaType == MediaType.KIDS
        val endpoint = if (preferTv) "tv" else "movie"

        fun pickFirstResult(json: JSONObject?, forcedKind: String? = null): Pair<String, String>? {
            val arr = json?.optJSONArray("results") ?: return null
            if (arr.length() == 0) return null
            if (forcedKind != null) {
                val obj = arr.optJSONObject(0) ?: return null
                val foundId = obj.optInt("id", 0)
                return if (foundId > 0) foundId.toString() to forcedKind else null
            }
            // For /search/multi: strictly skip person results and prefer matching media_type first
            var bestFallback: Pair<String, String>? = null
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val mt = obj.optString("media_type", "").lowercase(Locale.US)
                if (mt != "movie" && mt != "tv") continue
                val id = obj.optInt("id", 0)
                if (id <= 0) continue
                if ((preferTv && mt == "tv") || (!preferTv && mt == "movie")) {
                    return id.toString() to mt
                }
                if (bestFallback == null) bestFallback = id.toString() to mt
            }
            return bestFallback
        }

        // Attempt 1: strict typed search with year when known
        val encoded = URLEncoder.encode(cleanTitle, "UTF-8").replace("+", "%20")
        if (year != null) {
            val yearParam = if (endpoint == "tv") "&first_air_date_year=$year" else "&primary_release_year=$year"
            pickFirstResult(getJson("$API_BASE/search/$endpoint?query=$encoded&include_adult=false$yearParam"), endpoint)?.let {
                return@withContext it
            }
        }

        // Attempt 2: strict typed search without year (prevents TV/Kids series from colliding with unrelated movies/persons)
        pickFirstResult(getJson("$API_BASE/search/$endpoint?query=$encoded&include_adult=false"), endpoint)?.let {
            return@withContext it
        }

        // Attempt 3: /search/multi without strict year (skips person entries cleanly)
        pickFirstResult(getJson("$API_BASE/search/multi?query=$encoded&include_adult=false"))?.let {
            return@withContext it
        }

        // Attempt 4: clean anime/sequel suffixes ("2nd Season", "Final Season", "Part 2", subtitle after ':')
        val simplifiedTitle = cleanSearchTitleForTmdb(cleanTitle)
        if (simplifiedTitle.length >= 2 && !simplifiedTitle.equals(cleanTitle, ignoreCase = true)) {
            val encodedSimple = URLEncoder.encode(simplifiedTitle, "UTF-8").replace("+", "%20")
            pickFirstResult(getJson("$API_BASE/search/$endpoint?query=$encodedSimple&include_adult=false"), endpoint)?.let {
                return@withContext it
            }
            pickFirstResult(getJson("$API_BASE/search/multi?query=$encodedSimple&include_adult=false"))?.let {
                return@withContext it
            }
        }
        null
    }

    internal fun cleanSearchTitleForTmdb(raw: String): String {
        var working = raw.trim()
        working = working.replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ")
        working = working.replace(
            Regex("""\b(?:the\s+)?(?:final\s+season|(?:\d+(?:st|nd|rd|th)?\s+)?season(?:\s+\d+)?|part\s+\d+|cour\s+\d+|movie|ova|specials?)\b.*$""", RegexOption.IGNORE_CASE),
            "",
        )
        if (':' in working) {
            val beforeColon = working.substringBefore(':').trim()
            if (beforeColon.length >= 4) working = beforeColon
        }
        return working.replace(Regex("\\s+"), " ").trim(' ', '-', ':', '|')
    }

    suspend fun fetchLogoUrl(tmdbKind: String, tmdbId: String): String? = withContext(Dispatchers.IO) {
        val key = "$tmdbKind:$tmdbId"
        logoCache[key]?.let { return@withContext it.ifEmpty { null } }
        if (!isEnabled()) return@withContext null
        val json = getJson("$API_BASE/$tmdbKind/$tmdbId/images?include_image_language=en,hi,null") ?: return@withContext null
        val logo = extractBestLogoUrl(json.optJSONArray("logos"))
        logoCache[key] = logo.orEmpty()
        logo
    }

    /**
     * Enriches any [UnifiedMedia] with HD TMDB poster/backdrop, official marquee logo PNG,
     * actor profile photos & character names, age certification, tagline, IMDb/TMDB cross-IDs,
     * and season episode stills — returning `media` untouched if TMDB lookup fails.
     */
    suspend fun enrichMediaDetails(media: UnifiedMedia): UnifiedMedia = withContext(Dispatchers.IO) {
        if (!isEnabled() || media.type == MediaType.LIVE_TV) return@withContext media
        enrichedDetailCache[media.id]?.let { cached ->
            return@withContext cached.copy(
                sources = media.sources.ifEmpty { cached.sources },
                episodes = if (cached.episodes.isNotEmpty()) cached.episodes else media.episodes,
            )
        }

        val parsedContent = IdResolver.parseContentId(
            rawId = media.externalId ?: media.id,
            mediaType = media.type,
            hasEpisodes = media.episodes.isNotEmpty() || media.seasonsMeta.isNotEmpty(),
            tmdbIdHint = media.tmdbId,
            imdbIdHint = media.imdbId,
        )

        var fetchedDetail: JSONObject? = null
        var tmdbId = ""
        var tmdbKind = if (parsedContent.type == ResolvedContentKind.SERIES) "tv" else "movie"

        // Phase 3 wrapper: prefer strict typed ID fetch (/tv/{id} or /movie/{id}) first; never hit /person/{id}
        try {
            val directUrl = IdResolver.getTmdbDetailsUrl(parsedContent)
            if (directUrl != null) {
                val directJson = getJson(directUrl)
                if (directJson != null && (directJson.optString("overview").isNotBlank() || directJson.optString("poster_path").isNotBlank())) {
                    fetchedDetail = directJson
                    tmdbId = parsedContent.id
                    tmdbKind = if (parsedContent.type == ResolvedContentKind.SERIES) "tv" else "movie"
                }
            }
        } catch (_: Throwable) {
            // Fall through safely to legacy IMDb/title resolution below
        }

        if (fetchedDetail == null) {
            val fallbackPair = findTmdbIdAndType(media.imdbId, media.title, media.type, media.year)
                ?: return@withContext media
            tmdbId = fallbackPair.first
            tmdbKind = fallbackPair.second
            val append = if (tmdbKind == "movie") {
                "credits,images,external_ids,release_dates,recommendations"
            } else {
                "credits,images,external_ids,content_ratings,recommendations"
            }
            fetchedDetail = getJson("$API_BASE/$tmdbKind/$tmdbId?append_to_response=$append&include_image_language=en,hi,null")
                ?: return@withContext media
        }
        val detail = fetchedDetail ?: return@withContext media

        val posterPath = detail.optString("poster_path", "").trim()
        val backdropPath = detail.optString("backdrop_path", "").trim()
        val hdPoster = if (posterPath.startsWith("/")) "$IMG_POSTER_HD$posterPath" else media.poster
        val hdBackdrop = if (backdropPath.startsWith("/")) "$IMG_BACKDROP_HD$backdropPath" else media.backdrop

        val extImdb = detail.optJSONObject("external_ids")?.optString("imdb_id", "")?.trim()
            ?.takeIf { it.startsWith("tt", ignoreCase = true) }
            ?: detail.optString("imdb_id", "").trim().takeIf { it.startsWith("tt", ignoreCase = true) }

        val logoUrl = extractBestLogoUrl(detail.optJSONObject("images")?.optJSONArray("logos"))
            ?.also { logoCache["$tmdbKind:$tmdbId"] = it }
            ?: media.logoUrl

        val tagline = detail.optString("tagline", "").trim().ifBlank { media.tagline }
        val overview = detail.optString("overview", "").trim()
        val synopsis = if (overview.length > media.synopsis.length || media.synopsis.isBlank()) overview else media.synopsis

        val rating = detail.optDouble("vote_average", 0.0).takeIf { !it.isNaN() && it > 0.0 }
            ?.let { kotlin.math.round(it * 10.0) / 10.0 }
            ?: media.rating
        val voteCount = detail.optInt("vote_count", -1).takeIf { it >= 0 } ?: media.voteCount

        val runtime = if (tmdbKind == "movie") {
            detail.optInt("runtime", 0)
        } else {
            detail.optJSONArray("episode_run_time")?.optInt(0, 0) ?: 0
        }.takeIf { it > 0 } ?: media.runtimeMinutes

        val parsedGenres = buildList {
            detail.optJSONArray("genres")?.let { gArr ->
                for (i in 0 until gArr.length()) {
                    gArr.optJSONObject(i)?.optString("name", "")?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
                }
            }
        }.ifEmpty { media.genres }

        val certification = extractCertification(detail, tmdbKind).ifBlank { media.certification }
        val releaseStatus = detail.optString("status", "").trim().ifBlank { media.releaseStatus }
        val originalLanguage = detail.optString("original_language", "").trim().uppercase(Locale.US)
            .ifBlank { media.originalLanguage }
        val originCountry = buildList {
            detail.optJSONArray("origin_country")?.let { ocArr ->
                for (i in 0 until ocArr.length()) {
                    ocArr.optString(i, "").trim().takeIf { it.isNotEmpty() }?.let(::add)
                }
            }
            if (isEmpty()) {
                detail.optJSONArray("production_countries")?.let { pcArr ->
                    for (i in 0 until pcArr.length()) {
                        pcArr.optJSONObject(i)?.optString("iso_3166_1", "")?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
                    }
                }
            }
        }.distinct().joinToString(", ").ifBlank { media.originCountry }

        val prodCompanies = mutableListOf<String>()
        val prodLogos = mutableListOf<String>()
        detail.optJSONArray("production_companies")?.let { compArr ->
            for (i in 0 until compArr.length().coerceAtMost(6)) {
                val co = compArr.optJSONObject(i) ?: continue
                val cname = co.optString("name", "").trim()
                val cLogo = co.optString("logo_path", "").trim()
                if (cname.isNotEmpty()) prodCompanies.add(cname)
                if (cLogo.startsWith("/") && !cLogo.endsWith(".svg", ignoreCase = true)) {
                    prodLogos.add("https://image.tmdb.org/t/p/w185$cLogo")
                }
            }
        }

        val creditsObj = detail.optJSONObject("credits")
        val directors = mutableListOf<String>()
        val writers = mutableListOf<String>()
        if (tmdbKind == "tv") {
            detail.optJSONArray("created_by")?.let { createdArr ->
                for (i in 0 until createdArr.length()) {
                    createdArr.optJSONObject(i)?.optString("name", "")?.trim()?.takeIf { it.isNotEmpty() }?.let(directors::add)
                }
            }
        }
        creditsObj?.optJSONArray("crew")?.let { crewArr ->
            for (i in 0 until crewArr.length()) {
                val cr = crewArr.optJSONObject(i) ?: continue
                val cname = cr.optString("name", "").trim()
                val job = cr.optString("job", "").trim()
                if (cname.isEmpty()) continue
                when {
                    job.equals("Director", ignoreCase = true) -> directors.add(cname)
                    job.equals("Writer", ignoreCase = true) ||
                        job.equals("Screenplay", ignoreCase = true) ||
                        job.equals("Story", ignoreCase = true) -> writers.add(cname)
                }
            }
        }

        val castList = buildList {
            creditsObj?.optJSONArray("cast")?.let { cArr ->
                for (i in 0 until cArr.length().coerceAtMost(14)) {
                    val c = cArr.optJSONObject(i) ?: continue
                    val actorName = c.optString("name", "").trim()
                    if (actorName.isEmpty()) continue
                    val character = c.optString("character", "").trim()
                    val profilePath = c.optString("profile_path", "").trim()
                    add(
                        CastMember(
                            name = actorName,
                            character = character,
                            profileUrl = if (profilePath.startsWith("/")) "$IMG_PROFILE$profilePath" else "",
                        ),
                    )
                }
            }
        }.ifEmpty { media.castMembers }

        val recommendedItems = buildList {
            detail.optJSONObject("recommendations")?.optJSONArray("results")?.let { recArr ->
                for (i in 0 until recArr.length().coerceAtMost(12)) {
                    val recObj = recArr.optJSONObject(i) ?: continue
                    val recType = recObj.optString("media_type", "").lowercase(Locale.US).ifBlank { tmdbKind }
                    parseTmdbListItem(recObj, tmdbMediaType = recType, isTrending = false)?.let(::add)
                }
            }
        }
        if (recommendedItems.isNotEmpty()) {
            recommendationsCache[media.id] = recommendedItems
        }

        val parsedSeasonsMeta = if (tmdbKind == "tv") {
            buildList {
                detail.optJSONArray("seasons")?.let { sArr ->
                    for (i in 0 until sArr.length()) {
                        val sObj = sArr.optJSONObject(i) ?: continue
                        val sNum = sObj.optInt("season_number", -1)
                        if (sNum < 0) continue
                        val epCount = sObj.optInt("episode_count", 0)
                        if (epCount <= 0 && media.episodes.none { it.season == sNum }) continue
                        val sPoster = sObj.optString("poster_path", "").trim()
                        val sName = sObj.optString("name", "").trim().ifBlank {
                            if (sNum == 0) "Specials" else "Season $sNum"
                        }
                        add(
                            SeasonMeta(
                                seasonNumber = sNum,
                                name = sName,
                                posterUrl = if (sPoster.startsWith("/")) "$IMG_POSTER_HD$sPoster" else hdPoster,
                                episodeCount = epCount,
                                airDate = formatAirDate(sObj.optString("air_date", "")),
                            ),
                        )
                    }
                }
            }.sortedWith(compareBy<SeasonMeta> { if (it.seasonNumber == 0) Int.MAX_VALUE else it.seasonNumber })
        } else {
            media.seasonsMeta
        }

        val mergedEpisodes = if (tmdbKind == "tv") {
            val initialSeason = parsedSeasonsMeta.firstOrNull { it.seasonNumber >= 1 }?.seasonNumber
                ?: parsedSeasonsMeta.firstOrNull()?.seasonNumber
                ?: media.episodes.map { it.season }.distinct().minOrNull()
            if (initialSeason != null) {
                val tmdbSeasonEps = withTimeoutOrNull(3_600L) { fetchSeasonEpisodes(tmdbId, initialSeason) }.orEmpty()
                mergeSeasonEpisodesWithExisting(media.episodes, tmdbSeasonEps, initialSeason)
            } else {
                media.episodes
            }
        } else {
            media.episodes
        }

        media.copy(
            tmdbId = tmdbId,
            imdbId = media.imdbId ?: extImdb,
            poster = hdPoster,
            backdrop = hdBackdrop.ifBlank { hdPoster },
            rating = rating,
            voteCount = voteCount,
            runtimeMinutes = runtime,
            genres = parsedGenres,
            synopsis = synopsis,
            tagline = tagline,
            certification = certification,
            director = directors.distinct().take(2).joinToString(", ").ifBlank { media.director },
            writers = writers.distinct().take(3).ifEmpty { media.writers },
            productionCompanies = prodCompanies.ifEmpty { media.productionCompanies },
            productionLogos = prodLogos.ifEmpty { media.productionLogos },
            originCountry = originCountry,
            originalLanguage = originalLanguage,
            releaseStatus = releaseStatus,
            relatedIds = recommendedItems.map { it.id }.ifEmpty { media.relatedIds },
            seasonsMeta = parsedSeasonsMeta.ifEmpty { media.seasonsMeta },
            logoUrl = logoUrl,
            cast = castList.map { it.name }.ifEmpty { media.cast },
            castMembers = castList,
            episodes = mergedEpisodes,
        ).also { enriched ->
            enrichedDetailCache[media.id] = enriched
        }
    }

    /**
     * Fetches and caches a single TMDB TV season (`GET /tv/{id}/season/{season}`) on demand so
     * multi-season or 1000+ episode series load fast without blocking initial UI or leaking RAM.
     */
    suspend fun fetchSeasonEpisodes(tmdbId: String, seasonNumber: Int): List<EpisodeItem> = withContext(Dispatchers.IO) {
        if (!isEnabled()) return@withContext emptyList()
        val cacheKey = "$tmdbId:$seasonNumber"
        seasonEpisodesCache[cacheKey]?.let { cached ->
            if (cached.isNotEmpty()) return@withContext cached
        }
        val json = getJson("$API_BASE/tv/$tmdbId/season/$seasonNumber?language=en-US") ?: return@withContext emptyList()
        val arr = json.optJSONArray("episodes") ?: return@withContext emptyList()
        val parsed = buildList {
            for (i in 0 until arr.length()) {
                val eo = arr.optJSONObject(i) ?: continue
                val epNum = eo.optInt("episode_number", 0)
                if (epNum <= 0) continue
                val stillPath = eo.optString("still_path", "").trim()
                val hdStill = if (stillPath.startsWith("/")) "$IMG_STILL$stillPath" else ""
                val epTitle = eo.optString("name", "").trim().ifBlank { "Episode $epNum" }
                val epOverview = eo.optString("overview", "").trim()
                val epRuntime = eo.optInt("runtime", 0).coerceAtLeast(0)
                val airDate = formatAirDate(eo.optString("air_date", ""))
                add(
                    EpisodeItem(
                        id = "tmdb_${tmdbId}_s${seasonNumber}_e$epNum",
                        season = seasonNumber,
                        episode = epNum,
                        title = epTitle,
                        synopsis = epOverview,
                        stillUrl = hdStill,
                        durationMinutes = epRuntime,
                        airDate = airDate,
                    ),
                )
            }
        }
        if (parsed.isNotEmpty()) {
            seasonEpisodesCache[cacheKey] = parsed
        }
        parsed
    }

    internal fun mergeSeasonEpisodesWithExisting(
        existingEpisodes: List<EpisodeItem>,
        tmdbSeasonEps: List<EpisodeItem>,
        seasonNumber: Int,
    ): MutableList<EpisodeItem> {
        if (tmdbSeasonEps.isEmpty()) return existingEpisodes.toMutableList()
        val existingForSeason = existingEpisodes
            .filter { it.season == seasonNumber }
            .associateBy { it.episode }
        val otherSeasons = existingEpisodes.filter { it.season != seasonNumber }
        val enrichedSeason = tmdbSeasonEps.map { tmdbEp ->
            val old = existingForSeason[tmdbEp.episode]
            if (old == null) {
                tmdbEp
            } else {
                old.copy(
                    title = tmdbEp.title.ifBlank { old.title },
                    synopsis = tmdbEp.synopsis.ifBlank { old.synopsis },
                    stillUrl = tmdbEp.stillUrl.ifBlank { old.stillUrl },
                    durationMinutes = if (tmdbEp.durationMinutes > 0) tmdbEp.durationMinutes else old.durationMinutes,
                    airDate = tmdbEp.airDate.ifBlank { old.airDate },
                )
            }
        }
        val extraLocalOnly = existingForSeason.values.filter { old -> tmdbSeasonEps.none { it.episode == old.episode } }
        return (otherSeasons + enrichedSeason + extraLocalOnly)
            .sortedWith(compareBy<EpisodeItem>({ it.season }, { it.episode }))
            .toMutableList()
    }

    internal fun formatAirDate(raw: String): String {
        val clean = raw.trim()
        if (clean.length < 10) return clean
        return runCatching {
            val parser = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = parser.parse(clean.take(10)) ?: return clean
            java.text.SimpleDateFormat("MMMM d, yyyy", Locale.US).format(date)
        }.getOrDefault(clean)
    }

    internal fun parseTmdbListItem(
        obj: JSONObject,
        tmdbMediaType: String,
        isTrending: Boolean,
        collectionTags: List<String> = emptyList(),
    ): UnifiedMedia? {
        val id = obj.optInt("id", 0)
        if (id <= 0) return null
        val isAdult = obj.optBoolean("adult", false)
        if (isAdult) return null

        val posterPath = obj.optString("poster_path", "").trim()
        val backdropPath = obj.optString("backdrop_path", "").trim()
        if (posterPath.isBlank()) return null

        val title = (if (tmdbMediaType == "tv") {
            obj.optString("name", "").ifBlank { obj.optString("original_name", "") }
        } else {
            obj.optString("title", "").ifBlank { obj.optString("original_title", "") }
        }).trim()
        if (title.isEmpty()) return null

        val dateStr = if (tmdbMediaType == "tv") {
            obj.optString("first_air_date", "")
        } else {
            obj.optString("release_date", "")
        }
        val year = dateStr.take(4).toIntOrNull()?.takeIf { it in 1900..2100 }
        val overview = obj.optString("overview", "").trim()
        val voteAvg = obj.optDouble("vote_average", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
        val voteCount = obj.optInt("vote_count", -1).takeIf { it >= 0 }
        val origLang = obj.optString("original_language", "").lowercase(Locale.US)
        val originCountries = buildList {
            obj.optJSONArray("origin_country")?.let { arr ->
                for (c in 0 until arr.length()) {
                    arr.optString(c, "").trim().uppercase(Locale.US).takeIf { it.isNotEmpty() }?.let(::add)
                }
            }
        }.joinToString(",")

        val genreLookup = if (tmdbMediaType == "tv") TV_GENRES else MOVIE_GENRES
        val genreIds = mutableListOf<Int>()
        val genres = buildList {
            obj.optJSONArray("genre_ids")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val gid = arr.optInt(i, -1)
                    if (gid > 0) {
                        genreIds.add(gid)
                        genreLookup[gid]?.let(::add)
                    }
                }
            }
        }

        val classifiedType = when {
            16 in genreIds && origLang == "ja" -> MediaType.ANIME
            10762 in genreIds || (10751 in genreIds && tmdbMediaType == "movie") -> MediaType.KIDS
            tmdbMediaType == "tv" -> MediaType.SERIES
            else -> MediaType.MOVIE
        }

        return UnifiedMedia(
            id = "tmdb_${tmdbMediaType}_$id",
            title = title,
            year = year,
            poster = "$IMG_POSTER_HD$posterPath",
            backdrop = if (backdropPath.startsWith("/")) "$IMG_BACKDROP_HD$backdropPath" else "$IMG_POSTER_HD$posterPath",
            rating = kotlin.math.round(voteAvg * 10.0) / 10.0,
            synopsis = overview,
            type = classifiedType,
            tmdbId = id.toString(),
            externalId = "tmdb:$id",
            genres = genres,
            collections = collectionTags,
            originCountry = originCountries,
            originalLanguage = origLang.uppercase(Locale.US),
            isTrending = isTrending,
            voteCount = voteCount,
        )
    }

    internal fun extractBestLogoUrl(logosArr: JSONArray?): String? {
        if (logosArr == null || logosArr.length() == 0) return null
        val candidates = mutableListOf<Pair<Int, String>>()
        for (i in 0 until logosArr.length()) {
            val obj = logosArr.optJSONObject(i) ?: continue
            val path = obj.optString("file_path", "").trim()
            if (!path.startsWith("/") || path.endsWith(".svg", ignoreCase = true)) continue
            val iso = obj.optString("iso_639_1", "").lowercase(Locale.US)
            val width = obj.optInt("width", 0)
            val vote = obj.optDouble("vote_average", 0.0)
            var score = when (iso) {
                "en" -> 1_000
                "hi" -> 750
                "", "null", "xx" -> 500
                else -> 200
            }
            if (width in 300..1200) score += 80
            score += (vote * 20).toInt()
            candidates.add(score to "$IMG_LOGO_HD$path")
        }
        return candidates.maxByOrNull { it.first }?.second
    }

    internal fun extractCertification(detail: JSONObject, tmdbKind: String): String {
        if (tmdbKind == "movie") {
            val results = detail.optJSONObject("release_dates")?.optJSONArray("results") ?: return ""
            var usCert = ""
            for (i in 0 until results.length()) {
                val entry = results.optJSONObject(i) ?: continue
                val country = entry.optString("iso_3166_1", "").uppercase(Locale.US)
                if (country != "IN" && country != "US") continue
                val relArr = entry.optJSONArray("release_dates") ?: continue
                for (j in 0 until relArr.length()) {
                    val cert = relArr.optJSONObject(j)?.optString("certification", "")?.trim().orEmpty()
                    if (cert.isNotEmpty()) {
                        if (country == "IN") return cert
                        if (usCert.isEmpty()) usCert = cert
                    }
                }
            }
            return usCert
        } else {
            val results = detail.optJSONObject("content_ratings")?.optJSONArray("results") ?: return ""
            var usCert = ""
            for (i in 0 until results.length()) {
                val entry = results.optJSONObject(i) ?: continue
                val country = entry.optString("iso_3166_1", "").uppercase(Locale.US)
                val rating = entry.optString("rating", "").trim()
                if (rating.isEmpty()) continue
                if (country == "IN") return rating
                if (country == "US" && usCert.isEmpty()) usCert = rating
            }
            return usCert
        }
    }

    private fun getJson(url: String): JSONObject? {
        val creds = credentialsProvider()
        if (!creds.isConfigured) return null
        val finalUrl = if (creds.readToken.isBlank() && creds.apiKey.isNotBlank()) {
            val sep = if (url.contains('?')) '&' else '?'
            "${url}${sep}api_key=${creds.apiKey}"
        } else {
            url
        }
        val reqBuilder = Request.Builder()
            .url(finalUrl)
            .header("Accept", "application/json")
            .header("User-Agent", SourceResolver.VOD_USER_AGENT)
            .get()
        if (creds.readToken.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${creds.readToken}")
        }
        return runCatching {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) null else JSONObject(body)
            }
        }.getOrNull()
    }
}
