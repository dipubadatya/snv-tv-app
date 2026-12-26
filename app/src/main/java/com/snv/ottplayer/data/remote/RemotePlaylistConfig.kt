package com.snv.ottplayer.data.remote

import android.content.Context
import com.snv.ottplayer.domain.model.ManagedPlaylistSpec
import com.snv.ottplayer.ott.model.OttRepositorySpec
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

// ONLY playlist source - hosted privately on Vercel
// To change playlists, edit the remote config file, NOT this code
object RemotePlaylistConfig {
    const val REMOTE_CONFIG_URL: String = "https://snv-tv-config-x7k29.vercel.app/playlist-config.json"
}

@Serializable
data class RemoteAppUpdateEntry(
    val latest_version_code: Int = 0,
    val download_url: String = "",
    val title: String = "Update Available",
    val notes: String = "Bug fixes and performance improvements.",
    val force_update: Boolean = false,
)

@Serializable
data class RemoteOttRepositoryEntry(
    val id: String = "",
    val name: String = "",
    val url: String = "",
    val enabled: Boolean = true,
    val priority: Int = 0,
    val type: String = "json",
    val category: String = "",
    val description: String = "",
    val headers: Map<String, String> = emptyMap(),
    val is_premium: Boolean = false,
)

@Serializable
data class RemoteOttSectionPayload(
    val repositories: List<RemoteOttRepositoryEntry> = emptyList(),
    val tmdb_api_key: String = "",
    val tmdb_read_token: String = "",
)

@Serializable
data class RemoteFeaturesPayload(
    val use_dynamic_catalog: Boolean = true,
    val fast_cloud_resolver: Boolean = true,
    val auto_reconnect_live_tv: Boolean = true,
)

@Serializable
data class RemoteDashboardCoversPayload(
    val live_tv: String = "",
    val tv_guide: String = "",
    val movies: String = "",
    val anime: String = "",
    val kids: String = "",
    val settings: String = "",
)

data class DashboardCoverUrls(
    val liveTvUrl: String = "",
    val tvGuideUrl: String = "",
    val moviesUrl: String = "",
    val animeUrl: String = "",
    val kidsUrl: String = "",
    val settingsUrl: String = "",
)

@Serializable
data class RemotePlaylistConfigPayload(
    val premium_code: String = "",
    val features: RemoteFeaturesPayload? = null,
    val app_update: RemoteAppUpdateEntry? = null,
    val playlists: List<RemotePlaylistEntry> = emptyList(),
    val ott: RemoteOttSectionPayload? = null,
    val dashboard_covers: RemoteDashboardCoversPayload? = null,
)

@Serializable
data class RemotePlaylistEntry(
    val id: String = "",
    val name: String = "",
    val url: String = "",
    val enabled: Boolean = true,
    val order: Int = Int.MAX_VALUE,
    val type: String = "free",
)

data class AppUpdateInfo(
    val latestVersionCode: Int,
    val downloadUrl: String,
    val title: String,
    val notes: String,
    val forceUpdate: Boolean,
) {
    fun shouldPromptForVersion(installedVersionCode: Int): Boolean =
        latestVersionCode > installedVersionCode && downloadUrl.isNotBlank()
}

data class ParsedRemoteConfig(
    val appUpdate: AppUpdateInfo?,
    val playlists: List<ManagedPlaylistSpec>,
    val premiumCode: String = "",
    val ottRepositories: List<OttRepositorySpec> = emptyList(),
    val tmdbApiKey: String = "",
    val tmdbReadToken: String = "",
    val useDynamicCatalog: Boolean = true,
    val fastCloudResolver: Boolean = true,
    val autoReconnectLiveTv: Boolean = true,
    val configFingerprint: String = "",
    val dashboardCovers: DashboardCoverUrls = DashboardCoverUrls(),
)

