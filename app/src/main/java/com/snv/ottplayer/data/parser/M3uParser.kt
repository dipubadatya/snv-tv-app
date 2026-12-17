package com.snv.ottplayer.data.parser

import com.snv.ottplayer.domain.model.CatchupSpec
import com.snv.ottplayer.domain.model.CatchupType
import com.snv.ottplayer.domain.model.Channel
import com.snv.ottplayer.domain.model.DrmConfig
import com.snv.ottplayer.domain.model.DrmScheme
import com.snv.ottplayer.domain.model.MediaKind
import com.snv.ottplayer.domain.model.StreamFormat
import com.snv.ottplayer.player.network.StreamHeaderParser
import org.json.JSONObject
import java.io.BufferedReader
import java.io.StringReader
import java.security.MessageDigest

data class M3uParseResult(
    val epgUrls: List<String> = emptyList(),
    val playlistUserAgent: String? = null,
    val channels: List<Channel> = emptyList(),
    val nestedPlaylistUrls: List<String> = emptyList(),
)

/**
 * Full M3U / M3U8 parser reconstructed from `Ldj2`, `Ldj2$b`, and `Ldj2$c`:
 * - Strips UTF-8 BOM (`\uFEFF`) and BBCode `[color]...[/color]` tags
 * - Supports `#EXTM3U` global attributes (`url-tvg`, `x-tvg-url`, `tvg-shift`, `user-agent`, `catchup-*`)
 * - Supports `#EXTINF` quote-aware CSV split and key="val" / key=val attributes
 * - Supports `#EXTGRP:` (with semicolon `;` multi-group expansion -> cloned channel entries or primary)
 * - Supports `#EXTVLCOPT:`, `#KODIPROP:`, `#EXTHTTP:`, `#EXTATTRFROMURL:`
 * - Supports recursive playlist inclusion (`maxDepth = 20` + visited-URL cycle set)
 */
