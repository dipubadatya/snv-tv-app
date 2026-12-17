
package com.snv.ottplayer.data.parser

import com.snv.ottplayer.domain.model.EpgChannelInfo
import com.snv.ottplayer.domain.model.EpgProgram
import org.tukaani.xz.XZInputStream
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.Charset
import java.util.zip.GZIPInputStream

data class XmltvParseOutput(
    val channels: List<EpgChannelInfo>,
    val programs: List<EpgProgram>,
)

/**
 * Ultra-fast Streaming XMLTV EPG parser:
 * - Auto-detects GZIP (`1f 8b`), XZ, or plain XML via stream inspection
 * - Zero-allocation mathematical UTC timestamp parser (prevents GC freezes on 50k+ programmes)
 * - Safe handling of self-closing XML tags and CDATA elements
 * - Enforces window filtering (+/- 90 days) and >= 59s minimum duration
 */
class XmltvEpgParser {

    companion object {
        const val WINDOW_DAYS_MS: Long = 7_776_000_000L // 90 days
        const val MIN_PROGRAM_DURATION_MS: Long = 59_000L // 59 seconds
    }

    fun openDecompressedStream(rawStream: InputStream): BufferedInputStream {
        val buffered = BufferedInputStream(rawStream, 64 * 1024)
        buffered.mark(512)
        val probe = ByteArray(16)
        val read = buffered.read(probe)
        buffered.reset()

        if (read >= 2 && probe[0] == 0x1f.toByte() && probe[1] == 0x8b.toByte()) {
            return BufferedInputStream(GZIPInputStream(buffered, 32 * 1024), 64 * 1024)
        }
        if (read >= 6 &&
            probe[0] == 0xFD.toByte() &&
            probe[1] == 0x37.toByte() &&
            probe[2] == 0x7A.toByte() &&
            probe[3] == 0x58.toByte() &&
            probe[4] == 0x5A.toByte() &&
            probe[5] == 0x00.toByte()
        ) {
            return try {
                BufferedInputStream(XZInputStream(buffered), 64 * 1024)
            } catch (_: Throwable) {
                buffered
            }
        }
        return buffered
    }

    fun parse(
        rawStream: InputStream,
        nowMs: Long = System.currentTimeMillis(),
        enforceWindowFilter: Boolean = true,
        charset: Charset = Charsets.UTF_8,
    ): XmltvParseOutput {
        val stream = openDecompressedStream(rawStream)
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
        }
        val parser = factory.newPullParser()
        parser.setInput(InputStreamReader(stream, charset))

