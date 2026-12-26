package com.snv.ottplayer.ott.ui

import android.app.Application
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.ui.PlayerView
import com.snv.ottplayer.AppContainer
import com.snv.ottplayer.ott.model.MediaType
import com.snv.ottplayer.ott.model.ResolvedMediaStream
import com.snv.ottplayer.ott.model.VodTrackOption
import com.snv.ottplayer.ott.model.VodWatchProgressItem
import com.snv.ottplayer.ott.player.OttVodPlayerManager
import com.snv.ottplayer.ott.player.VodPlayerTelemetry
import com.snv.ottplayer.player.config.DeviceCapabilityDetector
import com.snv.ottplayer.player.network.NetworkConnectivityMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MoviePlayerUiState(
    val title: String = "",
    val subtitle: String = "",
    val backdropUrl: String = "",
    val logoUrl: String = "",
    val searchingSourceLabel: String = "",
    val isSeriesContent: Boolean = false,
    val seasonNumbers: List<Int> = emptyList(),
    val isLoadingSeasonEpisodes: Boolean = false,
    val episodes: List<com.snv.ottplayer.ott.model.EpisodeItem> = emptyList(),
    val activeEpisodeId: String? = null,
    val isResolvingSources: Boolean = false,
    val rankedStreams: List<ResolvedMediaStream> = emptyList(),
    val activeSourceIndex: Int = 0,
    val fallbackAttemptCount: Int = 0,
    val statusBanner: String? = null,
    val fatalError: String? = null,
    val errorDetails: List<String> = emptyList(),
) {
    val activeStream: ResolvedMediaStream?
        get() = rankedStreams.getOrNull(activeSourceIndex)
}