class M3uParser(
    private val includeFetcher: (suspend (url: String, headers: Map<String, String>) -> String?)? = null,
) {
    companion object {
        const val MAX_INCLUDE_DEPTH = 20
        private val COLOR_TAG_REGEX = Regex("\\[/?color[^\\]]*]", RegexOption.IGNORE_CASE)
        private val ATTR_REGEX = Regex("""([A-Za-z0-9_.:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s,]+))""")
    }

    suspend fun parseRecursive(
        content: String,
        providerId: String,
        sourceUrl: String? = null,
        depth: Int = 0,
        visitedUrls: MutableSet<String> = hashSetOf(),
    ): M3uParseResult {
        if (sourceUrl != null && !visitedUrls.add(sourceUrl)) {
            return M3uParseResult()
        }
        val firstPass = parse(content, providerId)
        if (depth >= MAX_INCLUDE_DEPTH || includeFetcher == null || firstPass.nestedPlaylistUrls.isEmpty()) {
            return firstPass
        }

        val allChannels = firstPass.channels.toMutableList()
        val allEpg = firstPass.epgUrls.toMutableSet()
        for (nestedUrl in firstPass.nestedPlaylistUrls) {
            if (nestedUrl in visitedUrls) continue
            val fetched = includeFetcher.invoke(nestedUrl, emptyMap()) ?: continue
            val sub = parseRecursive(
                content = fetched,
                providerId = providerId,
                sourceUrl = nestedUrl,
                depth = depth + 1,
                visitedUrls = visitedUrls,
            )
            allChannels.addAll(sub.channels)
            allEpg.addAll(sub.epgUrls)
        }
        return firstPass.copy(
            epgUrls = allEpg.toList(),
            channels = allChannels,
        )
    }

    fun parse(rawContent: String, providerId: String): M3uParseResult {
        val cleaned = rawContent.removePrefix("\uFEFF")
        val reader = BufferedReader(StringReader(cleaned))

        val epgUrls = linkedSetOf<String>()
        val nestedPlaylists = mutableListOf<String>()
        val channels = mutableListOf<Channel>()

        var headerUserAgent: String? = null
        var headerShiftHours = 0.0
        var headerCatchup = CatchupSpec()

        var pendingName = ""
        var pendingDuration = -1
        var pendingAttrs = linkedMapOf<String, String>()
        var pendingGroups = mutableListOf<String>()
        val pendingHeaders = linkedMapOf<String, String>()
        val pendingKodiProps = linkedMapOf<String, String>()
        var pendingSubUrl: String? = null
        var pendingUserAgent: String? = null
        var pendingReferer: String? = null
        var pendingOrigin: String? = null
        var pendingAttrFromUrl = false
        var hasPendingInf = false
        var channelCounter = 0

        fun resetPending() {
            pendingName = ""
            pendingDuration = -1
            pendingAttrs = linkedMapOf()
            pendingGroups = mutableListOf()
            pendingHeaders.clear()
            pendingKodiProps.clear()
            pendingSubUrl = null
            pendingUserAgent = null
            pendingReferer = null
            pendingOrigin = null
            pendingAttrFromUrl = false
            hasPendingInf = false
        }

        reader.forEachLine { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEachLine

            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> {
                    val attrs = parseAttributes(line.substringAfter("#EXTM3U", ""))
                    attrs["url-tvg"]?.split(',', ';')?.forEach { u ->
                        u.trim().takeIf { it.isNotEmpty() }?.let(epgUrls::add)
                    }
                    attrs["x-tvg-url"]?.split(',', ';')?.forEach { u ->
                        u.trim().takeIf { it.isNotEmpty() }?.let(epgUrls::add)
                    }
                    headerShiftHours = attrs["tvg-shift"]?.toDoubleOrNull() ?: 0.0
                    headerUserAgent = attrs["user-agent"] ?: attrs["http-user-agent"]
                    headerCatchup = parseCatchupSpec(attrs, headerCatchup)
                }

                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    hasPendingInf = true
                    val body = line.substringAfter(':', "")
                    val commaIdx = findQuoteAwareComma(body)
                    val metaPart = if (commaIdx >= 0) body.substring(0, commaIdx) else body
                    val rawTitle = if (commaIdx >= 0) body.substring(commaIdx + 1).trim() else ""
                    pendingName = stripColorTags(rawTitle)

                    val firstSpace = metaPart.indexOfFirst { it.isWhitespace() }
                    pendingDuration = if (firstSpace > 0) {
                        metaPart.substring(0, firstSpace).trim().toIntOrNull() ?: -1
                    } else {
                        metaPart.trim().toIntOrNull() ?: -1
                    }
                    val attrPart = if (firstSpace > 0) metaPart.substring(firstSpace + 1) else ""
                    pendingAttrs.putAll(parseAttributes(attrPart))
                    pendingAttrs["group-title"]?.let { grp ->
                        pendingGroups.addAll(grp.split(';').map { it.trim() }.filter { it.isNotEmpty() })
                    }
                }

                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    val grpRaw = line.substringAfter(':', "").trim()
                    if (grpRaw.isNotEmpty()) {
                        pendingGroups.addAll(grpRaw.split(';').map { it.trim() }.filter { it.isNotEmpty() })
                    }
                }

                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = line.substringAfter(':', "").trim()
                    val key = opt.substringBefore('=', "").trim().lowercase()
                    val value = opt.substringAfter('=', "").trim()
                    when (key) {
                        "http-user-agent" -> {
                            pendingUserAgent = value
                            pendingHeaders["User-Agent"] = value
                        }

                        "http-referrer" -> {
                            pendingReferer = value
                            pendingHeaders["Referer"] = value
                        }

                        "http-origin" -> {
                            pendingOrigin = value
                            pendingHeaders["Origin"] = value
                        }

                        "sub-file" -> pendingSubUrl = value
                    }
                }

                line.startsWith("#KODIPROP:", ignoreCase = true) -> {
                    val prop = line.substringAfter(':', "").trim()
                    val key = prop.substringBefore('=', "").trim()
                    val value = prop.substringAfter('=', "").trim()
                    if (key.isNotEmpty()) {
                        pendingKodiProps[key] = value
                    }
                }

                line.startsWith("#EXTHTTP:", ignoreCase = true) -> {
                    val rawJson = line.substringAfter(':', "").trim()
                    StreamHeaderParser.parseHeaderMapString(rawJson, pendingHeaders)
                }

                line.startsWith("#EXTATTRFROMURL", ignoreCase = true) -> {
                    pendingAttrFromUrl = true
                }

                line.startsWith("#") -> {
                    // Other unrecognized comment / HLS tag
                }

                else -> {
                    val attrs = pendingAttrs.toMutableMap()
                    if (pendingAttrFromUrl) {
                        extractQueryParamsInto(line, attrs)
                    }

                    if (attrs["type"].equals("playlist", ignoreCase = true)) {
                        nestedPlaylists.add(line)
                        resetPending()
                        return@forEachLine
                    }

                    channelCounter += 1
                    val streamHeaders = LinkedHashMap(pendingHeaders)
                    attrs["http-h"]?.let { StreamHeaderParser.parseHeaderMapString(it, streamHeaders) }
                    attrs["http-hm"]?.let { StreamHeaderParser.parseHeaderMapString(it, streamHeaders) }
                    pendingKodiProps["inputstream.adaptive.stream_headers"]?.let {
                        StreamHeaderParser.parseHeaderMapString(it, streamHeaders)
                    }

                    val effectiveUa = pendingUserAgent
                        ?: attrs["user-agent"]
                        ?: attrs["http-user-agent"]
                        ?: streamHeaders["User-Agent"]
                        ?: headerUserAgent

                    val effectiveReferer = pendingReferer
                        ?: attrs["referer"]
                        ?: attrs["http-referrer"]
                        ?: streamHeaders["Referer"]

                    val effectiveOrigin = pendingOrigin
                        ?: attrs["orig"]
                        ?: attrs["http-origin"]
                        ?: streamHeaders["Origin"]

                    val drm = parseKodiDrm(pendingKodiProps, attrs, streamHeaders)
                    val format = parseExplicitFormat(attrs["sfl"] ?: pendingKodiProps["inputstream.adaptive.manifest_type"])
                    val catchup = parseCatchupSpec(attrs, headerCatchup)
                    val title = pendingName.ifBlank { attrs["tvg-name"].orEmpty() }.ifBlank { "Channel $channelCounter" }
                    val groupList = pendingGroups.ifEmpty { listOf("Uncategorized") }
                    val lowerUrl = line.substringBefore('|').substringBefore('?').lowercase()
                    val isVodFile = lowerUrl.endsWith(".mp4") || lowerUrl.endsWith(".mkv") ||
                        lowerUrl.endsWith(".avi") || lowerUrl.endsWith(".mov") ||
                        lowerUrl.endsWith(".m4v") || lowerUrl.endsWith(".flv")
                    val kind = if (attrs["type"].equals("vod", ignoreCase = true) || isVodFile) {
                        MediaKind.VOD
                    } else {
                        MediaKind.LIVE
                    }

                    val primaryGroup = groupList.first()
                    val stableId = stableChannelId(providerId, line, attrs["tvg-id"], title, channelCounter)
                    val isHd = title.contains("HD", ignoreCase = true) ||
                        title.contains("FHD", ignoreCase = true) ||
                        title.contains("UHD", ignoreCase = true) ||
                        title.contains("4K", ignoreCase = true) ||
                        title.contains("1080", ignoreCase = true)

                    channels.add(
                        Channel(
                            id = stableId,
                            providerId = providerId,
                            name = title,
                            streamUrl = line,
                            kind = kind,
                            categoryId = primaryGroup.lowercase(),
                            categoryName = primaryGroup,
                            language = attrs["tvg-language"]?.takeIf { it.isNotBlank() } ?: "Hindi",
                            genre = primaryGroup,
                            isHd = isHd,
                            tvgCountry = attrs["tvg-country"]?.takeIf { it.isNotBlank() },
                            tvgLanguage = attrs["tvg-language"]?.takeIf { it.isNotBlank() },
                            tvgId = attrs["tvg-id"]?.takeIf { it.isNotBlank() },
                            tvgName = attrs["tvg-name"]?.takeIf { it.isNotBlank() },
                            tvgShiftHours = attrs["tvg-shift"]?.toDoubleOrNull() ?: headerShiftHours,
                            logoUrl = attrs["tvg-logo"]?.takeIf { it.isNotBlank() },
                            number = (attrs["tvg-chno"]
                                ?: attrs["channel-number"]
                                ?: attrs["ch-number"]
                                ?: attrs["tvg-number"])
                                ?.trim()
                                ?.toIntOrNull()
                                ?.takeIf { it > 0 }
                                ?: channelCounter,
                            userAgent = effectiveUa,
                            referer = effectiveReferer,
                            origin = effectiveOrigin,
                            subtitleUrl = pendingSubUrl ?: attrs["sub-file"],
                            httpHeaders = streamHeaders,
                            kodiProps = pendingKodiProps.toMap(),
                            drmConfig = drm,
                            streamFormat = format,
                            catchup = catchup,
                            tunnelingOverride = attrs["tun"]?.let { it == "1" || it.equals("true", true) },
                            softAudioOverride = attrs["soundSoft"]?.let { it == "1" || it.equals("true", true) },
                            isAdult = attrs["censored"] == "1" || attrs["parent-code"] != null,
                        ),
                    )
                    resetPending()
                }
            }
        }

        return M3uParseResult(
            epgUrls = epgUrls.toList(),
            playlistUserAgent = headerUserAgent,
            channels = channels,
            nestedPlaylistUrls = nestedPlaylists,
        )
    }

    fun parseAttributes(input: String): LinkedHashMap<String, String> {
        val out = linkedMapOf<String, String>()
        ATTR_REGEX.findAll(input).forEach { match ->
            val key = match.groupValues[1].lowercase()
            val value = match.groupValues[2].ifEmpty {
                match.groupValues[3].ifEmpty { match.groupValues[4] }
            }
            out[key] = value
        }
        return out
    }

    fun findQuoteAwareComma(text: String): Int {
        var inDouble = false
        var inSingle = false
        for (i in text.indices) {
            when (val ch = text[i]) {
                '"' -> if (!inSingle) inDouble = !inDouble
                '\'' -> if (!inDouble) inSingle = !inSingle
                ',' -> if (!inDouble && !inSingle) return i
            }
        }
        return -1
    }

    fun stripColorTags(text: String): String = COLOR_TAG_REGEX.replace(text, "").trim()

    private fun parseCatchupSpec(attrs: Map<String, String>, fallback: CatchupSpec): CatchupSpec {
        val rawType = attrs["catchup-type"] ?: attrs["catchup"]
        val type = when (rawType?.lowercase()) {
            "default" -> CatchupType.DEFAULT
            "append" -> CatchupType.APPEND
            "shift", "timeshift" -> CatchupType.SHIFT
            "flussonic", "flussonic-hls", "flussonic-ts" -> CatchupType.FLUSSONIC
            "fs" -> CatchupType.FS
            "xc" -> CatchupType.XC
            else -> fallback.type
        }
        val days = attrs["catchup-days"]?.toIntOrNull()
            ?: attrs["timeshift"]?.toIntOrNull()
            ?: fallback.days
        val src = attrs["catchup-source"] ?: fallback.sourceTemplate
        return CatchupSpec(type = type, days = days, sourceTemplate = src)
    }

    private fun parseKodiDrm(
        kodiProps: Map<String, String>,
        attrs: Map<String, String>,
        streamHeaders: Map<String, String>,
    ): DrmConfig? {
        val rawType = kodiProps["inputstream.adaptive.license_type"] ?: attrs["d-t"] ?: return null
        val rawKey = kodiProps["inputstream.adaptive.license_key"] ?: attrs["d-k"] ?: return null
        val flags = kodiProps["inputstream.adaptive.license_flags"] ?: ""

        val scheme = when {
            rawType.contains("widevine", ignoreCase = true) -> DrmScheme.WIDEVINE
            rawType.contains("playready", ignoreCase = true) -> DrmScheme.PLAYREADY
            rawType.contains("clearkey", ignoreCase = true) || rawType.contains("org.w3.clearkey", ignoreCase = true) ->
                DrmScheme.CLEARKEY
            else -> return null
        }

        // Kodi format often appends `|Header=Val|Post|Resp` after license URL
        val parts = rawKey.split('|')
        val licenseUrlOrKey = parts.firstOrNull().orEmpty().trim()
        val licenseHeaders = LinkedHashMap(streamHeaders)
        parts.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { hdrStr ->
            StreamHeaderParser.parseHeaderMapString(hdrStr, licenseHeaders)
        }

        return DrmConfig(
            scheme = scheme,
            licenseUrlOrKey = licenseUrlOrKey,
            licenseHeaders = licenseHeaders,
            multiSession = flags.contains("persistent", ignoreCase = true) || attrs["d-ms"] == "1",
            forceWidevineL3 = flags.contains("force_secure_decoder", ignoreCase = true) || attrs["d-l3"] == "1",
        )
    }

    private fun parseExplicitFormat(sfl: String?): StreamFormat {
        return when (sfl?.lowercase()) {
            "hls", "m3u8" -> StreamFormat.HLS
            "mpd", "dash" -> StreamFormat.DASH
            "ism", "ss", "smoothstreaming" -> StreamFormat.SMOOTH_STREAMING
            "rtsp" -> StreamFormat.RTSP
            "rtmp" -> StreamFormat.RTMP
            "udp", "rtp" -> StreamFormat.UDP
            "ts", "mpegts" -> StreamFormat.MPEG_TS
            else -> StreamFormat.AUTO
        }
    }

    private fun extractQueryParamsInto(url: String, attrs: MutableMap<String, String>) {
        val qIdx = url.substringBefore('|').indexOf('?')
        if (qIdx < 0) return
        val query = url.substringBefore('|').substring(qIdx + 1)
        query.split('&').forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = pair.substring(0, eq).lowercase()
                val v = pair.substring(eq + 1)
                attrs.putIfAbsent(k, v)
            }
        }
    }

    private fun stableChannelId(
        providerId: String,
        url: String,
        tvgId: String?,
        name: String,
        index: Int,
    ): String {
        val key = "$providerId|$index|${tvgId.orEmpty()}|$name|$url"
        val digest = MessageDigest.getInstance("MD5").digest(key.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }
}
