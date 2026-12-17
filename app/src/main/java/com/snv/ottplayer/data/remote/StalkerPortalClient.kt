package com.snv.ottplayer.data.remote

import com.snv.ottplayer.domain.model.Category
import com.snv.ottplayer.domain.model.Channel
import com.snv.ottplayer.domain.model.MediaKind
import com.snv.ottplayer.domain.model.StalkerSession
import com.snv.ottplayer.domain.model.StreamFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.abs

/**
 * Stalker Portal / Ministra client reconstructed from `Lrj4` and `Lbj4`:
 * - Deterministic MAG MAC `00:1A:79:XX:XX:XX` (`Lrj4.a`)
 * - Portal URL normalizer (`/stalker_portal/server/load.php` / `portal.php` + redirect strip) (`Lrj4.b`)
 * - `handshake` token/random fetch -> `get_profile` (`sn` = MD5(MAC).uppercase().take(13), STB `ver` metadata)
 * - `Mutex`-guarded token refresh when portal returns `"Authorization failed"` or empty `js`
 * - `get_genres`, `get_all_channels`, and `create_link` playback URL resolution
 */
class StalkerPortalClient(private val httpClient: OkHttpClient) {

    private val refreshMutex = Mutex()

    fun generateMagMac(deviceSeed: String): String {
        val h = abs(deviceSeed.hashCode())
        val b4 = (h ushr 16) and 0xFF
        val b5 = (h ushr 8) and 0xFF
        val b6 = h and 0xFF
        return String.format(Locale.US, "00:1A:79:%02X:%02X:%02X", b4, b5, b6)
    }