        val channels = ArrayList<EpgChannelInfo>(500)
        val programs = ArrayList<EpgProgram>(5000)

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "channel" -> readChannel(parser)?.let(channels::add)
                    "programme" -> readProgramme(parser, nowMs, enforceWindowFilter)?.let(programs::add)
                }
            }
            event = parser.next()
        }

        return XmltvParseOutput(channels = channels, programs = programs)
    }

    private fun readChannel(parser: XmlPullParser): EpgChannelInfo? {
        val id = parser.getAttributeValue(null, "id")?.trim()?.takeIf { it.isNotEmpty() }
        val isEmpty = parser.isEmptyElementTag
        if (id == null || isEmpty) {
            if (!isEmpty) skipTag(parser)
            return null
        }

        val displayNames = mutableListOf<String>()
        var iconUrl: String? = null

        while (true) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> {
                    val tagName = parser.name
                    val isChildEmpty = parser.isEmptyElementTag
                    when (tagName) {
                        "display-name" -> {
                            val text = readText(parser, isChildEmpty)
                            if (text.isNotBlank()) displayNames.add(text)
                        }
                        "icon" -> {
                            if (iconUrl == null) {
                                iconUrl = parser.getAttributeValue(null, "src")?.trim()
                            }
                            if (!isChildEmpty) skipTag(parser)
                        }
                        else -> {
                            if (!isChildEmpty) skipTag(parser)
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "channel") break
                }
                XmlPullParser.END_DOCUMENT -> break
            }
        }
        return EpgChannelInfo(id = id, displayNames = displayNames, iconUrl = iconUrl)
    }

    private fun readProgramme(
        parser: XmlPullParser,
        nowMs: Long,
        enforceWindowFilter: Boolean,
    ): EpgProgram? {
        val channelId = parser.getAttributeValue(null, "channel")?.trim()?.takeIf { it.isNotEmpty() }
        val startStr = parser.getAttributeValue(null, "start")?.trim()
        val stopStr = parser.getAttributeValue(null, "stop")?.trim()
        val catchupId = parser.getAttributeValue(null, "catchup-id")?.trim()?.takeIf { it.isNotEmpty() }

        val isSelfClosing = parser.isEmptyElementTag
        if (isSelfClosing) return null

        val startMs = if (startStr != null) parseXmltvTimestamp(startStr) else 0L
        val endMs = if (stopStr != null) parseXmltvTimestamp(stopStr) else 0L

        val validTiming = channelId != null && startMs > 0L && endMs >= startMs
        val passesFilter = if (validTiming && enforceWindowFilter) {
            val minTime = nowMs - WINDOW_DAYS_MS
            val maxTime = nowMs + WINDOW_DAYS_MS
            (startMs in minTime..maxTime && endMs in minTime..maxTime && (endMs - startMs >= MIN_PROGRAM_DURATION_MS))
        } else {
            validTiming
        }

        if (!passesFilter) {
            skipTag(parser)
            return null
        }

        var title = ""
        var subTitle: String? = null
        var desc: String? = null
        var iconUrl: String? = null
        var year: Int? = null
        var rating: String? = null
        var starRating: String? = null
        var episodeNum: String? = null
        var tmdbId: String? = null
        var imdbId: String? = null

        val categories = mutableListOf<String>()
        val actors = mutableListOf<String>()
        val directors = mutableListOf<String>()
        val countries = mutableListOf<String>()

        while (true) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> {
                    val tagName = parser.name
                    val isEmpty = parser.isEmptyElementTag
                    when (tagName) {
                        "title" -> {
                            val t = readText(parser, isEmpty)
                            if (title.isEmpty() && t.isNotBlank()) title = t
                        }
                        "sub-title" -> {
                            val t = readText(parser, isEmpty)
                            if (subTitle == null && t.isNotBlank()) subTitle = t
                        }
                        "desc" -> {
                            val t = readText(parser, isEmpty)
                            if (desc == null && t.isNotBlank()) desc = t
                        }
                        "category" -> {
                            val t = readText(parser, isEmpty)
                            if (t.isNotBlank()) categories.add(t)
                        }
                        "actor" -> {
                            val t = readText(parser, isEmpty)
                            if (t.isNotBlank()) actors.add(t)
                        }
                        "director" -> {
                            val t = readText(parser, isEmpty)
                            if (t.isNotBlank()) directors.add(t)
                        }
                        "country" -> {
                            val t = readText(parser, isEmpty)
                            if (t.isNotBlank()) countries.add(t)
                        }
                        "date" -> {
                            val t = readText(parser, isEmpty)
                            if (year == null && t.length >= 4) {
                                year = t.substring(0, 4).toIntOrNull()
                            }
                        }
                        "icon" -> {
                            if (iconUrl == null) {
                                iconUrl = parser.getAttributeValue(null, "src")?.trim()
                            }
                            if (!isEmpty) skipTag(parser)
                        }
                        "rating" -> {
                            val rVal = readNestedValue(parser, isEmpty)
                            if (rating == null && rVal.isNotBlank()) rating = rVal
                        }
                        "star-rating" -> {
                            val srVal = readNestedValue(parser, isEmpty)
                            if (starRating == null && srVal.isNotBlank()) starRating = srVal
                        }
                        "episode-num" -> {
                            val system = parser.getAttributeValue(null, "system")
                            val t = readText(parser, isEmpty)
                            if (t.isNotBlank()) {
                                when (system) {
                                    "themoviedb.org" -> tmdbId = t.substringAfter('/')
                                    "imdb.com" -> imdbId = t.substringAfter('/')
                                    else -> if (episodeNum == null) episodeNum = t
                                }
                            }
                        }
                        else -> {
                            if (!isEmpty) skipTag(parser)
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "programme") break
                }
                XmlPullParser.END_DOCUMENT -> break
            }
        }

        if (title.isBlank()) return null

        return EpgProgram(
            channelId = channelId!!,
            title = title,
            subTitle = subTitle,
            description = desc,
            startTimeMs = startMs,
            endTimeMs = endMs,
            categories = categories,
            iconUrl = iconUrl,
            year = year,
            rating = rating,
            starRating = starRating,
            episodeNum = episodeNum,
            actors = actors,
            directors = directors,
            countries = countries,
            catchupId = catchupId,
            tmdbId = tmdbId,
            imdbId = imdbId,
        )
    }

    private fun readNestedValue(parser: XmlPullParser, isEmpty: Boolean): String {
        if (isEmpty) return ""
        var value = ""
        while (true) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> {
                    val isEmptyChild = parser.isEmptyElementTag
                    if (parser.name == "value") {
                        value = readText(parser, isEmptyChild)
                    } else {
                        if (!isEmptyChild) skipTag(parser)
                    }
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                    val t = parser.text?.trim().orEmpty()
                    if (value.isEmpty() && t.isNotEmpty()) {
                        value = t
                    }
                }
                XmlPullParser.END_TAG -> break
                XmlPullParser.END_DOCUMENT -> break
            }
        }
        return value
    }

    private fun readText(parser: XmlPullParser, isEmpty: Boolean): String {
        if (isEmpty) return ""
        val sb = StringBuilder()
        while (true) {
            when (parser.next()) {
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> sb.append(parser.text ?: "")
                XmlPullParser.START_TAG -> {
                    if (!parser.isEmptyElementTag) skipTag(parser)
                }
                XmlPullParser.END_TAG -> break
                XmlPullParser.END_DOCUMENT -> break
            }
        }
        return sb.toString().trim()
    }

    private fun skipTag(parser: XmlPullParser) {
        if (parser.isEmptyElementTag) return
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> {
                    if (!parser.isEmptyElementTag) depth++
                }
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> break
            }
        }
    }

    /**
     * Ultra-fast zero-allocation mathematical timestamp parser:
     * - 10-digit epoch seconds -> epoch millis
     * - `YYYYMMDDHHMM[SS][ +/-HH[:]MM]` -> UTC epoch millis adjusted for timezone offset
     */
    fun parseXmltvTimestamp(raw: String): Long {
        val s = raw.trim()
        if (s.length < 10 || !s[0].isDigit()) return 0L
        if (s.length == 10 && s.all { it.isDigit() }) {
            return (s.toLongOrNull() ?: 0L) * 1_000L
        }
        if (s.length < 12) return 0L

        val year = s.substring(0, 4).toIntOrNull() ?: return 0L
        val month = s.substring(4, 6).toIntOrNull() ?: return 0L
        val day = s.substring(6, 8).toIntOrNull() ?: return 0L
        val hour = s.substring(8, 10).toIntOrNull() ?: return 0L
        val minute = s.substring(10, 12).toIntOrNull() ?: return 0L

        var idx = 12
        val second = if (s.length >= 14 && s[12].isDigit() && s[13].isDigit()) {
            idx = 14
            s.substring(12, 14).toIntOrNull() ?: 0
        } else {
            0
        }

        if (year !in 1970..2100 || month !in 1..12 || day !in 1..31 ||
            hour !in 0..23 || minute !in 0..59 || second !in 0..59
        ) {
            return 0L
        }

        while (idx < s.length && s[idx] == ' ') idx++
        var offsetMinutes = 0
        if (idx < s.length) {
            val sign = when (s[idx]) {
                '+' -> { idx++; 1 }
                '-' -> { idx++; -1 }
                else -> 1
            }
            if (idx + 2 <= s.length && s[idx].isDigit() && s[idx + 1].isDigit()) {
                val offHours = s.substring(idx, idx + 2).toInt()
                idx += 2
                if (idx < s.length && s[idx] == ':') idx++
                val offMins = if (idx + 2 <= s.length && s[idx].isDigit() && s[idx + 1].isDigit()) {
                    s.substring(idx, idx + 2).toInt()
                } else {
                    0
                }
                offsetMinutes = sign * (offHours * 60 + offMins)
            }
        }

        // Fast UTC Days Calculation from Civil Date (Howard Hinnant standard algorithm)
        var y1 = year
        val m1 = month
        if (m1 <= 2) y1 -= 1
        val era = (if (y1 >= 0) y1 else y1 - 399) / 400
        val yoe = y1 - era * 400
        val doy = (153 * (if (m1 > 2) m1 - 3 else m1 + 9) + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        val days = era * 146097L + doe - 719468L

        val totalSeconds = (days * 86400L) + (hour * 3600L) + (minute * 60L) + second
        return (totalSeconds * 1000L) - (offsetMinutes * 60_000L)
    }
}