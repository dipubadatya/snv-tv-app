package com.snv.ottplayer.player.network

import org.json.JSONObject
import java.net.URLDecoder
import java.util.Base64

data class ParsedStreamRequest(
    val cleanUrl: String,
    val headers: Map<String, String>,
    val userAgent: String?,
    val referer: String?,
    val origin: String?,
    val cookie: String?,
    val postBody: String?,
    val postContentType: String?,
)

/**
 * Extracts Kodi/VLC/IPTV pipe-delimited HTTP headers (`url|User-Agent=...&Referer=...`),
 * HTTP Basic Auth from URI `userInfo`, JSON/form header maps (`http-h`, `http-hm`, `orig`),
 * and POST payload auto-typing matching `Lg35.b` / `Lg35.c` / `Lpf2`.
 */
object StreamHeaderParser {

    fun parse(
        rawUrl: String,
        channelHeaders: Map<String, String> = emptyMap(),
        channelUserAgent: String? = null,
        channelReferer: String? = null,
        channelOrigin: String? = null,
    ): ParsedStreamRequest {
        val mergedHeaders = linkedMapOf<String, String>()
        mergedHeaders.putAll(channelHeaders)

        var cleanUrl = rawUrl.trim()
        var userAgent = channelUserAgent
        var referer = channelReferer
        var origin = channelOrigin
        var cookie: String? = null
        var postBody: String? = null

        val pipeIdx = cleanUrl.indexOf('|')
        if (pipeIdx > 0) {
            val suffix = cleanUrl.substring(pipeIdx + 1)
            cleanUrl = cleanUrl.substring(0, pipeIdx).trim()

            suffix.split('&').forEach { token ->
                val eq = token.indexOf('=')
                if (eq > 0) {
                    val rawKey = token.substring(0, eq).trim()
                    val rawVal = token.substring(eq + 1).trim()
                    val key = decodeIfPercentEncoded(rawKey)
                    val value = decodeIfPercentEncoded(rawVal)
                    when {
                        key.equals("User-Agent", ignoreCase = true) ||
                            key.equals("http-user-agent", ignoreCase = true) -> {
                            userAgent = value
                            mergedHeaders["User-Agent"] = value
                        }

                        key.equals("Referer", ignoreCase = true) ||
                            key.equals("Referrer", ignoreCase = true) ||
                            key.equals("http-referrer", ignoreCase = true) -> {
                            referer = value
                            mergedHeaders["Referer"] = value
                        }

                        key.equals("Origin", ignoreCase = true) ||
                            key.equals("orig", ignoreCase = true) ||
                            key.equals("http-origin", ignoreCase = true) -> {
                            origin = value
                            mergedHeaders["Origin"] = value
                        }

                        key.equals("Cookie", ignoreCase = true) -> {
                            cookie = value
                            mergedHeaders["Cookie"] = value
                        }

                        key.equals("postdata", ignoreCase = true) -> {
                            postBody = value
                        }

                        key.equals("http-h", ignoreCase = true) ||
                            key.equals("http-hm", ignoreCase = true) -> {
                            parseHeaderMapString(value, mergedHeaders)
                        }

                        else -> mergedHeaders[key] = value
                    }
                }
            }
        }

        // Extract Basic Auth credentials from URL userinfo if present (e.g. http://user:pass@host/...)
        val schemeEnd = cleanUrl.indexOf("://")
        if (schemeEnd > 0 && "Authorization" !in mergedHeaders) {
            val authorityStart = schemeEnd + 3
            val slashIdx = cleanUrl.indexOf('/', authorityStart).let { if (it < 0) cleanUrl.length else it }
            val atIdx = cleanUrl.indexOf('@', authorityStart)
            if (atIdx in (authorityStart + 1) until slashIdx) {
                val userInfo = cleanUrl.substring(authorityStart, atIdx)
                val encoded = Base64.getEncoder().encodeToString(userInfo.toByteArray(Charsets.UTF_8))
                mergedHeaders["Authorization"] = "Basic $encoded"
            }
        }

        // Apply typed overrides cleanly if not already in header map
        if (!userAgent.isNullOrBlank()) mergedHeaders.putIfAbsent("User-Agent", userAgent)
        if (!referer.isNullOrBlank()) mergedHeaders.putIfAbsent("Referer", referer)
        if (!origin.isNullOrBlank()) mergedHeaders.putIfAbsent("Origin", origin)

        val contentType = postBody?.let { body ->
            val trimmed = body.trimStart()
            if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                "application/json"
            } else {
                "application/x-www-form-urlencoded"
            }
        }

        return ParsedStreamRequest(
            cleanUrl = cleanUrl,
            headers = mergedHeaders,
            userAgent = userAgent ?: mergedHeaders["User-Agent"],
            referer = referer ?: mergedHeaders["Referer"],
            origin = origin ?: mergedHeaders["Origin"],
            cookie = cookie ?: mergedHeaders["Cookie"],
            postBody = postBody,
            postContentType = contentType,
        )
    }

    fun parseHeaderMapString(raw: String, out: MutableMap<String, String>) {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            runCatching {
                val obj = JSONObject(trimmed)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    out[k] = obj.optString(k)
                }
                return
            }
        }
        trimmed.split('&').forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val k = decodeIfPercentEncoded(pair.substring(0, idx).trim())
                val v = decodeIfPercentEncoded(pair.substring(idx + 1).trim())
                if (k.isNotEmpty()) out[k] = v
            }
        }
    }

    private fun decodeIfPercentEncoded(value: String): String {
        if ('%' !in value) return value
        return runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
    }
}