    fun normalizePortalBaseUrl(rawUrl: String): String {
        var url = rawUrl.trim().trimEnd('/')
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            url = "http://$url"
        }
        url = url
            .removeSuffix("/c")
            .removeSuffix("/c/")
            .removeSuffix("/portal.php")
            .removeSuffix("/server/load.php")
            .trimEnd('/')
        return url
    }

    fun resolvePortalEndpoint(baseUrl: String): String {
        val normalized = normalizePortalBaseUrl(baseUrl)
        return if (normalized.endsWith("stalker_portal", ignoreCase = true)) {
            "$normalized/server/load.php"
        } else {
            "$normalized/portal.php"
        }
    }

    fun serialFromMac(mac: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(mac.uppercase(Locale.US).toByteArray())
        return digest.joinToString("") { "%02X".format(it) }.take(13)
    }

    suspend fun establishSession(
        portalUrl: String,
        macAddress: String,
        timezone: String = "UTC",
    ): StalkerSession {
        val normalizedBase = normalizePortalBaseUrl(portalUrl)
        val endpoint = resolvePortalEndpoint(normalizedBase)
        val serial = serialFromMac(macAddress)
        val deviceId = serialFromMac("dev|$macAddress")

        val handshakeResp = callPortal(
            endpoint = endpoint,
            mac = macAddress,
            timezone = timezone,
            token = null,
            params = mapOf("type" to "stb", "action" to "handshake"),
        )
        val js = handshakeResp.optJSONObject("js")
            ?: throw IOException("Stalker handshake missing 'js' object")
        val token = js.optString("token").takeIf { it.isNotBlank() }
            ?: throw IOException("Stalker handshake returned empty token")
        val random = js.optString("random").takeIf { it.isNotBlank() }

        val verPayload = "ImageDescription: 0.2.18-r23-250; ImageDate: Fri Jan 15 15:20:44 EET 2016; " +
            "PORTAL version: 5.3.0; API Version: JS API version: 328; STB API version: 134"
        val metrics = JSONObject()
            .put("mac", macAddress)
            .put("sn", serial)
            .put("type", "STB")
            .put("model", "MAG250")
            .put("uid", "")
            .put("random", random.orEmpty())
            .toString()

        callPortal(
            endpoint = endpoint,
            mac = macAddress,
            timezone = timezone,
            token = token,
            params = mapOf(
                "type" to "stb",
                "action" to "get_profile",
                "hd" to "1",
                "ver" to verPayload,
                "num_banks" to "2",
                "sn" to serial,
                "stb_type" to "MAG250",
                "image_version" to "218",
                "device_id" to deviceId,
                "device_id2" to deviceId,
                "signature" to "",
                "auth_second_step" to "1",
                "hw_version" to "1.7-BD-00",
                "not_valid_token" to "0",
                "metrics" to metrics,
                "timestamp" to (System.currentTimeMillis() / 1_000L).toString(),
                "api_signature" to "262",
            ),
        )

        return StalkerSession(
            normalizedBaseUrl = normalizedBase,
            portalPhpUrl = endpoint,
            macAddress = macAddress,
            serialNumber = serial,
            token = token,
            random = random,
            deviceId = deviceId,
        )
    }

    suspend fun getGenres(session: StalkerSession): List<Category> {
        val resp = callWithRetry(session, mapOf("type" to "itv", "action" to "get_genres"))
        val arr = resp.optJSONArray("js") ?: return emptyList()
        return List(arr.length()) { idx ->
            val obj = arr.getJSONObject(idx)
            Category(
                id = obj.optString("id"),
                name = obj.optString("title", "General"),
                kind = MediaKind.LIVE,
                sortOrder = idx,
            )
        }
    }

    suspend fun getAllChannels(
        providerId: String,
        session: StalkerSession,
        genreMap: Map<String, String>,
    ): List<Channel> {
        val resp = callWithRetry(
            session,
            mapOf("type" to "itv", "action" to "get_all_channels", "force_ch_link_check" to "0"),
        )
        val js = resp.optJSONObject("js") ?: return emptyList()
        val data = js.optJSONArray("data") ?: return emptyList()
        val channels = ArrayList<Channel>(data.length())

        for (i in 0 until data.length()) {
            val obj = data.getJSONObject(i)
            val id = obj.optString("id")
            val name = obj.optString("name", "Channel $i")
            val cmd = obj.optString("cmd").removePrefix("ffmpeg ").trim()
            if (cmd.isBlank()) continue
            val genreId = obj.optString("tv_genre_id")
            val logo = obj.optString("logo").takeIf { it.isNotBlank() }?.let { rawLogo ->
                if (rawLogo.startsWith("http")) rawLogo else "${session.normalizedBaseUrl}/$rawLogo"
            }

            channels.add(
                Channel(
                    id = "${providerId}_st_$id",
                    providerId = providerId,
                    name = name,
                    streamUrl = cmd,
                    kind = MediaKind.LIVE,
                    categoryId = genreId,
                    categoryName = genreMap[genreId] ?: "Live TV",
                    tvgId = obj.optString("xmltv_id").takeIf { it.isNotBlank() },
                    logoUrl = logo,
                    number = obj.optString("number").toIntOrNull(),
                    streamFormat = StreamFormat.AUTO,
                    httpHeaders = mapOf(
                        "X-User-Agent" to "Model: MAG250; Link: WiFi",
                        "Cookie" to "mac=${session.macAddress}; stb_lang=en; timezone=UTC",
                    ),
                ),
            )
        }
        return channels
    }

    suspend fun createLink(session: StalkerSession, cmd: String): String {
        val resp = callWithRetry(
            session,
            mapOf(
                "type" to "itv",
                "action" to "create_link",
                "cmd" to cmd,
                "forced_storage" to "0",
                "disable_ad" to "0",
            ),
        )
        val js = resp.optJSONObject("js") ?: return cmd
        return js.optString("cmd").removePrefix("ffmpeg ").trim().ifBlank { cmd }
    }

    private suspend fun callWithRetry(
        session: StalkerSession,
        params: Map<String, String>,
    ): JSONObject {
        val first = runCatching {
            callPortal(session.portalPhpUrl, session.macAddress, "UTC", session.token, params)
        }.getOrNull()
        if (first != null && !first.optString("text").contains("Authorization failed", ignoreCase = true)) {
            return first
        }
        val refreshed = refreshMutex.withLock {
            establishSession(session.normalizedBaseUrl, session.macAddress)
        }
        return callPortal(refreshed.portalPhpUrl, refreshed.macAddress, "UTC", refreshed.token, params)
    }

    private suspend fun callPortal(
        endpoint: String,
        mac: String,
        timezone: String,
        token: String?,
        params: Map<String, String>,
    ): JSONObject = withContext(Dispatchers.IO) {
        val urlBuilder = endpoint.toHttpUrlOrNull()?.newBuilder()
            ?: throw IOException("Invalid Stalker portal endpoint: $endpoint")
        params.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        urlBuilder.addQueryParameter("JsHttpRequest", "1-xml")

        val reqBuilder = Request.Builder()
            .url(urlBuilder.build())
            .header("Cookie", "mac=$mac; stb_lang=en; timezone=$timezone")
            .header("X-User-Agent", "Model: MAG250; Link: WiFi")
        if (!token.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer $token")
        }

        httpClient.newCall(reqBuilder.get().build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Stalker HTTP ${resp.code}")
            val body = resp.body?.string() ?: throw IOException("Empty Stalker body")
            JSONObject(body)
        }
    }
}
