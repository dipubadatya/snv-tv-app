package com.snv.ottplayer.ott.resolver

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import com.snv.ottplayer.ott.model.ExternalSubtitleSpec
import com.snv.ottplayer.ott.model.MediaSource
import com.snv.ottplayer.ott.model.NuvioScraperSpec
import com.snv.ottplayer.ott.model.ResolvedMediaStream
import com.snv.ottplayer.player.network.StreamHeaderParser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

fun interface NuvioStreamResolver {
    suspend fun resolveNuvioUri(nuvioUri: String): List<ResolvedMediaStream>

    suspend fun resolveNuvioUriProgressive(
        nuvioUri: String,
        onPartialStreams: suspend (List<ResolvedMediaStream>) -> Unit,
    ): List<ResolvedMediaStream> = resolveNuvioUri(nuvioUri)
}

/**
 * Executes Nuvio JavaScript scraper plugins (e.g. All-in-One-Nuvio `manifest.json > scrapers[]`)
 * inside an isolated, zero-native-binary headless WebView Chromium V8 sandbox backed by OkHttp,
 * bypassing CORS while requiring 0 extra `.so` libraries (100% 16 KB page-size safe).
 */
class NuvioScraperEngine(
    context: Context,
    baseHttpClient: OkHttpClient,
    private val scraperSupplier: () -> List<NuvioScraperSpec>,
    private val tmdbFallbackLookup: (suspend (imdbId: String, mediaType: String) -> String?)? = null,
) : NuvioStreamResolver {

    companion object {
        private const val NUVIO_CACHE_DIR = "nuvio_js_cache"
        private const val SCRIPT_CACHE_MAX_AGE_MS = 24L * 60L * 60L * 1000L
        private const val PER_PROVIDER_TIMEOUT_MS = 8_500L
        private const val BATCH_RACE_TIMEOUT_MS = 12_500L
        private const val MAX_CONCURRENT_SCRAPERS = 12

        // Providers requiring raw BitTorrent or Node core net/http2 modules are skipped cleanly
        private val SKIPPED_PROVIDER_IDS = setOf("torrentio", "vixsrc")

        // Prioritize Indian / Hindi / Dual-Audio + fastest English CDN providers first for instant playback
        private val PRIORITY_ORDER_VOD = listOf(
            "hdhub4u",
            "moviesdrive",
            "netmirror",
            "desiflix",
            "4khdhub",
            "moviebox",
            "1shows",
            "moviesmod",
            "uhdmovies",
            "vidlink",
            "vidsrc",
            "cineby",
            "mapple",
            "showbox",
        )

        private val PRIORITY_ORDER_ANIME = listOf(
            "animesalt",
            "animedekho",
            "allanime",
            "hianime",
            "animekai",
            "reanime",
            "moviebox",
            "4khdhub",
            "1shows",
        )

        private val ANIME_ONLY_PROVIDER_IDS = setOf(
            "animesalt",
            "animedekho",
            "allanime",
            "hianime",
            "animekai",
            "reanime",
        )

        internal fun selectScrapersForQuery(
            scrapers: List<NuvioScraperSpec>,
            nuvioType: String,
            isAnime: Boolean,
        ): List<NuvioScraperSpec> {
            val baseEligible = scrapers.filter { spec ->
                val cleanId = spec.id.lowercase(Locale.US)
                cleanId !in SKIPPED_PROVIDER_IDS &&
                    (spec.supportedTypes.isEmpty() || spec.supportedTypes.any { t ->
                        t.equals(nuvioType, ignoreCase = true) ||
                            ((t.equals("series", true) || t.equals("tv", true) || t.equals("anime", true)) &&
                                (nuvioType.equals("tv", true) || nuvioType.equals("series", true)))
                    })
            }
            val filtered = if (!isAnime) {
                val nonAnime = baseEligible.filterNot { spec ->
                    val cat = spec.sourceRepoCategory.lowercase(Locale.US)
                    val cleanId = spec.id.lowercase(Locale.US)
                    cat.contains("anime") || cat.contains("cartoon") || cleanId in ANIME_ONLY_PROVIDER_IDS
                }
                nonAnime.ifEmpty { baseEligible }
            } else {
                baseEligible
            }
            val orderList = if (isAnime) PRIORITY_ORDER_ANIME else PRIORITY_ORDER_VOD
            return filtered
                .sortedWith(
                    compareBy<NuvioScraperSpec> { spec ->
                        val cat = spec.sourceRepoCategory.lowercase(Locale.US)
                        val cleanId = spec.id.lowercase(Locale.US)
                        if (isAnime) {
                            when {
                                cat.contains("anime") || cat.contains("cartoon") || cat.contains("kids") || cleanId in ANIME_ONLY_PROVIDER_IDS -> 0
                                else -> 1
                            }
                        } else {
                            when {
                                cat.contains("vip") || cat.contains("bollywood") || cat.contains("hindi") || cat.contains("serial") -> 0
                                else -> 1
                            }
                        }
                    }.thenBy { spec ->
                        val idx = orderList.indexOfFirst { it.equals(spec.id, ignoreCase = true) }
                        if (idx >= 0) idx else 1_000
                    }.thenBy { spec ->
                        if (spec.formats.any { it.equals("m3u8", ignoreCase = true) }) 0 else 1
                    }.thenBy { it.priority },
                )
                .take(MAX_CONCURRENT_SCRAPERS)
        }

        internal fun parseNuvioOutput(
            rawJson: String,
            scraper: NuvioScraperSpec,
            latencyMs: Long,
            expectedSeason: Int = 0,
            expectedEpisode: Int = 0,
            expectedYear: Int? = null,
            isEpisodicQuery: Boolean = expectedSeason > 0 && expectedEpisode > 0,
        ): List<ResolvedMediaStream> {
            val trimmed = rawJson.trim()
            val arr = when {
                trimmed.startsWith("[") -> runCatching { JSONArray(trimmed) }.getOrNull()
                trimmed.startsWith("{") -> runCatching {
                    val root = JSONObject(trimmed)
                    root.optJSONArray("streams") ?: root.optJSONArray("sources")
                }.getOrNull()
                else -> null
            } ?: return emptyList()
            val out = mutableListOf<ResolvedMediaStream>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.has("infoHash")) continue
                val rawUrl = listOf("url", "streamUrl", "file", "hls", "directUrl", "link")
                    .firstNotNullOfOrNull { key ->
                        obj.optString(key, "").trim().takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                    }
                    .orEmpty()
                if (rawUrl.isBlank() || SourceResolver.isP2pOrBlockedUrl(rawUrl)) continue
                val lowerUrl = rawUrl.lowercase(Locale.US)
                if (!lowerUrl.startsWith("http://") &&
                    !lowerUrl.startsWith("https://") &&
                    !lowerUrl.startsWith("rtsp://")
                ) {
                    continue
                }
                if (lowerUrl.endsWith(".zip") || lowerUrl.endsWith(".rar") || lowerUrl.endsWith(".7z") || lowerUrl.endsWith(".torrent")) continue

                val parsedUrl = StreamHeaderParser.parse(rawUrl, emptyMap())
                val cleanUrl = parsedUrl.cleanUrl.ifBlank { rawUrl }
                val headers = LinkedHashMap<String, String>(parsedUrl.headers)
                obj.optJSONObject("behaviorHints")
                    ?.optJSONObject("proxyHeaders")
                    ?.optJSONObject("request")
                    ?.let { reqHeaders ->
                        val keys = reqHeaders.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val v = reqHeaders.optString(k, "").trim()
                            if (k.isNotBlank() && v.isNotBlank()) headers[k] = v
                        }
                    }
                obj.optJSONObject("headers")?.let { hdr ->
                    val keys = hdr.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = hdr.optString(k, "").trim()
                        if (k.isNotBlank() && v.isNotBlank()) headers[k] = v
                    }
                }
                if (headers.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                    headers["User-Agent"] = SourceResolver.VOD_USER_AGENT
                }

                val streamName = obj.optString("name", "").trim()
                val titleMeta = obj.optString("title", "").trim()
                val descMeta = obj.optString("description", "").trim()
                val qualityRaw = obj.optString("quality", "").trim()
                val rawSizeField = obj.optString("size", "").trim()
                val combinedHint = "$streamName $titleMeta $descMeta $qualityRaw $rawSizeField".trim()
                if (SourceResolver.isStreamMismatchForExpected(
                        labelText = "$streamName $titleMeta $descMeta",
                        rawUrl = cleanUrl,
                        expectedSeason = expectedSeason,
                        expectedEpisode = expectedEpisode,
                        expectedYear = expectedYear,
                        isEpisodic = isEpisodicQuery,
                    )
                ) {
                    continue
                }

                val langs = SourceResolver.extractLanguagesFromMeta(combinedHint)
                val format = SourceResolver.detectFormat("$cleanUrl $combinedHint", null)
                val (qualityLabel, qualityScore) = SourceResolver.detectQuality(cleanUrl, combinedHint)
                val isRemux = combinedHint.lowercase(Locale.US).contains("remux")
                val score = SourceResolver.scoreStream(
                    format = format,
                    qualityScore = qualityScore,
                    isDirectCdn = true,
                    isReachable = true,
                    latencyMs = latencyMs,
                    priority = scraper.priority,
                    isRemux = isRemux,
                    languageBonus = SourceResolver.languagePriorityBonus(langs, combinedHint),
                    cdnBonus = SourceResolver.cdnPriorityBonus(cleanUrl, scraper.name, true),
                )

                val subtitles = mutableListOf<ExternalSubtitleSpec>()
                obj.optJSONArray("subtitles")?.let { subsArr ->
                    for (s in 0 until subsArr.length()) {
                        val subObj = subsArr.optJSONObject(s) ?: continue
                        val subUrl = subObj.optString("url", "").trim()
                        if (!subUrl.startsWith("http", ignoreCase = true)) continue
                        val subHeaders = LinkedHashMap<String, String>()
                        subObj.optJSONObject("headers")?.let { sh ->
                            val sk = sh.keys()
                            while (sk.hasNext()) {
                                val k = sk.next()
                                val v = sh.optString(k, "").trim()
                                if (k.isNotBlank() && v.isNotBlank()) subHeaders[k] = v
                            }
                        }
                        subtitles.add(
                            ExternalSubtitleSpec(
                                url = subUrl,
                                language = subObj.optString("language", "en").ifBlank { "en" },
                                name = subObj.optString("name", "").ifBlank {
                                    subObj.optString("language", "Subtitle").uppercase(Locale.US)
                                },
                                headers = subHeaders,
                            ),
                        )
                    }
                }

                val primaryLabel = streamName.ifBlank { titleMeta }
                val displayProvider = buildString {
                    append(scraper.name)
                    if (primaryLabel.isNotBlank() && !primaryLabel.equals(scraper.name, ignoreCase = true)) {
                        append(" · ")
                        append(primaryLabel)
                    }
                }

                val sizeBadge = rawSizeField.ifBlank { SourceResolver.extractSizeLabelFromMeta(combinedHint) }
                val codecs = SourceResolver.extractCodecTagsFromMeta(combinedHint, format)
                val fullDescription = (descMeta.ifBlank { titleMeta })
                    .replace('\n', ' ')
                    .trim()
                    .takeIf { !it.equals(primaryLabel, ignoreCase = true) }
                    .orEmpty()

                val note = buildList {
                    add(qualityLabel)
                    if (sizeBadge.isNotBlank()) add(sizeBadge)
                    if (langs.isNotEmpty()) add(langs.first())
                    add("${latencyMs}ms")
                }.joinToString(" · ")

                out.add(
                    ResolvedMediaStream(
                        source = MediaSource(
                            providerName = displayProvider,
                            playUrl = cleanUrl,
                            priority = scraper.priority,
                            headers = headers,
                            qualityHint = combinedHint,
                            isDirectCdn = true,
                        ),
                        resolvedUrl = cleanUrl,
                        headers = headers,
                        streamFormat = format,
                        qualityScore = qualityScore,
                        qualityLabel = qualityLabel,
                        latencyMs = latencyMs,
                        score = score,
                        isReachable = true,
                        statusNote = note,
                        sizeLabel = sizeBadge,
                        description = fullDescription,
                        languages = langs,
                        codecTags = codecs,
                        subtitles = subtitles,
                    ),
                )
            }
            return out
        }
    }

    private val appContext = context.applicationContext
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initMutex = Mutex()
    private val imdbToTmdbCache = ConcurrentHashMap<String, String>()
    private val memoryScriptCache = ConcurrentHashMap<String, String>()
    private val pendingExecs = ConcurrentHashMap<Int, CompletableDeferred<String>>()
    private val execCounter = AtomicInteger(1)

    @Volatile
    private var webView: WebView? = null

    @Volatile
    private var runtimeLoaded: Boolean = false

    private val bridgeHttpClient: OkHttpClient = baseHttpClient.newBuilder()
        .connectTimeout(5_500L, TimeUnit.MILLISECONDS)
        .readTimeout(9_000L, TimeUnit.MILLISECONDS)
        .writeTimeout(5_000L, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val warmUpStarted = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * Silently warms up WebView V8 runtime and prefetches top JS provider scripts in background
     * so the very first Play click resolves instantaneously instead of failing a cold boot timeout.
     */
    fun warmUpInBackground() {
        if (runtimeLoaded && memoryScriptCache.isNotEmpty()) return
        if (!warmUpStarted.compareAndSet(false, true)) return
        engineScope.launch {
            try {
                val runtimeJob = async { runCatching { ensureRuntimeReady() }.getOrDefault(false) }
                val topVod = selectScrapersForQuery(scraperSupplier(), "movie", isAnime = false)
                val topAnime = selectScrapersForQuery(scraperSupplier(), "tv", isAnime = true)
                (topVod + topAnime)
                    .distinctBy { it.id }
                    .take(14)
                    .map { spec -> async { runCatching { loadScraperScript(spec) } } }
                    .awaitAll()
                val ok = runtimeJob.await()
                if (!ok) {
                    warmUpStarted.set(false)
                }
            } catch (_: Throwable) {
                warmUpStarted.set(false)
            }
        }
    }

    override suspend fun resolveNuvioUri(nuvioUri: String): List<ResolvedMediaStream> =
        resolveNuvioUriProgressive(nuvioUri) {}

    override suspend fun resolveNuvioUriProgressive(
        nuvioUri: String,
        onPartialStreams: suspend (List<ResolvedMediaStream>) -> Unit,
    ): List<ResolvedMediaStream> {
        val parsed = runCatching { Uri.parse(nuvioUri) }.getOrNull() ?: return emptyList()
        val rawTmdb = parsed.getQueryParameter("tmdb").orEmpty().trim()
        val rawImdb = parsed.getQueryParameter("imdb").orEmpty().trim()
        val rawType = parsed.getQueryParameter("type").orEmpty().trim().lowercase(Locale.US)
        val isAnimeHint = parsed.getQueryParameter("anime") == "1"
        val season = parsed.getQueryParameter("s")?.toIntOrNull() ?: 0
        val episode = parsed.getQueryParameter("e")?.toIntOrNull() ?: 0
        val expectedYear = parsed.getQueryParameter("y")?.toIntOrNull()

        val allScrapers = scraperSupplier()
        if (allScrapers.isEmpty()) return emptyList()

        val nuvioMediaType = if (rawType == "series" || rawType == "tv" || rawType == "anime") "tv" else "movie"
        val selected = selectScrapersForQuery(
            scrapers = allScrapers,
            nuvioType = nuvioMediaType,
            isAnime = isAnimeHint || rawType == "anime",
        )
        if (selected.isEmpty()) return emptyList()

        val bag = ConcurrentLinkedQueue<ResolvedMediaStream>()
        val emitMutex = kotlinx.coroutines.sync.Mutex()

        coroutineScope {
            // Prepare WebView runtime & TMDB ID resolution concurrently so cold starts never stack sequentially
            val runtimeReadyDeferred = async { ensureRuntimeReady() }
            val resolvedTmdb = if (rawTmdb.isNotBlank() && rawTmdb.all(Char::isDigit)) {
                rawTmdb
            } else {
                resolveTmdbFromImdb(rawImdb, rawType)
            }
            if (resolvedTmdb.isNullOrBlank()) {
                runtimeReadyDeferred.cancel()
                return@coroutineScope
            }

            withTimeoutOrNull(BATCH_RACE_TIMEOUT_MS) {
                selected.map { scraper ->
                    async(Dispatchers.IO) {
                        val scriptText = withTimeoutOrNull(5_000L) { loadScraperScript(scraper) } ?: return@async
                        if (!runtimeReadyDeferred.await()) return@async
                        val started = System.nanoTime()
                        val rawJson = withTimeoutOrNull(PER_PROVIDER_TIMEOUT_MS) {
                            runScraperJs(
                                scraper = scraper,
                                preloadedScript = scriptText,
                                tmdbId = resolvedTmdb,
                                mediaType = nuvioMediaType,
                                season = season,
                                episode = episode,
                            )
                        } ?: return@async
                        val latencyMs = ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
                        val parsedStreams = parseNuvioOutput(
                            rawJson = rawJson,
                            scraper = scraper,
                            latencyMs = latencyMs,
                            expectedSeason = season,
                            expectedEpisode = episode,
                            expectedYear = expectedYear,
                            isEpisodicQuery = nuvioMediaType == "tv",
                        )
                        if (parsedStreams.isNotEmpty()) {
                            parsedStreams.forEach(bag::add)
                            emitMutex.lock()
                            try {
                                val snapshot = bag
                                    .distinctBy { it.resolvedUrl.trim() }
                                    .sortedByDescending { it.score }
                                    .take(24)
                                onPartialStreams(snapshot)
                            } finally {
                                emitMutex.unlock()
                            }
                        }
                    }
                }.awaitAll()
            }
        }

        return bag
            .distinctBy { it.resolvedUrl.trim() }
            .sortedByDescending { it.score }
            .take(24)
    }

    private suspend fun resolveTmdbFromImdb(imdbId: String, rawType: String): String? {
        if (!imdbId.startsWith("tt", ignoreCase = true)) return null
        val normalizedImdb = imdbId.substringBefore(':').lowercase(Locale.US)
        imdbToTmdbCache[normalizedImdb]?.let { return it }

        val metaType = if (rawType == "series" || rawType == "tv" || rawType == "anime") "series" else "movie"
        return withContext(Dispatchers.IO) {
            withTimeoutOrNull(3_000L) {
                val url = "https://v3-cinemeta.strem.io/meta/$metaType/$normalizedImdb.json"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", SourceResolver.VOD_USER_AGENT)
                    .get()
                    .build()
                runCatching {
                    bridgeHttpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@runCatching null
                        val body = resp.body?.string().orEmpty()
                        val metaObj = JSONObject(body).optJSONObject("meta") ?: return@runCatching null
                        val idVal = metaObj.optInt("moviedb_id", 0)
                        if (idVal > 0) {
                            idVal.toString().also { imdbToTmdbCache[normalizedImdb] = it }
                        } else {
                            null
                        }
                    }
                }.getOrNull() ?: tmdbFallbackLookup?.invoke(normalizedImdb, metaType)?.also {
                    imdbToTmdbCache[normalizedImdb] = it
                }
            }
        }
    }

    private suspend fun runScraperJs(
        scraper: NuvioScraperSpec,
        preloadedScript: String,
        tmdbId: String,
        mediaType: String,
        season: Int,
        episode: Int,
    ): String? {
        val codeB64 = Base64.encodeToString(preloadedScript.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val execId = execCounter.getAndIncrement()
        val deferred = CompletableDeferred<String>()
        pendingExecs[execId] = deferred

        withContext(Dispatchers.Main) {
            val view = webView
            if (view == null || !runtimeLoaded) {
                pendingExecs.remove(execId)
                deferred.complete("[]")
            } else {
                val safeTmdb = JSONObject.quote(tmdbId)
                val safeType = JSONObject.quote(mediaType)
                val js = "window.__nuvioRunProvider($execId, '$codeB64', $safeTmdb, $safeType, $season, $episode);"
                view.evaluateJavascript(js, null)
            }
        }
        return try {
            deferred.await()
        } finally {
            pendingExecs.remove(execId)
        }
    }

    private suspend fun loadScraperScript(scraper: NuvioScraperSpec): String? {
        memoryScriptCache[scraper.id]?.let { return it }
        return withContext(Dispatchers.IO) {
            val dir = File(appContext.filesDir, NUVIO_CACHE_DIR).apply { mkdirs() }
            val safeName = scraper.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val file = File(dir, "$safeName.js")
            if (file.exists() && file.length() > 64L &&
                (System.currentTimeMillis() - file.lastModified()) < SCRIPT_CACHE_MAX_AGE_MS
            ) {
                val cached = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
                if (!cached.isNullOrBlank()) {
                    memoryScriptCache[scraper.id] = cached
                    return@withContext cached
                }
            }
            val downloaded = runCatching {
                val req = Request.Builder()
                    .url(scraper.scriptUrl)
                    .header("User-Agent", SourceResolver.VOD_USER_AGENT)
                    .get()
                    .build()
                bridgeHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    resp.body?.string()?.take(500_000)
                }
            }.getOrNull()
            if (!downloaded.isNullOrBlank()) {
                memoryScriptCache[scraper.id] = downloaded
                runCatching { file.writeText(downloaded, Charsets.UTF_8) }
                downloaded
            } else if (file.exists()) {
                runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
            } else {
                null
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private suspend fun ensureRuntimeReady(): Boolean {
        if (runtimeLoaded && webView != null) return true
        return initMutex.withLock {
            if (runtimeLoaded && webView != null) return@withLock true
            val runtimeJs = withContext(Dispatchers.IO) {
                runCatching {
                    appContext.assets.open("nuvio_runtime.js").bufferedReader(Charsets.UTF_8).use { it.readText() }
                }.getOrNull()
            } ?: return@withLock false

            withContext(Dispatchers.Main) {
                runCatching {
                    val created = WebView(appContext).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        addJavascriptInterface(JsBridge(), "__nuvioBridge")
                    }
                    val pageReady = CompletableDeferred<Unit>()
                    created.webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (!pageReady.isCompleted) pageReady.complete(Unit)
                        }
                    }
                    created.loadDataWithBaseURL("https://localhost/", "<html><body></body></html>", "text/html", "UTF-8", null)
                    withTimeoutOrNull(6_000L) { pageReady.await() }
                    val injected = CompletableDeferred<Boolean>()
                    created.evaluateJavascript(runtimeJs) {
                        created.evaluateJavascript("typeof window.__nuvioRunProvider === 'function'") { probeRes ->
                            injected.complete(probeRes?.contains("true") == true)
                        }
                    }
                    var isReady = withTimeoutOrNull(3_000L) { injected.await() } == true
                    if (!isReady) {
                        val retryInject = CompletableDeferred<Boolean>()
                        created.evaluateJavascript(runtimeJs) {
                            created.evaluateJavascript("typeof window.__nuvioRunProvider === 'function'") { probeRes ->
                                retryInject.complete(probeRes?.contains("true") == true)
                            }
                        }
                        isReady = withTimeoutOrNull(2_500L) { retryInject.await() } == true
                    }
                    if (isReady) {
                        webView = created
                        runtimeLoaded = true
                        true
                    } else {
                        runCatching { created.destroy() }
                        webView = null
                        runtimeLoaded = false
                        false
                    }
                }.getOrDefault(false)
            }
        }
    }

    private inner class JsBridge {
        @JavascriptInterface
        fun httpRequest(reqId: Int, url: String, method: String, headersJson: String, body: String?) {
            engineScope.launch {
                val res = executeBridgeHttp(url, method, headersJson, body)
                withContext(Dispatchers.Main) {
                    val view = webView ?: return@withContext
                    val script = "window.__nuvioResolveFetch($reqId, ${res.ok}, ${res.status}, ${JSONObject.quote(res.statusText)}, ${JSONObject.quote(res.finalUrl)}, ${JSONObject.quote(res.headersJson)}, ${JSONObject.quote(res.bodyB64)}, ${if (res.error != null) JSONObject.quote(res.error) else "null"});"
                    view.evaluateJavascript(script, null)
                }
            }
        }

        @JavascriptInterface
        fun onExecResult(execId: Int, jsonArrayStr: String, errorMsg: String?) {
            pendingExecs.remove(execId)?.complete(jsonArrayStr.ifBlank { "[]" })
        }
    }

    private data class BridgeHttpResponse(
        val ok: Boolean,
        val status: Int,
        val statusText: String,
        val finalUrl: String,
        val headersJson: String,
        val bodyB64: String,
        val error: String?,
    )

    private fun executeBridgeHttp(
        url: String,
        method: String,
        headersJson: String,
        body: String?,
    ): BridgeHttpResponse {
        return runCatching {
            val reqBuilder = Request.Builder().url(url)
            val parsedHeaders = runCatching { JSONObject(headersJson) }.getOrNull()
            var hasUa = false
            var contentType: String? = null
            if (parsedHeaders != null) {
                val keys = parsedHeaders.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = parsedHeaders.optString(k, "").trim()
                    if (k.isNotBlank() && v.isNotBlank()) {
                        reqBuilder.header(k, v)
                        if (k.equals("User-Agent", ignoreCase = true)) hasUa = true
                        if (k.equals("Content-Type", ignoreCase = true)) contentType = v
                    }
                }
            }
            if (!hasUa) {
                reqBuilder.header("User-Agent", SourceResolver.CHROME_BROWSER_USER_AGENT)
            }
            when (method.uppercase(Locale.US)) {
                "POST", "PUT", "PATCH" -> {
                    val mediaType = (contentType ?: "application/json; charset=utf-8").toMediaTypeOrNull()
                    reqBuilder.method(method.uppercase(Locale.US), (body ?: "").toRequestBody(mediaType))
                }
                "HEAD" -> reqBuilder.head()
                "DELETE" -> reqBuilder.delete(body?.let { it.toRequestBody((contentType ?: "text/plain").toMediaTypeOrNull()) })
                else -> reqBuilder.get()
            }
            bridgeHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val bytes = resp.body?.bytes() ?: ByteArray(0)
                val hdrJson = JSONObject().apply {
                    for (i in 0 until resp.headers.size) {
                        put(resp.headers.name(i), resp.headers.value(i))
                    }
                }.toString()
                BridgeHttpResponse(
                    ok = resp.isSuccessful,
                    status = resp.code,
                    statusText = resp.message,
                    finalUrl = resp.request.url.toString(),
                    headersJson = hdrJson,
                    bodyB64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                    error = null,
                )
            }
        }.getOrElse { err ->
            BridgeHttpResponse(
                ok = false,
                status = 0,
                statusText = "",
                finalUrl = url,
                headersJson = "{}",
                bodyB64 = "",
                error = err.message ?: "Network error",
            )
        }
    }
}
