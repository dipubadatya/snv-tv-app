package com.snv.ottplayer

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import com.snv.ottplayer.data.parser.M3uParser
import com.snv.ottplayer.data.parser.XmltvEpgParser
import com.snv.ottplayer.data.remote.RemotePlaylistConfigLoader
import com.snv.ottplayer.data.remote.RemotePlaylistConfigParser
import com.snv.ottplayer.data.remote.StalkerPortalClient
import com.snv.ottplayer.data.remote.XtreamApiClient
import com.snv.ottplayer.domain.model.CatchupType
import com.snv.ottplayer.domain.model.DrmScheme
import com.snv.ottplayer.domain.model.ManagedPlaylistConstants
import com.snv.ottplayer.domain.model.MediaKind
import com.snv.ottplayer.domain.model.PlaylistProvider
import com.snv.ottplayer.domain.model.ProviderType
import com.snv.ottplayer.domain.model.StreamFormat
import com.snv.ottplayer.player.codec.AudioDelayProcessor
import com.snv.ottplayer.player.config.BufferTiers
import com.snv.ottplayer.player.network.NetworkClients
import com.snv.ottplayer.player.network.StreamHeaderParser
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPOutputStream

class EngineAndParsersTest {

    @Test
    fun `buffer tiers match exact decompiled values and heap budget clamping`() {
        assertEquals(listOf(15_000, 30_000, 60_000, 250_000, 1_500), BufferTiers.MIN_MAX_BUFFER_MS.toList())
        assertEquals(listOf(1_250, 5_000, 10_000, 45_000, 1_000), BufferTiers.PLAYBACK_REBUFFER_MS.toList())

        val t2 = BufferTiers.getSpec(2)
        assertEquals(60_000, t2.minBufferMs)
        assertEquals(60_000, t2.maxBufferMs)
        assertEquals(10_000, t2.bufferForPlaybackMs)
        assertEquals(10_000, t2.bufferForPlaybackAfterRebufferMs)

        // VOD override takes precedence when >= 0
        assertEquals(3, BufferTiers.resolveTierIndex(MediaKind.VOD, liveTierIndex = 0, vodTierIndex = 3))
        assertEquals(0, BufferTiers.resolveTierIndex(MediaKind.LIVE, liveTierIndex = 0, vodTierIndex = 3))

        // Bitrate cap: max(1500, min(tierMs, bitrate * 8000 / 8_000_000))
        assertEquals(4_000L, BufferTiers.computeBitrateCappedBufferMs(0, 4_000_000L))
        assertEquals(15_000L, BufferTiers.computeBitrateCappedBufferMs(0, 50_000_000L))
        assertEquals(1_500L, BufferTiers.computeBitrateCappedBufferMs(0, 500_000L))

        // Heap budget: 8 GiB RAM, 512 MiB largeHeap -> min(512/3=170.6MiB, 512MiB) -> clamped to 144 MiB (150_994_944)
        val normalBudget = BufferTiers.computeHeapBufferBudgetBytes(
            totalMemBytes = 8L * 1024L * 1024L * 1024L,
            largeMemoryClassMb = 512,
            isLowRamDevice = false,
        )
        assertEquals(150_994_944, normalBudget)

        val lowRamBudget = BufferTiers.computeHeapBufferBudgetBytes(
            totalMemBytes = 8L * 1024L * 1024L * 1024L,
            largeMemoryClassMb = 512,
            isLowRamDevice = true,
        )
        assertEquals(150_994_944 / 2, lowRamBudget)
    }

    @Test
    fun `pipe syntax header parser extracts User-Agent, Referer, Origin, Cookie, Basic Auth`() {
        val raw = "https://user:pass@cdn.example.com/live/ch1.m3u8|User-Agent=CustomPlayer%2F2.0&Referer=https%3A%2F%2Fref.tv&orig=https://origin.tv&http-h=%7B%22X-Token%22%3A%22abc123%22%7D&postdata=%7B%22hello%22%3A1%7D"
        val parsed = StreamHeaderParser.parse(raw)

        assertEquals("https://user:pass@cdn.example.com/live/ch1.m3u8", parsed.cleanUrl)
        assertEquals("CustomPlayer/2.0", parsed.userAgent)
        assertEquals("https://ref.tv", parsed.referer)
        assertEquals("https://origin.tv", parsed.origin)
        assertEquals("abc123", parsed.headers["X-Token"])
        assertEquals("Basic dXNlcjpwYXNz", parsed.headers["Authorization"])
        assertEquals("application/json", parsed.postContentType)
    }

