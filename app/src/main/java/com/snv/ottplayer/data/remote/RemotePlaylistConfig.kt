package com.snv.ottplayer.data.remote

import android.content.Context
import com.snv.ottplayer.domain.model.ManagedPlaylistSpec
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
data class RemotePlaylistConfigPayload(
    val app_update: RemoteAppUpdateEntry? = null,
    val playlists: List<RemotePlaylistEntry> = emptyList(),
)

@Serializable
data class RemotePlaylistEntry(
    val id: String = "",
    val name: String = "",
    val url: String = "",
    val enabled: Boolean = true,
    val order: Int = Int.MAX_VALUE,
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
)

data class RemoteConfigLoadResult(
    val playlists: List<ManagedPlaylistSpec>,
    val appUpdate: AppUpdateInfo? = null,
    val fromLiveRemote: Boolean,
    val fetchFailed: Boolean = false,
)

object RemotePlaylistConfigParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    /**
     * Parses both `app_update` and `playlists` from the single `playlist-config.json` payload.
     * - Retains ONLY `enabled == true` playlists with valid `id` & `url`, sorted ascending by `order`.
     * - Validates `app_update`: returns `null` silently if missing or `download_url` is blank.
     */
    fun parseConfig(rawJson: String): ParsedRemoteConfig {
        val payload = json.decodeFromString(RemotePlaylistConfigPayload.serializer(), rawJson)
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
                )
            }
            .sortedWith(
                compareBy<ManagedPlaylistSpec>(
                    { it.order },
                    { it.name.lowercase() },
                ),
            )
            .toList()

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

        return ParsedRemoteConfig(
            appUpdate = parsedUpdate,
            playlists = playlists,
        )
    }

    fun parseActivePlaylists(rawJson: String): List<ManagedPlaylistSpec> =
        parseConfig(rawJson).playlists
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

    fun hasCachedConfig(): Boolean = !prefs.getString(KEY_CACHED_JSON, null).isNullOrBlank()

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
                    return RemoteConfigLoadResult(
                        playlists = parsed.playlists,
                        appUpdate = parsed.appUpdate,
                        fromLiveRemote = true,
                        fetchFailed = false,
                    )
                }
            }
        }

        // Level 2: Last saved config from local storage
        val cachedJson = prefs.getString(KEY_CACHED_JSON, null)
        if (!cachedJson.isNullOrBlank()) {
            val parsedCached = runCatching { RemotePlaylistConfigParser.parseConfig(cachedJson) }
                .getOrNull()
            if (parsedCached != null) {
                return RemoteConfigLoadResult(
                    playlists = parsedCached.playlists,
                    appUpdate = null,
                    fromLiveRemote = false,
                    fetchFailed = false,
                )
            }
        }

        // No hardcoded backup playlists exist: surface clean empty/error state with retry
        return RemoteConfigLoadResult(
            playlists = emptyList(),
            appUpdate = null,
            fromLiveRemote = false,
            fetchFailed = true,
        )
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
