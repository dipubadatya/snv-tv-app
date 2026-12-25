
package com.snv.ottplayer

import com.snv.ottplayer.data.filter.IndianChannelProcessor
import com.snv.ottplayer.data.parser.EpgChannelMatcher
import com.snv.ottplayer.domain.model.Channel
import com.snv.ottplayer.domain.model.ManagedPlaylistConstants
import com.snv.ottplayer.domain.model.PlayerConfig
import com.snv.ottplayer.domain.model.PlaylistProvider
import com.snv.ottplayer.domain.model.ProviderType
import com.snv.ottplayer.player.config.DeviceCapabilityDetector
import com.snv.ottplayer.player.config.DeviceTier
import com.snv.ottplayer.player.config.NetworkSpeedClass
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IndianFilterAndDeviceAdaptTest {

    @Test
    fun `device capability classifier adapts low-end phone, high-end phone, tablet, and TV`() {
        val lowEnd = DeviceCapabilityDetector.classify(
            isTv = false,
            isTablet = false,
            isLowRamFlag = true,
            totalRamMb = 2048L,
            cpuCores = 4,
            supportsHardwareH264 = true,
            supportsHardwareHevc = false,
            networkSpeed = NetworkSpeedClass.SLOW_CELLULAR,
        )
        assertEquals(DeviceTier.LOW_END_PHONE, lowEnd.tier)
        assertTrue(lowEnd.isLowRam)
        assertEquals(720, lowEnd.maxRecommendedVideoHeight)
        assertTrue(lowEnd.recommendedVlcCachingMs in 1500..2500)
        assertEquals(2500, lowEnd.recommendedVlcCachingMs)
        assertTrue(lowEnd.recommendedInitialBitrateBps <= 1_000_000L)

        val tv = DeviceCapabilityDetector.classify(
            isTv = true,
            isTablet = false,
            isLowRamFlag = false,
            totalRamMb = 4096L,
            cpuCores = 4,
            supportsHardwareH264 = true,
            supportsHardwareHevc = true,
            networkSpeed = NetworkSpeedClass.WIFI_ETHERNET,
        )
        assertEquals(DeviceTier.TV, tv.tier)
        assertTrue(tv.isTv)
        assertEquals(1500, tv.recommendedVlcCachingMs)
        assertEquals(2160, tv.maxRecommendedVideoHeight)
    }

    @Test
    fun `indian geo filter blocks UK, USA, Pakistan, Bangladesh and keeps Indian channels`() = runTest {
        val mixed = listOf(
            ch("BBC One UK", "https://cdn.live/bbc.m3u8", country = "UK", id = "BBC1.uk"),
            ch("ARY News", "https://cdn.live/ary.m3u8", country = "PK", id = "ARYNews.pk"),
            ch("Geo TV", "https://cdn.live/geo.m3u8", group = "Pakistan"),
            ch("CNN US", "https://cdn.live/cnn.m3u8", country = "US", id = "CNN.us"),
            ch("Somoy TV", "https://cdn.live/somoy.m3u8", group = "Bangladesh", id = "Somoy.bd"),
            ch("OTV [Offline]", "https://cdn.live/otv_dead.m3u8", country = "IN"),
            ch("OTV", "https://cdn.live/otv.m3u8", country = "IN", group = "Odia"),
            ch("Aaj Tak HD", "https://cdn.live/aajtak.m3u8", country = "IN", group = "News"),
            ch("Star Sports 1", "https://cdn.live/starsports.m3u8", country = "IN", group = "Sports"),
            ch("Sun TV", "https://cdn.live/suntv.m3u8", group = "Tamil"),
            ch("Asianet", "https://cdn.live/asianet.m3u8", group = "Malayalam"),
            ch("ETV Telugu", "https://cdn.live/etv.m3u8", group = "Telugu"),
            ch("Udaya TV", "https://cdn.live/udaya.m3u8", group = "Kannada"),
            ch("Star Jalsha", "https://cdn.live/jalsha.m3u8", group = "Bengali"),
            ch("Pogo", "https://cdn.live/pogo.m3u8", country = "IN", group = "Kids"),
            ch("Aastha TV", "https://cdn.live/aastha.m3u8", country = "IN"),
            ch("9XM", "https://cdn.live/9xm.m3u8", country = "IN"),
            ch("Zee Cinema", "https://cdn.live/zeecinema.m3u8", country = "IN"),
            ch("History TV18", "https://cdn.live/history.m3u8", country = "IN"),
        )

        val filtered = IndianChannelProcessor.processCatalog(
            rawChannels = mixed,
            networkClients = null,
            probeLinks = false,
            strictIndianOnly = true,
        )

        val names = filtered.map { it.name }.toSet()
        assertFalse("BBC One UK" in names)
        assertFalse("ARY News" in names)
        assertFalse("Geo TV" in names)
        assertFalse("CNN US" in names)
        assertFalse("Somoy TV" in names)
        assertFalse("OTV [Offline]" in names)

        assertEquals(13, filtered.size)

        val byName = filtered.associateBy { it.name }
        assertEquals("Odia", byName["OTV"]?.language)
        assertEquals("News", byName["OTV"]?.genre)
        assertEquals("Hindi", byName["Aaj Tak HD"]?.language)
        assertEquals("News", byName["Aaj Tak HD"]?.genre)
        assertTrue(byName["Aaj Tak HD"]?.isHd == true)
        assertEquals("Sports", byName["Star Sports 1"]?.genre)
        assertEquals("Tamil", byName["Sun TV"]?.language)
        assertEquals("Malayalam", byName["Asianet"]?.language)
        assertEquals("Telugu", byName["ETV Telugu"]?.language)
        assertEquals("Kannada", byName["Udaya TV"]?.language)
        assertEquals("Bengali", byName["Star Jalsha"]?.language)
        assertEquals("Kids", byName["Pogo"]?.genre)
        assertEquals("Devotional", byName["Aastha TV"]?.genre)
        assertEquals("Music", byName["9XM"]?.genre)
        assertEquals("Movies", byName["Zee Cinema"]?.genre)
        assertEquals("Infotainment", byName["History TV18"]?.genre)
    }

    @Test
    fun `epg channel matcher includes fallback sources and matches JioTV aliases`() {
        assertEquals(
            listOf(
                "https://mitthu786.github.io/tvepg/epg.xml.gz",
                "https://mitthu786.github.io/tvepg/jiotv/epg.xml.gz",
                "https://raw.githubusercontent.com/mitthu786/tvepg/main/epg.xml.gz",
                "https://iptv-org.github.io/epg/guides/in.xml.gz",
            ),
            EpgChannelMatcher.DEFAULT_EPG_SOURCES,
        )

        val aliases = mapOf(
            "aajtak" to "143",
            "otv" to "892",
        )
        val aajTak = ch("Aaj Tak HD", "https://cdn.live/aajtak.m3u8", id = "AajTak.in")
        val otv = ch("OTV", "https://cdn.live/otv.m3u8", id = "OTV.in")

        assertEquals("143", EpgChannelMatcher.resolveEpgChannelId(aajTak, aliases))
        assertEquals("892", EpgChannelMatcher.resolveEpgChannelId(otv, aliases))
    }

    @Test
    fun `language classification keeps Odia and Telugu strict without JioTV or substring leakage and defaults audio to Hindi`() = runTest {
        val sample = listOf(
            // Must NOT match Odia even though "@jiotv" contains substring "otv"
            ch("Colors HD", "https://cdn.live/colors.m3u8", group = "JioTV Hindi", country = "IN", id = "ColorsHD.in@jiotv"),
            // Must NOT match Telugu even though "Hindi News" contains substring "i news"
            ch("Hindi News 24", "https://cdn.live/hnews.m3u8", group = "Hindi News", country = "IN", id = "HindiNews@jiotv"),
            // Must match Tamil, NOT Odia despite "news7"
            ch("News7 Tamil", "https://cdn.live/news7ta.m3u8", group = "Tamil News", country = "IN", id = "News7Tamil@jiotv"),
            // True Odia channels
            ch("Tarang TV", "https://cdn.live/tarang.m3u8", group = "JioTV Entertainment", country = "IN", id = "Tarang@jiotv"),
            ch("Prameya News7", "https://cdn.live/prameya.m3u8", group = "JioTV News", country = "IN", id = "Prameya@jiotv"),
            // True Telugu channel
            ch("Gemini TV", "https://cdn.live/gemini.m3u8", group = "JioTV Entertainment", country = "IN", id = "Gemini@jiotv"),
        )

        val processed = IndianChannelProcessor.processCatalog(
            rawChannels = sample,
            networkClients = null,
            probeLinks = false,
            strictIndianOnly = true,
        ).associateBy { it.name }

        assertEquals("Hindi", processed["Colors HD"]?.language)
        assertEquals("Hindi", processed["Hindi News 24"]?.language)
        assertEquals("Tamil", processed["News7 Tamil"]?.language)
        assertEquals("Odia", processed["Tarang TV"]?.language)
        assertEquals("Odia", processed["Prameya News7"]?.language)
        assertEquals("Telugu", processed["Gemini TV"]?.language)

        // Cached entity wrongly tagged "Odia" from old @jiotv rule must auto-repair to "Hindi"
        val staleDbRow = ch("Colors HD", "https://cdn.live/colors.m3u8", group = "JioTV Entertainment")
            .copy(language = "Odia")
        assertEquals("Hindi", IndianChannelProcessor.normalizeCachedChannel(staleDbRow).language)

        // Default PlayerConfig audio priority starts with Hindi
        val defaultAudio = PlayerConfig().preferredAudioLanguages.map { it.lowercase() }
        assertTrue(defaultAudio.isNotEmpty())
        assertTrue(defaultAudio.first() == "hi" || defaultAudio.first() == "hin")
    }

    @Test
    fun `remote managed providers track ascending order while custom sources stay separate`() {
        val managedFirst = PlaylistProvider(
            id = "srv_1",
            name = "Primary Feed",
            type = ProviderType.M3U_URL,
            url = "https://cdn.example.com/feed1.m3u",
            createdAtMs = ManagedPlaylistConstants.ORDER_BASE_MS + 1L,
        )
        val managedSecond = PlaylistProvider(
            id = "srv_2",
            name = "Secondary Feed",
            type = ProviderType.M3U_URL,
            url = "https://cdn.example.com/feed2.m3u",
            createdAtMs = ManagedPlaylistConstants.ORDER_BASE_MS + 25L,
        )
        val customUserSource = PlaylistProvider(
            id = "custom-uuid",
            name = "User Custom M3U",
            type = ProviderType.M3U_URL,
            url = "https://user.example.com/custom.m3u",
            createdAtMs = 1_797_400_000_000L,
        )

        assertTrue(managedFirst.isRemoteManaged())
        assertEquals(1L, managedFirst.managedOrderValue())
        assertTrue(managedSecond.isRemoteManaged())
        assertEquals(25L, managedSecond.managedOrderValue())
        assertFalse(customUserSource.isRemoteManaged())
        assertEquals(null, customUserSource.managedOrderValue())
    }

    @Test
    fun `jiotv group titles do not leak into news and genre tabs filter hindi first with flagship priority`() = runTest {
        val mixed = listOf(
            ch("Pogo", "https://cdn.live/pogo.m3u8", group = "JioTV Kids"),
            ch("Disney Channel", "https://cdn.live/disney.m3u8", group = "JioTV Kids"),
            ch("Hungama TV", "https://cdn.live/hungama.m3u8", group = "JioTV Kids"),
            ch("Kushi TV", "https://cdn.live/kushi.m3u8", group = "JioTV Telugu Kids"),
            ch("Chutti TV", "https://cdn.live/chutti.m3u8", group = "JioTV Tamil Kids"),
            ch("Sony SAB", "https://cdn.live/sab.m3u8", group = "JioTV Entertainment"),
            ch("Star Sports 1 Hindi", "https://cdn.live/ss1hi.m3u8", group = "JioTV Sports"),
            ch("Star Sports Select 1", "https://cdn.live/sssel1.m3u8", group = "JioTV Sports", lang = "English"),
            ch("Star Gold", "https://cdn.live/stargold.m3u8", group = "JioTV Movies"),
            ch("Discovery Channel", "https://cdn.live/disc.m3u8", group = "JioTV Infotainment"),
            ch("OTV", "https://cdn.live/otv.m3u8", group = "JioTV Odia News"),
        )

        val catalog = IndianChannelProcessor.processCatalog(
            rawChannels = mixed,
            networkClients = null,
            probeLinks = false,
            strictIndianOnly = false,
        )
        val byName = catalog.associateBy { it.name }

        // "JioTV" must NEVER falsely match "otv" -> "News"
        assertEquals("Kids", byName["Disney Channel"]?.genre)
        assertEquals("Kids", byName["Hungama TV"]?.genre)
        assertEquals("Kids", byName["Pogo"]?.genre)
        assertEquals("Kids", byName["Kushi TV"]?.genre)
        assertEquals("Kids", byName["Chutti TV"]?.genre)
        assertEquals("Entertainment", byName["Sony SAB"]?.genre)
        assertEquals("Sports", byName["Star Sports 1 Hindi"]?.genre)
        assertEquals("Movies", byName["Star Gold"]?.genre)
        assertEquals("Infotainment", byName["Discovery Channel"]?.genre)
        assertEquals("News", byName["OTV"]?.genre)
        assertEquals("Odia", byName["OTV"]?.language)

        // Telugu & Tamil Kids stay in Telugu/Tamil tabs, NOT Hindi/English Kids genre tab
        val kidsTab = IndianChannelProcessor.sortChannelsByPriority(
            IndianChannelProcessor.filterForGenreTab(catalog, "Kids"),
            preferHindiOverEnglish = true,
        )
        assertEquals(listOf("Disney Channel", "Hungama TV", "Pogo"), kidsTab.map { it.name })

        // Sports genre tab places Hindi ahead of English
        val sportsTab = IndianChannelProcessor.sortChannelsByPriority(
            IndianChannelProcessor.filterForGenreTab(catalog, "Sports"),
            preferHindiOverEnglish = true,
        )
        assertEquals(listOf("Star Sports 1 Hindi", "Star Sports Select 1"), sportsTab.map { it.name })

        // Telugu language tab retains Kushi TV cleanly
        val teluguTab = catalog.filter { it.language == "Telugu" }
        assertEquals(listOf("Kushi TV"), teluguTab.map { it.name })
    }

    @Test
    fun `slow cellular and low ram tv tuning keeps startup bitrate low and avoids 4k oom`() {
        val slowLowRamTv = DeviceCapabilityDetector.classify(
            isTv = true,
            isTablet = false,
            isLowRamFlag = true,
            totalRamMb = 1024L,
            cpuCores = 4,
            supportsHardwareH264 = true,
            supportsHardwareHevc = true,
            networkSpeed = NetworkSpeedClass.SLOW_CELLULAR,
        )
        assertEquals(550_000L, slowLowRamTv.recommendedInitialBitrateBps)
        assertEquals(1, slowLowRamTv.recommendedLiveTierIndex)
        assertEquals(1920, slowLowRamTv.maxRecommendedVideoWidth)
        assertEquals(1080, slowLowRamTv.maxRecommendedVideoHeight)
    }

    @Test
    fun `universal remote key helpers recognize TV, Fire TV, gamepad, and PC keys`() {
        assertTrue(com.snv.ottplayer.presentation.theme.TvRemoteFeedback.isConfirmKey(android.view.KeyEvent.KEYCODE_DPAD_CENTER))
        assertTrue(com.snv.ottplayer.presentation.theme.TvRemoteFeedback.isConfirmKey(android.view.KeyEvent.KEYCODE_ENTER))
        assertTrue(com.snv.ottplayer.presentation.theme.TvRemoteFeedback.isConfirmKey(android.view.KeyEvent.KEYCODE_NUMPAD_ENTER))
        assertTrue(com.snv.ottplayer.presentation.theme.TvRemoteFeedback.isConfirmKey(android.view.KeyEvent.KEYCODE_BUTTON_A))
        assertTrue(com.snv.ottplayer.presentation.theme.TvRemoteFeedback.isConfirmKey(android.view.KeyEvent.KEYCODE_BUTTON_SELECT))

        assertTrue(com.snv.ottplayer.presentation.theme.TvRemoteFeedback.isBackKey(android.view.KeyEvent.KEYCODE_BACK))
        assertTrue(com.snv.ottplayer.presentation.theme.TvRemoteFeedback.isBackKey(android.view.KeyEvent.KEYCODE_ESCAPE))
        assertTrue(com.snv.ottplayer.presentation.theme.TvRemoteFeedback.isBackKey(android.view.KeyEvent.KEYCODE_BUTTON_B))

        assertTrue(com.snv.ottplayer.presentation.theme.TvRemoteFeedback.isPlayPauseKey(android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        assertTrue(com.snv.ottplayer.presentation.theme.TvRemoteFeedback.isPlayPauseKey(android.view.KeyEvent.KEYCODE_MEDIA_PLAY))
        assertTrue(com.snv.ottplayer.presentation.theme.TvRemoteFeedback.isPlayPauseKey(android.view.KeyEvent.KEYCODE_MEDIA_PAUSE))
        assertTrue(com.snv.ottplayer.presentation.theme.TvRemoteFeedback.isPlayPauseKey(android.view.KeyEvent.KEYCODE_SPACE))
    }

    private fun ch(
        name: String,
        url: String,
        group: String = "General",
        country: String? = null,
        id: String? = null,
        lang: String? = null,
    ) = Channel(
        id = name,
        providerId = "p1",
        name = name,
        streamUrl = url,
        categoryName = group,
        tvgCountry = country,
        tvgId = id,
        tvgLanguage = lang,
    )
}