class MoviePlayerViewModel(
    application: Application,
    private val container: AppContainer,
) : AndroidViewModel(application) {

    companion object {
        const val MAX_AUTO_FALLBACK_ATTEMPTS = 10

        private val QUALITY_NOISE_REGEX = Regex(
            """\s*[·|]\s*(?:2160p|4k|1080p|720p|480p|360p|auto|uhd|fhd|hd|sd|web-?dl|hevc|h\.?264|x264|x265)\b.*$""",
            RegexOption.IGNORE_CASE,
        )

        fun compactProviderName(rawName: String): String {
            val cleaned = QUALITY_NOISE_REGEX.replace(rawName.trim(), "").trim()
            val parts = cleaned.split("·").map { it.trim() }.filter { it.isNotEmpty() }
            val joined = when {
                parts.isEmpty() -> rawName.trim()
                parts.size >= 2 -> "${parts[0]} · ${parts[1]}"
                else -> parts[0]
            }
            return if (joined.length > 26) joined.take(25).trimEnd() + "…" else joined
        }
    }

    val isTvDevice: Boolean = DeviceCapabilityDetector.detect(application).isTv
    private val networkMonitor = NetworkConnectivityMonitor(application)
    val playerManager = OttVodPlayerManager(
        context = application,
        sharedHttpClient = container.networkClients.buildStreamingClient(container.baseHttpClient),
    )
    val telemetry: StateFlow<VodPlayerTelemetry> = playerManager.telemetry

    private val _uiState = MutableStateFlow(MoviePlayerUiState())
    val uiState: StateFlow<MoviePlayerUiState> = _uiState.asStateFlow()

    private var currentMediaId: String = ""
    private var currentEpisodeId: String? = null
    private var currentStreamCacheKey: String = ""
    private var playedFromCache: Boolean = false
    private var hasAttemptedLiveReResolve: Boolean = false
    private var initializedOnce = false
    private var activeRawSources: List<com.snv.ottplayer.ott.model.MediaSource> = emptyList()
    private var activePreferredLanguage: String = container.ottWatchProgressStore.getPreferredAudioLanguage()
    private var activeOriginalLanguage: String = ""
    private var activePreferredProvider: String = ""
    private var userManuallySelectedSource: Boolean = false

    @Volatile
    private var activeExternalSubtitles: List<com.snv.ottplayer.ott.model.ExternalSubtitleSpec> = emptyList()

    @Volatile
    private var isWaitingForNetworkReconnect: Boolean = false
    private var pendingReconnectJob: Job? = null
    private val runtimeFailureLog = mutableListOf<String>()
    private val browserUaRetriedUrls = HashSet<String>()

    init {
        playerManager.setCallbacks(
            onError = { error, reason ->
                handlePlaybackError(error, reason)
            },
            onCheckpoint = { posMs, durMs ->
                saveWatchCheckpoint(posMs, durMs)
            },
        )
        viewModelScope.launch {
            networkMonitor.networkRestored.collect {
                if (!isWaitingForNetworkReconnect) return@collect
                isWaitingForNetworkReconnect = false
                pendingReconnectJob?.cancel()
                val active = _uiState.value.activeStream
                _uiState.update {
                    it.copy(
                        fatalError = null,
                        errorDetails = emptyList(),
                        statusBanner = "Connection restored · Resuming...",
                    )
                }
                if (active != null) {
                    playerManager.playStream(
                        active,
                        resumePositionMs = playerManager.lastSavedPositionMs,
                        preferredAudioLanguage = activePreferredLanguage,
                        originalLanguage = activeOriginalLanguage,
                    )
                } else {
                    refreshSources()
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    fun attachPlayerView(view: PlayerView?) {
        playerManager.attachPlayerView(view)
    }

    fun startOrResumePlayback(
        mediaId: String,
        episodeId: String?,
        fallbackTitle: String,
        fallbackSubtitle: String,
        initialResumeMs: Long = 0L,
        startFromBeginning: Boolean = false,
    ) {
        currentMediaId = mediaId
        currentEpisodeId = episodeId

        val stateNow = _uiState.value
        val activeStream = stateNow.activeStream
        if (initializedOnce && activeStream != null) {
            playerManager.playStream(
                activeStream,
                resumePositionMs = playerManager.lastSavedPositionMs,
                preferredAudioLanguage = activePreferredLanguage,
                originalLanguage = activeOriginalLanguage,
            )
            return
        }

        initializedOnce = true
        userManuallySelectedSource = false
        browserUaRetriedUrls.clear()
        runtimeFailureLog.clear()
        val cacheKey = MovieDetailViewModel.buildStreamCacheKey(mediaId, episodeId)
        currentStreamCacheKey = cacheKey
        playedFromCache = false
        hasAttemptedLiveReResolve = false
        val cachedRanked = container.ottCatalogRepository.getCachedResolvedStreams(cacheKey)
        val media = container.ottCatalogRepository.findMediaByIdOrTitle(mediaId, fallbackTitle)
        val (epSeason, epNumber) = com.snv.ottplayer.ott.data.OttWatchProgressStore.extractSeasonEpisode(episodeId)
        activeExternalSubtitles = emptyList()
        viewModelScope.launch {
            val resolvedType = media?.type ?: if (!episodeId.isNullOrBlank()) MediaType.SERIES else MediaType.MOVIE
            val fetchedSubs = container.ottCatalogRepository.fetchExternalSubtitlesForMedia(
                mediaId = media?.id ?: mediaId,
                mediaType = resolvedType,
                imdbId = media?.imdbId,
                season = epSeason.takeIf { it > 0 },
                episode = epNumber.takeIf { it > 0 },
            )
            if (fetchedSubs.isNotEmpty()) {
                activeExternalSubtitles = fetchedSubs
                _uiState.update { cur ->
                    cur.copy(
                        rankedStreams = cur.rankedStreams.map { stream ->
                            val mergedSubs = (stream.subtitles + fetchedSubs).distinctBy { it.url.trim() }
                            if (mergedSubs.size == stream.subtitles.size) stream else stream.copy(subtitles = mergedSubs)
                        },
                    )
                }
            }
        }
        val progressEntry = container.ottWatchProgressStore.getProgressItem(
            mediaId = mediaId,
            episodeId = episodeId,
            tmdbId = media?.tmdbId,
            imdbId = media?.imdbId,
            title = media?.title ?: fallbackTitle,
            season = epSeason,
            episode = epNumber,
        )
        activePreferredLanguage = progressEntry?.preferredAudioLanguage
            ?.takeIf { it.isNotBlank() }
            ?: container.ottWatchProgressStore.getPreferredAudioLanguage()
        activeOriginalLanguage = media?.originalLanguage?.trim().orEmpty()
        activePreferredProvider = progressEntry?.preferredProviderHint?.takeIf { it.isNotBlank() }.orEmpty()
        val storedResume = when {
            startFromBeginning -> 0L
            initialResumeMs > 0L -> initialResumeMs
            else -> progressEntry?.positionMs ?: container.ottWatchProgressStore.getResumePositionMs(
                mediaId = mediaId,
                episodeId = episodeId,
                tmdbId = media?.tmdbId,
                imdbId = media?.imdbId,
                title = media?.title ?: fallbackTitle,
                season = epSeason,
                episode = epNumber,
            )
        }

        val resolvedTitle = media?.title ?: progressEntry?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle
        val isEpisodeContext = !episodeId.isNullOrBlank() ||
            media?.type == MediaType.SERIES ||
            media?.type == MediaType.ANIME ||
            !media?.episodes.isNullOrEmpty()
        val matchedEpisode = media?.episodes?.firstOrNull {
            it.id == episodeId || (epSeason > 0 && epNumber > 0 && it.season == epSeason && it.episode == epNumber)
        }
        val resolvedSub = when {
            matchedEpisode != null -> "S${matchedEpisode.season} E${matchedEpisode.episode}  ${matchedEpisode.title}"
            isEpisodeContext -> fallbackSubtitle.replace(" · ", "  ").ifBlank { progressEntry?.subtitle.orEmpty() }
            else -> ""
        }
        val resolvedBackdrop = media?.backdrop?.takeIf { it.isNotBlank() }
            ?: progressEntry?.backdrop?.takeIf { it.isNotBlank() }
            ?: media?.poster?.takeIf { it.isNotBlank() }
            ?: progressEntry?.poster.orEmpty()
        val resolvedLogo = media?.logoUrl.orEmpty()
        val mediaEpisodes = media?.episodes?.sortedWith(compareBy({ it.season }, { it.episode })).orEmpty()
        val seasonNums = buildSeasonList(media)
        val isSeries = isEpisodeContext || seasonNums.isNotEmpty()

        val immediateSources = media?.sourcesForEpisode(episodeId).orEmpty()
            .ifEmpty { progressEntry?.fallbackSources.orEmpty() }
        if (immediateSources.isNotEmpty()) {
            activeRawSources = immediateSources
        }

        val initialSearchHint = immediateSources.firstOrNull()?.providerName?.let {
            "Searching ${compactProviderName(it)}"
        } ?: "Searching sources..."

        if (!cachedRanked.isNullOrEmpty()) {
            playedFromCache = true
            val preferredIdx = selectStreamIndexForPreference(cachedRanked, activePreferredLanguage, activePreferredProvider)
            _uiState.value = MoviePlayerUiState(
                title = resolvedTitle,
                subtitle = resolvedSub,
                backdropUrl = resolvedBackdrop,
                logoUrl = resolvedLogo,
                searchingSourceLabel = "",
                isSeriesContent = isSeries,
                seasonNumbers = seasonNums,
                episodes = mediaEpisodes,
                activeEpisodeId = episodeId,
                rankedStreams = cachedRanked,
                activeSourceIndex = preferredIdx,
            )
            playerManager.playStream(
                cachedRanked[preferredIdx],
                resumePositionMs = storedResume,
                preferredAudioLanguage = activePreferredLanguage,
                originalLanguage = activeOriginalLanguage,
            )
            if (cachedRanked.size < 4) {
                viewModelScope.launch {
                    val existingUrls = cachedRanked.map { it.resolvedUrl.trim() }.toHashSet()
                    val recovered = container.ottCatalogRepository.recoverSourcesForPlayback(
                        mediaId = mediaId,
                        episodeId = episodeId,
                        title = resolvedTitle,
                        imdbId = progressEntry?.imdbId ?: media?.imdbId,
                        tmdbId = progressEntry?.tmdbId ?: media?.tmdbId,
                        mediaType = progressEntry?.mediaType ?: media?.type ?: MediaType.UNKNOWN,
                        storedSources = immediateSources + progressEntry?.fallbackSources.orEmpty(),
                    )
                    if (recovered.isNotEmpty()) {
                        activeRawSources = (immediateSources + recovered).distinctBy { it.playUrl.trim() }
                        val extraReport = container.ottSourceResolver.resolveWithReport(recovered)
                        val newPlayable = extraReport.playableStreams.filter { it.resolvedUrl.trim() !in existingUrls }
                        if (newPlayable.isNotEmpty()) {
                            mergeStreamsIntoStatePreservingActive(newPlayable, finishResolving = true)
                            container.ottCatalogRepository.cacheResolvedStreams(
                                cacheKey,
                                _uiState.value.rankedStreams,
                            )
                        }
                    }
                }
            }
            return
        }

        _uiState.value = MoviePlayerUiState(
            title = resolvedTitle,
            subtitle = resolvedSub,
            backdropUrl = resolvedBackdrop,
            logoUrl = resolvedLogo,
            searchingSourceLabel = initialSearchHint,
            isSeriesContent = isSeries,
            seasonNumbers = seasonNums,
            episodes = mediaEpisodes,
            activeEpisodeId = episodeId,
            isResolvingSources = true,
            statusBanner = null,
        )

        container.nuvioScraperEngine.warmUpInBackground()

        viewModelScope.launch {
            val canStartResolvingImmediately = immediateSources.isNotEmpty() &&
                (!isSeries || !episodeId.isNullOrBlank() || !media?.episodes.isNullOrEmpty())

            var resolvedEnrichedMedia = media
            var resolvedEpId = episodeId

            val enrichJob = launch {
                var activeMedia = media
                var activeEpisodeId = episodeId
                val needsMetaOrLogo = activeMedia != null &&
                    activeMedia.type != MediaType.LIVE_TV &&
                    (activeMedia.logoUrl.isBlank() ||
                        activeMedia.imdbId.isNullOrBlank() ||
                        (isSeries && activeMedia.episodes.isEmpty()))

                if (needsMetaOrLogo && activeMedia != null) {
                    val enriched = container.ottCatalogRepository.enrichMediaDetailsIfNeeded(activeMedia.id)
                    if (enriched != null) {
                        activeMedia = enriched
                    }
                }
                if (isSeries && activeMedia != null && epSeason > 1 &&
                    activeMedia.episodes.none { it.season == epSeason && (epNumber <= 0 || it.episode == epNumber) }
                ) {
                    activeMedia = container.ottCatalogRepository.loadSeasonEpisodesIfNeeded(activeMedia.id, epSeason) ?: activeMedia
                }
                resolvedEnrichedMedia = activeMedia
                if (activeMedia != null) {
                    val sortedEps = activeMedia.episodes.sortedWith(compareBy({ it.season }, { it.episode }))
                    val selectedEp = if (activeEpisodeId.isNullOrBlank() && sortedEps.isNotEmpty()) {
                        sortedEps.first().also { firstEp ->
                            activeEpisodeId = firstEp.id
                            currentEpisodeId = firstEp.id
                            currentStreamCacheKey = MovieDetailViewModel.buildStreamCacheKey(mediaId, firstEp.id)
                        }
                    } else {
                        sortedEps.firstOrNull {
                            it.id == activeEpisodeId || (epSeason > 0 && epNumber > 0 && it.season == epSeason && it.episode == epNumber)
                        }?.also { foundEp ->
                            if (foundEp.id != activeEpisodeId) {
                                activeEpisodeId = foundEp.id
                                currentEpisodeId = foundEp.id
                            }
                        }
                    }
                    if (activeMedia.originalLanguage.isNotBlank()) {
                        activeOriginalLanguage = activeMedia.originalLanguage.trim()
                    }
                    resolvedEpId = activeEpisodeId
                    val updatedSeasons = buildSeasonList(activeMedia)
                    _uiState.update { cur ->
                        cur.copy(
                            backdropUrl = activeMedia.backdrop.ifBlank { activeMedia.poster }.ifBlank { cur.backdropUrl },
                            logoUrl = activeMedia.logoUrl.ifBlank { cur.logoUrl },
                            isSeriesContent = cur.isSeriesContent || updatedSeasons.isNotEmpty() || sortedEps.isNotEmpty(),
                            seasonNumbers = if (updatedSeasons.isNotEmpty()) updatedSeasons else cur.seasonNumbers,
                            episodes = if (sortedEps.isNotEmpty()) sortedEps else cur.episodes,
                            activeEpisodeId = activeEpisodeId ?: cur.activeEpisodeId,
                            subtitle = if (selectedEp != null) {
                                "S${selectedEp.season} E${selectedEp.episode}  ${selectedEp.title}"
                            } else {
                                cur.subtitle
                            },
                        )
                    }
                }
            }

            if (canStartResolvingImmediately) {
                activeRawSources = immediateSources
                _uiState.update {
                    it.copy(searchingSourceLabel = "Searching ${compactProviderName(immediateSources.first().providerName)}")
                }
                val immediateReport = resolveProgressiveWithRetry(
                    rawSources = immediateSources,
                    resumeAtMs = storedResume,
                    retryOnEmpty = false,
                )
                if (immediateReport.playableStreams.isNotEmpty()) {
                    container.ottCatalogRepository.cacheResolvedStreams(currentStreamCacheKey, immediateReport.playableStreams)
                    mergeStreamsIntoStatePreservingActive(immediateReport.playableStreams, finishResolving = true)
                    // Also discover any post-enrichment sources (e.g. Cinemeta/TMDB IMDb ID or Stremio endpoints)
                    // so the Sources list always includes ALL providers, never just a partial subset.
                    enrichJob.join()
                    val existingUrls = immediateSources.map { it.playUrl.trim() }.toHashSet()
                    val expandedRawSources = (resolvedEnrichedMedia?.sourcesForEpisode(resolvedEpId).orEmpty() +
                        container.ottCatalogRepository.recoverSourcesForPlayback(
                            mediaId = mediaId,
                            episodeId = resolvedEpId,
                            title = resolvedTitle,
                            imdbId = progressEntry?.imdbId ?: resolvedEnrichedMedia?.imdbId,
                            tmdbId = progressEntry?.tmdbId ?: resolvedEnrichedMedia?.tmdbId,
                            mediaType = progressEntry?.mediaType ?: resolvedEnrichedMedia?.type ?: MediaType.UNKNOWN,
                            storedSources = progressEntry?.fallbackSources.orEmpty(),
                        ))
                        .distinctBy { it.playUrl.trim() }
                    val extraNewSources = expandedRawSources.filter { it.playUrl.trim() !in existingUrls }
                    if (extraNewSources.isNotEmpty()) {
                        activeRawSources = (immediateSources + extraNewSources).distinctBy { it.playUrl.trim() }
                        val extraReport = container.ottSourceResolver.resolveWithReport(extraNewSources)
                        if (extraReport.playableStreams.isNotEmpty()) {
                            val combined = com.snv.ottplayer.ott.resolver.SourceResolver.sortRankedStreams(
                                attachExternalSubtitles(immediateReport.playableStreams + extraReport.playableStreams),
                                activePreferredLanguage,
                            )
                            container.ottCatalogRepository.cacheResolvedStreams(currentStreamCacheKey, combined)
                            mergeStreamsIntoStatePreservingActive(combined, finishResolving = true)
                        }
                    }
                    return@launch
                }
                // Immediate sources returned 0 playable links: join enrichment & gather full sources (including Nuvio + Stremio + DesiFlix) before retrying!
                enrichJob.join()
                val recoveredAll = (resolvedEnrichedMedia?.sourcesForEpisode(resolvedEpId).orEmpty() +
                    container.ottCatalogRepository.recoverSourcesForPlayback(
                        mediaId = mediaId,
                        episodeId = resolvedEpId,
                        title = resolvedTitle,
                        imdbId = progressEntry?.imdbId ?: resolvedEnrichedMedia?.imdbId,
                        tmdbId = progressEntry?.tmdbId ?: resolvedEnrichedMedia?.tmdbId,
                        mediaType = progressEntry?.mediaType ?: resolvedEnrichedMedia?.type ?: MediaType.UNKNOWN,
                        storedSources = progressEntry?.fallbackSources.orEmpty() + immediateSources,
                    ))
                    .distinctBy { it.playUrl.trim() }
                val fallbackSources = recoveredAll
                    .filter { src -> immediateSources.none { it.playUrl.trim() == src.playUrl.trim() } }
                    .ifEmpty { immediateSources }
                if (fallbackSources.isNotEmpty()) {
                    activeRawSources = (immediateSources + fallbackSources).distinctBy { it.playUrl.trim() }
                    val fallbackReport = resolveProgressiveWithRetry(
                        rawSources = fallbackSources,
                        resumeAtMs = storedResume,
                        retryOnEmpty = true,
                    )
                    if (fallbackReport.playableStreams.isNotEmpty()) {
                        container.ottCatalogRepository.cacheResolvedStreams(currentStreamCacheKey, fallbackReport.playableStreams)
                        mergeStreamsIntoStatePreservingActive(fallbackReport.playableStreams, finishResolving = true)
                        return@launch
                    }
                }
                if (!networkMonitor.isOnlineNow()) {
                    isWaitingForNetworkReconnect = true
                    _uiState.update {
                        it.copy(
                            isResolvingSources = false,
                            searchingSourceLabel = "Waiting for internet...",
                            statusBanner = "Internet disconnected · Auto-reconnecting when Wi-Fi returns...",
                            fatalError = null,
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isResolvingSources = false,
                            searchingSourceLabel = "",
                            statusBanner = null,
                            fatalError = "No playable stream returned.",
                            errorDetails = immediateReport.failureReasons.ifEmpty {
                                listOf("All tested servers timed out or returned non-video links.")
                            },
                        )
                    }
                }
                return@launch
            }

            enrichJob.join()
            val postEnrichSources = resolvedEnrichedMedia?.sourcesForEpisode(resolvedEpId).orEmpty()
                .ifEmpty { immediateSources }

            val recovered = container.ottCatalogRepository.recoverSourcesForPlayback(
                mediaId = mediaId,
                episodeId = resolvedEpId,
                title = resolvedTitle,
                imdbId = progressEntry?.imdbId ?: resolvedEnrichedMedia?.imdbId,
                tmdbId = progressEntry?.tmdbId ?: resolvedEnrichedMedia?.tmdbId,
                mediaType = progressEntry?.mediaType ?: resolvedEnrichedMedia?.type ?: MediaType.UNKNOWN,
                storedSources = postEnrichSources + progressEntry?.fallbackSources.orEmpty(),
            )
            val rawSources = (postEnrichSources + recovered)
                .distinctBy { it.playUrl.trim() }
                .sortedBy { it.priority }
            if (rawSources.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isResolvingSources = false,
                        searchingSourceLabel = "",
                        statusBanner = null,
                        fatalError = "No playable sources found.",
                        errorDetails = listOf("This title has 0 configured video URLs."),
                    )
                }
                return@launch
            }
            activeRawSources = rawSources
            val searchingText = "Searching ${compactProviderName(rawSources.first().providerName)}"
            _uiState.update { it.copy(searchingSourceLabel = searchingText) }
            val report = resolveProgressiveWithRetry(rawSources, resumeAtMs = storedResume)
            val ranked = report.playableStreams
            if (ranked.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isResolvingSources = false,
                        searchingSourceLabel = "",
                        statusBanner = null,
                        fatalError = "No playable stream returned.",
                        errorDetails = report.failureReasons.ifEmpty {
                            listOf("All tested servers timed out or returned non-video links.")
                        },
                    )
                }
                return@launch
            }
            container.ottCatalogRepository.cacheResolvedStreams(currentStreamCacheKey, ranked)
            mergeStreamsIntoStatePreservingActive(ranked, finishResolving = true)
        }
    }

    fun switchEpisode(episode: com.snv.ottplayer.ott.model.EpisodeItem) {
        playerManager.savePositionAndRelease(preservePosition = true)
        initializedOnce = false
        _uiState.update {
            it.copy(
                rankedStreams = emptyList(),
                activeSourceIndex = 0,
                fatalError = null,
                errorDetails = emptyList(),
                statusBanner = null,
            )
        }
        startOrResumePlayback(
            mediaId = currentMediaId,
            episodeId = episode.id,
            fallbackTitle = _uiState.value.title,
            fallbackSubtitle = "S${episode.season} E${episode.episode}  ${episode.title}",
            initialResumeMs = 0L,
        )
    }

    fun playNextEpisode(): Boolean {
        val eps = _uiState.value.episodes
        val curIdx = eps.indexOfFirst { it.id == _uiState.value.activeEpisodeId }
        val nextEp = if (curIdx >= 0 && curIdx + 1 < eps.size) eps[curIdx + 1] else null
        if (nextEp != null) {
            switchEpisode(nextEp)
            return true
        }
        return false
    }

    fun loadSeasonInPlayer(seasonNumber: Int) {
        if (currentMediaId.isBlank()) return
        val existing = _uiState.value.episodes.filter { it.season == seasonNumber }
        if (existing.isNotEmpty() && existing.any { it.stillUrl.isNotBlank() || it.airDate.isNotBlank() }) {
            return
        }
        _uiState.update { it.copy(isLoadingSeasonEpisodes = true) }
        viewModelScope.launch {
            val updated = runCatching {
                container.ottCatalogRepository.loadSeasonEpisodesIfNeeded(currentMediaId, seasonNumber)
            }.getOrNull()
            val sorted = updated?.episodes?.sortedWith(compareBy({ it.season }, { it.episode }))
            _uiState.update { cur ->
                cur.copy(
                    episodes = if (!sorted.isNullOrEmpty()) sorted else cur.episodes,
                    seasonNumbers = buildSeasonList(updated).ifEmpty { cur.seasonNumbers },
                    isLoadingSeasonEpisodes = false,
                )
            }
        }
    }

    private fun buildSeasonList(media: com.snv.ottplayer.ott.model.UnifiedMedia?): List<Int> {
        if (media == null) return emptyList()
        return (media.seasonsMeta.map { it.seasonNumber } + media.episodes.map { it.season })
            .distinct()
            .sortedWith(compareBy { if (it == 0) Int.MAX_VALUE else it })
    }

    private fun selectStreamIndexForPreference(
        streams: List<ResolvedMediaStream>,
        preferredLang: String,
        preferredProvider: String,
    ): Int {
        if (streams.isEmpty()) return 0
        if (preferredProvider.isNotBlank() && preferredLang.isNotBlank()) {
            val exactProviderAndLang = streams.indexOfFirst { s ->
                compactProviderName(s.source.providerName).equals(preferredProvider, ignoreCase = true) &&
                    com.snv.ottplayer.ott.resolver.SourceResolver.streamMatchesPreferredLanguage(s, preferredLang)
            }
            if (exactProviderAndLang >= 0) return exactProviderAndLang
        }
        if (preferredLang.isNotBlank()) {
            val langMatch = streams.indexOfFirst { s ->
                com.snv.ottplayer.ott.resolver.SourceResolver.streamMatchesPreferredLanguage(s, preferredLang)
            }
            if (langMatch >= 0) return langMatch
        }
        if (preferredProvider.isNotBlank()) {
            val provMatch = streams.indexOfFirst { s ->
                compactProviderName(s.source.providerName).equals(preferredProvider, ignoreCase = true)
            }
            if (provMatch >= 0) return provMatch
        }
        return 0
    }

    private suspend fun resolveProgressiveWithRetry(
        rawSources: List<com.snv.ottplayer.ott.model.MediaSource>,
        resumeAtMs: Long,
        retryOnEmpty: Boolean = true,
    ): com.snv.ottplayer.ott.resolver.SourceResolver.SourceResolutionReport {
        val playbackStarted = java.util.concurrent.atomic.AtomicBoolean(false)
        val prefLang = activePreferredLanguage
        val prefProvider = activePreferredProvider
        val first = container.ottSourceResolver.resolveProgressive(
            sources = rawSources,
            preferredLanguage = prefLang,
            onInitialPlayable = { initialBatch ->
                if (initialBatch.isNotEmpty() && playbackStarted.compareAndSet(false, true)) {
                    val enrichedBatch = attachExternalSubtitles(initialBatch)
                    val chosenIdx = selectStreamIndexForPreference(enrichedBatch, prefLang, prefProvider)
                    withContext(Dispatchers.Main) {
                        _uiState.update {
                            it.copy(
                                isResolvingSources = false,
                                rankedStreams = enrichedBatch,
                                activeSourceIndex = chosenIdx,
                                fallbackAttemptCount = 0,
                                statusBanner = null,
                                fatalError = null,
                                errorDetails = emptyList(),
                            )
                        }
                        playerManager.playStream(
                            enrichedBatch[chosenIdx],
                            resumePositionMs = resumeAtMs,
                            preferredAudioLanguage = prefLang,
                            originalLanguage = activeOriginalLanguage,
                        )
                    }
                }
            },
            onStreamsUpdated = { updatedBatch ->
                val enrichedBatch = attachExternalSubtitles(updatedBatch)
                withContext(Dispatchers.Main) {
                    mergeStreamsIntoStatePreservingActive(enrichedBatch, finishResolving = false)
                }
            },
        )
        if (first.playableStreams.isNotEmpty()) {
            val enrichedPlayable = attachExternalSubtitles(first.playableStreams)
            container.ottCatalogRepository.cacheResolvedStreams(currentStreamCacheKey, enrichedPlayable)
            if (playbackStarted.compareAndSet(false, true)) {
                val chosenIdx = selectStreamIndexForPreference(enrichedPlayable, prefLang, prefProvider)
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            isResolvingSources = false,
                            rankedStreams = enrichedPlayable,
                            activeSourceIndex = chosenIdx,
                            fallbackAttemptCount = 0,
                            statusBanner = null,
                            fatalError = null,
                            errorDetails = emptyList(),
                        )
                    }
                    playerManager.playStream(
                        enrichedPlayable[chosenIdx],
                        resumePositionMs = resumeAtMs,
                        preferredAudioLanguage = prefLang,
                        originalLanguage = activeOriginalLanguage,
                    )
                }
            }
            return first.copy(playableStreams = enrichedPlayable)
        }
        if (!retryOnEmpty) {
            return first
        }
        kotlinx.coroutines.delay(250L)
        _uiState.update { it.copy(statusBanner = "Retrying stream servers...") }
        val retry = container.ottSourceResolver.resolveWithReport(rawSources)
        val enrichedRetry = com.snv.ottplayer.ott.resolver.SourceResolver.sortRankedStreams(
            attachExternalSubtitles(retry.playableStreams),
            prefLang,
        )
        if (enrichedRetry.isNotEmpty() && playbackStarted.compareAndSet(false, true)) {
            val chosenIdx = selectStreamIndexForPreference(enrichedRetry, prefLang, prefProvider)
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        isResolvingSources = false,
                        rankedStreams = enrichedRetry,
                        activeSourceIndex = chosenIdx,
                        fallbackAttemptCount = 0,
                        statusBanner = null,
                        fatalError = null,
                        errorDetails = emptyList(),
                    )
                }
                playerManager.playStream(
                    enrichedRetry[chosenIdx],
                    resumePositionMs = resumeAtMs,
                    preferredAudioLanguage = prefLang,
                    originalLanguage = activeOriginalLanguage,
                )
            }
        }
        return retry.copy(playableStreams = enrichedRetry)
    }

    private fun attachExternalSubtitles(streams: List<ResolvedMediaStream>): List<ResolvedMediaStream> {
        val ext = activeExternalSubtitles
        if (ext.isEmpty()) return streams
        return streams.map { stream ->
            val merged = (stream.subtitles + ext).distinctBy { it.url.trim() }
            if (merged.size == stream.subtitles.size) stream else stream.copy(subtitles = merged)
        }
    }

    private fun mergeStreamsIntoStatePreservingActive(
        updated: List<ResolvedMediaStream>,
        finishResolving: Boolean,
    ) {
        var autoUpgradeTarget: ResolvedMediaStream? = null
        val prefLang = activePreferredLanguage
        val telemetryNow = playerManager.telemetry.value
        val canSafelyUpgradeLanguage = !userManuallySelectedSource &&
            !telemetryNow.hasFirstFrame &&
            telemetryNow.positionMs < 3_500L &&
            prefLang.isNotBlank()

        _uiState.update { cur ->
            val currentActive = cur.activeStream
            val currentActiveUrl = currentActive?.resolvedUrl
            val unionRaw = (cur.rankedStreams + updated)
                .distinctBy { it.resolvedUrl.trim() }
            val sortedStreams = com.snv.ottplayer.ott.resolver.SourceResolver.sortRankedStreams(
                items = attachExternalSubtitles(unionRaw),
                preferredLanguage = prefLang,
            )
            val finalList = if (currentActiveUrl != null && sortedStreams.none { it.resolvedUrl == currentActiveUrl }) {
                listOfNotNull(currentActive) + sortedStreams
            } else {
                sortedStreams
            }
            val shouldUpgradeToPref = canSafelyUpgradeLanguage &&
                currentActive != null &&
                !com.snv.ottplayer.ott.resolver.SourceResolver.streamMatchesPreferredLanguage(currentActive, prefLang) &&
                finalList.any { com.snv.ottplayer.ott.resolver.SourceResolver.streamMatchesPreferredLanguage(it, prefLang) }

            val targetIdx = if (shouldUpgradeToPref) {
                selectStreamIndexForPreference(finalList, prefLang, activePreferredProvider).also { idx ->
                    autoUpgradeTarget = finalList.getOrNull(idx)
                }
            } else if (currentActiveUrl != null) {
                finalList.indexOfFirst { it.resolvedUrl == currentActiveUrl }.coerceAtLeast(0)
            } else {
                0
            }
            cur.copy(
                isResolvingSources = if (finishResolving) false else cur.isResolvingSources,
                rankedStreams = finalList,
                activeSourceIndex = targetIdx,
            )
        }
        autoUpgradeTarget?.let { upgraded ->
            playerManager.playStream(
                upgraded,
                resumePositionMs = playerManager.lastSavedPositionMs,
                preferredAudioLanguage = prefLang,
                originalLanguage = activeOriginalLanguage,
            )
        }
    }

    fun refreshSources() {
        container.ottCatalogRepository.invalidateResolvedStreams(currentStreamCacheKey)
        browserUaRetriedUrls.clear()
        runtimeFailureLog.clear()
        val media = container.ottCatalogRepository.findMediaByIdOrTitle(currentMediaId, _uiState.value.title)
        val storedSources = media?.sourcesForEpisode(currentEpisodeId).orEmpty()
        _uiState.update {
            it.copy(
                isResolvingSources = true,
                fatalError = null,
                errorDetails = emptyList(),
                statusBanner = "Refreshing streams...",
            )
        }
        val resumeAt = playerManager.lastSavedPositionMs
        viewModelScope.launch {
            val recovered = container.ottCatalogRepository.recoverSourcesForPlayback(
                mediaId = currentMediaId,
                episodeId = currentEpisodeId,
                title = _uiState.value.title,
                imdbId = media?.imdbId,
                tmdbId = media?.tmdbId,
                mediaType = media?.type ?: MediaType.UNKNOWN,
                storedSources = activeRawSources,
            )
            val raw = (storedSources + recovered + activeRawSources).distinctBy { it.playUrl.trim() }
            if (raw.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isResolvingSources = false,
                        fatalError = "No playable sources found.",
                        errorDetails = listOf("This title has 0 configured video URLs."),
                    )
                }
                return@launch
            }
            activeRawSources = raw
            val report = resolveProgressiveWithRetry(raw, resumeAtMs = resumeAt)
            val fresh = report.playableStreams
            if (fresh.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isResolvingSources = false,
                        statusBanner = null,
                        fatalError = "No playable stream returned.",
                        errorDetails = report.failureReasons.ifEmpty {
                            listOf("All tested servers timed out or returned non-video links.")
                        },
                    )
                }
                return@launch
            }
            container.ottCatalogRepository.cacheResolvedStreams(currentStreamCacheKey, fresh)
            mergeStreamsIntoStatePreservingActive(fresh, finishResolving = true)
        }
    }

    fun selectManualSource(index: Int) {
        val streams = _uiState.value.rankedStreams
        if (index !in streams.indices) return
        val chosen = streams[index]
        userManuallySelectedSource = true
        activePreferredProvider = compactProviderName(chosen.source.providerName)
        val explicitPrimaryLang = chosen.languages.firstOrNull { !it.equals("Dual Audio", ignoreCase = true) }
        if (!explicitPrimaryLang.isNullOrBlank()) {
            activePreferredLanguage = explicitPrimaryLang
            container.ottWatchProgressStore.setPreferredAudioLanguage(explicitPrimaryLang)
        }
        val resumeAt = playerManager.lastSavedPositionMs
        _uiState.update {
            it.copy(
                activeSourceIndex = index,
                fallbackAttemptCount = 0,
                fatalError = null,
                errorDetails = emptyList(),
                statusBanner = "Switched to ${chosen.source.providerName} (${chosen.qualityLabel})",
            )
        }
        playerManager.playStream(
            chosen,
            resumePositionMs = resumeAt,
            preferredAudioLanguage = activePreferredLanguage,
            originalLanguage = activeOriginalLanguage,
        )
        saveWatchCheckpoint(resumeAt, playerManager.telemetry.value.durationMs)
    }

    fun selectAudioTrack(option: VodTrackOption) {
        val canonicalLang = option.label.substringBefore(" (").trim()
        if (canonicalLang.isNotBlank() && !canonicalLang.startsWith("Audio ", ignoreCase = true)) {
            activePreferredLanguage = canonicalLang
            container.ottWatchProgressStore.setPreferredAudioLanguage(canonicalLang)
        }
        playerManager.selectAudioTrack(option)
        _uiState.update { it.copy(statusBanner = "Audio: ${option.label}") }
        saveWatchCheckpoint(playerManager.lastSavedPositionMs, playerManager.telemetry.value.durationMs)
    }

    fun selectSubtitleTrack(option: VodTrackOption?) {
        playerManager.selectSubtitleTrack(option)
        _uiState.update { it.copy(statusBanner = "Subtitles: ${option?.label ?: "Off"}") }
    }

    fun selectVideoQuality(option: VodTrackOption?) {
        playerManager.selectVideoQuality(option)
        _uiState.update { it.copy(statusBanner = "Quality: ${option?.label ?: "Auto"}") }
    }

    fun cycleResizeMode() {
        val mode = playerManager.cycleResizeMode()
        _uiState.update { it.copy(statusBanner = "Screen: ${mode.label}") }
    }

    fun setResizeMode(mode: com.snv.ottplayer.ott.model.VodResizeMode) {
        playerManager.setResizeMode(mode)
        _uiState.update { it.copy(statusBanner = "Screen: ${mode.label}") }
    }

    fun cyclePlaybackSpeed() {
        val spd = playerManager.cyclePlaybackSpeed()
        val label = if (spd == 1.0f || spd == 2.0f) "${spd.toInt()}x" else "${spd}x"
        _uiState.update { it.copy(statusBanner = "Speed: $label") }
    }

    fun setPlaybackSpeed(speed: Float) {
        playerManager.setPlaybackSpeed(speed)
        val label = when (speed) {
            1.0f -> "Normal"
            2.0f -> "2x"
            else -> "${speed}x"
        }
        _uiState.update { it.copy(statusBanner = "Speed: $label") }
    }

    fun retryActiveOrFallback() {
        val streams = _uiState.value.rankedStreams
        val active = streams.getOrNull(_uiState.value.activeSourceIndex)
        if (active == null) {
            refreshSources()
            return
        }
        _uiState.update {
            it.copy(
                fatalError = null,
                errorDetails = emptyList(),
                statusBanner = "Reconnecting...",
            )
        }
        playerManager.playStream(
            active,
            resumePositionMs = playerManager.lastSavedPositionMs,
            preferredAudioLanguage = activePreferredLanguage,
            originalLanguage = activeOriginalLanguage,
        )
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    private fun isNetworkDisconnectError(error: PlaybackException): Boolean {
        if (!networkMonitor.isOnlineNow()) return true
        if (error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        ) {
            return true
        }
        return generateSequence<Throwable>(error) { it.cause }.any {
            it is java.net.UnknownHostException ||
                it is java.net.ConnectException ||
                it is java.net.SocketTimeoutException ||
                it is java.net.SocketException
        }
    }

    private fun handlePlaybackError(error: PlaybackException, reason: String) {
        val current = _uiState.value
        val activeStream = current.activeStream

        // If Wi-Fi / Mobile data dropped, pause cleanly and auto-resume from last position when network returns
        if (!networkMonitor.isOnlineNow() && activeStream != null) {
            isWaitingForNetworkReconnect = true
            _uiState.update {
                it.copy(
                    statusBanner = "Internet disconnected · Auto-reconnecting when back online...",
                    fatalError = null,
                )
            }
            return
        }

        // On transient network jitter while online, give active stream one quick 2s reconnect before switching mirrors
        if (isNetworkDisconnectError(error) && activeStream != null && !isWaitingForNetworkReconnect && current.fallbackAttemptCount == 0) {
            isWaitingForNetworkReconnect = true
            _uiState.update {
                it.copy(
                    fallbackAttemptCount = 1,
                    statusBanner = "Weak signal · Reconnecting...",
                    fatalError = null,
                )
            }
            pendingReconnectJob?.cancel()
            pendingReconnectJob = viewModelScope.launch {
                delay(2_000L)
                if (networkMonitor.isOnlineNow() && isWaitingForNetworkReconnect) {
                    isWaitingForNetworkReconnect = false
                    playerManager.playStream(
                        activeStream,
                        resumePositionMs = playerManager.lastSavedPositionMs,
                        preferredAudioLanguage = activePreferredLanguage,
                        originalLanguage = activeOriginalLanguage,
                    )
                }
            }
            return
        }

        isWaitingForNetworkReconnect = false
        val failedSourceName = activeStream?.source?.providerName ?: "Source"
        val logEntry = "$failedSourceName: $reason"
        if (logEntry !in runtimeFailureLog) {
            runtimeFailureLog.add(logEntry)
        }

        val httpError = generateSequence<Throwable>(error) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()
        val isAuthOrForbidden = httpError?.responseCode in listOf(401, 403, 410, 458) ||
            reason.contains("403", ignoreCase = true) ||
            reason.contains("401", ignoreCase = true)

        if (isAuthOrForbidden && activeStream != null && browserUaRetriedUrls.add(activeStream.resolvedUrl.trim())) {
            val browserHeaders = com.snv.ottplayer.ott.resolver.SourceResolver.buildBrowserRetryHeaders(
                url = activeStream.resolvedUrl,
                existingHeaders = activeStream.headers,
            )
            val updatedStream = activeStream.copy(headers = browserHeaders)
            _uiState.update { cur ->
                val list = cur.rankedStreams.toMutableList()
                if (cur.activeSourceIndex in list.indices) {
                    list[cur.activeSourceIndex] = updatedStream
                }
                cur.copy(
                    rankedStreams = list,
                    statusBanner = "Bypassing CDN block · Retrying...",
                    fatalError = null,
                )
            }
            playerManager.playStream(
                updatedStream,
                resumePositionMs = playerManager.lastSavedPositionMs,
                preferredAudioLanguage = activePreferredLanguage,
                originalLanguage = activeOriginalLanguage,
            )
            return
        }

        val nextIndex = current.activeSourceIndex + 1
        val nextAttemptCount = current.fallbackAttemptCount + 1

        if (nextAttemptCount <= MAX_AUTO_FALLBACK_ATTEMPTS && nextIndex < current.rankedStreams.size) {
            val backup = current.rankedStreams[nextIndex]
            _uiState.update {
                it.copy(
                    activeSourceIndex = nextIndex,
                    fallbackAttemptCount = nextAttemptCount,
                    statusBanner = "Auto-switched to ${compactProviderName(backup.source.providerName)} (${backup.qualityLabel})",
                    fatalError = null,
                    errorDetails = runtimeFailureLog.toList(),
                )
            }
            playerManager.playStream(
                backup,
                resumePositionMs = playerManager.lastSavedPositionMs,
                preferredAudioLanguage = activePreferredLanguage,
                originalLanguage = activeOriginalLanguage,
            )
        } else if ((playedFromCache || isAuthOrForbidden) && !hasAttemptedLiveReResolve) {
            // Cached or short-lived CDN tokens (403/410) can expire; evict cache and fetch fresh stream URLs once
            hasAttemptedLiveReResolve = true
            playedFromCache = false
            browserUaRetriedUrls.clear()
            container.ottCatalogRepository.invalidateResolvedStreams(currentStreamCacheKey)
            val mediaObj = container.ottCatalogRepository.findMediaByIdOrTitle(currentMediaId, _uiState.value.title)
            val rawSources = (mediaObj?.sourcesForEpisode(currentEpisodeId).orEmpty() + activeRawSources)
                .distinctBy { it.playUrl.trim() }
            if (rawSources.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        isResolvingSources = true,
                        statusBanner = "Refreshing expired stream tokens...",
                        fatalError = null,
                    )
                }
                viewModelScope.launch {
                    val freshSources = (rawSources + container.ottCatalogRepository.recoverSourcesForPlayback(
                        mediaId = currentMediaId,
                        episodeId = currentEpisodeId,
                        title = _uiState.value.title,
                        imdbId = mediaObj?.imdbId,
                        tmdbId = mediaObj?.tmdbId,
                        mediaType = mediaObj?.type ?: MediaType.UNKNOWN,
                        storedSources = rawSources,
                    )).distinctBy { it.playUrl.trim() }
                    val report = container.ottSourceResolver.resolveWithReport(freshSources)
                    val freshRanked = com.snv.ottplayer.ott.resolver.SourceResolver.sortRankedStreams(
                        attachExternalSubtitles(report.playableStreams),
                        activePreferredLanguage,
                    )
                    if (freshRanked.isNotEmpty()) {
                        container.ottCatalogRepository.cacheResolvedStreams(currentStreamCacheKey, freshRanked)
                        _uiState.update {
                            it.copy(
                                isResolvingSources = false,
                                rankedStreams = freshRanked,
                                activeSourceIndex = 0,
                                fallbackAttemptCount = 0,
                                statusBanner = null,
                                fatalError = null,
                                errorDetails = emptyList(),
                            )
                        }
                        playerManager.playStream(
                            freshRanked.first(),
                            resumePositionMs = playerManager.lastSavedPositionMs,
                            preferredAudioLanguage = activePreferredLanguage,
                            originalLanguage = activeOriginalLanguage,
                        )
                    } else {
                        _uiState.update {
                            it.copy(
                                isResolvingSources = false,
                                statusBanner = null,
                                fatalError = reason.ifBlank { error.localizedMessage ?: "Playback failed across all tested sources." },
                                errorDetails = (runtimeFailureLog + report.failureReasons).distinct(),
                            )
                        }
                    }
                }
            } else {
                _uiState.update {
                    it.copy(
                        statusBanner = null,
                        fatalError = reason.ifBlank { error.localizedMessage ?: "Playback failed across all tested sources." },
                        errorDetails = runtimeFailureLog.toList(),
                    )
                }
            }
        } else {
            _uiState.update {
                it.copy(
                    statusBanner = null,
                    fatalError = reason.ifBlank { error.localizedMessage ?: "Playback failed across all tested sources." },
                    errorDetails = runtimeFailureLog.toList(),
                )
            }
        }
    }

    private fun saveWatchCheckpoint(posMs: Long, durMs: Long) {
        if (currentMediaId.isBlank() || posMs < 5_000L) return
        val snap = _uiState.value
        val media = container.ottCatalogRepository.findMediaByIdOrTitle(currentMediaId, snap.title)
        val (epSeason, epNumber) = com.snv.ottplayer.ott.data.OttWatchProgressStore.extractSeasonEpisode(currentEpisodeId)
        val existingEntry = container.ottWatchProgressStore.getProgressItem(
            mediaId = currentMediaId,
            episodeId = currentEpisodeId,
            tmdbId = media?.tmdbId,
            imdbId = media?.imdbId,
            title = snap.title.ifBlank { media?.title.orEmpty() },
            season = epSeason,
            episode = epNumber,
        )
        val resolvedEp = media?.episodes?.firstOrNull { it.id == currentEpisodeId }
        val persistedSources = (media?.sourcesForEpisode(currentEpisodeId).orEmpty()
            .ifEmpty { activeRawSources }
            .ifEmpty { existingEntry?.fallbackSources.orEmpty() })
            .distinctBy { it.playUrl.trim() }
            .take(8)
        container.ottWatchProgressStore.saveProgress(
            VodWatchProgressItem(
                mediaId = currentMediaId,
                episodeId = currentEpisodeId,
                season = resolvedEp?.season ?: epSeason.takeIf { it > 0 } ?: existingEntry?.season ?: 0,
                episode = resolvedEp?.episode ?: epNumber.takeIf { it > 0 } ?: existingEntry?.episode ?: 0,
                title = snap.title.ifBlank { media?.title.orEmpty() },
                subtitle = snap.subtitle,
                backdrop = media?.backdrop?.takeIf { it.isNotBlank() } ?: existingEntry?.backdrop.orEmpty(),
                poster = media?.poster?.takeIf { it.isNotBlank() } ?: existingEntry?.poster.orEmpty(),
                positionMs = posMs,
                durationMs = durMs,
                updatedAtMs = System.currentTimeMillis(),
                mediaType = media?.type ?: existingEntry?.mediaType ?: com.snv.ottplayer.ott.model.MediaType.UNKNOWN,
                imdbId = media?.imdbId ?: existingEntry?.imdbId,
                tmdbId = media?.tmdbId ?: existingEntry?.tmdbId,
                year = media?.year ?: existingEntry?.year,
                fallbackSources = persistedSources,
                preferredAudioLanguage = activePreferredLanguage,
                preferredProviderHint = activePreferredProvider,
            ),
        )
    }

    fun onPauseOrStop() {
        playerManager.savePositionAndRelease()
    }

    override fun onCleared() {
        pendingReconnectJob?.cancel()
        networkMonitor.close()
        playerManager.savePositionAndRelease()
        super.onCleared()
    }

    class Factory(
        private val app: Application,
        private val container: AppContainer,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MoviePlayerViewModel(app, container) as T
        }
    }
}