    @Test
    fun `m3u parser handles BOM, attributes, EXTGRP, EXTVLCOPT, KODIPROP, and includes`() = runTest {
        val childPlaylist = """
            #EXTM3U
            #EXTINF:-1 tvg-id="child1",Child Channel
            https://cdn.example.com/child.ts
        """.trimIndent()

        val rootPlaylist = "\uFEFF" + """
            #EXTM3U url-tvg="https://epg.example.com/guide.xml.gz" tvg-shift="2.5"
            #EXTINF:-1 tvg-id="sports.1" tvg-chno="101" catchup="flussonic" catchup-days="7" catchup-source="https://catchup.tv/{utc}",[color yellow]Sports, HD[/color]
            #EXTGRP:Sports;HD Feeds
            #EXTVLCOPT:http-user-agent=VlcCustom/3.0
            #EXTVLCOPT:http-referrer=https://sports.ref/
            #KODIPROP:inputstream.adaptive.license_type=com.widevine.alpha
            #KODIPROP:inputstream.adaptive.license_key=https://lic.drm.tv/wv|X-Api-Key=secret
            #KODIPROP:inputstream.adaptive.manifest_type=mpd
            https://cdn.example.com/sports/manifest.mpd

            #EXTINF:-1 type="playlist",Included List
            https://cdn.example.com/sub.m3u8
        """.trimIndent()

        val parser = M3uParser { url, _ ->
            if (url == "https://cdn.example.com/sub.m3u8") childPlaylist else null
        }

        val result = parser.parseRecursive(rootPlaylist, providerId = "prov1")
        assertEquals(listOf("https://epg.example.com/guide.xml.gz"), result.epgUrls)
        assertEquals(2, result.channels.size)

        val ch = result.channels[0]
        assertEquals("Sports, HD", ch.name)
        assertEquals("sports.1", ch.tvgId)
        assertEquals(101, ch.number)
        assertEquals(2.5, ch.tvgShiftHours, 0.001)
        assertEquals("Sports", ch.categoryName)
        assertEquals("VlcCustom/3.0", ch.userAgent)
        assertEquals("https://sports.ref/", ch.referer)
        assertEquals(StreamFormat.DASH, ch.streamFormat)
        assertEquals(CatchupType.FLUSSONIC, ch.catchup.type)
        assertEquals(7, ch.catchup.days)
        assertNotNull(ch.drmConfig)
        assertEquals(DrmScheme.WIDEVINE, ch.drmConfig?.scheme)
        assertEquals("https://lic.drm.tv/wv", ch.drmConfig?.licenseUrlOrKey)
        assertEquals("secret", ch.drmConfig?.licenseHeaders?.get("X-Api-Key"))

        assertEquals("Child Channel", result.channels[1].name)
    }

