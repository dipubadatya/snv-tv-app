package com.snv.ottplayer.data.remote

import com.snv.ottplayer.domain.model.CatchupSpec
import com.snv.ottplayer.domain.model.CatchupType
import com.snv.ottplayer.domain.model.Category
import com.snv.ottplayer.domain.model.Channel
import com.snv.ottplayer.domain.model.MediaKind
import com.snv.ottplayer.domain.model.StreamFormat
import com.snv.ottplayer.domain.model.XtreamAuthResponse
import com.snv.ottplayer.domain.model.XtreamCategoryDto
import com.snv.ottplayer.domain.model.XtreamStreamDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Xtream Codes client reconstructed from `Ljo5` (`get.php`/`xmltv.php`),
 * `Ljn5` (`player_api.php` actions), `Le5` (`server_info` parser), and `Lb84`:
 * - Auth + `server_info`: `player_api.php?username=U&password=P`
 * - Categories: `get_live_categories`, `get_vod_categories`, `get_series_categories`
 * - Streams: `get_live_streams`, `get_vod_streams`, `get_series`
 * - Item details / EPG: `get_vod_info`, `get_series_info`, `get_short_epg`
 * - Playlist & XMLTV endpoints: `get.php?username=...&password=...&type=m3u_plus&output=ts` and `xmltv.php`
 */
class XtreamApiClient(private val httpClient: OkHttpClient) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun normalizeServerBaseUrl(rawUrl: String): String {
        var trimmed = rawUrl.trim().trimEnd('/')
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed = "http://$trimmed"
        }
        return trimmed
    }

    fun buildPlayerApiUrl(
        serverUrl: String,
        username: String,
        password: String,
        action: String? = null,
        extraParams: Map<String, String> = emptyMap(),
    ): String {
        val base = normalizeServerBaseUrl(serverUrl)
        val parsed = "$base/player_api.php".toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid Xtream server URL: $serverUrl")
        val builder = parsed.newBuilder()
            .addQueryParameter("username", username)
            .addQueryParameter("password", password)
        if (!action.isNullOrBlank()) {
            builder.addQueryParameter("action", action)
        }
        extraParams.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        return builder.build().toString()
    }

    /** Matches `Ljo5.W()`: `get.php?username=...&password=...&type=m3u_plus&output=ts`. */
    fun buildM3uPlusUrl(serverUrl: String, username: String, password: String): String {
        val base = normalizeServerBaseUrl(serverUrl)
        val parsed = "$base/get.php".toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid Xtream server URL: $serverUrl")
        return parsed.newBuilder()
            .addQueryParameter("username", username)
            .addQueryParameter("password", password)
            .addQueryParameter("type", "m3u_plus")
            .addQueryParameter("output", "ts")
            .build()
            .toString()
    }

    /** Matches `Ljo5.h()`: `xmltv.php?username=...&password=...`. */
    fun buildXmltvUrl(serverUrl: String, username: String, password: String): String {
        val base = normalizeServerBaseUrl(serverUrl)
        val parsed = "$base/xmltv.php".toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid Xtream server URL: $serverUrl")
        return parsed.newBuilder()
            .addQueryParameter("username", username)
            .addQueryParameter("password", password)
            .build()
            .toString()
    }

    suspend fun authenticate(serverUrl: String, username: String, password: String): XtreamAuthResponse {
        val url = buildPlayerApiUrl(serverUrl, username, password)
        val body = executeGet(url)
        return json.decodeFromString(XtreamAuthResponse.serializer(), body)
    }

    suspend fun getLiveCategories(serverUrl: String, username: String, password: String): List<Category> {
        val url = buildPlayerApiUrl(serverUrl, username, password, "get_live_categories")
        val dtos = json.decodeFromString<List<XtreamCategoryDto>>(executeGet(url))
        return dtos.mapIndexed { idx, dto ->
            Category(id = dto.category_id, name = dto.category_name, kind = MediaKind.LIVE, sortOrder = idx)
        }
    }

    suspend fun getVodCategories(serverUrl: String, username: String, password: String): List<Category> {
        val url = buildPlayerApiUrl(serverUrl, username, password, "get_vod_categories")
        val dtos = json.decodeFromString<List<XtreamCategoryDto>>(executeGet(url))
        return dtos.mapIndexed { idx, dto ->
            Category(id = "vod_${dto.category_id}", name = dto.category_name, kind = MediaKind.VOD, sortOrder = idx)
        }
    }

    suspend fun getLiveStreams(
        providerId: String,
        serverUrl: String,
        username: String,
        password: String,
        categoryMap: Map<String, String>,
        preferHls: Boolean = false,
    ): List<Channel> {
        val base = normalizeServerBaseUrl(serverUrl)
        val url = buildPlayerApiUrl(base, username, password, "get_live_streams")
        val dtos = json.decodeFromString<List<XtreamStreamDto>>(executeGet(url))
        val ext = if (preferHls) "m3u8" else "ts"
        return dtos.mapNotNull { dto ->
            val sid = dto.stream_id ?: return@mapNotNull null
            val streamUrl = dto.direct_source?.takeIf { it.isNotBlank() }
                ?: "$base/live/$username/$password/$sid.$ext"
            Channel(
                id = "${providerId}_live_$sid",
                providerId = providerId,
                name = dto.name,
                streamUrl = streamUrl,
                kind = MediaKind.LIVE,
                categoryId = dto.category_id,
                categoryName = categoryMap[dto.category_id] ?: "Live TV",
                tvgId = dto.epg_channel_id?.takeIf { it.isNotBlank() },
                logoUrl = dto.stream_icon?.takeIf { it.isNotBlank() },
                number = dto.num,
                streamFormat = if (preferHls) StreamFormat.HLS else StreamFormat.MPEG_TS,
                catchup = if (dto.tv_archive > 0) {
                    CatchupSpec(type = CatchupType.XC, days = dto.tv_archive_duration)
                } else {
                    CatchupSpec()
                },
            )
        }
    }

    suspend fun getVodStreams(
        providerId: String,
        serverUrl: String,
        username: String,
        password: String,
        categoryMap: Map<String, String>,
    ): List<Channel> {
        val base = normalizeServerBaseUrl(serverUrl)
        val url = buildPlayerApiUrl(base, username, password, "get_vod_streams")
        val dtos = json.decodeFromString<List<XtreamStreamDto>>(executeGet(url))
        return dtos.mapNotNull { dto ->
            val sid = dto.stream_id ?: return@mapNotNull null
            val ext = dto.container_extension?.takeIf { it.isNotBlank() } ?: "mp4"
            val streamUrl = dto.direct_source?.takeIf { it.isNotBlank() }
                ?: "$base/movie/$username/$password/$sid.$ext"
            Channel(
                id = "${providerId}_vod_$sid",
                providerId = providerId,
                name = dto.name,
                streamUrl = streamUrl,
                kind = MediaKind.VOD,
                categoryId = dto.category_id?.let { "vod_$it" },
                categoryName = categoryMap[dto.category_id] ?: "Movies",
                logoUrl = dto.stream_icon?.takeIf { it.isNotBlank() },
                number = dto.num,
                streamFormat = StreamFormat.PROGRESSIVE,
            )
        }
    }

    private suspend fun executeGet(url: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).get().build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Xtream HTTP ${resp.code} for $url")
            }
            resp.body?.string() ?: throw IOException("Empty response body from $url")
        }
    }
}
