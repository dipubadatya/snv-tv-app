package com.snv.ottplayer.ott

import com.snv.ottplayer.data.remote.RemotePlaylistConfigParser
import com.snv.ottplayer.ott.data.OttFeedParser
import com.snv.ottplayer.ott.data.OttImageUrlHelper
import com.snv.ottplayer.ott.dedup.DeduplicationMerger
import com.snv.ottplayer.ott.model.EpisodeItem
import com.snv.ottplayer.ott.model.MediaSource
import com.snv.ottplayer.ott.model.MediaType
import com.snv.ottplayer.ott.model.OttRepositorySpec
import com.snv.ottplayer.ott.model.StreamFormat
import com.snv.ottplayer.ott.model.UnifiedMedia
import com.snv.ottplayer.ott.resolver.SourceProbeResult
import com.snv.ottplayer.ott.resolver.SourceProber
import com.snv.ottplayer.ott.resolver.SourceResolver
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OttModuleTests {

    @Test
    fun dedupMergesAvengersVariantsAndEnrichesMetadata() {
        val repo1Item = UnifiedMedia(
            id = "r1_1",
            title = "Avengers Endgame 2019 1080p",
            year = 2019,
            poster = "",
            backdrop = "",
            rating = 0.0,
            synopsis = "",
            type = MediaType.MOVIE,
            sources = mutableListOf(MediaSource("Repo A", "https://cdn-a.example/endgame.mp4", priority = 2)),
        )
        val repo2Item = UnifiedMedia(
            id = "r2_1",
            title = "Avengers: Endgame",
            year = null,
            poster = "https://img.example/poster.jpg",
            backdrop = "https://img.example/backdrop.jpg",
            rating = 8.4,
            synopsis = "The Avengers assemble once more.",
            type = MediaType.MOVIE,
            tmdbId = "299534",
            sources = mutableListOf(MediaSource("Repo B", "https://cdn-b.example/endgame.m3u8", priority = 1)),
        )

        val merged = DeduplicationMerger.merge(listOf(repo1Item, repo2Item))
        assertEquals(1, merged.size)
        val card = merged.first()
        assertEquals(2, card.sources.size)
        assertEquals("https://img.example/poster.jpg", card.poster)
        assertEquals(8.4, card.rating, 0.01)
        assertEquals(2019, card.year)
        assertEquals("299534", card.tmdbId)
    }

    @Test
    fun dedupMatchesExactTmdbOrImdbIdBeforeTitle() {
        val localized = UnifiedMedia(
            id = "r1_id",
            title = "The Matrix Hindi",
            tmdbId = "603",
            imdbId = "tt0133093",
            type = MediaType.MOVIE,
            sources = mutableListOf(MediaSource("Repo A", "https://a.example/1.m3u8", 1)),
        )
        val canonical = UnifiedMedia(
            id = "r2_id",
            title = "Matrix (1999)",
            tmdbId = "603",
            type = MediaType.MOVIE,
            sources = mutableListOf(MediaSource("Repo B", "https://b.example/2.mp4", 2)),
        )

        val merged = DeduplicationMerger.merge(listOf(localized, canonical))
        assertEquals(1, merged.size)
        assertEquals(2, merged.first().sources.size)
    }

    @Test
    fun dedupKeepsDistinctRemakesWithDifferentYearsSeparate() {
        val dune1984 = UnifiedMedia(
            id = "d1",
            title = "Dune",
            year = 1984,
            type = MediaType.MOVIE,
            sources = mutableListOf(MediaSource("ClassicRepo", "https://example.com/dune84.mp4", 1)),
        )
        val dune2021 = UnifiedMedia(
            id = "d2",
            title = "Dune",
            year = 2021,
            type = MediaType.MOVIE,
            sources = mutableListOf(MediaSource("ModernRepo", "https://example.com/dune21.m3u8", 1)),
        )

        val merged = DeduplicationMerger.merge(listOf(dune1984, dune2021))
        assertEquals(2, merged.size)
    }

    @Test
    fun dedupMergesSeriesEpisodesAcrossRepositories() {
        val s1Ep1RepoA = EpisodeItem(
            id = "ep_a",
            season = 1,
            episode = 1,
            title = "Pilot",
            sources = mutableListOf(MediaSource("Repo A", "https://a.example/s1e1.mp4", 2)),
        )
        val s1Ep1RepoB = EpisodeItem(
            id = "ep_b",
            season = 1,
            episode = 1,
            title = "",
            sources = mutableListOf(MediaSource("Repo B", "https://b.example/s1e1.m3u8", 1)),
        )
        val seriesA = UnifiedMedia(
            id = "sA",
            title = "Breaking Bad",
            imdbId = "tt0903747",
            type = MediaType.SERIES,
            episodes = mutableListOf(s1Ep1RepoA),
        )
        val seriesB = UnifiedMedia(
            id = "sB",
            title = "Breaking Bad (2008)",
            imdbId = "tt0903747",
            type = MediaType.SERIES,
            episodes = mutableListOf(s1Ep1RepoB),
        )

        val merged = DeduplicationMerger.merge(listOf(seriesA, seriesB))
        assertEquals(1, merged.size)
        assertEquals(1, merged.first().episodes.size)
        assertEquals(2, merged.first().episodes.first().sources.size)
    }

    @Test
    fun sourceResolverScoresHls1080pAboveMp4720pAndHandlesParallelTimeout() = runBlocking {
        val fakeProber = SourceProber { url, _ ->
            when {
                url.contains("slow-dead") -> {
                    delay(4_000L)
                    SourceProbeResult(url, null, reachable = false, isDirectMedia = false, latencyMs = 4_000L)
                }
                url.contains("403-fail") -> {
                    SourceProbeResult(url, null, reachable = false, isDirectMedia = true, latencyMs = 120L, httpCode = 403)
                }
                url.contains("mp4-720") -> {
                    SourceProbeResult(url, "video/mp4", reachable = true, isDirectMedia = true, latencyMs = 180L, httpCode = 200)
                }
                url.contains("hls-1080") -> {
                    SourceProbeResult(url, "application/vnd.apple.mpegurl", reachable = true, isDirectMedia = true, latencyMs = 110L, httpCode = 200)
                }
                else -> SourceProbeResult(url, null, reachable = false, isDirectMedia = false, latencyMs = 300L)
            }
        }

        val resolver = SourceResolver(OkHttpClient(), customProber = fakeProber)
        val ranked = resolver.resolveAllBestSources(
            sources = listOf(
                MediaSource("Slow Dead", "https://cdn.example/slow-dead.mp4", priority = 1),
                MediaSource("Blocked CDN", "https://cdn.example/403-fail_1080p.m3u8", priority = 1),
                MediaSource("Backup MP4", "https://cdn.example/mp4-720p.mp4", priority = 1),
                MediaSource(
                    "Fast HLS",
                    "https://cdn.example/hls-1080p.m3u8|User-Agent=CustomUA&Referer=https://ref.example/",
                    priority = 2,
                ),
            ),
            timeoutMs = 1_200L,
        )

        assertTrue(ranked.size >= 2)
        val best = ranked.first()
        assertEquals("Fast HLS", best.source.providerName)
        assertEquals(StreamFormat.HLS, best.streamFormat)
        assertEquals("1080p", best.qualityLabel)
        assertEquals("CustomUA", best.headers["User-Agent"])
        assertEquals("https://ref.example/", best.headers["Referer"])
        assertEquals("Backup MP4", ranked[1].source.providerName)
    }

    @Test
    fun remoteConfigParserPreservesPlaylistsAndParsesOttRepositories() {
        val sampleJson = """
            {
              "premium_code": "SNV2025PRO",
              "ott": {
                "repositories": [
                  {
                    "id": "repo_cine",
                    "name": "Cinema Repo",
                    "url": "https://example.com/ott/cinema.json",
                    "enabled": true,
                    "priority": 1,
                    "type": "json"
                  },
                  {
                    "id": "repo_disabled",
                    "name": "Disabled Repo",
                    "url": "https://example.com/ott/off.json",
                    "enabled": false,
                    "priority": 2
                  }
                ]
              },
              "playlists": [
                {
                  "id": "f1",
                  "name": "Free TV",
                  "url": "https://example.com/live.m3u",
                  "type": "free",
                  "enabled": true,
                  "order": 1
                }
              ]
            }
        """.trimIndent()

        val parsed = RemotePlaylistConfigParser.parseConfig(sampleJson)
        assertEquals(1, parsed.playlists.size)
        assertEquals("Free TV", parsed.playlists.first().name)
        assertEquals(1, parsed.ottRepositories.size)
        assertEquals("Cinema Repo", parsed.ottRepositories.first().name)
    }

    @Test
    fun ottFeedParserParsesVodJsonCatalog() {
        val repo = OttRepositorySpec(id = "r1", name = "TestRepo", url = "https://example.com/feed.json")
        val jsonFeed = """
            {
              "items": [
                {
                  "title": "Inception",
                  "year": 2010,
                  "tmdb_id": "27205",
                  "type": "movie",
                  "rating": 8.8,
                  "poster": "https://img.example/inception.jpg",
                  "backdrop": "https://img.example/inception_bg.jpg",
                  "synopsis": "A mind-bending thriller.",
                  "cast": ["Leonardo DiCaprio"],
                  "playUrl": "https://cdn.example/inception_1080p.m3u8"
                }
              ]
            }
        """.trimIndent()

        val items = OttFeedParser.parseJsonCatalog(jsonFeed, repo)
        assertEquals(1, items.size)
        assertEquals("Inception", items.first().title)
        assertEquals(MediaType.MOVIE, items.first().type)
        assertEquals(1, items.first().sources.size)
    }

    @Test
    fun remoteConfigParserHandlesCloudStreamSchemeAndCommaSeparatedUrls() {
        val sampleJson = """
            {
              "ott": {
                "repositories": [
                  {
                    "id": "cs_bundle",
                    "name": "CloudStream Bundle",
                    "url": "cloudstreamrepo://cs.eclipsia.dpdns.org/repo.json,cloudstreamrepo://raw.githubusercontent.com/dipender98/Indflix/builds/repo.json,cloudstreamrepo://raw.githubusercontent.com/KSHITIJ8473/raghav/builds/repo.json",
                    "enabled": true,
                    "priority": 1
                  }
                ]
              },
              "playlists": []
            }
        """.trimIndent()

        val parsed = RemotePlaylistConfigParser.parseConfig(sampleJson)
        assertEquals(3, parsed.ottRepositories.size)
        assertEquals("https://cs.eclipsia.dpdns.org/repo.json", parsed.ottRepositories[0].url)
        assertEquals("https://raw.githubusercontent.com/dipender98/Indflix/builds/repo.json", parsed.ottRepositories[1].url)
        assertEquals("https://raw.githubusercontent.com/KSHITIJ8473/raghav/builds/repo.json", parsed.ottRepositories[2].url)
    }

    @Test
    fun ottFeedParserParsesStremioMetasAndAttachesStreamEndpoint() {
        val repo = OttRepositorySpec(id = "stremio1", name = "Stremio Addon", url = "https://addon.example/manifest.json")
        val metasJson = """
            {
              "metas": [
                {
                  "id": "tt0816692",
                  "type": "movie",
                  "name": "Interstellar",
                  "releaseInfo": "2014",
                  "imdbRating": "8.7",
                  "poster": "https://img.example/interstellar.jpg",
                  "background": "https://img.example/interstellar_bg.jpg",
                  "description": "Explorers travel through a wormhole in space."
                }
              ]
            }
        """.trimIndent()

        val items = OttFeedParser.parseJsonCatalog(
            rawJson = metasJson,
            repo = repo,
            stremioStreamBaseUrl = "https://addon.example",
        )
        assertEquals(1, items.size)
        val item = items.first()
        assertEquals("Interstellar", item.title)
        assertEquals("tt0816692", item.imdbId)
        assertEquals(2014, item.year)
        assertEquals(8.7, item.rating, 0.01)
        assertEquals("https://addon.example/stream/movie/tt0816692.json", item.sources.first().playUrl)
    }

    @Test
    fun archiveOrgCatalogAndMetadataStreamResolutionWorkEndToEnd() {
        val repo = OttRepositorySpec(
            id = "ia_test",
            name = "Feature Films",
            url = "https://archive.org/advancedsearch.php",
            type = "archive_movies",
            priority = 1,
        )
        val searchJson = """
            {
              "response": {
                "docs": [
                  {
                    "identifier": "night_of_the_living_dead",
                    "title": "Night of the Living Dead",
                    "year": "1968",
                    "description": "<p>Classic horror feature film.</p>",
                    "subject": ["Horror", "Sci-Fi"]
                  }
                ]
              }
            }
        """.trimIndent()

        val items = OttFeedParser.parseJsonCatalog(searchJson, repo)
        assertEquals(1, items.size)
        val movie = items.first()
        assertEquals("Night of the Living Dead", movie.title)
        assertEquals(1968, movie.year)
        assertEquals("Classic horror feature film.", movie.synopsis)
        assertEquals("https://archive.org/services/img/night_of_the_living_dead", movie.poster)
        assertEquals("https://archive.org/metadata/night_of_the_living_dead", movie.sources.first().playUrl)

        val resolver = SourceResolver(OkHttpClient())
        val metadataJson = """
            {
              "server": "ia800308.us.archive.org",
              "dir": "/21/items/night_of_the_living_dead",
              "files": [
                { "name": "night_1080p.mp4", "format": "MPEG4" },
                { "name": "night_512kb.mp4", "format": "512Kb MPEG4" },
                { "name": "night.m3u8", "format": "HLS" }
              ]
            }
        """.trimIndent()
        val streams = resolver.extractCandidateStreamsFromPayload(metadataJson, movie.sources.first())
        assertTrue(streams.isNotEmpty())
        assertTrue(streams.any { it.resolvedUrl == "https://ia800308.us.archive.org/21/items/night_of_the_living_dead/night.m3u8" })
    }

    @Test
    fun sourceResolverExpandsStremioStreamsWithProxyHeadersAndSkipsP2pOnly() {
        val resolver = SourceResolver(OkHttpClient())
        val stremioStreamResponse = """
            {
              "streams": [
                {
                  "name": "P2P Torrent Only",
                  "infoHash": "abcdef1234567890"
                },
                {
                  "name": "CDN 1080p",
                  "title": "1080p HLS Mirror",
                  "url": "https://cdn.example/movie_1080p.m3u8",
                  "behaviorHints": {
                    "proxyHeaders": {
                      "request": {
                        "Referer": "https://embed.example/"
                      }
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val expanded = resolver.extractCandidateStreamsFromPayload(
            body = stremioStreamResponse,
            baseSource = MediaSource("Stremio HTTP", "https://addon.example/stream/movie/tt1234567.json"),
        )
        assertEquals(1, expanded.size)
        assertEquals("https://cdn.example/movie_1080p.m3u8", expanded.first().resolvedUrl)
        assertEquals("https://embed.example/", expanded.first().headers["Referer"])
        assertEquals(StreamFormat.HLS, expanded.first().streamFormat)
    }

    @Test
    fun sourceResolverReportSurfacesClearFailureReasonsWithoutPassingRawJson() = runBlocking {
        val fakeProber = SourceProber { _, _ ->
            SourceProbeResult(
                resolvedUrl = "https://addon.example/stream/movie/tt999.json",
                contentType = "p2p_only",
                reachable = false,
                isDirectMedia = false,
                latencyMs = 150L,
                httpCode = 200,
            )
        }
        val resolver = SourceResolver(OkHttpClient(), customProber = fakeProber)
        val report = resolver.resolveWithReport(
            sources = listOf(MediaSource("Torrent Addon", "https://addon.example/stream/movie/tt999.json", 1)),
        )
        assertTrue(report.playableStreams.isEmpty())
        assertTrue(report.failureReasons.first().contains("Torrent-only addon stream"))
    }

    @Test
    fun ottFeedParserParsesNestedSeasonsEpisodesArray() {
        val repo = OttRepositorySpec(id = "ser1", name = "Series Repo", url = "https://example.com/series.json")
        val json = """
            {
              "series": [
                {
                  "id": "s101",
                  "title": "Sample Show",
                  "type": "series",
                  "seasons": [
                    {
                      "season": 2,
                      "episodes": [
                        {
                          "episode": 1,
                          "title": "Season Premiere",
                          "playUrl": "https://cdn.example/s2e1.m3u8"
                        }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val items = OttFeedParser.parseJsonCatalog(json, repo)
        assertEquals(1, items.size)
        assertEquals(1, items.first().episodes.size)
        assertEquals(2, items.first().episodes.first().season)
        assertEquals("Season Premiere", items.first().episodes.first().title)
    }

    @Test
    fun strictMediaTypeExcludesUnknownAndSeparatesKidsAnimeSeriesMovies() {
        val repo = OttRepositorySpec(id = "mix", name = "Mixed Catalog", url = "https://example.com/feed.json")
        val json = """
            {
              "items": [
                { "title": "Feature Movie", "type": "movie", "playUrl": "https://cdn.example/m.mp4" },
                { "title": "Drama Series", "type": "series", "playUrl": "https://cdn.example/s.m3u8" },
                { "title": "Shounen Anime", "type": "anime", "playUrl": "https://cdn.example/a.m3u8" },
                { "title": "Family Cartoon", "type": "kids", "genres": ["Family"], "playUrl": "https://cdn.example/k.mp4" },
                { "title": "Unknown Mystery", "type": "podcast", "playUrl": "https://cdn.example/u.mp3" }
              ]
            }
        """.trimIndent()

        val parsed = OttFeedParser.parseJsonCatalog(json, repo)
        assertEquals(4, parsed.size)
        assertEquals(MediaType.MOVIE, parsed[0].type)
        assertEquals(MediaType.SERIES, parsed[1].type)
        assertEquals(MediaType.ANIME, parsed[2].type)
        assertEquals(MediaType.KIDS, parsed[3].type)
    }

    @Test
    fun m3uLiveRepositoryParsesChannelsWithLogoAndGroupCategories() {
        val repo = OttRepositorySpec(id = "ott_tv", name = "OTT Live", url = "https://example.com/ott_tv.m3u", type = "m3u")
        val m3u = """
            #EXTM3U
            #EXTINF:-1 tvg-logo="https://img.example/news.png" group-title="World News",Global News HD
            https://cdn.example/news/live.m3u8
            #EXTINF:-1 tvg-logo="https://img.example/sports.png" group-title="Sports Cricket",Sports One
            https://cdn.example/sports/live.m3u8
            #EXTINF:-1 tvg-logo="https://img.example/kids.png" group-title="Kids Zone",Toon TV
            https://cdn.example/kids/live.m3u8
        """.trimIndent()

        val channels = OttFeedParser.parseVodM3u(m3u, repo)
        assertEquals(3, channels.size)
        assertTrue(channels.all { it.type == MediaType.LIVE_TV })
        assertEquals("News", channels[0].channelGroup)
        assertEquals("Sports", channels[1].channelGroup)
        assertEquals("Kids", channels[2].channelGroup)
    }

    @Test
    fun tmdbTrendingFiltersAdultLowVotesMissingPosterMissingSynopsisAndOptimizesSizes() {
        val repo = OttRepositorySpec(
            id = "tmdb_wk",
            name = "TMDB Trending",
            url = "https://api.themoviedb.org/3/trending/movie/week",
            type = "tmdb_trending",
        )
        val tmdbJson = """
            {
              "results": [
                {
                  "id": 1001,
                  "title": "Dune: Part Two",
                  "release_date": "2024-02-28",
                  "poster_path": "/dune.jpg",
                  "backdrop_path": "/dune_bg.jpg",
                  "overview": "Paul Atreides unites with the Fremen.",
                  "vote_average": 8.3,
                  "vote_count": 4200,
                  "adult": false,
                  "media_type": "movie"
                },
                {
                  "id": 1002,
                  "title": "Low Votes Film",
                  "release_date": "2024-01-01",
                  "poster_path": "/low.jpg",
                  "overview": "Has overview.",
                  "vote_count": 12,
                  "adult": false,
                  "media_type": "movie"
                },
                {
                  "id": 1003,
                  "title": "No Poster Film",
                  "release_date": "2024-01-01",
                  "overview": "Has overview.",
                  "vote_count": 120,
                  "adult": false,
                  "media_type": "movie"
                },
                {
                  "id": 1004,
                  "title": "Adult Film",
                  "release_date": "2024-01-01",
                  "poster_path": "/adult.jpg",
                  "overview": "Hidden adult film.",
                  "vote_count": 200,
                  "adult": true,
                  "media_type": "movie"
                }
              ]
            }
        """.trimIndent()

        val items = OttFeedParser.parseJsonCatalog(tmdbJson, repo)
        assertEquals(1, items.size)
        val clean = items.first()
        assertEquals("Dune: Part Two", clean.title)
        assertEquals("https://image.tmdb.org/t/p/w342/dune.jpg", clean.poster)
        assertEquals("https://image.tmdb.org/t/p/w780/dune_bg.jpg", clean.backdrop)
        assertEquals(
            "https://image.tmdb.org/t/p/w342/abc.jpg",
            OttImageUrlHelper.optimizePoster("https://image.tmdb.org/t/p/original/abc.jpg"),
        )
        assertEquals("plaYtv/7.1.3 (Linux; Android 11) ExoPlayerLib/2.18.7", com.snv.ottplayer.ott.resolver.SourceResolver.VOD_USER_AGENT)
    }

    @Test
    fun sourceResolverSkipsZipArchivesAndNormalizesPixelDrainLinks() {
        val resolver = SourceResolver(OkHttpClient())
        val payload = """
            {
              "streams": [
                {
                  "name": "Donate",
                  "externalUrl": "https://hdhub.example/donate.html"
                },
                {
                  "name": "4KHDHub 1080p",
                  "description": "Beast.Games.S01.1080p.WEB-DL.zip",
                  "url": "https://pixeldrain.dev/api/file/zipPack123?download"
                },
                {
                  "name": "HdHub 1080p",
                  "description": "[PixelDrain] Show.S01E01.1080p.WEB-DL.mkv",
                  "url": "https://pixeldrain.dev/u/abcXYZ99",
                  "behaviorHints": { "filename": "Show.S01E01.1080p.mkv" }
                }
              ]
            }
        """.trimIndent()

        val extracted = resolver.extractCandidateStreamsFromPayload(
            body = payload,
            baseSource = MediaSource("HdHub", "https://hdhub.example/stream/series/tt1:1:1.json"),
        )
        assertEquals(1, extracted.size)
        assertEquals("https://pixeldrain.dev/api/file/abcXYZ99?download", extracted.first().resolvedUrl)
        assertEquals(com.snv.ottplayer.ott.model.StreamFormat.MKV, extracted.first().streamFormat)
    }

    @Test
    fun ottFeedParserDecodesCncBase64TvIdAndAddsSeriesS1E1Fallback() {
        val cncJson = """{"url":"https://cdn.example/live/master.m3u8","title":"India News HD","headers":{"Referer":"https://origin.example/"}}"""
        val b64 = java.util.Base64.getEncoder().encodeToString("INDIA:$cncJson".toByteArray(Charsets.UTF_8))
        val tvRepo = OttRepositorySpec(id = "cnc", name = "CNC TV", url = "https://cnc.example/manifest.json", type = "tv")
        val tvCatalog = """
            {
              "metas": [
                { "id": "cnc:$b64", "type": "tv", "name": "India News HD", "poster": "https://img.example/tv.png" }
              ]
            }
        """.trimIndent()

        val tvItems = OttFeedParser.parseJsonCatalog(
            rawJson = tvCatalog,
            repo = tvRepo,
            stremioStreamBaseUrl = "https://cnc.example",
            forcedType = MediaType.LIVE_TV,
        )
        assertEquals(1, tvItems.size)
        assertEquals("https://cdn.example/live/master.m3u8", tvItems.first().sources.first().playUrl)
        assertEquals("https://origin.example/", tvItems.first().sources.first().headers["Referer"])

        val seriesRepo = OttRepositorySpec(id = "hd", name = "HdHub", url = "https://hd.example/manifest.json", type = "archive_series")
        val seriesJson = """
            {
              "metas": [
                { "id": "tt37196475", "type": "series", "name": "Frisco King", "poster": "https://img.example/fk.jpg" }
              ]
            }
        """.trimIndent()
        val seriesItems = OttFeedParser.parseJsonCatalog(
            rawJson = seriesJson,
            repo = seriesRepo,
            stremioStreamBaseUrl = "https://hd.example",
            allowDeferredSources = true,
        )
        assertEquals(1, seriesItems.size)
        assertTrue(seriesItems.first().sources.any { it.playUrl.endsWith("/stream/series/tt37196475:1:1.json") })
    }

    @Test
    fun stremioMetaOverlayAttachesBothKitsuAndImdbEpisodeSources() {
        val base = com.snv.ottplayer.ott.model.UnifiedMedia(
            id = "kitsu_7442",
            title = "Attack on Titan",
            type = MediaType.ANIME,
            imdbId = "tt2560140",
            externalId = "kitsu:7442",
        )
        val kitsuMeta = """
            {
              "meta": {
                "id": "kitsu:7442",
                "description": "Titans attack Humanity.",
                "videos": [
                  { "id": "kitsu:7442:1", "season": 1, "episode": 1, "title": "To You, 2000 Years Later" }
                ]
              }
            }
        """.trimIndent()
        val updated = OttFeedParser.parseStremioMetaOverlay(
            rawJson = kitsuMeta,
            baseMedia = base,
            streamBases = listOf(Triple("HdHub", "https://hdhub.example", 2 to emptyMap())),
        )
        assertNotNull(updated)
        val epSources = updated!!.episodes.first().sources
        assertTrue(epSources.any { it.playUrl == "https://hdhub.example/stream/series/kitsu:7442:1.json" })
        assertTrue(epSources.any { it.playUrl == "https://hdhub.example/stream/series/tt2560140:1:1.json" })
    }
}
