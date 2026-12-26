package com.snv.ottplayer.ott.resolver

import com.snv.ottplayer.ott.model.ExternalSubtitleSpec
import com.snv.ottplayer.ott.model.MediaSource
import com.snv.ottplayer.ott.model.ResolvedMediaStream
import com.snv.ottplayer.ott.model.StreamFormat
import com.snv.ottplayer.player.network.StreamHeaderParser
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
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit

data class SourceProbeResult(
    val resolvedUrl: String,
    val contentType: String?,
    val reachable: Boolean,
    val isDirectMedia: Boolean,
    val latencyMs: Long,
    val httpCode: Int = 0,
    val expandedStreams: List<ResolvedMediaStream> = emptyList(),
    val effectiveHeaders: Map<String, String> = emptyMap(),
)

fun interface SourceProber {
    suspend fun probe(url: String, headers: Map<String, String>): SourceProbeResult
}

/**
 * Resolves all attached hidden [MediaSource] links IN PARALLEL with a bounded timeout (8-10s),
 * extracts indirect JSON/HTML stream URLs when needed, scores candidates by protocol (HLS > DASH > MP4),
 * quality (1080p > 720p), CDN directness, and latency, and returns a ranked playback list for silent
 * auto-fallback.
 */
class SourceResolver(
    httpClient: OkHttpClient,
    private val customProber: SourceProber? = null,
    private val nuvioResolver: NuvioStreamResolver? = null,
) {
    companion object {
        const val VOD_USER_AGENT = "plaYtv/7.1.3 (Linux; Android 11) ExoPlayerLib/2.18.7"
        const val CHROME_BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        const val DEFAULT_RESOLVE_TIMEOUT_MS = 14_000L
        const val PER_SOURCE_PROBE_TIMEOUT_MS = 8_000L
        const val NUVIO_PROBE_TIMEOUT_MS = 13_000L

        fun buildBrowserRetryHeaders(url: String, existingHeaders: Map<String, String> = emptyMap()): Map<String, String> {
            val out = LinkedHashMap<String, String>()
            existingHeaders.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank() && !k.equals("User-Agent", ignoreCase = true)) {
                    out[k] = v
                }
            }
            out["User-Agent"] = CHROME_BROWSER_USER_AGENT
            val parsedHost = runCatching { java.net.URI(url) }.getOrNull()
            val scheme = parsedHost?.scheme?.takeIf { it.isNotBlank() } ?: "https"
            val host = parsedHost?.host?.takeIf { it.isNotBlank() }
            if (host != null) {
                val origin = "$scheme://$host/"
                if (out.keys.none { it.equals("Referer", ignoreCase = true) }) {
                    out["Referer"] = origin
                }
                if (out.keys.none { it.equals("Origin", ignoreCase = true) }) {
                    out["Origin"] = origin.trimEnd('/')
                }
            }
            return out
        }

        fun sortRankedStreams(
            items: Collection<ResolvedMediaStream>,
            preferredLanguage: String? = null,
        ): List<ResolvedMediaStream> {
            val sortLanguage = preferredLanguage?.takeIf { it.isNotBlank() }
            return items
                .asSequence()
                .filter { it.isReachable }
                .distinctBy { it.resolvedUrl.trim() }
                .sortedWith(
                    compareByDescending<ResolvedMediaStream> { it.score + preferredLanguageBonus(it, sortLanguage) }
                        .thenByDescending { it.qualityScore }
                        .thenBy { it.source.priority }
                        .thenBy { it.latencyMs },
                )
                .toList()
        }

        fun streamMatchesPreferredLanguage(stream: ResolvedMediaStream, preferredLanguage: String?): Boolean {
            val cleanPref = preferredLanguage?.trim().orEmpty()
            if (cleanPref.isEmpty()) return false
            val prefLower = cleanPref.lowercase(Locale.US)
            if (stream.languages.any { it.equals(cleanPref, ignoreCase = true) }) return true
            if (prefLower == "hindi" && stream.languages.any { it.equals("Dual Audio", ignoreCase = true) }) return true
            val hint = "${stream.source.providerName} ${stream.description} ${stream.qualityLabel} ${stream.resolvedUrl}".lowercase(Locale.US)
            return when {
                prefLower == "hindi" -> hint.contains("hindi") || hint.contains("हिंदी") || hint.contains("dual audio") || hint.contains("dual-audio")
                prefLower == "english" -> hint.contains("english") || hint.contains("dual audio") || hint.contains("dual-audio")
                else -> hint.contains(prefLower)
            }
        }

        fun preferredLanguageBonus(stream: ResolvedMediaStream, preferredLanguage: String?): Int {
            val cleanPref = preferredLanguage?.trim().orEmpty()
            if (cleanPref.isEmpty()) return 0
            return if (streamMatchesPreferredLanguage(stream, cleanPref)) 450 else 0
        }

        fun languagePriorityBonus(languages: List<String>, rawHint: String = ""): Int {
            val lower = rawHint.lowercase(Locale.US)
            return when {
                "Dual Audio" in languages || lower.contains("dual audio") || lower.contains("dual-audio") || lower.contains("multi") -> 180
                "Hindi" in languages || lower.contains("hindi") || lower.contains("हिंदी") -> 165
                "English" in languages || lower.contains("english") -> 65
                languages.any { it in setOf("Tamil", "Telugu", "Malayalam", "Kannada", "Bengali", "Punjabi", "Marathi") } -> 45
                else -> 0
            }
        }

        /**
         * Boosts high-speed VIP / direct HTTP CDNs (Pengu, Plavio, FSL, PixelDrain, R2, HubCloud Direct)
         * so fast streaming links always rise to the top above slow/unstable mirrors.
         */
        fun cdnPriorityBonus(url: String, providerName: String = "", isDirectCdn: Boolean = false): Int {
            val combined = "$url $providerName".lowercase(Locale.US)
            return when {
                combined.contains("pengu") || combined.contains("plavio") -> 150
                combined.contains("fsl") || combined.contains("r2.cloudflarestorage.com") -> 130
                combined.contains("pixeldrain") || combined.contains("vip") || combined.contains("akamaized.net") -> 110
                isDirectCdn -> 60
                else -> 0
            }
        }

        fun isP2pOrBlockedUrl(url: String): Boolean {
            val lower = url.trim().lowercase(Locale.US)
            if (lower.isEmpty()) return true
            if (lower.startsWith("magnet:") ||
                lower.startsWith("udp://") ||
                lower.startsWith("acestream://") ||
                lower.startsWith("sop://") ||
                lower.startsWith("ftp://")
            ) {
                return true
            }
            if (lower.contains(".torrent") || lower.contains("xt=urn:btih:") || lower.contains("infohash")) {
                return true
            }
            return !(lower.startsWith("http://") ||
                lower.startsWith("https://") ||
                lower.startsWith("rtsp://") ||
                lower.startsWith("nuvio://") ||
                lower.startsWith("//"))
        }

        fun detectFormat(url: String, contentType: String?): StreamFormat {
            val u = url.lowercase(Locale.US)
            val ct = contentType?.lowercase(Locale.US).orEmpty()
            return when {
                u.startsWith("rtsp://") || ct.contains("rtsp") -> StreamFormat.RTSP
                u.contains(".m3u8") || ct.contains("mpegurl") || u.contains("/hls/") -> StreamFormat.HLS
                u.contains(".mpd") || ct.contains("dash+xml") -> StreamFormat.DASH
                u.contains(".mp4") || u.contains(".m4v") || u.contains(".webm") || ct.contains("video/mp4") || ct.contains("video/webm") -> StreamFormat.MP4
                u.contains(".mkv") || ct.contains("x-matroska") -> StreamFormat.MKV
                else -> StreamFormat.UNKNOWN
            }
        }

        fun detectQuality(url: String, qualityHint: String): Pair<String, Int> {
            val combined = "$qualityHint $url".lowercase(Locale.US)
            return when {
                combined.contains("2160") || combined.contains("4k") || combined.contains("uhd") -> "4K" to 220
                combined.contains("1080") || combined.contains("fhd") -> "1080p" to 180
                combined.contains("720") || combined.contains("hd") -> "720p" to 120
                combined.contains("480") || combined.contains("sd") -> "480p" to 60
                else -> "Auto" to 40
            }
        }

        fun looksLikeDirectMediaUrl(url: String): Boolean {
            val lower = url.lowercase(Locale.US)
            return lower.startsWith("rtsp://") ||
                lower.contains(".m3u8") ||
                lower.contains(".mpd") ||
                lower.contains(".mp4") ||
                lower.contains(".m4v") ||
                lower.contains(".webm") ||
                lower.contains(".mkv") ||
                lower.contains(".ts")
        }

        fun extractLanguagesFromMeta(rawText: String): List<String> {
            val lower = rawText.lowercase(Locale.US)
            val found = mutableListOf<String>()
            val checks = listOf(
                "Hindi" to Regex("""hindi|hindub|हिंदी|\b(hi|hin|hi-in|hin-in)\b"""),
                "English" to Regex("""english|\b(en|eng)\b"""),
                "Tamil" to Regex("""tamil|தமிழ்|\b(tam)\b"""),
                "Telugu" to Regex("""telugu|తెలుగు|\b(tel)\b"""),
                "Malayalam" to Regex("""malayalam|\b(mal)\b"""),
                "Kannada" to Regex("""kannada|\b(kan)\b"""),
                "Bengali" to Regex("""bengali|bangla|\b(ben)\b"""),
                "Punjabi" to Regex("""punjabi|\b(pun)\b"""),
                "Marathi" to Regex("""marathi|\b(mar)\b"""),
                "Japanese" to Regex("""japanese|\b(jpn|jap)\b"""),
                "Korean" to Regex("""korean|\b(kor)\b"""),
                "Dual Audio" to Regex("""dual[\s._-]?audio|multi[\s._-]?(?:audio)?|hin[\s._+/&-]+eng|eng[\s._+/&-]+hin"""),
            )
            checks.forEach { (label, pattern) ->
                if (pattern.containsMatchIn(lower)) found.add(label)
            }
            return found
        }

        fun extractCodecTagsFromMeta(rawText: String, format: StreamFormat): List<String> {
            val lower = rawText.lowercase(Locale.US)
            val tags = mutableListOf<String>()
            if (lower.contains("265") || lower.contains("hevc")) tags.add("HEVC")
            else if (lower.contains("264") || lower.contains("avc")) tags.add("H.264")
            if (lower.contains("atmos")) tags.add("ATMOS")
            else if (lower.contains("ddp") || lower.contains("dd+") || lower.contains("eac3")) tags.add("DD+")
            if (lower.contains("5.1") || lower.contains("5 1")) tags.add("5.1")
            else if (lower.contains("7.1")) tags.add("7.1")
            if (lower.contains("10bit") || lower.contains("10-bit")) tags.add("10-Bit")
            if (lower.contains("web-dl") || lower.contains("webdl")) tags.add("WEB-DL")
            else if (lower.contains("webrip") || lower.contains("web-rip")) tags.add("WEBRip")
            else if (lower.contains("bluray") || lower.contains("blu-ray")) tags.add("BluRay")
            if (format != StreamFormat.UNKNOWN && format.name !in tags) {
                tags.add(format.name)
            }
            return tags.distinct().take(5)
        }

        fun extractSizeLabelFromMeta(rawText: String, bytes: Long = 0L): String {
            if (bytes > 0L) {
                val mb = bytes / (1024.0 * 1024.0)
                return if (mb >= 1024.0) {
                    String.format(Locale.US, "%.2f GB", mb / 1024.0)
                } else {
                    String.format(Locale.US, "%.0f MB", mb)
                }
            }
            val m = Regex("""\b(\d+(?:\.\d+)?)\s*(GB|MB)\b""", RegexOption.IGNORE_CASE).find(rawText) ?: return ""
            return "${m.groupValues[1]} ${m.groupValues[2].uppercase(Locale.US)}"
        }

        fun scoreStream(
            format: StreamFormat,
            qualityScore: Int,
            isDirectCdn: Boolean,
            isReachable: Boolean,
            latencyMs: Long,
            priority: Int,
            videoSizeBytes: Long = 0L,
            isRemux: Boolean = false,
            languageBonus: Int = 0,
            cdnBonus: Int = 0,
        ): Int {
            val formatScore = when (format) {
                StreamFormat.HLS -> 480
                StreamFormat.DASH -> 340
                StreamFormat.MP4 -> 240
                StreamFormat.MKV -> 140
                StreamFormat.RTSP -> 120
                StreamFormat.UNKNOWN -> 80
            }
            val directBonus = if (isDirectCdn) 120 else 0
            val reachabilityScore = if (isReachable) 200 else -500
            val speedBonus = when {
                latencyMs in 1..300 -> 50
                latencyMs in 301..800 -> 35
                latencyMs in 801..2_000 -> 15
                else -> 0
            }
            // Prefer adaptive/smooth streams; penalize huge Remux files that stall on mobile/TV
            val gb = videoSizeBytes / (1024.0 * 1024.0 * 1024.0)
            val bitrateSmoothnessScore = when {
                isRemux -> -220
                videoSizeBytes <= 0L -> 0
                gb <= 4.5 -> 95
                gb <= 8.0 -> 25
                gb <= 14.0 -> -130
                else -> -260
            }
            val priorityBonus = (20 - priority.coerceIn(0, 20)) * 3
            return formatScore + qualityScore + directBonus + reachabilityScore + speedBonus + bitrateSmoothnessScore + priorityBonus + languageBonus + cdnBonus
        }

        private val M3U8_IN_TEXT_REGEX = Regex(
            """((?:https?:)?//[^\s"'<>\\]+\.m3u8(?:\?[^\s"'<>\\]*)?)""",
            RegexOption.IGNORE_CASE,
        )
        private val MPD_IN_TEXT_REGEX = Regex(
            """((?:https?:)?//[^\s"'<>\\]+\.mpd(?:\?[^\s"'<>\\]*)?)""",
            RegexOption.IGNORE_CASE,
        )
        private val MP4_IN_TEXT_REGEX = Regex(
            """((?:https?:)?//[^\s"'<>\\]+\.(?:mp4|m4v|webm)(?:\?[^\s"'<>\\]*)?)""",
            RegexOption.IGNORE_CASE,
        )
        private val MKV_IN_TEXT_REGEX = Regex(
            """((?:https?:)?//[^\s"'<>\\]+\.mkv(?:\?[^\s"'<>\\]*)?)""",
            RegexOption.IGNORE_CASE,
        )
        private val RTSP_IN_TEXT_REGEX = Regex(
            """(rtsp://[^\s"'<>\\]+)""",
            RegexOption.IGNORE_CASE,
        )
        private val HTML_MEDIA_ATTR_REGEX = Regex(
            """(?:<source[^>]+src|<video[^>]+src|["']?(?:file|src|source|hls|streamUrl|videoUrl)["']?\s*[:=]\s*|window\.location(?:\.href)?\s*=\s*)['"]?((?:https?://|rtsp://|//)[^\s"'<>\\]+)['"]?""",
            RegexOption.IGNORE_CASE,
        )
        private val ATOB_BASE64_REGEX = Regex(
            """atob\(\s*['"]([A-Za-z0-9+/=]{16,})['"]\s*\)""",
            RegexOption.IGNORE_CASE,
        )
        private val PIXELDRAIN_PAGE_REGEX = Regex(
            """https?://(?:www\.)?pixeldrain\.(?:dev|com|net)/u/([A-Za-z0-9_-]+)""",
            RegexOption.IGNORE_CASE,
        )
        private val GAMERXYT_VAR_URL_REGEX = Regex(
            """var\s+url\s*=\s*['"](https?://[^'"]+)['"]""",
            RegexOption.IGNORE_CASE,
        )
        private val HREF_LINK_REGEX = Regex(
            """href\s*=\s*['"](https?://[^'"]+)['"]""",
            RegexOption.IGNORE_CASE,
        )
        private val STREMIO_BARE_SERIES_REGEX = Regex(
            """^(.*/stream/series/([^/]+))\.json(?:\?.*)?$""",
            RegexOption.IGNORE_CASE,
        )
        private val STREAM_SEASON_EP_REGEX = Regex(
            """\b(?:S(\d{1,2})[\s._-]*E(\d{1,4})|Season\s*(\d{1,2})[^\n]{0,20}?Episode\s*(\d{1,4}))\b""",
            RegexOption.IGNORE_CASE,
        )
        private val STREAM_RELEASE_YEAR_REGEX = Regex(
            """(?:^|[\s.(\[_-])((?:19\d\d|20[0-3]\d))(?=$|[\s.)\]_-])""",
        )

        fun isBackupFallbackSource(source: MediaSource): Boolean =
            source.priority >= 90 ||
                source.providerName.contains("torrentio", ignoreCase = true) ||
                source.playUrl.contains("torrentio", ignoreCase = true)

        fun extractExpectedSeasonEpisodeFromSourceUrl(url: String): Pair<Int, Int>? {
            if (url.isBlank()) return null
            val decoded = runCatching {
                java.net.URLDecoder.decode(url, "UTF-8")
            }.getOrDefault(url)
            if (decoded.startsWith("nuvio://", ignoreCase = true)) {
                val s = Regex("""[?&]s=(\d+)""").find(decoded)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val e = Regex("""[?&]e=(\d+)""").find(decoded)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                if (s > 0 && e > 0) return s to e
            }
            val stremioEp = Regex("""/stream/series/[^/:]+:(\d+):(\d+)\.json""", RegexOption.IGNORE_CASE)
                .find(decoded)
            if (stremioEp != null) {
                val s = stremioEp.groupValues[1].toIntOrNull() ?: 0
                val e = stremioEp.groupValues[2].toIntOrNull() ?: 0
                if (s > 0 && e > 0) return s to e
            }
            return null
        }

        fun isStreamMismatchForExpected(
            labelText: String,
            rawUrl: String,
            expectedSeason: Int,
            expectedEpisode: Int,
            expectedYear: Int?,
            isEpisodic: Boolean,
        ): Boolean {
            if (isEpisodic && expectedSeason > 0 && expectedEpisode > 0) {
                val epMatches = STREAM_SEASON_EP_REGEX.findAll("$labelText $rawUrl")
                    .mapNotNull { m ->
                        val s = (m.groupValues[1].ifBlank { m.groupValues[3] }).toIntOrNull() ?: return@mapNotNull null
                        val e = (m.groupValues[2].ifBlank { m.groupValues[4] }).toIntOrNull() ?: return@mapNotNull null
                        s to e
                    }
                    .toList()
                if (epMatches.isNotEmpty() && epMatches.none { (s, e) -> s == expectedSeason && e == expectedEpisode }) {
                    return true
                }
            }
            if (!isEpisodic && expectedYear != null && expectedYear in 1900..2100 && labelText.isNotBlank()) {
                val explicitYears = STREAM_RELEASE_YEAR_REGEX.findAll(labelText)
                    .mapNotNull { it.groupValues[1].toIntOrNull() }
                    .filter { it in 1900..2035 }
                    .toList()
                if (explicitYears.isNotEmpty() && explicitYears.none { kotlin.math.abs(it - expectedYear) <= 1 }) {
                    return true
                }
            }
            return false
        }
    }

    private val probeClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(4_500L, TimeUnit.MILLISECONDS)
        .readTimeout(7_500L, TimeUnit.MILLISECONDS)
        .writeTimeout(4_500L, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    // Ultra-fast non-retrying client for verifying expanded candidate video URLs in parallel
    private val quickVerifyClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(2_500L, TimeUnit.MILLISECONDS)
        .readTimeout(3_200L, TimeUnit.MILLISECONDS)
        .writeTimeout(2_500L, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(false)
        .build()

    data class SourceResolutionReport(
        val playableStreams: List<ResolvedMediaStream>,
        val failureReasons: List<String>,
    )

    /**
     * Progressive early-winner stream resolver:
     * Fires [onInitialPlayable] as soon as fast providers deliver playable stream(s) (~0.8-1.8s),
     * while slower providers continue resolving in the background and push enriched updates via
     * [onStreamsUpdated]. Never blocks player startup waiting for the slowest server.
     */
    suspend fun resolveProgressive(
        sources: List<MediaSource>,
        earlyStartGraceMs: Long = 1_150L,
        timeoutMs: Long = DEFAULT_RESOLVE_TIMEOUT_MS,
        preferredLanguage: String? = null,
        onInitialPlayable: suspend (List<ResolvedMediaStream>) -> Unit,
        onStreamsUpdated: suspend (List<ResolvedMediaStream>) -> Unit = {},
    ): SourceResolutionReport = withContext(Dispatchers.IO) {
        if (sources.isEmpty()) {
            return@withContext SourceResolutionReport(emptyList(), listOf("No sources attached to this title."))
        }
        val bag = ConcurrentLinkedQueue<ResolvedMediaStream>()
        val initialTriggered = java.util.concurrent.atomic.AtomicBoolean(false)
        val initialSignal = kotlinx.coroutines.CompletableDeferred<Unit>()
        val emitMutex = kotlinx.coroutines.sync.Mutex()
        val sortLanguage = preferredLanguage?.takeIf { it.isNotBlank() }

        fun rankSnapshot(items: Collection<ResolvedMediaStream>): List<ResolvedMediaStream> =
            sortRankedStreams(items, sortLanguage)

        suspend fun publishSnapshot(isFinal: Boolean) {
            val snapshot = rankSnapshot(bag)
            if (snapshot.isEmpty()) return
            if (!initialSignal.isCompleted) {
                initialSignal.complete(Unit)
            }
            if (!isFinal && initialTriggered.get()) {
                emitMutex.lock()
                try {
                    onStreamsUpdated(snapshot)
                } finally {
                    emitMutex.unlock()
                }
            }
        }

        coroutineScope {
            val watcherJob = async {
                withTimeoutOrNull(timeoutMs) {
                    initialSignal.await()
                    val graceDeadline = System.currentTimeMillis() + earlyStartGraceMs.coerceAtLeast(0L)
                    val targetLang = sortLanguage ?: "Hindi"
                    while (System.currentTimeMillis() < graceDeadline) {
                        if (bag.any { it.isReachable && streamMatchesPreferredLanguage(it, targetLang) }) {
                            break
                        }
                        val remaining = (graceDeadline - System.currentTimeMillis()).coerceAtMost(120L)
                        if (remaining > 0L) kotlinx.coroutines.delay(remaining)
                    }
                    if (initialTriggered.compareAndSet(false, true)) {
                        val firstBatch = rankSnapshot(bag)
                        if (firstBatch.isNotEmpty()) {
                            onInitialPlayable(firstBatch)
                        }
                    }
                }
            }

            val fastSources = sources.filterNot { isBackupFallbackSource(it) }
            val backupSources = sources.filter { isBackupFallbackSource(it) }
            val initialWave = if (fastSources.isNotEmpty()) fastSources else backupSources

            withTimeoutOrNull(timeoutMs) {
                coroutineScope {
                    initialWave.map { source ->
                        async {
                            resolveSingleWithTimeout(source, timeoutMs) { partial ->
                                partial.forEach(bag::add)
                                publishSnapshot(isFinal = false)
                            }.forEach(bag::add)
                            publishSnapshot(isFinal = false)
                        }
                    }.awaitAll()
                }
            }
            // Only fall back to priority >= 90 / Torrentio sources if fast VIP & Nuvio servers yielded 0 playable links
            if (fastSources.isNotEmpty() && backupSources.isNotEmpty() && bag.none { it.isReachable }) {
                withTimeoutOrNull(timeoutMs) {
                    coroutineScope {
                        backupSources.map { source ->
                            async {
                                resolveSingleWithTimeout(source, timeoutMs) { partial ->
                                    partial.forEach(bag::add)
                                    publishSnapshot(isFinal = false)
                                }.forEach(bag::add)
                                publishSnapshot(isFinal = false)
                            }
                        }.awaitAll()
                    }
                }
            }
            watcherJob.cancel()
        }

        val resolved = bag.toList()
        val reachable = rankSnapshot(resolved)
        if (reachable.isNotEmpty()) {
            if (initialTriggered.compareAndSet(false, true)) {
                onInitialPlayable(reachable)
            } else {
                onStreamsUpdated(reachable)
            }
        }
        val failures = resolved
            .filterNot { it.isReachable }
            .distinctBy { "${it.source.providerName}|${it.statusNote}" }
            .map { "${it.source.providerName}: ${it.statusNote.ifBlank { "Unreachable" }}" }

        SourceResolutionReport(
            playableStreams = reachable,
            failureReasons = failures,
        )
    }

    suspend fun resolveWithReport(
        sources: List<MediaSource>,
        timeoutMs: Long = DEFAULT_RESOLVE_TIMEOUT_MS,
    ): SourceResolutionReport = withContext(Dispatchers.IO) {
        if (sources.isEmpty()) {
            return@withContext SourceResolutionReport(emptyList(), listOf("No sources attached to this title."))
        }
        val bag = ConcurrentLinkedQueue<ResolvedMediaStream>()
        withTimeoutOrNull(timeoutMs) {
            coroutineScope {
                sources.map { source ->
                    async {
                        resolveSingleWithTimeout(source, timeoutMs).forEach(bag::add)
                    }
                }.awaitAll()
            }
        }
        val resolved = bag.toList()

        val reachable = sortRankedStreams(resolved)

        val failures = resolved
            .filterNot { it.isReachable }
            .map { "${it.source.providerName}: ${it.statusNote.ifBlank { "Unreachable" }}" }

        SourceResolutionReport(
            playableStreams = reachable,
            failureReasons = failures,
        )
    }

    suspend fun resolveAllBestSources(
        sources: List<MediaSource>,
        timeoutMs: Long = DEFAULT_RESOLVE_TIMEOUT_MS,
    ): List<ResolvedMediaStream> = resolveWithReport(sources, timeoutMs).playableStreams

    private suspend fun resolveSingleWithTimeout(
        source: MediaSource,
        timeoutMs: Long,
        onPartialStreams: (suspend (List<ResolvedMediaStream>) -> Unit)? = null,
    ): List<ResolvedMediaStream> {
        val parsed = StreamHeaderParser.parse(
            rawUrl = source.playUrl,
            channelHeaders = source.headers,
        )
        if (isP2pOrBlockedUrl(parsed.cleanUrl)) {
            return listOf(
                ResolvedMediaStream(
                    source = source,
                    resolvedUrl = parsed.cleanUrl,
                    headers = emptyMap(),
                    streamFormat = StreamFormat.UNKNOWN,
                    qualityScore = 0,
                    qualityLabel = "Auto",
                    latencyMs = 0L,
                    score = -900,
                    isReachable = false,
                    statusNote = "Skipped unsupported P2P/torrent link",
                ),
            )
        }
        if (parsed.cleanUrl.startsWith("nuvio://", ignoreCase = true)) {
            val nuvioStreams = withTimeoutOrNull(timeoutMs.coerceAtMost(NUVIO_PROBE_TIMEOUT_MS)) {
                if (onPartialStreams != null) {
                    nuvioResolver?.resolveNuvioUriProgressive(parsed.cleanUrl) { partial ->
                        val verifiedPartial = if (customProber == null) verifyCandidateStreamsFast(partial, maxToCheck = 8) else partial
                        if (verifiedPartial.isNotEmpty()) {
                            onPartialStreams(verifiedPartial)
                        }
                    }.orEmpty()
                } else {
                    nuvioResolver?.resolveNuvioUri(parsed.cleanUrl).orEmpty()
                }
            }.orEmpty()
            val verifiedNuvio = if (customProber == null && nuvioStreams.isNotEmpty()) {
                verifyCandidateStreamsFast(nuvioStreams, maxToCheck = 12)
            } else {
                nuvioStreams
            }
            if (verifiedNuvio.isNotEmpty()) {
                return verifiedNuvio
            }
            return listOf(
                ResolvedMediaStream(
                    source = source,
                    resolvedUrl = parsed.cleanUrl,
                    headers = emptyMap(),
                    streamFormat = StreamFormat.UNKNOWN,
                    qualityScore = 0,
                    qualityLabel = "Auto",
                    latencyMs = 0L,
                    score = -500,
                    isReachable = false,
                    statusNote = "Nuvio plugins returned 0 working playable links for this title",
                ),
            )
        }
        val effectiveHeaders = buildMap {
            putAll(parsed.headers)
            if (keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                put("User-Agent", VOD_USER_AGENT)
            }
        }

        val probeResult = withTimeoutOrNull(timeoutMs.coerceAtMost(PER_SOURCE_PROBE_TIMEOUT_MS)) {
            if (customProber != null) {
                customProber.probe(parsed.cleanUrl, effectiveHeaders)
            } else {
                probeHttpUrl(parsed.cleanUrl, effectiveHeaders, source)
            }
        } ?: SourceProbeResult(
            resolvedUrl = parsed.cleanUrl,
            contentType = null,
            reachable = looksLikeDirectMediaUrl(parsed.cleanUrl),
            isDirectMedia = looksLikeDirectMediaUrl(parsed.cleanUrl) || source.isDirectCdn,
            latencyMs = timeoutMs,
            httpCode = 0,
        )

        if (probeResult.expandedStreams.isNotEmpty()) {
            return if (customProber == null) {
                verifyCandidateStreamsFast(probeResult.expandedStreams, maxToCheck = 12)
            } else {
                probeResult.expandedStreams
            }
        }

        val finalUrl = probeResult.resolvedUrl.ifBlank { parsed.cleanUrl }
        val resolvedHeaders = probeResult.effectiveHeaders.ifEmpty { effectiveHeaders }
        val format = detectFormat(finalUrl, probeResult.contentType)
        val (qualityLabel, qualityScore) = detectQuality(finalUrl, source.qualityHint)
        val langs = extractLanguagesFromMeta(source.qualityHint)
        val isDirect = probeResult.isDirectMedia || source.isDirectCdn || looksLikeDirectMediaUrl(finalUrl)
        val totalScore = scoreStream(
            format = format,
            qualityScore = qualityScore,
            isDirectCdn = isDirect,
            isReachable = probeResult.reachable,
            latencyMs = probeResult.latencyMs,
            priority = source.priority,
            languageBonus = languagePriorityBonus(langs, source.qualityHint),
            cdnBonus = cdnPriorityBonus(finalUrl, source.providerName, isDirect),
        )

        return listOf(
            ResolvedMediaStream(
                source = source,
                resolvedUrl = finalUrl,
                headers = resolvedHeaders,
                streamFormat = format,
                qualityScore = qualityScore,
                qualityLabel = qualityLabel,
                latencyMs = probeResult.latencyMs,
                score = totalScore,
                isReachable = probeResult.reachable,
                languages = langs,
                statusNote = buildStatusNote(probeResult, format, qualityLabel),
            ),
        )
    }

    private fun buildStatusNote(
        probeResult: SourceProbeResult,
        format: StreamFormat,
        qualityLabel: String,
    ): String {
        if (probeResult.reachable) {
            return "Verified ${format.name} $qualityLabel · ${probeResult.latencyMs}ms"
        }
        return when {
            probeResult.contentType == "p2p_only" -> "Torrent-only addon stream (requires Debrid or HTTP/HLS/MP4 source)"
            probeResult.contentType == "empty_wrapper" -> "Source page did not expose a direct video stream"
            probeResult.httpCode == 403 -> "HTTP 403 Forbidden (blocked by host/CDN)"
            probeResult.httpCode == 404 -> "HTTP 404 Not Found"
            probeResult.httpCode > 0 -> "HTTP ${probeResult.httpCode} error"
            else -> "Connection timeout or unreachable"
        }
    }

    private fun probeHttpUrl(
        url: String,
        headers: Map<String, String>,
        source: MediaSource,
    ): SourceProbeResult {
        val normalizedInput = if (url.startsWith("//")) "https:$url" else url
        if (normalizedInput.startsWith("rtsp://", ignoreCase = true)) {
            return SourceProbeResult(
                resolvedUrl = normalizedInput,
                contentType = "application/x-rtsp",
                reachable = true,
                isDirectMedia = true,
                latencyMs = 1L,
            )
        }
        val firstAttempt = executeSingleProbeAttempt(normalizedInput, headers, source)
        if (!firstAttempt.reachable && firstAttempt.httpCode in listOf(401, 403, 458)) {
            val browserHeaders = buildBrowserRetryHeaders(normalizedInput, headers)
            val browserAttempt = executeSingleProbeAttempt(normalizedInput, browserHeaders, source)
            if (browserAttempt.reachable) {
                return if (browserAttempt.effectiveHeaders.isNotEmpty()) {
                    browserAttempt
                } else {
                    browserAttempt.copy(effectiveHeaders = browserHeaders)
                }
            }
        }
        val shouldRetryTransient = !firstAttempt.reachable &&
            (firstAttempt.httpCode == 429 || firstAttempt.httpCode in 500..599)
        if (!shouldRetryTransient) {
            return firstAttempt
        }
        runCatching { Thread.sleep(120L) }
        return executeSingleProbeAttempt(normalizedInput, headers, source)
    }

    private fun executeSingleProbeAttempt(
        url: String,
        headers: Map<String, String>,
        source: MediaSource,
    ): SourceProbeResult {
        val started = System.nanoTime()
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            return SourceProbeResult(
                resolvedUrl = url,
                contentType = null,
                reachable = url.isNotBlank(),
                isDirectMedia = false,
                latencyMs = 0L,
            )
        }

        val isDirectUrl = looksLikeDirectMediaUrl(url)
        val reqBuilder = Request.Builder()
            .url(url)
            .apply {
                // Only request byte range for direct binary/playlist streams so JSON/metadata responses aren't truncated
                if (isDirectUrl) {
                    header("Range", "bytes=0-16383")
                }
            }
            .get()
        headers.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) {
                reqBuilder.header(k, v)
            }
        }

        return runCatching {
            probeClient.newCall(reqBuilder.build()).execute().use { resp ->
                val elapsedMs = ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
                val finalUrl = resp.request.url.toString()
                val contentType = resp.header("Content-Type")?.lowercase(Locale.US)
                val ok = resp.isSuccessful || resp.code == 206

                if (!ok) {
                    // Some CDNs return 405 Method Not Allowed on partial GET or disallow sniffing on direct MP4/M3U8
                    if ((resp.code == 405 || resp.code == 416) && looksLikeDirectMediaUrl(finalUrl)) {
                        return SourceProbeResult(
                            resolvedUrl = finalUrl,
                            contentType = contentType,
                            reachable = true,
                            isDirectMedia = true,
                            latencyMs = elapsedMs,
                            httpCode = resp.code,
                        )
                    }
                    return SourceProbeResult(
                        resolvedUrl = finalUrl,
                        contentType = contentType,
                        reachable = false,
                        isDirectMedia = looksLikeDirectMediaUrl(finalUrl),
                        latencyMs = elapsedMs,
                        httpCode = resp.code,
                    )
                }

                val isWrapperPayload = !looksLikeDirectMediaUrl(finalUrl) &&
                    (contentType == null || contentType.contains("application/json") || contentType.contains("text/html") || contentType.contains("text/plain"))

                if (isWrapperPayload) {
                    val snippet = runCatching { resp.body?.string()?.take(2_500_000) }.getOrNull().orEmpty()
                    val rawExpanded = if (contentType?.contains("text/html") == true && isHubCloudWrapperUrl(finalUrl)) {
                        extractHubCloudStreams(snippet, finalUrl, source, headers, elapsedMs)
                    } else {
                        extractCandidateStreamsFromPayload(
                            body = snippet,
                            baseSource = source,
                            baseHeaders = headers,
                            latencyMs = elapsedMs,
                        )
                    }
                    val expanded = expandHubCloudIfNeeded(rawExpanded, source, headers, elapsedMs)
                    if (expanded.isNotEmpty()) {
                        return SourceProbeResult(
                            resolvedUrl = expanded.first().resolvedUrl,
                            contentType = null,
                            reachable = true,
                            isDirectMedia = true,
                            latencyMs = elapsedMs,
                            httpCode = resp.code,
                            expandedStreams = expanded,
                        )
                    }
                    // Safety net: if a bare Stremio series URL `/stream/series/{id}.json` (no :season:ep)
                    // returned 0 playable video streams (e.g. empty or zip-only packs), auto-probe S01E01
                    val bareSeriesMatch = STREMIO_BARE_SERIES_REGEX.matchEntire(finalUrl)
                    if (bareSeriesMatch != null) {
                        val rawSeg = runCatching {
                            java.net.URLDecoder.decode(bareSeriesMatch.groupValues[2], "UTF-8")
                        }.getOrDefault(bareSeriesMatch.groupValues[2])
                        val colonCount = rawSeg.count { it == ':' }
                        val needsEpisodeSuffix = (!rawSeg.startsWith("tmdb:", true) && !rawSeg.startsWith("kitsu:", true) && colonCount == 0) ||
                            (rawSeg.startsWith("tmdb:", true) && colonCount == 1) ||
                            (rawSeg.startsWith("kitsu:", true) && colonCount == 1)
                        if (needsEpisodeSuffix) {
                            val epSuffix = if (rawSeg.startsWith("kitsu:", true)) ":1" else ":1:1"
                            val ep1Url = "${bareSeriesMatch.groupValues[1]}$epSuffix.json"
                            val ep1Body = fetchTextUrl(ep1Url, headers)
                            if (!ep1Body.isNullOrBlank()) {
                                val ep1Expanded = expandHubCloudIfNeeded(
                                    extractCandidateStreamsFromPayload(ep1Body, source, headers, elapsedMs),
                                    source,
                                    headers,
                                    elapsedMs,
                                )
                                if (ep1Expanded.isNotEmpty()) {
                                    return SourceProbeResult(
                                        resolvedUrl = ep1Expanded.first().resolvedUrl,
                                        contentType = null,
                                        reachable = true,
                                        isDirectMedia = true,
                                        latencyMs = elapsedMs,
                                        httpCode = resp.code,
                                        expandedStreams = ep1Expanded,
                                    )
                                }
                            }
                        }
                    }

                    val trimmedBody = snippet.trim()
                    val looksLikeJsonOrHtml = (contentType?.contains("json") == true) ||
                        (contentType?.contains("html") == true) ||
                        trimmedBody.startsWith("{") ||
                        trimmedBody.startsWith("[") ||
                        trimmedBody.startsWith("<")
                    if (looksLikeJsonOrHtml) {
                        val hasP2pTorrent = trimmedBody.contains("\"infoHash\"")
                        return SourceProbeResult(
                            resolvedUrl = finalUrl,
                            contentType = if (hasP2pTorrent) "p2p_only" else "empty_wrapper",
                            reachable = false,
                            isDirectMedia = false,
                            latencyMs = elapsedMs,
                            httpCode = resp.code,
                        )
                    }
                }

                val direct = looksLikeDirectMediaUrl(finalUrl) ||
                    (contentType?.let {
                        it.contains("mpegurl") ||
                            it.contains("video/") ||
                            it.contains("dash+xml") ||
                            it.contains("octet-stream")
                    } == true)

                SourceProbeResult(
                    resolvedUrl = finalUrl,
                    contentType = contentType,
                    reachable = true,
                    isDirectMedia = direct,
                    latencyMs = elapsedMs,
                    httpCode = resp.code,
                    effectiveHeaders = headers,
                )
            }
        }.getOrElse {
            val elapsedMs = ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
            SourceProbeResult(
                resolvedUrl = url,
                contentType = null,
                reachable = false,
                isDirectMedia = looksLikeDirectMediaUrl(url),
                latencyMs = elapsedMs,
                httpCode = -1,
            )
        }
    }

    /**
     * Pre-validates top expanded candidate video URLs in parallel (under ~3.4s bounded timeout)
     * so dead links (404/410/5xx/unbypassable 403/HTML error pages) are eliminated BEFORE
     * ExoPlayer ever touches them, preventing endless "Connecting..." loops.
     */
    private suspend fun verifyCandidateStreamsFast(
        candidates: List<ResolvedMediaStream>,
        maxToCheck: Int = 12,
    ): List<ResolvedMediaStream> {
        if (candidates.isEmpty()) return emptyList()
        val toVerify = candidates.take(maxToCheck)
        val remainder = candidates.drop(maxToCheck)

        val verifiedResults = withTimeoutOrNull(3_400L) {
            coroutineScope {
                toVerify.map { stream ->
                    async {
                        verifySingleMediaCandidate(stream)
                    }
                }.awaitAll()
            }
        }
        if (verifiedResults == null) {
            return candidates
        }
        val aliveVerified = verifiedResults.filter { it.isReachable }
        if (aliveVerified.isNotEmpty()) {
            return (aliveVerified + remainder).distinctBy { it.resolvedUrl.trim() }
        }
        // Only fall back to candidates that timed out (httpCode == -1), never confirmed 404/403/5xx/HTML dead links
        return verifiedResults.filter { it.statusNote != "DEAD_CONFIRMED" }
    }

    private fun verifySingleMediaCandidate(stream: ResolvedMediaStream): ResolvedMediaStream {
        val rawUrl = stream.resolvedUrl.trim()
        if (!rawUrl.startsWith("http://", ignoreCase = true) &&
            !rawUrl.startsWith("https://", ignoreCase = true)
        ) {
            return stream
        }
        if (isHtmlLandingPageUrl(rawUrl)) return stream

        fun probeOnce(targetHeaders: Map<String, String>): Pair<Int, ResolvedMediaStream> {
            val started = System.nanoTime()
            val req = Request.Builder()
                .url(rawUrl)
                .header("Range", "bytes=0-1023")
                .apply {
                    targetHeaders.forEach { (k, v) ->
                        if (k.isNotBlank() && v.isNotBlank()) header(k, v)
                    }
                }
                .get()
                .build()
            return runCatching {
                quickVerifyClient.newCall(req).execute().use { resp ->
                    val elapsedMs = ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
                    val code = resp.code
                    val finalUrl = resp.request.url.toString()
                    val ct = resp.header("Content-Type")?.lowercase(Locale.US).orEmpty()

                    if (resp.isSuccessful || code == 206) {
                        val isTextOrHtml = ct.contains("text/html") ||
                            ct.contains("application/xhtml") ||
                            (ct.contains("text/plain") && !looksLikeDirectMediaUrl(finalUrl))
                        if (isTextOrHtml) {
                            val snippet = runCatching {
                                resp.body?.byteStream()?.use { ins ->
                                    val buf = ByteArray(1024)
                                    val n = ins.read(buf)
                                    if (n > 0) String(buf, 0, n, Charsets.UTF_8).lowercase(Locale.US) else ""
                                }
                            }.getOrNull().orEmpty()
                            val isPlaylist = snippet.contains("#extm3u") || snippet.contains("<mpd")
                            val looksDeadHtml = !isPlaylist && (
                                snippet.contains("<!doctype html") ||
                                    snippet.contains("<html") ||
                                    snippet.contains("not found") ||
                                    snippet.contains("403 forbidden") ||
                                    snippet.contains("expired") ||
                                    snippet.contains("cloudflare")
                                )
                            if (looksDeadHtml) {
                                return@use code to stream.copy(
                                    isReachable = false,
                                    score = -800,
                                    statusNote = "DEAD_CONFIRMED",
                                )
                            }
                        }
                        val updatedFormat = detectFormat(finalUrl, ct).takeIf { it != StreamFormat.UNKNOWN }
                            ?: stream.streamFormat
                        val speedDelta = when {
                            elapsedMs <= 250L -> 190
                            elapsedMs <= 700L -> 140
                            elapsedMs <= 1_600L -> 90
                            else -> 40
                        }
                        return@use code to stream.copy(
                            resolvedUrl = finalUrl,
                            headers = targetHeaders,
                            streamFormat = updatedFormat,
                            latencyMs = elapsedMs,
                            score = stream.score + speedDelta,
                            isReachable = true,
                        )
                    }

                    if ((code == 405 || code == 416) && looksLikeDirectMediaUrl(finalUrl)) {
                        return@use code to stream.copy(
                            resolvedUrl = finalUrl,
                            headers = targetHeaders,
                            latencyMs = elapsedMs,
                            score = stream.score + 80,
                            isReachable = true,
                        )
                    }

                    code to stream.copy(
                        isReachable = false,
                        score = -700,
                        statusNote = "DEAD_CONFIRMED",
                    )
                }
            }.getOrElse {
                // Network timeout / transient handshake: mark soft-unreachable (-1) without confirming dead
                -1 to stream.copy(
                    isReachable = false,
                    latencyMs = 3_200L,
                    score = stream.score - 220,
                )
            }
        }

        val (firstCode, firstOutcome) = probeOnce(stream.headers)
        if (firstOutcome.isReachable) return firstOutcome
        if (firstCode in listOf(401, 403, 458)) {
            val browserHeaders = buildBrowserRetryHeaders(rawUrl, stream.headers)
            val (_, retryOutcome) = probeOnce(browserHeaders)
            if (retryOutcome.isReachable) return retryOutcome
            return retryOutcome.copy(isReachable = false, statusNote = "DEAD_CONFIRMED")
        }
        return firstOutcome
    }

    internal fun extractCandidateStreamsFromPayload(
        body: String,
        baseSource: MediaSource,
        baseHeaders: Map<String, String> = emptyMap(),
        latencyMs: Long = 100L,
    ): List<ResolvedMediaStream> {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return emptyList()

        val collected = mutableListOf<ResolvedMediaStream>()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            collected.addAll(extractStreamsFromJsonPayload(trimmed, baseSource, baseHeaders, latencyMs))
        }
        if (collected.isEmpty()) {
            val unescaped = trimmed.replace("\\/", "/").replace("&amp;", "&")
            collectInlineTextAndHtmlStreams(unescaped, baseSource, baseHeaders, latencyMs, collected)

            if (collected.isEmpty()) {
                ATOB_BASE64_REGEX.findAll(unescaped).take(4).forEach { match ->
                    val encoded = match.groupValues.getOrNull(1).orEmpty()
                    val decoded = runCatching {
                        String(java.util.Base64.getDecoder().decode(encoded), Charsets.UTF_8)
                    }.getOrNull().orEmpty()
                    if (decoded.isNotBlank()) {
                        collectInlineTextAndHtmlStreams(decoded, baseSource, baseHeaders, latencyMs, collected)
                    }
                }
            }
        }
        return collected
            .distinctBy { it.resolvedUrl }
            .sortedByDescending { it.score }
            .take(24)
    }

    private fun collectInlineTextAndHtmlStreams(
        text: String,
        baseSource: MediaSource,
        baseHeaders: Map<String, String>,
        latencyMs: Long,
        out: MutableList<ResolvedMediaStream>,
    ) {
        fun normalizeProtocol(raw: String): String {
            val t = raw.trim()
            return if (t.startsWith("//")) "https:$t" else t
        }
        M3U8_IN_TEXT_REGEX.findAll(text).take(4).forEach { match ->
            match.groupValues.getOrNull(1)?.let { url ->
                out.add(buildResolvedStream(baseSource, normalizeProtocol(url), baseHeaders, "", latencyMs))
            }
        }
        MPD_IN_TEXT_REGEX.findAll(text).take(2).forEach { match ->
            match.groupValues.getOrNull(1)?.let { url ->
                out.add(buildResolvedStream(baseSource, normalizeProtocol(url), baseHeaders, "DASH", latencyMs))
            }
        }
        MP4_IN_TEXT_REGEX.findAll(text).take(4).forEach { match ->
            match.groupValues.getOrNull(1)?.let { url ->
                out.add(buildResolvedStream(baseSource, normalizeProtocol(url), baseHeaders, "", latencyMs))
            }
        }
        MKV_IN_TEXT_REGEX.findAll(text).take(4).forEach { match ->
            match.groupValues.getOrNull(1)?.let { url ->
                out.add(buildResolvedStream(baseSource, normalizeProtocol(url), baseHeaders, "MKV", latencyMs))
            }
        }
        RTSP_IN_TEXT_REGEX.findAll(text).take(2).forEach { match ->
            match.groupValues.getOrNull(1)?.let { url ->
                out.add(buildResolvedStream(baseSource, url, baseHeaders, "RTSP", latencyMs))
            }
        }
        HTML_MEDIA_ATTR_REGEX.findAll(text).take(6).forEach { match ->
            val candidate = normalizeProtocol(match.groupValues.getOrNull(1).orEmpty())
            val isMediaOrCdn = looksLikeDirectMediaUrl(candidate) ||
                looksLikeDirectCdnHost(candidate) ||
                candidate.contains(".webm", true) ||
                candidate.startsWith("rtsp://", true)
            if (candidate.isNotBlank() && isMediaOrCdn && !isNonPlayableTarget(candidate, "", candidate.lowercase(Locale.US))) {
                out.add(buildResolvedStream(baseSource, candidate, baseHeaders, "", latencyMs))
            }
        }
    }

    internal fun extractPlayableUrlFromPayload(body: String): String? =
        extractCandidateStreamsFromPayload(
            body = body,
            baseSource = MediaSource("Probe", ""),
        ).firstOrNull()?.resolvedUrl

    private fun extractStreamsFromJsonPayload(
        rawJson: String,
        baseSource: MediaSource,
        baseHeaders: Map<String, String>,
        latencyMs: Long,
    ): List<ResolvedMediaStream> = runCatching {
        val results = mutableListOf<ResolvedMediaStream>()
        if (rawJson.startsWith("[")) {
            val arr = JSONArray(rawJson)
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { itemObj ->
                    parseSingleJsonStreamEntry(itemObj, baseSource, baseHeaders, latencyMs, results)
                }
            }
            return results
        }

        val root = JSONObject(rawJson)

        // 1) Archive.org /metadata/{identifier} JSON format (`server`, `dir`, `files[]`)
        val archiveServer = root.optString("server", "").trim()
        val archiveDir = root.optString("dir", "").trim()
        val archiveFiles = root.optJSONArray("files")
        if (archiveServer.isNotEmpty() && archiveDir.isNotEmpty() && archiveFiles != null) {
            val normalizedDir = if (archiveDir.startsWith("/")) archiveDir else "/$archiveDir"
            val preferredNames = mutableListOf<Pair<String, String>>()
            for (i in 0 until archiveFiles.length()) {
                val f = archiveFiles.optJSONObject(i) ?: continue
                val fileName = f.optString("name", "").trim()
                if (fileName.isEmpty()) continue
                val lowerName = fileName.lowercase(Locale.US)
                val formatStr = f.optString("format", "").trim()
                val isVideoFile = lowerName.endsWith(".m3u8") ||
                    lowerName.endsWith(".mp4") ||
                    lowerName.endsWith(".mkv") ||
                    lowerName.endsWith(".webm") ||
                    lowerName.endsWith(".m4v") ||
                    lowerName.endsWith(".mov") ||
                    lowerName.endsWith(".ogv")
                if (!isVideoFile) continue
                val encodedPath = fileName.split('/').joinToString("/") { segment ->
                    java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
                }
                val directUrl = "https://$archiveServer$normalizedDir/$encodedPath"
                val hint = buildString {
                    append(formatStr)
                    if (lowerName.contains("1080")) append(" 1080p")
                    else if (lowerName.contains("720")) append(" 720p")
                    else if (lowerName.contains("_512kb")) append(" 480p")
                    else append(" 720p")
                }
                preferredNames.add(directUrl to hint.trim())
            }
            preferredNames
                .sortedByDescending { (u, hint) ->
                    var rank = if (u.endsWith(".m3u8", true)) 100 else 50
                    if (hint.contains("1080")) rank += 30
                    if (hint.contains("720")) rank += 20
                    if (u.contains("_512kb")) rank -= 25
                    rank
                }
                .take(4)
                .forEach { (url, hint) ->
                    results.add(buildResolvedStream(baseSource, url, baseHeaders, hint, latencyMs))
                }
            if (results.isNotEmpty()) return results
        }

        // 2) Stremio /stream/*.json & generic stream arrays
        pickUrlFromJsonObject(root)?.let { url ->
            results.add(buildResolvedStream(baseSource, url, baseHeaders, root.optString("quality", ""), latencyMs))
        }
        listOf("streams", "sources", "links", "data", "files", "qualities", "playlist").forEach { key ->
            root.optJSONArray(key)?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { subObj ->
                        parseSingleJsonStreamEntry(subObj, baseSource, baseHeaders, latencyMs, results)
                    }
                }
            }
        }
        results
    }.getOrDefault(emptyList())

    private fun parseSingleJsonStreamEntry(
        obj: JSONObject,
        baseSource: MediaSource,
        baseHeaders: Map<String, String>,
        latencyMs: Long,
        out: MutableList<ResolvedMediaStream>,
    ) {
        val rawUrl = pickUrlFromJsonObject(obj) ?: return
        if (obj.has("infoHash") || isP2pOrBlockedUrl(rawUrl)) return
        val hintsObj = obj.optJSONObject("behaviorHints")
        val hintsFilename = hintsObj?.optString("filename", "").orEmpty().trim()
        val videoSizeBytes = hintsObj?.optDouble("videoSize", 0.0)
            ?.takeIf { !it.isNaN() && it > 0.0 }
            ?.toLong()
            ?: 0L
        val titleField = obj.optString("title", "")
        val descField = obj.optString("description", "")
        val nameField = obj.optString("name", "")
        val combinedMeta = "$hintsFilename $titleField $descField $nameField $rawUrl".lowercase(Locale.US)

        // Skip archives, subtitles, and social/donation links that ExoPlayer cannot play
        if (isNonPlayableTarget(rawUrl, hintsFilename, combinedMeta)) return

        // Strict zero-mismatch check against expected episode or release year when stream carries explicit tags
        val expectedSeasonEp = extractExpectedSeasonEpisodeFromSourceUrl(baseSource.playUrl)
        val isEpisodicRequest = expectedSeasonEp != null ||
            baseSource.playUrl.contains("/stream/series/", ignoreCase = true)
        if (isStreamMismatchForExpected(
                labelText = "$hintsFilename $titleField $descField $nameField",
                rawUrl = rawUrl,
                expectedSeason = expectedSeasonEp?.first ?: 0,
                expectedEpisode = expectedSeasonEp?.second ?: 0,
                expectedYear = baseSource.expectedYear,
                isEpisodic = isEpisodicRequest,
            )
        ) {
            return
        }

        val normalizedUrl = normalizeDirectHostUrl(rawUrl)
        val labelHint = buildString {
            append(nameField)
            append(' ')
            append(titleField)
            append(' ')
            append(descField)
            append(' ')
            append(hintsFilename)
            append(' ')
            append(obj.optString("quality", ""))
        }.trim()

        val mergedHeaders = LinkedHashMap<String, String>(baseHeaders)
        hintsObj
            ?.optJSONObject("proxyHeaders")
            ?.optJSONObject("request")
            ?.let { reqHeaders ->
                val keys = reqHeaders.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = reqHeaders.optString(k, "").trim()
                    if (k.isNotBlank() && v.isNotBlank()) mergedHeaders[k] = v
                }
            }
        obj.optJSONObject("headers")?.let { hdrObj ->
            val keys = hdrObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = hdrObj.optString(k, "").trim()
                if (k.isNotBlank() && v.isNotBlank()) mergedHeaders[k] = v
            }
        }

        val streamLabelName = nameField.trim().takeIf { it.isNotEmpty() }
            ?: baseSource.providerName
        val cleanDesc = (hintsFilename.ifBlank { titleField.ifBlank { descField } })
            .replace('\n', ' ')
            .trim()
        val externalSubtitles = mutableListOf<ExternalSubtitleSpec>()
        obj.optJSONArray("subtitles")?.let { subsArr ->
            for (i in 0 until subsArr.length()) {
                val subObj = subsArr.optJSONObject(i) ?: continue
                val subUrl = listOf("url", "uri")
                    .firstNotNullOfOrNull { k -> subObj.optString(k, "").trim().takeIf { it.isNotBlank() } }
                    .orEmpty()
                if (!subUrl.startsWith("http://", ignoreCase = true) &&
                    !subUrl.startsWith("https://", ignoreCase = true)
                ) {
                    continue
                }
                val rawLang = listOf("lang", "language", "iso639")
                    .firstNotNullOfOrNull { k -> subObj.optString(k, "").trim().takeIf { it.isNotBlank() } }
                    .orEmpty()
                val normalizedLang = when (rawLang.lowercase(Locale.US)) {
                    "hin", "hi", "hindi" -> "hi"
                    "eng", "en", "english" -> "en"
                    else -> rawLang.lowercase(Locale.US).ifBlank { "en" }
                }
                val subName = listOf("label", "name", "title")
                    .firstNotNullOfOrNull { k -> subObj.optString(k, "").trim().takeIf { it.isNotBlank() } }
                    ?: when (normalizedLang) {
                        "hi" -> "Hindi"
                        "en" -> "English"
                        else -> rawLang.uppercase(Locale.US).ifBlank { "Subtitle" }
                    }
                val subHeaders = LinkedHashMap<String, String>()
                subObj.optJSONObject("headers")?.let { sh ->
                    val sk = sh.keys()
                    while (sk.hasNext()) {
                        val k = sk.next()
                        val v = sh.optString(k, "").trim()
                        if (k.isNotBlank() && v.isNotBlank()) subHeaders[k] = v
                    }
                }
                externalSubtitles.add(
                    ExternalSubtitleSpec(
                        url = subUrl,
                        language = normalizedLang,
                        name = subName,
                        headers = subHeaders,
                    ),
                )
            }
        }
        val isDirectHost = looksLikeDirectCdnHost(normalizedUrl) || looksLikeDirectMediaUrl(normalizedUrl)
        val isRemux = combinedMeta.contains("remux")
        val derivedSource = baseSource.copy(
            providerName = streamLabelName,
            isDirectCdn = isDirectHost,
        )
        out.add(
            buildResolvedStream(
                source = derivedSource,
                resolvedUrl = normalizedUrl,
                headers = mergedHeaders,
                qualityHint = labelHint,
                latencyMs = latencyMs,
                videoSizeBytes = videoSizeBytes,
                isRemux = isRemux,
                description = cleanDesc,
                subtitles = externalSubtitles,
            ),
        )
    }

    private fun isNonPlayableTarget(rawUrl: String, hintsFilename: String, combinedMeta: String): Boolean {
        if (isP2pOrBlockedUrl(rawUrl)) return true
        val lowerUrl = rawUrl.lowercase(Locale.US)
        val lowerFile = hintsFilename.lowercase(Locale.US)
        if (lowerUrl.contains("discord.gg") || lowerUrl.contains("t.me/") || lowerUrl.contains("footballia.net/")) {
            return true
        }
        if (combinedMeta.contains("magnet:?") || combinedMeta.contains("btih:")) {
            return true
        }
        val archiveExts = listOf(".zip", ".rar", ".7z", ".tar", ".gz", ".iso", ".apk", ".torrent", ".srt", ".ass", ".vtt")
        if (archiveExts.any { ext ->
                lowerUrl.contains("$ext?") || lowerUrl.endsWith(ext) ||
                    lowerFile.endsWith(ext) || combinedMeta.contains("$ext\n") || combinedMeta.contains("$ext ")
            }
        ) {
            return true
        }
        // Check `.zip` at end of token in description lines (e.g. `Beast.Games.S01...Com.zip`)
        val fileLineToken = Regex("""[^\s/\\]+\.(zip|rar|7z|iso|apk)\b""", RegexOption.IGNORE_CASE)
        if (fileLineToken.containsMatchIn(hintsFilename) || fileLineToken.containsMatchIn(combinedMeta)) {
            return true
        }
        return false
    }

    private fun normalizeDirectHostUrl(rawUrl: String): String {
        val pixelMatch = PIXELDRAIN_PAGE_REGEX.matchEntire(rawUrl.trim())
        if (pixelMatch != null) {
            return "https://pixeldrain.dev/api/file/${pixelMatch.groupValues[1]}?download"
        }
        return rawUrl
    }

    private fun looksLikeDirectCdnHost(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return lower.contains("r2.cloudflarestorage.com") ||
            lower.contains("pixeldrain.dev/api/file/") ||
            lower.contains("pixeldrain.com/api/file/") ||
            lower.contains("akamaized.net") ||
            lower.contains("archive.org/download/")
    }

    private fun isHubCloudWrapperUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return lower.contains("hubcloud.") || lower.contains("gamerxyt.com/hubcloud.php")
    }

    private fun isHtmlLandingPageUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return isHubCloudWrapperUrl(lower) ||
            lower.contains("hubdrive.") ||
            lower.contains("gdtot.") ||
            lower.contains("filepress.")
    }

    private fun expandHubCloudIfNeeded(
        streams: List<ResolvedMediaStream>,
        source: MediaSource,
        headers: Map<String, String>,
        latencyMs: Long,
    ): List<ResolvedMediaStream> {
        if (streams.isEmpty()) return streams
        val directStreams = streams.filter { !isHtmlLandingPageUrl(it.resolvedUrl) }
        val wrapperCandidates = streams.filter { isHtmlLandingPageUrl(it.resolvedUrl) }
        val expanded = mutableListOf<ResolvedMediaStream>()

        // If direct candidates are missing or very few (< 2), also expand up to 1 wrapper page so backup CDNs stay available
        if (directStreams.size < 2 && wrapperCandidates.isNotEmpty()) {
            for (candidate in wrapperCandidates.take(2)) {
                val html = fetchTextUrl(candidate.resolvedUrl, headers) ?: continue
                if (isHubCloudWrapperUrl(candidate.resolvedUrl)) {
                    expanded.addAll(extractHubCloudStreams(html, candidate.resolvedUrl, source, headers, latencyMs))
                } else {
                    expanded.addAll(
                        extractCandidateStreamsFromPayload(html, source, headers, latencyMs)
                            .filter { !isHtmlLandingPageUrl(it.resolvedUrl) },
                    )
                }
                if (expanded.isNotEmpty()) break
            }
        }

        val merged = (directStreams + expanded).distinctBy { it.resolvedUrl }
        return merged.sortedByDescending { it.score }
    }

    private fun extractHubCloudStreams(
        html: String,
        pageUrl: String,
        baseSource: MediaSource,
        headers: Map<String, String>,
        latencyMs: Long,
    ): List<ResolvedMediaStream> {
        val found = mutableListOf<ResolvedMediaStream>()
        val targetHtml = if (pageUrl.contains("hubcloud.", true) && !pageUrl.contains("gamerxyt.com", true)) {
            val nextUrl = GAMERXYT_VAR_URL_REGEX.find(html)?.groupValues?.getOrNull(1)
            if (!nextUrl.isNullOrBlank()) fetchTextUrl(nextUrl, headers).orEmpty() else html
        } else {
            html
        }
        HREF_LINK_REGEX.findAll(targetHtml).forEach { match ->
            val rawLink = match.groupValues[1].trim()
            val normalized = normalizeDirectHostUrl(rawLink)
            val isVideoCandidate = looksLikeDirectCdnHost(normalized) || looksLikeDirectMediaUrl(normalized)
            if (isVideoCandidate && !isHtmlLandingPageUrl(normalized)) {
                val hint = if (normalized.contains("pixeldrain", true)) "PixelDrain HD" else "HubCloud Direct"
                found.add(
                    buildResolvedStream(
                        baseSource.copy(providerName = "${baseSource.providerName} · $hint", isDirectCdn = true),
                        normalized,
                        headers,
                        hint,
                        latencyMs,
                    ),
                )
            }
        }
        return found.distinctBy { it.resolvedUrl }.sortedByDescending { it.score }
    }

    private fun fetchTextUrl(url: String, headers: Map<String, String>): String? {
        val reqBuilder = Request.Builder().url(url).get()
        headers.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) reqBuilder.header(k, v)
        }
        return runCatching {
            probeClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                resp.body?.string()?.take(1_500_000)
            }
        }.getOrNull()
    }

    private fun buildResolvedStream(
        source: MediaSource,
        resolvedUrl: String,
        headers: Map<String, String>,
        qualityHint: String,
        latencyMs: Long,
        videoSizeBytes: Long = 0L,
        isRemux: Boolean = false,
        description: String = "",
        subtitles: List<ExternalSubtitleSpec> = emptyList(),
    ): ResolvedMediaStream {
        val parsed = StreamHeaderParser.parse(resolvedUrl, headers)
        val clean = parsed.cleanUrl.ifBlank { resolvedUrl }
        val finalHeaders = buildMap {
            putAll(headers)
            putAll(parsed.headers)
            if (keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                put("User-Agent", VOD_USER_AGENT)
            }
        }
        val combinedHint = "$qualityHint ${source.qualityHint} $description".trim()
        val format = detectFormat("$clean $combinedHint", null)
        val (qualityLabel, qualityScore) = detectQuality(clean, combinedHint)
        val langs = extractLanguagesFromMeta(combinedHint)
        val isDirect = looksLikeDirectMediaUrl(clean) || looksLikeDirectCdnHost(clean) || source.isDirectCdn
        val score = scoreStream(
            format = format,
            qualityScore = qualityScore,
            isDirectCdn = isDirect,
            isReachable = true,
            latencyMs = latencyMs,
            priority = source.priority,
            videoSizeBytes = videoSizeBytes,
            isRemux = isRemux,
            languageBonus = languagePriorityBonus(langs, combinedHint),
            cdnBonus = cdnPriorityBonus(clean, source.providerName, isDirect),
        )
        val sizeBadge = extractSizeLabelFromMeta(combinedHint, videoSizeBytes)
        val codecs = extractCodecTagsFromMeta(combinedHint, format)
        val note = buildList {
            add(qualityLabel)
            if (sizeBadge.isNotEmpty()) add(sizeBadge)
            if (langs.isNotEmpty()) add(langs.first())
            add("${latencyMs}ms")
        }.joinToString(" · ")
        return ResolvedMediaStream(
            source = source,
            resolvedUrl = clean,
            headers = finalHeaders,
            streamFormat = format,
            qualityScore = qualityScore,
            qualityLabel = qualityLabel,
            latencyMs = latencyMs,
            score = score,
            isReachable = true,
            statusNote = note,
            sizeLabel = sizeBadge,
            description = description,
            languages = langs,
            codecTags = codecs,
            subtitles = subtitles,
        )
    }

    private fun formatByteSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(Locale.US, "%.1f GB", mb / 1024.0)
        } else {
            String.format(Locale.US, "%.0f MB", mb)
        }
    }

    private fun pickUrlFromJsonObject(obj: JSONObject): String? {
        val keys = listOf(
            "hls",
            "m3u8",
            "streamUrl",
            "stream_url",
            "playUrl",
            "play_url",
            "videoUrl",
            "video_url",
            "mediaUrl",
            "url",
            "file",
            "src",
            "link",
            "stream",
        )
        for (k in keys) {
            val value = obj.optString(k, "").trim()
            val normalized = if (value.startsWith("//")) "https:$value" else value
            if (!isP2pOrBlockedUrl(normalized) &&
                (normalized.startsWith("http://", true) ||
                    normalized.startsWith("https://", true) ||
                    normalized.startsWith("rtsp://", true))
            ) {
                return normalized
            }
        }
        val ext = obj.optString("externalUrl", "").trim()
        if (ext.startsWith("http://", true) || ext.startsWith("https://", true)) {
            if (looksLikeDirectMediaUrl(ext) || looksLikeDirectCdnHost(ext) || isHtmlLandingPageUrl(ext)) {
                return ext
            }
        }
        return null
    }

    fun detectFormat(url: String, contentType: String?): StreamFormat =
        Companion.detectFormat(url, contentType)

    fun detectQuality(url: String, qualityHint: String): Pair<String, Int> =
        Companion.detectQuality(url, qualityHint)

    fun looksLikeDirectMediaUrl(url: String): Boolean =
        Companion.looksLikeDirectMediaUrl(url)

    fun scoreStream(
        format: StreamFormat,
        qualityScore: Int,
        isDirectCdn: Boolean,
        isReachable: Boolean,
        latencyMs: Long,
        priority: Int,
        videoSizeBytes: Long = 0L,
        isRemux: Boolean = false,
    ): Int = Companion.scoreStream(
        format = format,
        qualityScore = qualityScore,
        isDirectCdn = isDirectCdn,
        isReachable = isReachable,
        latencyMs = latencyMs,
        priority = priority,
        videoSizeBytes = videoSizeBytes,
        isRemux = isRemux,
    )
}
