
package com.snv.ottplayer.data.parser

import com.snv.ottplayer.domain.model.Channel

/**
 * Matches IPTV channels (e.g., M3U `tvg-id="AajTak.in"` or name `"Aaj Tak HD"`) against
 * XMLTV `<channel>` IDs and `<display-name>`s (e.g., JioTV numeric IDs + display names).
 */
object EpgChannelMatcher {

    /**
     * High-speed, CDN-cached EPG sources for Indian & Hindi TV with 99.9% uptime.
     */
    val DEFAULT_EPG_SOURCES = listOf(
        "https://mitthu786.github.io/tvepg/epg.xml.gz",
        "https://mitthu786.github.io/tvepg/jiotv/epg.xml.gz",
        "https://raw.githubusercontent.com/mitthu786/tvepg/main/epg.xml.gz",
        "https://iptv-org.github.io/epg/guides/in.xml.gz",
    )

    private val PREFIX_STRIP_REGEX = Regex("""^(in\s*[:|-]|jiotv\s*[:|-]|hindi\s*[:|-])\s*""", RegexOption.IGNORE_CASE)
    private val SUFFIX_STRIP_REGEX = Regex("""\b(hd|fhd|uhd|sd|4k|tv|channel|live|plus|\+)\b""", RegexOption.IGNORE_CASE)
    private val NON_ALNUM_REGEX = Regex("""[^a-z0-9]""")

    /**
     * Fast exact normalizer: removes domain tags (.in, @jiotv) and non-alphanumeric chars.
     * Example: "AajTak.in@jiotv" -> "aajtak"
     */
    fun normalizeExact(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val clean = raw.lowercase()
            .substringBefore('@')
            .substringBefore(".in")
            .substringBefore(".com")
        return NON_ALNUM_REGEX.replace(clean, "")
    }

    /**
     * Compact normalizer: removes noise like "HD", "TV", prefixes and spaces.
     * Example: "JioTV: Star Sports 1 HD" -> "starsports1"
     */
    fun normalizeCompact(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var text = raw.lowercase()
            .substringBefore('@')
            .substringBefore(".in")

        text = PREFIX_STRIP_REGEX.replace(text, "")
        text = SUFFIX_STRIP_REGEX.replace(text, " ")
        return NON_ALNUM_REGEX.replace(text, "")
    }

    /**
     * Resolves EPG Channel ID using aliases or fallback normalized strings.
     */
    fun resolveEpgChannelId(channel: Channel, aliasMap: Map<String, String>): String {
        val candidates = listOfNotNull(
            channel.tvgId,
            channel.tvgName,
            channel.name,
        )

        for (raw in candidates) {
            val lower = raw.trim().lowercase()

            // 1. Direct lowercase match
            aliasMap[lower]?.let { return it }

            // 2. Exact stripped match (.in, @jiotv removed)
            val exact = normalizeExact(raw)
            if (exact.isNotEmpty()) {
                aliasMap[exact]?.let { return it }
            }

            // 3. Compact match (HD, TV, prefixes removed)
            val compact = normalizeCompact(raw)
            if (compact.isNotEmpty()) {
                aliasMap[compact]?.let { return it }
            }
        }

        // Fallback: Return original tvgId or cleaned channel name
        return channel.tvgId?.takeIf { it.isNotBlank() } ?: channel.name
    }
}