data class RemoteConfigLoadResult(
    val playlists: List<ManagedPlaylistSpec>,
    val appUpdate: AppUpdateInfo? = null,
    val premiumCode: String = "",
    val fromLiveRemote: Boolean,
    val fetchFailed: Boolean = false,
    val ottRepositories: List<OttRepositorySpec> = emptyList(),
    val configFingerprint: String = "",
)

object RemotePlaylistConfigParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    /**
     * Strips JSONC `/* ... */` block comments and `// ...` line comments outside of JSON string
     * literals so URLs (`https://...`) inside strings are preserved intact.
     */
    fun stripJsonComments(rawJson: String): String {
        if (!rawJson.contains("/*") && !rawJson.contains("//")) return rawJson
        val sb = StringBuilder(rawJson.length)
        var i = 0
        val len = rawJson.length
        var inString = false
        var escaped = false
        while (i < len) {
            val c = rawJson[i]
            if (inString) {
                sb.append(c)
                if (escaped) {
                    escaped = false
                } else if (c == '\\') {
                    escaped = true
                } else if (c == '"') {
                    inString = false
                }
                i++
                continue
            }
            if (c == '"') {
                inString = true
                sb.append(c)
                i++
            } else if (c == '/' && i + 1 < len && rawJson[i + 1] == '*') {
                val end = rawJson.indexOf("*/", i + 2)
                i = if (end >= 0) end + 2 else len
            } else if (c == '/' && i + 1 < len && rawJson[i + 1] == '/') {
                var end = i + 2
                while (end < len && rawJson[end] != '\n' && rawJson[end] != '\r') {
                    end++
                }
                i = end
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    /**
     * Parses both `app_update` and `playlists` from the single `playlist-config.json` payload.
     * - Retains ONLY `enabled == true` playlists with valid `id` & `url`, sorted ascending by `order`.
     * - Validates `app_update`: returns `null` silently if missing or `download_url` is blank.
     */
    fun parseConfig(rawJson: String): ParsedRemoteConfig {
        val cleanedJson = stripJsonComments(rawJson)
        val payload = json.decodeFromString(RemotePlaylistConfigPayload.serializer(), cleanedJson)
        val seenIds = HashSet<String>(payload.playlists.size)
        val playlists = payload.playlists
            .asSequence()
            .filter { it.enabled && it.id.isNotBlank() && it.url.isNotBlank() }
            .filter { seenIds.add(it.id.trim()) }
            .map { entry ->
                val cleanId = entry.id.trim()
                ManagedPlaylistSpec(
                    id = cleanId,
                    name = entry.name.trim().ifEmpty { cleanId },
                    url = entry.url.trim(),
                    order = entry.order,
                    isPremium = entry.type.trim().equals("premium", ignoreCase = true),
                )
            }
            .sortedWith(
                compareBy<ManagedPlaylistSpec>(
                    { it.order },
                    { it.name.lowercase() },
                ),
            )
            .toList()

        val cleanPremiumCode = payload.premium_code.trim()
        val rawUpdate = payload.app_update
        val cleanDownloadUrl = rawUpdate?.download_url?.trim().orEmpty()
        val parsedUpdate = if (rawUpdate != null && cleanDownloadUrl.isNotEmpty() && rawUpdate.latest_version_code > 0) {
            AppUpdateInfo(
                latestVersionCode = rawUpdate.latest_version_code,
                downloadUrl = cleanDownloadUrl,
                title = rawUpdate.title.trim().ifEmpty { "Update Available" },
                notes = rawUpdate.notes.trim().ifEmpty { "Bug fixes and performance improvements." },
                forceUpdate = rawUpdate.force_update,
            )
        } else {
            null
        }

        val ottRepos = buildList {
            payload.ott?.repositories.orEmpty()
                .filter { it.enabled && it.url.isNotBlank() }
                .forEachIndexed { idx, repo ->
                    val expandedUrls = splitAndNormalizeOttUrls(repo.url)
                    expandedUrls.forEachIndexed { subIdx, normalizedUrl ->
                        val baseId = repo.id.trim().ifEmpty { "repo_${idx + 1}" }
                        val finalId = if (expandedUrls.size > 1) "${baseId}_${subIdx + 1}" else baseId
                        add(
                            OttRepositorySpec(
                                id = finalId,
                                name = repo.name.trim().ifEmpty { finalId },
                                url = normalizedUrl,
                                enabled = repo.enabled,
                                priority = repo.priority + subIdx,
                                type = repo.type.trim().ifEmpty {
                                    when {
                                        normalizedUrl.contains(".m3u", ignoreCase = true) -> "m3u"
                                        rawUrlLooksCloudStream(repo.url) -> "cloudstream"
                                        else -> "json"
                                    }
                                },
                                headers = repo.headers,
                                isPremium = repo.is_premium,
                                category = repo.category.trim(),
                            ),
                        )
                    }
                }
        }.sortedWith(compareBy<OttRepositorySpec>({ it.priority }, { it.name.lowercase() }))

        val tmdbApiKey = payload.ott?.tmdb_api_key?.trim().orEmpty()
        val tmdbReadToken = payload.ott?.tmdb_read_token?.trim().orEmpty()
        val useDynamicCatalog = payload.features?.use_dynamic_catalog ?: true
        val fastCloudResolver = payload.features?.fast_cloud_resolver ?: true
        val autoReconnectLiveTv = payload.features?.auto_reconnect_live_tv ?: true
        val fingerprintInput = buildString {
            append(cleanPremiumCode).append('|')
            append(tmdbApiKey).append('|')
            append(tmdbReadToken).append('|')
            append(useDynamicCatalog).append('|')
            append(fastCloudResolver).append('|')
            append(autoReconnectLiveTv).append('|')
            ottRepos.forEach { r ->
                append(r.id).append(':').append(r.url).append(':')
                    .append(r.type).append(':').append(r.category).append(':')
                    .append(r.priority).append(':').append(r.isPremium).append(';')
            }
            playlists.forEach { p ->
                append(p.id).append(':').append(p.url).append(':')
                    .append(p.order).append(':').append(p.isPremium).append(';')
            }
            payload.dashboard_covers?.let { dc ->
                append(dc.live_tv).append(':').append(dc.tv_guide).append(':')
                    .append(dc.movies).append(':').append(dc.anime).append(':')
                    .append(dc.kids).append(':').append(dc.settings).append('|')
            }
        }
        val configFingerprint = MessageDigest.getInstance("SHA-256")
            .digest(fingerprintInput.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        return ParsedRemoteConfig(
            appUpdate = parsedUpdate,
            playlists = playlists,
            premiumCode = cleanPremiumCode,
            ottRepositories = ottRepos,
            tmdbApiKey = tmdbApiKey,
            tmdbReadToken = tmdbReadToken,
            useDynamicCatalog = useDynamicCatalog,
            fastCloudResolver = fastCloudResolver,
            autoReconnectLiveTv = autoReconnectLiveTv,
            configFingerprint = configFingerprint,
            dashboardCovers = payload.dashboard_covers?.let { dc ->
                DashboardCoverUrls(
                    liveTvUrl = dc.live_tv.trim(),
                    tvGuideUrl = dc.tv_guide.trim(),
                    moviesUrl = dc.movies.trim(),
                    animeUrl = dc.anime.trim(),
                    kidsUrl = dc.kids.trim(),
                    settingsUrl = dc.settings.trim(),
                )
            } ?: DashboardCoverUrls(),
        )
    }

    fun parseActivePlaylists(rawJson: String): List<ManagedPlaylistSpec> =
        parseConfig(rawJson).playlists

    fun normalizeOttUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val withScheme = when {
            trimmed.startsWith("cloudstreamrepo://", ignoreCase = true) ->
                "https://" + trimmed.substring("cloudstreamrepo://".length).trimStart('/')
            trimmed.startsWith("stremio://", ignoreCase = true) ->
                "https://" + trimmed.substring("stremio://".length).trimStart('/')
            trimmed.startsWith("nuviorepo://", ignoreCase = true) ->
                "https://" + trimmed.substring("nuviorepo://".length).trimStart('/')
            trimmed.startsWith("nuvio://", ignoreCase = true) &&
                !trimmed.startsWith("nuvio://resolve", ignoreCase = true) ->
                "https://" + trimmed.substring("nuvio://".length).trimStart('/')
            else -> trimmed
        }
        return rewriteGitHubBlobToRaw(withScheme)
    }

    fun splitStremioBaseAndQuery(rawUrl: String): Pair<String, String> {
        val normalized = normalizeOttUrl(rawUrl)
        val qIdx = normalized.indexOf('?')
        val pathPart = if (qIdx >= 0) normalized.substring(0, qIdx) else normalized
        val querySuffix = if (qIdx >= 0) normalized.substring(qIdx) else ""
        val lower = pathPart.lowercase()
        val stripped = if (lower.endsWith("/manifest.json")) {
            pathPart.substring(0, pathPart.length - "/manifest.json".length)
        } else {
            pathPart
        }
        return stripped.trimEnd('/') to querySuffix
    }

    fun toManifestFetchCandidates(rawUrl: String): List<String> {
        val normalized = normalizeOttUrl(rawUrl)
        val qIdx = normalized.indexOf('?')
        val pathPart = if (qIdx >= 0) normalized.substring(0, qIdx) else normalized
        val querySuffix = if (qIdx >= 0) normalized.substring(qIdx) else ""
        val lower = pathPart.lowercase()
        if (lower.endsWith("/manifest.json") ||
            lower.endsWith(".json") ||
            lower.endsWith(".js") ||
            lower.endsWith(".m3u") ||
            lower.endsWith(".m3u8")
        ) {
            return listOf(normalized)
        }
        val manifestCandidate = "${pathPart.trimEnd('/')}/manifest.json$querySuffix"
        return listOf(normalized, manifestCandidate).distinct()
    }

    private fun rewriteGitHubBlobToRaw(url: String): String {
        val blobRegex = Regex(
            "^https?://(?:www\\.)?github\\.com/([^/]+)/([^/]+)/(?:blob|raw)/(.+)$",
            RegexOption.IGNORE_CASE,
        )
        val match = blobRegex.matchEntire(url.trim()) ?: return url
        val owner = match.groupValues[1]
        val repo = match.groupValues[2]
        val branchAndPath = match.groupValues[3].trimStart('/')
        return "https://raw.githubusercontent.com/$owner/$repo/$branchAndPath"
    }

    fun splitAndNormalizeOttUrls(rawUrls: String): List<String> =
        rawUrls.split(',')
            .map { normalizeOttUrl(it) }
            .filter { it.toHttpUrlOrNull() != null }
            .distinct()

    private fun rawUrlLooksCloudStream(rawUrl: String): Boolean =
        rawUrl.contains("cloudstreamrepo://", ignoreCase = true) ||
            rawUrl.endsWith("/repo.json", ignoreCase = true)
}

/**
 * Remote-only Playlist & Update Config Loader with Local Cache Fallback:
 * - Level 1: Fetch live [RemotePlaylistConfig.REMOTE_CONFIG_URL] with cache-busting (`?t=` + `no-store`) -> persist locally.
 * - Level 2: Fall back to last successfully saved JSON in SharedPreferences if network/remote fails.
 * - Reuses the exact same single HTTP fetch for both playlists and optional `app_update` check.
 */
class RemotePlaylistConfigLoader(
    context: Context,
    httpClient: OkHttpClient,
) {
    companion object {
        private const val PREFS_NAME = "snv_remote_config_prefs_v1"
        private const val KEY_CACHED_JSON = "cached_playlist_config_json"
        private const val KEY_MANAGED_IDS = "managed_playlist_ids_v1"
        private const val KEY_PREMIUM_UNLOCKED = "premium_unlocked_v1"
        private const val KEY_UNLOCKED_CODE_HASH = "premium_code_hash_v1"

        fun normalizePremiumCode(raw: String): String =
            raw.trim().uppercase(Locale.US)

        fun hashPremiumCode(raw: String): String {
            val normalized = normalizePremiumCode(raw)
            if (normalized.isEmpty()) return ""
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(normalized.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val configHttpClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(6_000L, TimeUnit.MILLISECONDS)
        .readTimeout(8_000L, TimeUnit.MILLISECONDS)
        .writeTimeout(6_000L, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun getPreviouslyManagedIds(): Set<String> =
        prefs.getStringSet(KEY_MANAGED_IDS, null)?.toSet().orEmpty()

    fun savePreviouslyManagedIds(ids: Set<String>) {
        prefs.edit().putStringSet(KEY_MANAGED_IDS, ids.toSet()).apply()
    }

    fun isPremiumUnlocked(): Boolean = prefs.getBoolean(KEY_PREMIUM_UNLOCKED, false)

    fun savePremiumUnlocked(codeUsed: String) {
        val hash = hashPremiumCode(codeUsed)
        if (hash.isEmpty()) return
        prefs.edit()
            .putBoolean(KEY_PREMIUM_UNLOCKED, true)
            .putString(KEY_UNLOCKED_CODE_HASH, hash)
            .apply()
    }

    fun revokePremiumAccess() {
        prefs.edit()
            .putBoolean(KEY_PREMIUM_UNLOCKED, false)
            .remove(KEY_UNLOCKED_CODE_HASH)
            .apply()
    }

    /**
     * Re-validates stored premium unlock against the latest remote `premium_code`.
     * - Persists when `premium_code` matches the stored hash (case-insensitive).
     * - Revokes automatically whenever `premium_code` changes in remote config.
     */
    fun syncUnlockStatusWithConfigCode(configPremiumCode: String): Boolean {
        val storedUnlocked = isPremiumUnlocked()
        if (!storedUnlocked) return false

        val cleanConfigCode = configPremiumCode.trim()
        if (cleanConfigCode.isEmpty()) {
            revokePremiumAccess()
            return false
        }

        val configHash = hashPremiumCode(cleanConfigCode)
        val savedHash = prefs.getString(KEY_UNLOCKED_CODE_HASH, "").orEmpty()
        return if (savedHash.isNotEmpty() && savedHash == configHash) {
            true
        } else {
            revokePremiumAccess()
            false
        }
    }

    fun readCachedConfig(): ParsedRemoteConfig? {
        val cachedJson = prefs.getString(KEY_CACHED_JSON, null) ?: return null
        return runCatching { RemotePlaylistConfigParser.parseConfig(cachedJson) }.getOrNull()
    }

    fun hasCachedConfig(): Boolean = !prefs.getString(KEY_CACHED_JSON, null).isNullOrBlank()

    fun isDynamicCatalogEnabled(): Boolean = readCachedConfig()?.useDynamicCatalog ?: true

    fun isFastCloudResolverEnabled(): Boolean = readCachedConfig()?.fastCloudResolver ?: true

    fun isAutoReconnectLiveTvEnabled(): Boolean = readCachedConfig()?.autoReconnectLiveTv ?: true

    fun readConfigFingerprint(): String = readCachedConfig()?.configFingerprint.orEmpty()

    fun hasRemoteConfigChanged(previousFingerprint: String): Boolean {
        val current = readConfigFingerprint()
        return previousFingerprint.isNotBlank() && current.isNotBlank() && previousFingerprint != current
    }

    suspend fun loadActivePlaylists(
        configUrl: String = RemotePlaylistConfig.REMOTE_CONFIG_URL,
    ): RemoteConfigLoadResult {
        val cleanedUrl = configUrl.trim()
        val isConfigured = cleanedUrl.isNotEmpty() &&
            !cleanedUrl.contains("YOUR-VERCEL-PROJECT", ignoreCase = true)

        // Level 1: Live remote fetch with cache-busting & cancellation abort
        if (isConfigured) {
            val remoteRaw = fetchRemoteJsonCancellable(cleanedUrl)
            if (!remoteRaw.isNullOrBlank()) {
                val parsed = runCatching { RemotePlaylistConfigParser.parseConfig(remoteRaw) }
                    .getOrNull()
                if (parsed != null) {
                    prefs.edit().putString(KEY_CACHED_JSON, remoteRaw).apply()
                    syncUnlockStatusWithConfigCode(parsed.premiumCode)
                    return RemoteConfigLoadResult(
                        playlists = parsed.playlists,
                        appUpdate = parsed.appUpdate,
                        premiumCode = parsed.premiumCode,
                        fromLiveRemote = true,
                        fetchFailed = false,
                        ottRepositories = parsed.ottRepositories,
                        configFingerprint = parsed.configFingerprint,
                    )
                }
            }
        }

        // Level 2: Last saved config from local storage
        val parsedCached = readCachedConfig()
        if (parsedCached != null) {
            return RemoteConfigLoadResult(
                playlists = parsedCached.playlists,
                appUpdate = null,
                premiumCode = parsedCached.premiumCode,
                fromLiveRemote = false,
                fetchFailed = false,
                ottRepositories = parsedCached.ottRepositories,
                configFingerprint = parsedCached.configFingerprint,
            )
        }

        // No hardcoded backup playlists exist: surface clean empty/error state with retry
        return RemoteConfigLoadResult(
            playlists = emptyList(),
            appUpdate = null,
            premiumCode = "",
            fromLiveRemote = false,
            fetchFailed = true,
            ottRepositories = emptyList(),
        )
    }

    suspend fun loadOttRepositories(
        forceRefreshConfig: Boolean = false,
    ): List<OttRepositorySpec> {
        val parsed = if (forceRefreshConfig) {
            null
        } else {
            readCachedConfig()
        }
        val activeParsed = parsed ?: run {
            val loaded = loadActivePlaylists()
            ParsedRemoteConfig(
                appUpdate = loaded.appUpdate,
                playlists = loaded.playlists,
                premiumCode = loaded.premiumCode,
                ottRepositories = loaded.ottRepositories,
                configFingerprint = loaded.configFingerprint,
            )
        }
        val unlocked = syncUnlockStatusWithConfigCode(activeParsed.premiumCode)
        return activeParsed.ottRepositories.filter { repo ->
            !repo.isPremium || unlocked
        }
    }

    private suspend fun fetchRemoteJsonCancellable(baseUrl: String): String? =
        withContext(Dispatchers.IO) {
            val parsedHttp = baseUrl.toHttpUrlOrNull() ?: return@withContext null
            val cacheBustedUrl = parsedHttp.newBuilder()
                .setQueryParameter("t", System.currentTimeMillis().toString())
                .build()

            val request = Request.Builder()
                .url(cacheBustedUrl)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Cache-Control", "no-store, no-cache, must-revalidate, max-age=0")
                .header("Pragma", "no-cache")
                .header("Accept", "application/json")
                .get()
                .build()

            runCatching {
                executeCallCancellable(configHttpClient.newCall(request))
            }.getOrNull()
        }

    private suspend fun executeCallCancellable(call: Call): String? =
        suspendCancellableCoroutine { cont: CancellableContinuation<String?> ->
            cont.invokeOnCancellation {
                runCatching { call.cancel() }
            }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { resp ->
                        val bodyStr = if (resp.isSuccessful) resp.body?.string() else null
                        if (cont.isActive) cont.resume(bodyStr)
                    }
                }
            })
        }
}
