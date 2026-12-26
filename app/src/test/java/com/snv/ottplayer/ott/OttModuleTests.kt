package com.snv.ottplayer.ott

import com.snv.ottplayer.data.remote.RemotePlaylistConfigParser
import com.snv.ottplayer.ott.data.OttFeedParser
import com.snv.ottplayer.ott.data.OttImageUrlHelper
import com.snv.ottplayer.ott.dedup.DeduplicationMerger
import com.snv.ottplayer.ott.model.EpisodeItem
import com.snv.ottplayer.ott.model.MediaSource
import com.snv.ottplayer.ott.model.MediaType
import com.snv.ottplayer.ott.model.OttRepositorySpec
import com.snv.ottplayer.ott.model.OttStremioEndpointSpec
import com.snv.ottplayer.ott.model.ResolvedMediaStream
import com.snv.ottplayer.ott.model.SeasonMeta
import com.snv.ottplayer.ott.model.StreamFormat
import com.snv.ottplayer.ott.model.UnifiedMedia
import com.snv.ottplayer.ott.resolver.ContentIdSource
import com.snv.ottplayer.ott.resolver.IdResolver
import com.snv.ottplayer.ott.resolver.NuvioStreamResolver
import com.snv.ottplayer.ott.resolver.ResolvedContentKind
import com.snv.ottplayer.ott.resolver.SourceProbeResult
import com.snv.ottplayer.ott.resolver.SourceProber
import com.snv.ottplayer.ott.resolver.SourceResolver
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
        assertEquals("https://image.tmdb.org/t/p/w500/dune.jpg", clean.poster)
        assertEquals("https://image.tmdb.org/t/p/w1280/dune_bg.jpg", clean.backdrop)
        assertEquals(
            "https://image.tmdb.org/t/p/w500/abc.jpg",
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

    @Test
    fun ottLiveTvCategorizesIndianChannelsIntoKidsSportsMoviesAndExcludesForeign() {
        val tvGardenB64 = java.util.Base64.getEncoder()
            .encodeToString("TVGarden::https://cdn.example/pogo/index.m3u8".toByteArray(Charsets.UTF_8))
        val sportsB64 = java.util.Base64.getEncoder()
            .encodeToString("""{"url":"https://cdn.example/star_sports.m3u8","section":"ASIA SPORT"}""".toByteArray(Charsets.UTF_8))
        val moviesB64 = java.util.Base64.getEncoder()
            .encodeToString("""{"url":"https://cdn.example/cineplex.m3u8","nation":"Movies"}""".toByteArray(Charsets.UTF_8))

        val tvRepo = OttRepositorySpec(id = "cnc", name = "CNCVerse India TV", url = "https://cnc.example/manifest.json", type = "tv")
        val catalogJson = """
            {
              "metas": [
                { "id": "cnc:$tvGardenB64", "type": "tv", "name": "Pogo Hindi", "poster": "https://img.example/pogo.png" },
                { "id": "cnc:$sportsB64", "type": "tv", "name": "ASIA-IN| STAR SPORTS 1 HINDI FHD", "poster": "https://img.example/ss.png" },
                { "id": "cnc:$moviesB64", "type": "tv", "name": "Colors Cineplex HD", "poster": "https://img.example/cc.png" }
              ]
            }
        """.trimIndent()

        val items = OttFeedParser.parseJsonCatalog(
            rawJson = catalogJson,
            repo = tvRepo,
            stremioStreamBaseUrl = "https://cnc.example",
            forcedType = MediaType.LIVE_TV,
        )
        assertEquals(3, items.size)
        assertEquals("Kids", items[0].channelGroup)
        assertEquals("https://cdn.example/pogo/index.m3u8", items[0].sources.first().playUrl)
        assertEquals("Sports", items[1].channelGroup)
        assertEquals("Movies", items[2].channelGroup)

        assertFalse(OttFeedParser.isNonIndianLiveChannel("ASIA-IN| STAR SPORTS 1 HINDI FHD", "Sports"))
        assertFalse(OttFeedParser.isNonIndianLiveChannel("Pogo Hindi", "Kids"))
        assertTrue(OttFeedParser.isNonIndianLiveChannel("US| ESPN HD", "Sports"))
        assertTrue(OttFeedParser.isNonIndianLiveChannel("PK| Geo News", "News"))
        assertTrue(OttFeedParser.isNonIndianLiveChannel("UK| BBC One", "United Kingdom"))
    }

    @Test
    fun sourceResolverPrefersStreamableWebDlOverHeavyRemux() {
        val resolver = SourceResolver(OkHttpClient())
        val payload = """
            {
              "streams": [
                {
                  "name": "4KHDHub 1080p",
                  "description": "Attack.on.Titan.S01E01.1080p.BluRay.REMUX.mkv",
                  "url": "https://cdn.example/remux.mkv",
                  "behaviorHints": { "videoSize": 22000000000 }
                },
                {
                  "name": "4KHDHub 1080p",
                  "description": "Attack.on.Titan.S01E01.1080p.WEB-DL.mkv",
                  "url": "https://cdn.example/webdl_1080p.mkv",
                  "behaviorHints": { "videoSize": 1800000000 }
                }
              ]
            }
        """.trimIndent()
        val parsed = resolver.extractCandidateStreamsFromPayload(
            body = payload,
            baseSource = MediaSource("HdHub", "https://hdhub.example/stream/series/tt1:1:1.json"),
        )
        assertEquals(2, parsed.size)
        assertEquals("https://cdn.example/webdl_1080p.mkv", parsed.first().resolvedUrl)
        assertTrue(parsed.first().statusNote.contains("GB"))
    }

    @Test
    fun sourceResolverExtractsHtmlVideoJsFileAndRtspStreams() {
        val resolver = SourceResolver(OkHttpClient())
        val htmlWithVideo = """
            <html><body><video controls><source src="//cdn.example/embed/movie_1080p.mp4?token=abc" type="video/mp4"></video></body></html>
        """.trimIndent()
        val htmlStreams = resolver.extractCandidateStreamsFromPayload(
            body = htmlWithVideo,
            baseSource = MediaSource("EmbedHost", "https://embed.example/v/123"),
        )
        assertEquals(1, htmlStreams.size)
        assertEquals("https://cdn.example/embed/movie_1080p.mp4?token=abc", htmlStreams.first().resolvedUrl)

        val escapedJsPlayer = """
            <script>jwplayer("v").setup({ file: "https:\/\/hls.example\/master.m3u8?e=1" });</script>
        """.trimIndent()
        val hlsStreams = resolver.extractCandidateStreamsFromPayload(
            body = escapedJsPlayer,
            baseSource = MediaSource("PlayerJS", "https://player.example/e/1"),
        )
        assertEquals(1, hlsStreams.size)
        assertEquals(StreamFormat.HLS, hlsStreams.first().streamFormat)
        assertEquals("https://hls.example/master.m3u8?e=1", hlsStreams.first().resolvedUrl)

        assertEquals(StreamFormat.RTSP, resolver.detectFormat("rtsp://cam.example:554/live", null))
        assertTrue(resolver.looksLikeDirectMediaUrl("rtsp://cam.example:554/live"))
    }

    @Test
    fun ottSearchMatcherRanksExactTitleAboveSubstringAndIgnoresGenreNoise() {
        val items = listOf(
            com.snv.ottplayer.ott.model.UnifiedMedia(
                id = "m_noise",
                title = "Funny Movie",
                genres = listOf("Dark Comedy"),
                poster = "https://img.example/1.jpg",
                type = MediaType.MOVIE,
                rating = 9.0,
            ),
            com.snv.ottplayer.ott.model.UnifiedMedia(
                id = "m_sub",
                title = "Afterdark Stories",
                poster = "https://img.example/2.jpg",
                type = MediaType.MOVIE,
                rating = 8.0,
            ),
            com.snv.ottplayer.ott.model.UnifiedMedia(
                id = "m_prefix",
                title = "Dark Knight",
                poster = "https://img.example/3.jpg",
                type = MediaType.MOVIE,
                rating = 9.0,
            ),
            com.snv.ottplayer.ott.model.UnifiedMedia(
                id = "m_exact",
                title = "Dark",
                poster = "https://img.example/4.jpg",
                type = MediaType.SERIES,
                rating = 8.7,
            ),
        )
        val ranked = com.snv.ottplayer.ott.data.OttSearchMatcher.filterAndSort(items, "Dark")
        assertEquals(listOf("m_exact", "m_prefix", "m_sub"), ranked.map { it.id })
    }

    @Test
    fun sourceResolverDelegatesNuvioUriAndPreservesFastStreamsAcrossTimeout() = runBlocking {
        val resolver = SourceResolver(
            httpClient = OkHttpClient(),
            customProber = SourceProber { url, _ ->
                if (url.contains("slow.example")) {
                    kotlinx.coroutines.delay(5_000L)
                }
                SourceProbeResult(
                    resolvedUrl = url,
                    contentType = "video/mp4",
                    reachable = true,
                    isDirectMedia = true,
                    latencyMs = 200L,
                )
            },
            nuvioResolver = com.snv.ottplayer.ott.resolver.NuvioStreamResolver { nuvioUri ->
                assertTrue(nuvioUri.startsWith("nuvio://resolve?"))
                listOf(
                    ResolvedMediaStream(
                        source = MediaSource("MovieBox · HD", "https://cdn.example/nuvio/master.m3u8", priority = 0, isDirectCdn = true),
                        resolvedUrl = "https://cdn.example/nuvio/master.m3u8",
                        streamFormat = StreamFormat.HLS,
                        qualityLabel = "1080p",
                        latencyMs = 90L,
                        score = SourceResolver.scoreStream(StreamFormat.HLS, 180, true, true, 90L, 0),
                        isReachable = true,
                    ),
                )
            },
        )
        val report = resolver.resolveWithReport(
            sources = listOf(
                MediaSource("Nuvio", "nuvio://resolve?tmdb=27205&imdb=tt1375666&type=movie", priority = 0),
                MediaSource("SlowMirror", "https://slow.example/video.mp4", priority = 1),
            ),
            timeoutMs = 600L,
        )
        assertTrue(report.playableStreams.isNotEmpty())
        assertEquals("https://cdn.example/nuvio/master.m3u8", report.playableStreams.first().resolvedUrl)
    }

    @Test
    fun stremioMetaOverlayExtractsMoviedbIdAndAttachesNuvioEpisodeSources() {
        val base = com.snv.ottplayer.ott.model.UnifiedMedia(
            id = "series_got",
            title = "Game of Thrones",
            type = MediaType.SERIES,
            imdbId = "tt0944947",
        )
        val metaJson = """
            {
              "meta": {
                "id": "tt0944947",
                "moviedb_id": 1399,
                "videos": [
                  { "id": "tt0944947:1:1", "season": 1, "episode": 1, "title": "Winter Is Coming" }
                ]
              }
            }
        """.trimIndent()
        val updated = OttFeedParser.parseStremioMetaOverlay(
            rawJson = metaJson,
            baseMedia = base,
            streamBases = emptyList(),
            includeNuvioSources = true,
        )
        assertNotNull(updated)
        assertEquals("1399", updated!!.tmdbId)
        val epUrl = updated.episodes.first().sources.first().playUrl
        assertTrue(epUrl.contains("tmdb=1399"))
        assertTrue(epUrl.contains("imdb=tt0944947"))
        assertTrue(epUrl.contains("s=1&e=1"))
    }

    @Test
    fun watchProgressJsonBackwardsCompatibleAndRetainsFallbackSources() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; isLenient = true }
        val legacyJson = """[{"mediaId":"m1","title":"Inception","positionMs":45000,"durationMs":600000,"updatedAtMs":123}]"""
        val decodedLegacy = json.decodeFromString<List<com.snv.ottplayer.ott.model.VodWatchProgressItem>>(legacyJson)
        assertEquals(1, decodedLegacy.size)
        assertEquals("Inception", decodedLegacy.first().title)
        assertTrue(decodedLegacy.first().fallbackSources.isEmpty())

        val modern = com.snv.ottplayer.ott.model.VodWatchProgressItem(
            mediaId = "m2",
            episodeId = "tt0944947:1:1",
            title = "Game of Thrones",
            positionMs = 120_000L,
            durationMs = 3_600_000L,
            mediaType = MediaType.SERIES,
            imdbId = "tt0944947",
            tmdbId = "1399",
            fallbackSources = listOf(MediaSource("Nuvio", "nuvio://resolve?tmdb=1399&imdb=tt0944947&type=series&s=1&e=1")),
        )
        val encoded = json.encodeToString(kotlinx.serialization.builtins.ListSerializer(com.snv.ottplayer.ott.model.VodWatchProgressItem.serializer()), listOf(modern))
        val roundTrip = json.decodeFromString<List<com.snv.ottplayer.ott.model.VodWatchProgressItem>>(encoded)
        assertEquals("1399", roundTrip.first().tmdbId)
        assertEquals(1, roundTrip.first().fallbackSources.size)
    }

    @Test
    fun tmdbClientParsesTrendingLogoCertificationAndDegradesSafelyWhenUnconfigured() = runBlocking {
        val disabledClient = com.snv.ottplayer.ott.data.TmdbClient(OkHttpClient()) {
            com.snv.ottplayer.ott.data.TmdbCredentials(apiKey = "", readToken = "")
        }
        assertFalse(disabledClient.isEnabled())
        assertTrue(disabledClient.fetchTrendingCatalog().isEmpty())

        val client = com.snv.ottplayer.ott.data.TmdbClient(OkHttpClient()) {
            com.snv.ottplayer.ott.data.TmdbCredentials(apiKey = "test", readToken = "")
        }
        val logos = org.json.JSONArray(
            """
            [
              {"file_path":"/logo_fr.png","iso_639_1":"fr","width":500,"vote_average":5.5},
              {"file_path":"/logo_vec.svg","iso_639_1":"en","width":500,"vote_average":9.0},
              {"file_path":"/logo_en.png","iso_639_1":"en","width":640,"vote_average":5.2}
            ]
            """.trimIndent(),
        )
        assertEquals("https://image.tmdb.org/t/p/w500/logo_en.png", client.extractBestLogoUrl(logos))

        val certJson = org.json.JSONObject(
            """
            {
              "release_dates": {
                "results": [
                  { "iso_3166_1": "US", "release_dates": [ {"certification": "PG-13"} ] },
                  { "iso_3166_1": "IN", "release_dates": [ {"certification": "UA 13+"} ] }
                ]
              }
            }
            """.trimIndent(),
        )
        assertEquals("UA 13+", client.extractCertification(certJson, "movie"))

        val trendingObj = org.json.JSONObject(
            """
            {
              "id": 157336,
              "title": "Interstellar",
              "release_date": "2014-11-05",
              "poster_path": "/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg",
              "backdrop_path": "/rAiYTfKGqDCRIIqo664sY9XZIvQ.jpg",
              "overview": "A team of explorers travel through a wormhole in space.",
              "vote_average": 8.43,
              "vote_count": 35000,
              "genre_ids": [12, 18, 878],
              "original_language": "en"
            }
            """.trimIndent(),
        )
        val parsed = client.parseTmdbListItem(trendingObj, tmdbMediaType = "movie", isTrending = true)
        assertNotNull(parsed)
        assertEquals("157336", parsed!!.tmdbId)
        assertEquals("https://image.tmdb.org/t/p/w500/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg", parsed.poster)
        assertEquals("https://image.tmdb.org/t/p/w1280/rAiYTfKGqDCRIIqo664sY9XZIvQ.jpg", parsed.backdrop)
        assertEquals(MediaType.MOVIE, parsed.type)
    }

    @Test
    fun sourceMetadataExtractionPreservesFullNameSizeLanguagesAndCodecTags() {
        val resolver = SourceResolver(OkHttpClient())
        val payload = """
            {
              "streams": [
                {
                  "name": "CinemaOS · HDHub · PixelDrain · 1080p",
                  "description": "Scene.2026.1080p.NF.WEB-DL.Hindi-Multi.DDP5.1.ESub.x264-HDHub4u.mkv",
                  "url": "https://cdn.example/scene_1080p.mkv",
                  "behaviorHints": { "videoSize": 2265000000 }
                }
              ]
            }
        """.trimIndent()
        val parsed = resolver.extractCandidateStreamsFromPayload(
            body = payload,
            baseSource = MediaSource("HDHub", "https://hdhub.example/stream/movie/1.json"),
        )
        assertEquals(1, parsed.size)
        val item = parsed.first()
        assertEquals("CinemaOS · HDHub · PixelDrain · 1080p", item.source.providerName)
        assertTrue(item.languages.contains("Hindi"))
        assertTrue(item.codecTags.contains("H.264"))
        assertTrue(item.codecTags.contains("WEB-DL"))
        assertTrue(item.sizeLabel.endsWith("GB"))

        val tmdb = com.snv.ottplayer.ott.data.TmdbClient(OkHttpClient()) {
            com.snv.ottplayer.ott.data.TmdbCredentials(apiKey = "test", readToken = "")
        }
        assertEquals("Jujutsu Kaisen", tmdb.cleanSearchTitleForTmdb("Jujutsu Kaisen 2nd Season"))
        assertEquals("Attack on Titan", tmdb.cleanSearchTitleForTmdb("Attack on Titan: Final Season Part 2"))
    }

    @Test
    fun languagePriorityPrefersHindiAndDualAudioOverGenericStreams() {
        val resolver = SourceResolver(OkHttpClient())
        val payload = """
            {
              "streams": [
                {
                  "name": "Server A · 1080p",
                  "description": "Movie.2026.1080p.WEB-DL.Japanese.x264.m3u8",
                  "url": "https://cdn.example/japanese_1080p.m3u8"
                },
                {
                  "name": "Server B · 1080p Hindi",
                  "description": "Movie.2026.1080p.WEB-DL.Hindi.Dual.Audio.x264.m3u8",
                  "url": "https://cdn.example/hindi_1080p.m3u8"
                }
              ]
            }
        """.trimIndent()
        val parsed = resolver.extractCandidateStreamsFromPayload(
            body = payload,
            baseSource = MediaSource("Multi", "https://multi.example/stream/movie/1.json"),
        )
        assertEquals(2, parsed.size)
        assertEquals("https://cdn.example/hindi_1080p.m3u8", parsed.first().resolvedUrl)
        assertTrue(SourceResolver.languagePriorityBonus(listOf("Hindi")) > SourceResolver.languagePriorityBonus(listOf("English")))
    }

    @Test
    fun resolveProgressiveStartsFastBeforeSlowProvidersComplete() = runBlocking {
        val prober = SourceProber { url, _ ->
            if (url.contains("fast")) {
                kotlinx.coroutines.delay(50L)
                SourceProbeResult(url, "application/vnd.apple.mpegurl", reachable = true, isDirectMedia = true, latencyMs = 50L)
            } else {
                kotlinx.coroutines.delay(1_200L)
                SourceProbeResult(url, "video/mp4", reachable = true, isDirectMedia = true, latencyMs = 1_200L)
            }
        }
        val resolver = SourceResolver(OkHttpClient(), customProber = prober)
        var initialDelayMs = 0L
        val start = System.currentTimeMillis()
        var updatedCount = 0

        val report = resolver.resolveProgressive(
            sources = listOf(
                MediaSource("SlowServer", "https://slow.example/video.mp4", priority = 2),
                MediaSource("FastServer", "https://fast.example/master.m3u8", priority = 1),
            ),
            earlyStartGraceMs = 200L,
            onInitialPlayable = { initial ->
                initialDelayMs = System.currentTimeMillis() - start
                assertEquals(1, initial.size)
                assertEquals("https://fast.example/master.m3u8", initial.first().resolvedUrl)
            },
            onStreamsUpdated = { updated ->
                updatedCount = updated.size
            },
        )
        assertTrue("Expected initial callback to fire under 900ms, was $initialDelayMs", initialDelayMs < 900L)
        assertEquals(2, report.playableStreams.size)
        assertEquals(2, updatedCount)
    }

    @Test
    fun deduplicationPreservesCuratedCollectionTagsAcrossMerges() {
        val a = UnifiedMedia(
            id = "tmdb_101",
            title = "Kalki 2898 AD",
            year = 2024,
            type = MediaType.MOVIE,
            tmdbId = "101",
            collections = listOf("popular_movies"),
        )
        val b = UnifiedMedia(
            id = "tmdb_101_alt",
            title = "Kalki 2898 AD",
            year = 2024,
            type = MediaType.MOVIE,
            tmdbId = "101",
            collections = listOf("south_indian", "scifi_movies"),
        )
        val merged = DeduplicationMerger.merge(listOf(a, b))
        assertEquals(1, merged.size)
        assertEquals(setOf("popular_movies", "south_indian", "scifi_movies"), merged.first().collections.toSet())
    }

    @Test
    fun tmdbSeasonEpisodeMergePreservesSourcesAndFormatsAirDate() {
        val tmdb = com.snv.ottplayer.ott.data.TmdbClient(OkHttpClient()) {
            com.snv.ottplayer.ott.data.TmdbCredentials(apiKey = "test", readToken = "")
        }
        assertEquals("July 14, 2025", tmdb.formatAirDate("2025-07-14"))

        val existing = listOf(
            EpisodeItem(
                id = "stremio_1_1",
                season = 1,
                episode = 1,
                title = "Episode 1",
                sources = mutableListOf(MediaSource("Cinemeta", "https://cdn.example/s1e1.json")),
            ),
        )
        val tmdbSeason = listOf(
            EpisodeItem(
                id = "tmdb_1_s1_e1",
                season = 1,
                episode = 1,
                title = "A Beating Heart...",
                synopsis = "Dexter Morgan awakens from a ten-week coma.",
                stillUrl = "https://image.tmdb.org/t/p/w500/still.jpg",
                durationMinutes = 52,
                airDate = "July 14, 2025",
            ),
        )
        val merged = tmdb.mergeSeasonEpisodesWithExisting(existing, tmdbSeason, seasonNumber = 1)
        assertEquals(1, merged.size)
        assertEquals("A Beating Heart...", merged.first().title)
        assertEquals("July 14, 2025", merged.first().airDate)
        assertEquals(52, merged.first().durationMinutes)
        assertEquals("https://cdn.example/s1e1.json", merged.first().sources.first().playUrl)
    }

    @Test
    fun deduplicationPreservesSeasonsMetaOrderWithSpecialsLast() {
        val a = UnifiedMedia(
            id = "tmdb_500",
            title = "Dexter: Resurrection",
            type = MediaType.SERIES,
            tmdbId = "500",
            seasonsMeta = listOf(
                SeasonMeta(seasonNumber = 0, name = "Specials", episodeCount = 2),
                SeasonMeta(seasonNumber = 2, name = "Season 2", episodeCount = 10),
            ),
        )
        val b = UnifiedMedia(
            id = "imdb_500",
            title = "Dexter: Resurrection",
            type = MediaType.SERIES,
            tmdbId = "500",
            seasonsMeta = listOf(
                SeasonMeta(seasonNumber = 1, name = "Season 1", episodeCount = 10),
            ),
        )
        val merged = DeduplicationMerger.merge(listOf(a, b))
        assertEquals(1, merged.size)
        assertEquals(listOf(1, 2, 0), merged.first().seasonsMeta.map { it.seasonNumber })
    }

    @Test
    fun providerCatalogFetchDegradesSafelyWhenTmdbUnconfigured() = runBlocking {
        val tmdb = com.snv.ottplayer.ott.data.TmdbClient(OkHttpClient()) {
            com.snv.ottplayer.ott.data.TmdbCredentials(apiKey = "", readToken = "")
        }
        val res = tmdb.fetchProviderCatalogPage(
            providerKey = com.snv.ottplayer.ott.data.OttCollections.PROV_CRUNCHYROLL,
            mediaKind = "movie",
            sortKey = "popular",
            page = 1,
        )
        assertTrue(res.items.isEmpty())
        assertEquals(1, res.totalPages)
    }

    @Test
    fun continueWatchingCapsAtTenAndMarksCompletedWhenFinished() {
        var queue = emptyList<com.snv.ottplayer.ott.model.VodWatchProgressItem>()
        for (i in 1..12) {
            val (nextQueue, completed) = com.snv.ottplayer.ott.data.OttWatchProgressStore.applyProgressToQueue(
                current = queue,
                item = com.snv.ottplayer.ott.model.VodWatchProgressItem(
                    mediaId = "m_$i",
                    title = "Movie $i",
                    positionMs = 600_000L,
                    durationMs = 3_600_000L,
                ),
            )
            assertFalse(completed)
            queue = nextQueue
        }
        assertEquals(10, queue.size)
        assertEquals("m_12", queue.first().mediaId)
        assertEquals("m_3", queue.last().mediaId)
        assertFalse(queue.any { it.mediaId == "m_1" || it.mediaId == "m_2" })

        val (afterFinish, finished) = com.snv.ottplayer.ott.data.OttWatchProgressStore.applyProgressToQueue(
            current = queue,
            item = com.snv.ottplayer.ott.model.VodWatchProgressItem(
                mediaId = "m_12",
                title = "Movie 12",
                positionMs = 3_350_000L,
                durationMs = 3_600_000L,
            ),
        )
        assertTrue(finished)
        assertEquals(9, afterFinish.size)
        assertFalse(afterFinish.any { it.mediaId == "m_12" })
    }

    @Test
    fun searchMatcherRejectsShortSubstringNoiseAndPrioritizesTmdbHits() {
        val items = listOf(
            UnifiedMedia(
                id = "noise_substring",
                title = "Chameleon",
                poster = "https://img.example/cham.jpg",
                type = MediaType.MOVIE,
                rating = 8.0,
                voteCount = 500,
            ),
            UnifiedMedia(
                id = "no_poster_junk",
                title = "Leo",
                poster = "",
                type = MediaType.MOVIE,
                rating = 0.0,
                voteCount = 0,
            ),
            UnifiedMedia(
                id = "tmdb_leo",
                title = "Leo",
                year = 2023,
                tmdbId = "949229",
                poster = "https://image.tmdb.org/t/p/w500/leo.jpg",
                type = MediaType.MOVIE,
                rating = 7.6,
                voteCount = 850,
            ),
        )
        val ranked = com.snv.ottplayer.ott.data.OttSearchMatcher.filterAndSort(items, "leo")
        assertFalse(ranked.any { it.id == "noise_substring" })
        assertEquals("tmdb_leo", ranked.first().id)
    }

    @Test
    fun playerSelectsHindiTrackOverEnglishEvenWhenLanguageCodeIsUnd() {
        val tracks = listOf(
            com.snv.ottplayer.ott.player.OttVodPlayerManager.Companion.AudioTrackCandidate(
                groupIndex = 0,
                trackIndex = 0,
                language = "und",
                label = "English Track 1",
                channelCount = 2,
                isSelected = true,
            ),
            com.snv.ottplayer.ott.player.OttVodPlayerManager.Companion.AudioTrackCandidate(
                groupIndex = 0,
                trackIndex = 1,
                language = "und",
                label = "Hindi [Org]",
                channelCount = 2,
                isSelected = false,
            ),
        )
        val picked = com.snv.ottplayer.ott.player.OttVodPlayerManager.pickPreferredAudioCandidate(tracks)
        assertNotNull(picked)
        assertEquals(1, picked!!.trackIndex)

        val fallbackEnglish = listOf(
            com.snv.ottplayer.ott.player.OttVodPlayerManager.Companion.AudioTrackCandidate(0, 0, "jpn", "Japanese", 2, true),
            com.snv.ottplayer.ott.player.OttVodPlayerManager.Companion.AudioTrackCandidate(0, 1, "eng", "English", 2, false),
        )
        assertEquals(1, com.snv.ottplayer.ott.player.OttVodPlayerManager.pickPreferredAudioCandidate(fallbackEnglish)!!.trackIndex)
    }

    @Test
    fun resumeIdentityMatchesByTmdbAndEpisodeEvenAcrossDifferentCatalogIdsOrUrls() {
        val saved = com.snv.ottplayer.ott.model.VodWatchProgressItem(
            mediaId = "cinemeta_tt0903747",
            episodeId = "tt0903747:2:5",
            season = 2,
            episode = 5,
            title = "Breaking Bad",
            tmdbId = "1396",
            imdbId = "tt0903747",
            positionMs = 1_240_000L,
            durationMs = 2_800_000L,
        )
        assertTrue(
            com.snv.ottplayer.ott.data.OttWatchProgressStore.matchesEntryIdentity(
                entry = saved,
                mediaId = "tmdb_1396",
                tmdbId = "1396",
                imdbId = null,
                title = "Breaking Bad",
                episodeId = "tmdb_1396_s2_e5",
                season = 2,
                episode = 5,
            ),
        )
        assertFalse(
            com.snv.ottplayer.ott.data.OttWatchProgressStore.matchesEntryIdentity(
                entry = saved,
                mediaId = "tmdb_1396",
                tmdbId = "1396",
                episodeId = "tmdb_1396_s2_e6",
                season = 2,
                episode = 6,
            ),
        )
    }

    @Test
    fun sourceResolverBlocksTorrentsAndPrioritizesHindiVipCdnStreams() {
        assertTrue(SourceResolver.isP2pOrBlockedUrl("magnet:?xt=urn:btih:ABCDEF12345"))
        assertTrue(SourceResolver.isP2pOrBlockedUrl("https://files.example/movie.torrent"))
        assertFalse(SourceResolver.isP2pOrBlockedUrl("https://pengu.cdn.example/video.m3u8"))

        val resolver = SourceResolver(OkHttpClient())
        val payload = """
            {
              "streams": [
                {
                  "name": "Magnet P2P",
                  "url": "magnet:?xt=urn:btih:999999"
                },
                {
                  "name": "Standard English · 1080p",
                  "description": "Movie.2026.1080p.English.mp4",
                  "url": "https://mirror.example/eng_1080p.mp4"
                },
                {
                  "name": "Pengu VIP · Hindi 1080p",
                  "description": "Movie.2026.1080p.Dual.Audio.Hindi.HLS.m3u8",
                  "url": "https://pengu.vip.example/hindi_1080p.m3u8"
                }
              ]
            }
        """.trimIndent()
        val parsed = resolver.extractCandidateStreamsFromPayload(
            body = payload,
            baseSource = MediaSource("Addon", "https://addon.example/stream/movie/1.json"),
        )
        assertEquals(2, parsed.size)
        assertTrue(parsed.none { it.resolvedUrl.startsWith("magnet:") })
        assertEquals("https://pengu.vip.example/hindi_1080p.m3u8", parsed.first().resolvedUrl)
    }

    @Test
    fun compactProviderNameStripsResolutionAndTruncatesCleanly() {
        assertEquals(
            "CinemaOS · HdHub",
            com.snv.ottplayer.ott.ui.MoviePlayerViewModel.compactProviderName("CinemaOS · HdHub · 1080p"),
        )
        assertEquals(
            "HDHub · PixelDrain",
            com.snv.ottplayer.ott.ui.MoviePlayerViewModel.compactProviderName("HDHub · PixelDrain · HEVC · 2160p"),
        )
        val longName = com.snv.ottplayer.ott.ui.MoviePlayerViewModel.compactProviderName("SuperLongProviderNetwork · UltraFastStreamNode")
        assertTrue(longName.length <= 26)
    }

    @Test
    fun stripEpisodeSuffixPreservesTmdbAndKitsuPrefixesAndMatchesEpisodesStrictly() {
        assertEquals("tmdb:93405", OttFeedParser.stripEpisodeSuffixFromSeriesId("tmdb:93405"))
        assertEquals("tmdb:93405", OttFeedParser.stripEpisodeSuffixFromSeriesId("tmdb:93405:2:5"))
        assertEquals("kitsu:43806", OttFeedParser.stripEpisodeSuffixFromSeriesId("kitsu:43806:12"))
        assertEquals("tt1396", OttFeedParser.stripEpisodeSuffixFromSeriesId("tt1396:1:4"))

        val s1e1 = EpisodeItem(
            id = "tmdb_93405_s1_e1",
            season = 1,
            episode = 1,
            title = "Bread and Circuses",
            sources = mutableListOf(MediaSource("HdHub", "https://cdn.example/s1e1.m3u8")),
        )
        val s2e3 = EpisodeItem(
            id = "tmdb_93405_s2_e3",
            season = 2,
            episode = 3,
            title = "Episode 3",
            sources = mutableListOf(MediaSource("HdHub", "https://cdn.example/s2e3.m3u8")),
        )
        val series = UnifiedMedia(
            id = "tmdb_93405",
            title = "Squid Game",
            type = MediaType.SERIES,
            tmdbId = "93405",
            sources = mutableListOf(MediaSource("RootFallback", "https://cdn.example/s1e1.m3u8")),
            episodes = mutableListOf(s1e1, s2e3),
        )

        // Matches by season/episode even if Continue Watching stored Stremio-style id instead of tmdb_ id
        val crossIdMatch = series.sourcesForEpisode("tt10919420:2:3")
        assertEquals(listOf("https://cdn.example/s2e3.m3u8"), crossIdMatch.map { it.playUrl })

        // Never returns S1E1 root sources for an unhydrated S3E4 episode
        assertTrue(series.sourcesForEpisode("tmdb_93405_s3_e4").isEmpty())
    }

    @Test
    fun resolveProgressiveWaitsBrieflyForHindiAndContinueWatchingPreservesAudioLanguage() = runBlocking {
        val prober = SourceProber { url, _ ->
            if (url.contains("hindi")) {
                kotlinx.coroutines.delay(220L)
                SourceProbeResult(url, "application/vnd.apple.mpegurl", reachable = true, isDirectMedia = true, latencyMs = 220L)
            } else {
                kotlinx.coroutines.delay(40L)
                SourceProbeResult(url, "application/vnd.apple.mpegurl", reachable = true, isDirectMedia = true, latencyMs = 40L)
            }
        }
        val resolver = SourceResolver(OkHttpClient(), customProber = prober)
        var initialPickUrl = ""
        resolver.resolveProgressive(
            sources = listOf(
                MediaSource("English Mirror", "https://eng.example/master.m3u8", priority = 1),
                MediaSource("HDHub · Hindi Dual Audio", "https://hindi.example/master.m3u8", priority = 2, qualityHint = "1080p Hindi Dual Audio"),
            ),
            earlyStartGraceMs = 700L,
            preferredLanguage = "Hindi",
            onInitialPlayable = { initial ->
                initialPickUrl = initial.first().resolvedUrl
            },
        )
        assertEquals("https://hindi.example/master.m3u8", initialPickUrl)

        val tracks = listOf(
            com.snv.ottplayer.ott.player.OttVodPlayerManager.Companion.AudioTrackCandidate(0, 0, "en", "English", 2, isSelected = false),
            com.snv.ottplayer.ott.player.OttVodPlayerManager.Companion.AudioTrackCandidate(1, 0, "hi", "Hindi", 2, isSelected = false),
        )
        assertEquals(
            "hi",
            com.snv.ottplayer.ott.player.OttVodPlayerManager.pickPreferredAudioCandidate(tracks, preferredLanguage = "Hindi")?.language,
        )
        assertEquals(
            "en",
            com.snv.ottplayer.ott.player.OttVodPlayerManager.pickPreferredAudioCandidate(tracks, preferredLanguage = "English")?.language,
        )

        val initialProgress = com.snv.ottplayer.ott.model.VodWatchProgressItem(
            mediaId = "tmdb_555",
            title = "Series One",
            positionMs = 120_000L,
            durationMs = 1_800_000L,
            preferredAudioLanguage = "Hindi",
            preferredProviderHint = "HDHub · Hindi",
        )
        val (queue1, _) = com.snv.ottplayer.ott.data.OttWatchProgressStore.applyProgressToQueue(emptyList(), initialProgress)
        val nextCheckpointWithoutLang = initialProgress.copy(
            positionMs = 240_000L,
            preferredAudioLanguage = "",
            preferredProviderHint = "",
        )
        val (queue2, _) = com.snv.ottplayer.ott.data.OttWatchProgressStore.applyProgressToQueue(queue1, nextCheckpointWithoutLang)
        assertEquals("Hindi", queue2.first().preferredAudioLanguage)
        assertEquals("HDHub · Hindi", queue2.first().preferredProviderHint)
    }

    @Test
    fun searchMatcherResolvesIndianAbbreviationsAndDottedTitlesAccurately() {
        val cid = UnifiedMedia(
            id = "tmdb_61957",
            title = "C.I.D.",
            year = 1998,
            poster = "https://image.tmdb.org/t/p/w500/cid.jpg",
            type = MediaType.SERIES,
            tmdbId = "61957",
            originCountry = "IN",
        )
        val tmkoc = UnifiedMedia(
            id = "tmdb_56275",
            title = "Taarak Mehta Ka Ooltah Chashmah",
            year = 2008,
            poster = "https://image.tmdb.org/t/p/w500/tmkoc.jpg",
            type = MediaType.SERIES,
            tmdbId = "56275",
            originCountry = "IN",
        )
        val unrelated = UnifiedMedia(
            id = "tmdb_99999",
            title = "Acid Rain Documentary",
            year = 2021,
            poster = "https://image.tmdb.org/t/p/w500/other.jpg",
            type = MediaType.MOVIE,
            tmdbId = "99999",
        )

        val expandedTmkoc = com.snv.ottplayer.ott.data.TmdbClient.expandSearchQueries("tmkoc")
        assertTrue(expandedTmkoc.any { it.contains("Taarak Mehta", ignoreCase = true) })

        val cidResults = com.snv.ottplayer.ott.data.OttSearchMatcher.filterAndSort(listOf(unrelated, tmkoc, cid), "cid")
        assertEquals("tmdb_61957", cidResults.first().id)

        val tmkocResults = com.snv.ottplayer.ott.data.OttSearchMatcher.filterAndSort(listOf(unrelated, cid, tmkoc), "tmkoc")
        assertEquals(listOf("tmdb_56275"), tmkocResults.map { it.id })
    }

    @Test
    fun idResolverBuildsStrictTvAndMovieUrlsAndAvoidsTmdbCollisions() {
        val motuPatlu = IdResolver.parseContentId("tmdb:62715", rawType = "series", mediaType = MediaType.KIDS)
        assertEquals(ContentIdSource.TMDB, motuPatlu.source)
        assertEquals("62715", motuPatlu.id)
        assertEquals(ResolvedContentKind.SERIES, motuPatlu.type)
        val motuUrl = IdResolver.getTmdbDetailsUrl(motuPatlu, apiKey = "demo_key")!!
        assertTrue(motuUrl.startsWith("https://api.themoviedb.org/3/tv/62715?"))
        assertFalse(motuUrl.contains("/person/"))
        assertFalse(motuUrl.contains("/movie/"))

        val tmdbEpisode = IdResolver.parseContentId("tmdb:12345:1:2")
        assertEquals(ContentIdSource.TMDB, tmdbEpisode.source)
        assertEquals("12345", tmdbEpisode.id)
        assertEquals(ResolvedContentKind.SERIES, tmdbEpisode.type)
        assertEquals(1, tmdbEpisode.season)
        assertEquals(2, tmdbEpisode.episode)

        val onePieceImdb = IdResolver.parseContentId("tt0388629", rawType = "anime")
        assertEquals(ContentIdSource.IMDB, onePieceImdb.source)
        assertEquals("tt0388629", onePieceImdb.id)
        assertEquals(ResolvedContentKind.SERIES, onePieceImdb.type)
        assertTrue(onePieceImdb.isAnime)

        val kitsuItem = IdResolver.parseContentId("kitsu:21")
        assertEquals(ContentIdSource.KITSU, kitsuItem.source)
        assertEquals("21", kitsuItem.id)
        assertEquals(ResolvedContentKind.SERIES, kitsuItem.type)
        assertTrue(kitsuItem.isAnime)

        // Same numeric TMDB ID across Movie vs Series must never collapse into one card
        val movieWithSameTmdbId = UnifiedMedia(
            id = "tmdb_movie_62715",
            title = "Some Film",
            type = MediaType.MOVIE,
            tmdbId = "62715",
        )
        val seriesWithSameTmdbId = UnifiedMedia(
            id = "tmdb_tv_62715",
            title = "Motu Patlu",
            type = MediaType.SERIES,
            tmdbId = "62715",
        )
        val merged = DeduplicationMerger.merge(listOf(movieWithSameTmdbId, seriesWithSameTmdbId))
        assertEquals(2, merged.size)
    }

    @Test
    fun remoteConfigParsesUseDynamicCatalogFeatureFlagSafely() {
        val disabledJson = """
            {
              "features": { "use_dynamic_catalog": false },
              "playlists": []
            }
        """.trimIndent()
        assertFalse(RemotePlaylistConfigParser.parseConfig(disabledJson).useDynamicCatalog)

        val legacyWithoutFeaturesJson = """
            {
              "playlists": []
            }
        """.trimIndent()
        assertTrue(RemotePlaylistConfigParser.parseConfig(legacyWithoutFeaturesJson).useDynamicCatalog)
    }

    @Test
    fun remoteConfigStripsJsonCommentsAndTracksFingerprintChanges() {
        val jsoncConfig = """
            {
              "premium_code": "SNVULTRA05",
              "features": {
                "use_dynamic_catalog": true,
                "fast_cloud_resolver": true,
                "auto_reconnect_live_tv": false
              },
              "ott": {
                "tmdb_api_key": "key_one",
                "repositories": [
                  /* Block comment section header */
                  {
                    "id": "cncverse_anime_kids_master",
                    "name": "Anime Master",
                    "category": "Anime & Cartoons",
                    "description": "Primary anime server",
                    "url": "https://cncverse.dpdns.org/u/test/manifest.json", // inline comment
                    "type": "stream",
                    "enabled": true,
                    "priority": 4
                  }
                ]
              },
              "playlists": []
            }
        """.trimIndent()

        val parsed = RemotePlaylistConfigParser.parseConfig(jsoncConfig)
        assertEquals("SNVULTRA05", parsed.premiumCode)
        assertTrue(parsed.fastCloudResolver)
        assertFalse(parsed.autoReconnectLiveTv)
        assertEquals(1, parsed.ottRepositories.size)
        assertEquals("Anime & Cartoons", parsed.ottRepositories.first().category)
        assertEquals("https://cncverse.dpdns.org/u/test/manifest.json", parsed.ottRepositories.first().url)
        assertTrue(parsed.configFingerprint.isNotBlank())

        val updatedCodeJson = jsoncConfig.replace("SNVULTRA05", "SNVULTRA06")
        val parsedUpdated = RemotePlaylistConfigParser.parseConfig(updatedCodeJson)
        assertNotEquals(parsed.configFingerprint, parsedUpdated.configFingerprint)

        val updatedRepoJson = jsoncConfig.replace("/u/test/", "/u/new_server/")
        val parsedRepoChanged = RemotePlaylistConfigParser.parseConfig(updatedRepoJson)
        assertNotEquals(parsed.configFingerprint, parsedRepoChanged.configFingerprint)
    }

    @Test
    fun categorySmartRoutingPrioritizesServersPerMediaTypeAndDetectsIndianSerials() {
        val endpoints = listOf(
            OttStremioEndpointSpec(
                name = "Anime Master",
                baseUrl = "https://cncverse.dpdns.org/u/anime",
                priority = 4,
                category = "Anime & Cartoons",
            ),
            OttStremioEndpointSpec(
                name = "Pengu VIP",
                baseUrl = "https://pengu.uk/token",
                priority = 7,
                category = "VIP Streams",
            ),
            OttStremioEndpointSpec(
                name = "MoviesDrive",
                baseUrl = "https://raw.githubusercontent.com/yoruix/nuvio-providers/refs/heads/main",
                priority = 9,
                category = "Bollywood & Hindi Dubbed",
            ),
            OttStremioEndpointSpec(
                name = "DesiFlix",
                baseUrl = "https://manifest.desitvhub.eu.org",
                priority = 11,
                category = "Indian TV Serials",
            ),
            OttStremioEndpointSpec(
                name = "Torrentio Backup",
                baseUrl = "https://torrentio.strem.fun/cfg",
                priority = 99,
                category = "Backup Streams",
            ),
        )

        val animeOrder = OttFeedParser.prioritizeStreamEndpointsForMedia(endpoints, MediaType.ANIME, isIndianSerial = false)
        assertEquals("Anime Master", animeOrder.first().name)
        assertEquals("Torrentio Backup", animeOrder.last().name)

        assertTrue(OttFeedParser.isIndianSerialMedia("Taarak Mehta Ka Ooltah Chashmah", originCountry = "IN"))
        assertTrue(OttFeedParser.isIndianSerialMedia("C.I.D.", originCountry = "IN"))
        val serialOrder = OttFeedParser.prioritizeStreamEndpointsForMedia(endpoints, MediaType.SERIES, isIndianSerial = true)
        assertEquals("DesiFlix", serialOrder.first().name)
        assertEquals("Torrentio Backup", serialOrder.last().name)

        val movieOrder = OttFeedParser.prioritizeStreamEndpointsForMedia(endpoints, MediaType.MOVIE, isIndianSerial = false)
        assertEquals("Pengu VIP", movieOrder.first().name)
        assertEquals("MoviesDrive", movieOrder[1].name)
        assertEquals("Torrentio Backup", movieOrder.last().name)
    }

    @Test
    fun sourceResolverRejectsWrongEpisodeOrYearAndSkipsBackupWhenFastWins() = runBlocking {
        val resolver = SourceResolver(OkHttpClient())
        val epPayload = """
            {
              "streams": [
                {
                  "name": "Wrong Episode Server",
                  "title": "One.Piece.S02E05.1080p.mkv",
                  "url": "https://cdn.example/s02e05.mp4"
                },
                {
                  "name": "Exact Episode Hindi",
                  "title": "One.Piece.S01E02.Hindi.1080p.m3u8",
                  "url": "https://cdn.example/s01e02.m3u8"
                }
              ]
            }
        """.trimIndent()
        val epResults = resolver.extractCandidateStreamsFromPayload(
            body = epPayload,
            baseSource = MediaSource("Stremio", "https://addon.example/stream/series/tt0388629:1:2.json"),
        )
        assertEquals(1, epResults.size)
        assertEquals("https://cdn.example/s01e02.m3u8", epResults.first().resolvedUrl)

        val moviePayload = """
            {
              "streams": [
                {
                  "name": "Wrong Year Remake",
                  "title": "Title.2023.1080p.WEB-DL",
                  "url": "https://cdn.example/wrong_2023.m3u8"
                },
                {
                  "name": "Exact Movie Match",
                  "title": "Title.2019.Hindi.Dual.Audio.1080p",
                  "url": "https://cdn.example/exact_2019.m3u8"
                }
              ]
            }
        """.trimIndent()
        val movieResults = resolver.extractCandidateStreamsFromPayload(
            body = moviePayload,
            baseSource = MediaSource("VIP", "https://pengu.uk/stream/movie/tt1234.json", expectedYear = 2019),
        )
        assertEquals(1, movieResults.size)
        assertEquals("https://cdn.example/exact_2019.m3u8", movieResults.first().resolvedUrl)

        val probedUrls = mutableListOf<String>()
        val fakeProber = SourceProber { url, _ ->
            probedUrls.add(url)
            SourceProbeResult(
                resolvedUrl = url,
                contentType = "application/vnd.apple.mpegurl",
                reachable = true,
                isDirectMedia = true,
                latencyMs = 40L,
                httpCode = 200,
            )
        }
        val progressiveResolver = SourceResolver(OkHttpClient(), customProber = fakeProber)
        progressiveResolver.resolveProgressive(
            sources = listOf(
                MediaSource("VIP Fast", "https://cdn.example/fast_vip.m3u8", priority = 1, isDirectCdn = true),
                MediaSource("Torrentio Backup", "https://torrentio.strem.fun/stream/movie/tt1234.json", priority = 99),
            ),
            onInitialPlayable = {},
        )
        assertEquals(listOf("https://cdn.example/fast_vip.m3u8"), probedUrls)
    }

    @Test
    fun isEpisodicMediaSeparatesCartoonSeriesFromAnimatedMovies() {
        val motuPatlu = UnifiedMedia(
            id = "tmdb_tv_62715",
            title = "Motu Patlu",
            type = MediaType.KIDS,
            tmdbId = "62715",
        )
        val insideOut = UnifiedMedia(
            id = "tmdb_movie_150540",
            title = "Inside Out",
            type = MediaType.KIDS,
            tmdbId = "150540",
        )
        assertTrue(OttFeedParser.isEpisodicMedia(motuPatlu))
        assertFalse(OttFeedParser.isEpisodicMedia(insideOut))
    }

    @Test
    fun stremioAndNuvioUrlNormalizationHandlesSchemesGitHubAndQueryTokens() {
        assertEquals(
            "https://torrentio.strem.fun/manifest.json",
            RemotePlaylistConfigParser.normalizeOttUrl("stremio://torrentio.strem.fun/manifest.json"),
        )
        assertEquals(
            "https://raw.githubusercontent.com/user/repo/main/manifest.json",
            RemotePlaylistConfigParser.normalizeOttUrl("nuvio://raw.githubusercontent.com/user/repo/main/manifest.json"),
        )
        assertEquals(
            "nuvio://resolve?tmdb=123",
            RemotePlaylistConfigParser.normalizeOttUrl("nuvio://resolve?tmdb=123"),
        )
        assertEquals(
            "https://raw.githubusercontent.com/owner/repo/main/scrapers/manifest.json",
            RemotePlaylistConfigParser.normalizeOttUrl("nuviorepo://github.com/owner/repo/blob/main/scrapers/manifest.json"),
        )
        assertEquals(
            listOf("https://addon.example", "https://addon.example/manifest.json"),
            RemotePlaylistConfigParser.toManifestFetchCandidates("https://addon.example"),
        )
        assertEquals(
            listOf("https://addon.example?token=abc", "https://addon.example/manifest.json?token=abc"),
            RemotePlaylistConfigParser.toManifestFetchCandidates("https://addon.example?token=abc"),
        )
        val (base, query) = RemotePlaylistConfigParser.splitStremioBaseAndQuery(
            "https://addon.example/u/xyz/manifest.json?token=abc",
        )
        assertEquals("https://addon.example/u/xyz", base)
        assertEquals("?token=abc", query)
    }

    @Test
    fun stremioEndpointSpecMatchesTypesPrefixesAndPreservesQueryParams() {
        val ep = com.snv.ottplayer.ott.model.OttStremioEndpointSpec(
            name = "AnimeTokenAddon",
            baseUrl = "https://addon.example/u/1",
            priority = 2,
            querySuffix = "?token=abc",
            supportedTypes = listOf("anime", "movie"),
            idPrefixes = listOf("kitsu:", "tt"),
        )
        assertEquals(
            "https://addon.example/u/1/stream/series/kitsu%3A12%3A1.json?token=abc",
            ep.buildResourceUrl("stream/series/kitsu%3A12%3A1.json"),
        )
        assertTrue(ep.matchesQuery("series", "kitsu:12"))
        assertTrue(ep.matchesQuery("movie", "tt0388629"))
        assertFalse(ep.matchesQuery("series", "tmdb:99999"))
    }

    @Test
    fun stremioStreamAndSubtitlesResponsesAttachHindiAndEnglishSubtitles() {
        val resolver = SourceResolver(OkHttpClient())
        val payload = """
            {
              "streams": [
                {
                  "name": "VIP Stream",
                  "title": "Movie.2024.1080p",
                  "url": "https://cdn.example/video.m3u8",
                  "subtitles": [
                    { "url": "https://subs.example/en.vtt", "lang": "eng" },
                    { "url": "https://subs.example/hi.srt", "lang": "hin", "label": "Hindi Official" }
                  ]
                }
              ]
            }
        """.trimIndent()
        val streams = resolver.extractCandidateStreamsFromPayload(
            body = payload,
            baseSource = MediaSource("Stremio", "https://addon.example/stream/movie/tt1234.json"),
        )
        assertEquals(1, streams.size)
        val subs = streams.first().subtitles
        assertEquals(2, subs.size)
        assertEquals("en", subs[0].language)
        assertEquals("English", subs[0].name)
        assertEquals("hi", subs[1].language)
        assertEquals("Hindi Official", subs[1].name)

        val openSubsPayload = """
            {
              "subtitles": [
                { "url": "https://opensubs.example/1.srt", "lang": "hin" }
              ]
            }
        """.trimIndent()
        val parsedOpenSubs = OttFeedParser.parseStremioSubtitlesResponse(openSubsPayload)
        assertEquals(1, parsedOpenSubs.size)
        assertEquals("hi", parsedOpenSubs.first().language)
        assertEquals("Hindi", parsedOpenSubs.first().name)
    }

    @Test
    fun nuvioOutputParserSupportsWrappedObjectsProxyHeadersAndSeriesAlias() {
        val scraper = com.snv.ottplayer.ott.model.NuvioScraperSpec(
            id = "custom_js",
            name = "Custom JS",
            scriptUrl = "https://raw.githubusercontent.com/u/r/main/p.js",
            supportedTypes = listOf("series"),
        )
        val selected = com.snv.ottplayer.ott.resolver.NuvioScraperEngine.selectScrapersForQuery(
            scrapers = listOf(scraper),
            nuvioType = "tv",
            isAnime = false,
        )
        assertEquals(1, selected.size)

        val wrappedOutput = """
            {
              "streams": [
                {
                  "name": "Direct 1080p",
                  "streamUrl": "https://cdn.example/s01e01.mp4",
                  "behaviorHints": {
                    "proxyHeaders": {
                      "request": {
                        "Referer": "https://referer.example/"
                      }
                    }
                  }
                }
              ]
            }
        """.trimIndent()
        val parsed = com.snv.ottplayer.ott.resolver.NuvioScraperEngine.parseNuvioOutput(
            rawJson = wrappedOutput,
            scraper = scraper,
            latencyMs = 120L,
        )
        assertEquals(1, parsed.size)
        assertEquals("https://cdn.example/s01e01.mp4", parsed.first().resolvedUrl)
        assertEquals("https://referer.example/", parsed.first().headers["Referer"])
    }

    @Test
    fun sortRankedStreamsOrdersByLanguageScoreAndBrowserRetryBuildsHeaders() {
        val retryHdrs = SourceResolver.buildBrowserRetryHeaders(
            url = "https://fsl.cdn.example/video/1080p.mp4",
            existingHeaders = mapOf("X-Custom" to "1", "User-Agent" to SourceResolver.VOD_USER_AGENT),
        )
        assertEquals(SourceResolver.CHROME_BROWSER_USER_AGENT, retryHdrs["User-Agent"])
        assertEquals("https://fsl.cdn.example/", retryHdrs["Referer"])
        assertEquals("https://fsl.cdn.example", retryHdrs["Origin"])
        assertEquals("1", retryHdrs["X-Custom"])

        val eng4k = ResolvedMediaStream(
            source = MediaSource("Torrentio", "https://cdn.example/eng4k.m3u8", priority = 5),
            resolvedUrl = "https://cdn.example/eng4k.m3u8",
            qualityScore = 220,
            qualityLabel = "4K",
            score = 820,
            isReachable = true,
            languages = listOf("English"),
        )
        val hindi1080 = ResolvedMediaStream(
            source = MediaSource("Pengu VIP", "https://pengu.uk/hindi1080.m3u8", priority = 1, isDirectCdn = true),
            resolvedUrl = "https://pengu.uk/hindi1080.m3u8",
            qualityScore = 180,
            qualityLabel = "1080p",
            score = 780,
            isReachable = true,
            languages = listOf("Hindi"),
        )
        val broken = eng4k.copy(resolvedUrl = "https://cdn.example/dead.m3u8", isReachable = false)

        val sorted = SourceResolver.sortRankedStreams(
            items = listOf(broken, eng4k, hindi1080, hindi1080),
            preferredLanguage = "Hindi",
        )
        assertEquals(2, sorted.size)
        assertEquals("https://pengu.uk/hindi1080.m3u8", sorted[0].resolvedUrl)
        assertEquals("https://cdn.example/eng4k.m3u8", sorted[1].resolvedUrl)
    }

    @Test
    fun preferredAudioSelectsHindiFirstElseOfficialOriginalLanguage() {
        val tracksWithHindi = listOf(
            com.snv.ottplayer.ott.player.OttVodPlayerManager.Companion.AudioTrackCandidate(0, 0, "en", "English", 2, true),
            com.snv.ottplayer.ott.player.OttVodPlayerManager.Companion.AudioTrackCandidate(0, 1, "ja", "Japanese", 2, false),
            com.snv.ottplayer.ott.player.OttVodPlayerManager.Companion.AudioTrackCandidate(0, 2, "hi", "HinDub", 2, false),
        )
        val pickedHindi = com.snv.ottplayer.ott.player.OttVodPlayerManager.pickPreferredAudioCandidate(
            candidates = tracksWithHindi,
            preferredLanguage = "Hindi",
            originalLanguage = "ja",
        )
        assertEquals("hi", pickedHindi?.language)

        val tracksWithoutHindi = listOf(
            com.snv.ottplayer.ott.player.OttVodPlayerManager.Companion.AudioTrackCandidate(0, 0, "en", "English", 2, true),
            com.snv.ottplayer.ott.player.OttVodPlayerManager.Companion.AudioTrackCandidate(0, 1, "ja", "Japanese", 2, false),
            com.snv.ottplayer.ott.player.OttVodPlayerManager.Companion.AudioTrackCandidate(0, 2, "es", "Spanish", 2, false),
        )
        val pickedOfficial = com.snv.ottplayer.ott.player.OttVodPlayerManager.pickPreferredAudioCandidate(
            candidates = tracksWithoutHindi,
            preferredLanguage = "Hindi",
            originalLanguage = "ja",
        )
        assertEquals("ja", pickedOfficial?.language)

        val extracted = SourceResolver.extractLanguagesFromMeta("Doraemon.HinDub.1080p.Hin-Eng.WEB-DL")
        assertTrue("Hindi" in extracted)
        assertTrue("Dual Audio" in extracted)
    }

    @Test
    fun remoteConfigFingerprintDetectsVercelPlaylistAndRepoUpdates() {
        val baseJson = """
            {
              "premium_code": "SNVULTRA05",
              "features": { "use_dynamic_catalog": true },
              "ott": {
                "tmdb_api_key": "abc",
                "repositories": [
                  { "id": "cnc_stream", "name": "CNC VOD", "url": "https://cnc.example/manifest.json", "type": "stream", "enabled": true, "priority": 5 },
                  { "id": "cnc_tv", "name": "CNC TV", "url": "https://cnc.example/manifest.json", "type": "tv", "enabled": true, "priority": 9 }
                ]
              },
              "playlists": [
                { "id": "s1", "name": "Server 1", "url": "https://live.example/s1.m3u", "type": "premium", "enabled": true, "order": 1 }
              ]
            }
        """.trimIndent()
        val updatedPlaylistJson = baseJson.replace("s1.m3u", "s1_new.m3u")
        val p1 = com.snv.ottplayer.data.remote.RemotePlaylistConfigParser.parseConfig(baseJson)
        val p2 = com.snv.ottplayer.data.remote.RemotePlaylistConfigParser.parseConfig(updatedPlaylistJson)
        assertEquals(2, p1.ottRepositories.size)
        assertTrue(p1.configFingerprint.isNotBlank())
        assertTrue(p1.configFingerprint != p2.configFingerprint)
    }
}