    @Test
    fun `xmltv parser handles gzip compression, Ljn1 timestamps, and filters invalid durations`() {
        val parser = XmltvEpgParser()

        // Timestamp tests: epoch & timezone
        assertEquals(1_700_000_000_000L, parser.parseXmltvTimestamp("1700000000"))
        val utcNoOffset = parser.parseXmltvTimestamp("20261204120000 +0000")
        val utcPlusTwo = parser.parseXmltvTimestamp("20261204140000 +02:00")
        assertEquals(utcNoOffset, utcPlusTwo)

        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <channel id="ch.one"><display-name>Channel One</display-name></channel>
              <programme start="20261204100000 +0000" stop="20261204113000 +0000" channel="ch.one" catchup-id="c99">
                <title>Morning News</title>
                <sub-title>Daily Briefing</sub-title>
                <desc>Live coverage</desc>
                <category>News</category>
                <date>2026</date>
                <episode-num system="themoviedb.org">movie/550</episode-num>
              </programme>
              <programme start="20261204120000 +0000" stop="20261204120030 +0000" channel="ch.one">
                <title>Too Short Bumper</title>
              </programme>
            </tv>
        """.trimIndent()

        val gzBytes = ByteArrayOutputStream().use { bos ->
            GZIPOutputStream(bos).use { it.write(xml.toByteArray(Charsets.UTF_8)) }
            bos.toByteArray()
        }

        val nowMs = parser.parseXmltvTimestamp("20261204103000 +0000")
        val output = parser.parse(gzBytes.inputStream(), nowMs = nowMs, enforceWindowFilter = true)

        assertEquals(1, output.channels.size)
        assertEquals(1, output.programs.size) // bumper (<59s) filtered out!
        val prog = output.programs.first()
        assertEquals("Morning News", prog.title)
        assertEquals("Daily Briefing", prog.subTitle)
        assertEquals("c99", prog.catchupId)
        assertEquals("550", prog.tmdbId)
        assertEquals(2026, prog.year)
        assertTrue(prog.isLiveAt(nowMs))
    }

    @Test
    fun `xtream and stalker URL builders and MAG generators match extracted conventions`() {
        val client = OkHttpClient()
        val xtream = XtreamApiClient(client)
        assertEquals(
            "http://iptv.example.com:8080/get.php?username=alice&password=secret&type=m3u_plus&output=ts",
            xtream.buildM3uPlusUrl("iptv.example.com:8080/", "alice", "secret"),
        )
        assertEquals(
            "http://iptv.example.com:8080/xmltv.php?username=alice&password=secret",
            xtream.buildXmltvUrl("http://iptv.example.com:8080", "alice", "secret"),
        )
        assertEquals(
            "http://iptv.example.com:8080/player_api.php?username=alice&password=secret&action=get_live_streams",
            xtream.buildPlayerApiUrl("http://iptv.example.com:8080", "alice", "secret", "get_live_streams"),
        )

        val stalker = StalkerPortalClient(client)
        val mac = stalker.generateMagMac("device-seed-1")
        assertTrue(mac.startsWith("00:1A:79:"))
        assertEquals(17, mac.length)
        assertEquals(13, stalker.serialFromMac(mac).length)
        assertEquals(
            "http://portal.tv/stalker_portal/server/load.php",
            stalker.resolvePortalEndpoint("portal.tv/stalker_portal/c/"),
        )
        assertEquals(
            "http://portal.tv/portal.php",
            stalker.resolvePortalEndpoint("http://portal.tv/c/"),
        )
    }

    @Test
    fun `audio delay processor amplifies 16bit pcm cleanly at 200 and 300 boost without overflow`() {
        val processor = AudioDelayProcessor()
        processor.configure(AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        fun processSamples(quietSample: Short, loudSample: Short, boostPct: Int): Pair<Short, Short> {
            processor.boostPercent = boostPct
            val input = ByteBuffer.allocateDirect(4).order(ByteOrder.LITTLE_ENDIAN)
            input.putShort(quietSample)
            input.putShort(loudSample)
            input.flip()
            processor.queueInput(input)
            val out = processor.output.order(ByteOrder.LITTLE_ENDIAN)
            return out.getShort() to out.getShort()
        }

        val (q100, l100) = processSamples(2_000, 20_000, 100)
        assertEquals(2_000.toShort(), q100)
        assertEquals(20_000.toShort(), l100)

        val (q200, _) = processSamples(2_000, 20_000, 200)
        assertTrue("200% boost should exceed 2x quiet gain", q200 > 4_500)

        val (q300, l300) = processSamples(2_000, 25_000, 300)
        assertTrue("300% boost should amplify quiet samples > 3x", q300 >= 6_800)
        assertTrue("300% soft limiter must prevent negative overflow", l300 in 28_000..32_767)
    }

    @Test
    fun `remote playlist config filters disabled entries, sorts ascending by order, and supports 100 plus items`() {
        val rawJson = """
            {
              "playlists": [
                { "id": "s3", "name": "Renamed Server 3", "url": "https://cdn.example.com/s3.m3u", "enabled": true, "order": 10 },
                { "id": "s2", "name": "Disabled Server", "url": "https://cdn.example.com/s2.m3u", "enabled": false, "order": 1 },
                { "id": "s1", "name": "Sports First", "url": "https://cdn.example.com/new-s1.m3u", "enabled": true, "order": 2 },
                { "id": "bad", "name": "No URL", "url": "", "enabled": true, "order": 0 }
              ]
            }
        """.trimIndent()

        val active = RemotePlaylistConfigParser.parseActivePlaylists(rawJson)
        assertEquals(listOf("s1", "s3"), active.map { it.id })
        assertEquals(listOf("Sports First", "Renamed Server 3"), active.map { it.name })
        assertEquals("https://cdn.example.com/new-s1.m3u", active.first().url)

        // Verify unlimited capacity (120 playlists) in descending JSON order gets sorted strictly ascending
        val manyEntries = (120 downTo 1).joinToString(",") { i ->
            """{"id":"srv_$i","name":"Server $i","url":"https://example.com/$i.m3u","enabled":true,"order":$i}"""
        }
        val bulkParsed = RemotePlaylistConfigParser.parseActivePlaylists("""{"playlists":[$manyEntries]}""")
        assertEquals(120, bulkParsed.size)
        assertEquals("srv_1", bulkParsed.first().id)
        assertEquals(120, bulkParsed.last().order)
    }

    @Test
    fun `remote app update config handles missing fields, version comparison rules, and force update`() {
        // Missing app_update or blank download_url -> silently returns null
        val noUpdateJson = """{"playlists":[{"id":"s1","name":"One","url":"https://example.com/1.m3u","enabled":true,"order":1}]}"""
        assertNull(RemotePlaylistConfigParser.parseConfig(noUpdateJson).appUpdate)

        val emptyUrlJson = """
            {
              "app_update": { "latest_version_code": 5, "download_url": "", "title": "Update", "notes": "Fixes", "force_update": false },
              "playlists": []
            }
        """.trimIndent()
        assertNull(RemotePlaylistConfigParser.parseConfig(emptyUrlJson).appUpdate)

        // Valid app_update -> version compare > vs <= installed
        val validUpdateJson = """
            {
              "app_update": {
                "latest_version_code": 2,
                "download_url": "https://cdn.example.com/snv-tv-v2.apk",
                "title": "New Version Available",
                "notes": "Faster channel switching.",
                "force_update": true
              },
              "playlists": []
            }
        """.trimIndent()
        val parsed = RemotePlaylistConfigParser.parseConfig(validUpdateJson)
        val info = parsed.appUpdate
        assertNotNull(info)
        info!!
        assertTrue(info.shouldPromptForVersion(installedVersionCode = 1))
        assertFalse(info.shouldPromptForVersion(installedVersionCode = 2))
        assertFalse(info.shouldPromptForVersion(installedVersionCode = 3))
        assertTrue(info.forceUpdate)
        assertEquals("New Version Available", info.title)
    }

    @Test
    fun `custom user playlists are editable while remote managed default servers stay protected`() {
        val defaultServer = PlaylistProvider(
            id = "s1",
            name = "Default Server 1",
            type = ProviderType.M3U_URL,
            url = "https://default.example.com/s1.m3u",
            createdAtMs = ManagedPlaylistConstants.ORDER_BASE_MS + 1L,
        )
        assertTrue(defaultServer.isRemoteManaged())

        val userM3u = PlaylistProvider(
            id = "custom_1",
            name = "My Family M3U",
            type = ProviderType.M3U_URL,
            url = "https://my.example.com/list.m3u",
            createdAtMs = System.currentTimeMillis(),
        )
        val userXtream = PlaylistProvider(
            id = "custom_2",
            name = "My Xtream",
            type = ProviderType.XTREAM_CODES,
            url = "http://panel.example.com:8080",
            username = "u1",
            password = "p1",
            createdAtMs = 1_650_000_000_000L,
        )
        assertFalse(userM3u.isRemoteManaged())
        assertFalse(userXtream.isRemoteManaged())
    }

    @Test
    fun `premium code filters free vs all servers in order and detects code rotation`() {
        val rawConfig = """
            {
              "premium_code": "SNV2025PRO",
              "playlists": [
                { "id": "s2", "name": "Server 2 (Ultra)", "url": "https://cdn.example.com/s2.m3u", "enabled": true, "order": 2, "type": "premium" },
                { "id": "f2", "name": "Free TV+", "url": "https://cdn.example.com/f2.m3u", "enabled": true, "order": 8, "type": "free" },
                { "id": "s1", "name": "Server 1 (Premium)", "url": "https://cdn.example.com/s1.m3u", "enabled": true, "order": 1, "type": "premium" },
                { "id": "s3", "name": "Server 3", "url": "https://cdn.example.com/s3.m3u", "enabled": true, "order": 3, "type": "premium" },
                { "id": "s4", "name": "Server 4", "url": "https://cdn.example.com/s4.m3u", "enabled": true, "order": 4, "type": "premium" },
                { "id": "s5", "name": "Server 5", "url": "https://cdn.example.com/s5.m3u", "enabled": true, "order": 5, "type": "premium" },
                { "id": "s6", "name": "Server 6", "url": "https://cdn.example.com/s6.m3u", "enabled": true, "order": 6, "type": "premium" },
                { "id": "f1", "name": "Free TV", "url": "https://cdn.example.com/f1.m3u", "enabled": true, "order": 7, "type": "free" }
              ]
            }
        """.trimIndent()

        val parsed = RemotePlaylistConfigParser.parseConfig(rawConfig)
        assertEquals("SNV2025PRO", parsed.premiumCode)
        assertEquals(8, parsed.playlists.size)

        // Default locked view -> ONLY type == "free" servers sorted ascending by order
        val freeOnly = parsed.playlists.filter { !it.isPremium }
        assertEquals(listOf("f1", "f2"), freeOnly.map { it.id })
        assertEquals(listOf("Free TV", "Free TV+"), freeOnly.map { it.name })

        // Unlocked view -> ALL 8 servers strictly sorted ascending by order
        assertEquals(listOf("s1", "s2", "s3", "s4", "s5", "s6", "f1", "f2"), parsed.playlists.map { it.id })

        // Case-insensitive match & hash invalidation on code change
        assertEquals(
            RemotePlaylistConfigLoader.hashPremiumCode("snv2025pro"),
            RemotePlaylistConfigLoader.hashPremiumCode("SNV2025PRO"),
        )
        assertFalse(
            RemotePlaylistConfigLoader.hashPremiumCode("SNV2025PRO") ==
                RemotePlaylistConfigLoader.hashPremiumCode("SNV2026PRO"),
        )
    }

    @Test
    fun `streaming http client sets playtv user agent, 15s timeouts, and cross-protocol redirects`() {
        val clients = NetworkClients()
        assertEquals(
            "plaYtv/7.1.3 (Linux; Android 11; Build/RP1A.200720.011) ExoPlayerLib/2.18.7",
            clients.defaultUserAgent(),
        )

        val base = clients.buildBaseClient()
        val streaming = clients.buildStreamingClient(base)
        assertEquals(15_000, streaming.connectTimeoutMillis)
        assertEquals(15_000, streaming.readTimeoutMillis)
        assertTrue(streaming.followRedirects)
        assertTrue(streaming.followSslRedirects)

        val httpPipe = StreamHeaderParser.parse("http://live.example.com/stream.m3u8|User-Agent=Custom/1.0")
        assertEquals("http://live.example.com/stream.m3u8", httpPipe.cleanUrl)
        val httpsPipe = StreamHeaderParser.parse("https://live.example.com/master.m3u8|Referer=https://ref.example.com")
        assertEquals("https://live.example.com/master.m3u8", httpsPipe.cleanUrl)
    }
}
