package com.snv.ottplayer.ott.ui

import android.app.Application
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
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
        const val MAX_AUTO_FALLBACK_ATTEMPTS = 3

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
    private var activePreferredProvider: String = ""
    private var userManuallySelectedSource: Boolean = false

    @Volatile
    private var isWaitingForNetworkReconnect: Boolean = false
    private var pendingReconnectJob: Job? = null
    private val runtimeFailureLog = mutableListOf<String>()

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
            )
            return
        }

        initializedOnce = true
        userManuallySelectedSource = false
        val cacheKey = MovieDetailViewModel.buildStreamCacheKey(mediaId, episodeId)
        currentStreamCacheKey = cacheKey
        playedFromCache = false
        hasAttemptedLiveReResolve = false
        val cachedRanked = container.ottCatalogRepository.getCachedResolvedStreams(cacheKey)
        val media = container.ottCatalogRepository.findMediaByIdOrTitle(mediaId, fallbackTitle)
        val (epSeason, epNumber) = com.snv.ottplayer.ott.data.OttWatchProgressStore.extractSeasonEpisode(episodeId)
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
            )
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
                val immediateReport = resolveProgressiveWithRetry(immediateSources, resumeAtMs = storedResume)
                if (immediateReport.playableStreams.isNotEmpty()) {
                    container.ottCatalogRepository.cacheResolvedStreams(currentStreamCacheKey, immediateReport.playableStreams)
                    mergeStreamsIntoStatePreservingActive(immediateReport.playableStreams, finishResolving = true)
                    return@launch
                }
                // Fallback if immediate sources returned 0 playable streams while enrichment discovered richer IDs/sources
                enrichJob.join()
                val fallbackSources = (resolvedEnrichedMedia?.sourcesForEpisode(resolvedEpId).orEmpty() +
                    container.ottCatalogRepository.recoverSourcesForPlayback(
                        mediaId = mediaId,
                        episodeId = resolvedEpId,
                        title = resolvedTitle,
                        imdbId = progressEntry?.imdbId ?: resolvedEnrichedMedia?.imdbId,
                        tmdbId = progressEntry?.tmdbId ?: resolvedEnrichedMedia?.tmdbId,
                        mediaType = progressEntry?.mediaType ?: resolvedEnrichedMedia?.type ?: MediaType.UNKNOWN,
                        storedSources = progressEntry?.fallbackSources.orEmpty(),
                    ))
                    .distinctBy { "${it.providerName}|${it.playUrl}" }
                    .filter { src -> immediateSources.none { it.playUrl == src.playUrl } }
                if (fallbackSources.isNotEmpty()) {
                    activeRawSources = (immediateSources + fallbackSources).distinctBy { it.playUrl }
                    val fallbackReport = resolveProgressiveWithRetry(fallbackSources, resumeAtMs = storedResume)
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

            val rawSources = postEnrichSources.ifEmpty {
                container.ottCatalogRepository.recoverSourcesForPlayback(
                    mediaId = mediaId,
                    episodeId = resolvedEpId,
                    title = resolvedTitle,
                    imdbId = progressEntry?.imdbId ?: resolvedEnrichedMedia?.imdbId,
                    tmdbId = progressEntry?.tmdbId ?: resolvedEnrichedMedia?.tmdbId,
                    mediaType = progressEntry?.mediaType ?: resolvedEnrichedMedia?.type ?: MediaType.UNKNOWN,
                    storedSources = progressEntry?.fallbackSources.orEmpty(),
                )
            }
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
    ): com.snv.ottplayer.ott.resolver.SourceResolver.SourceResolutionReport {
        val playbackStarted = java.util.concurrent.atomic.AtomicBoolean(false)
        val prefLang = activePreferredLanguage
        val prefProvider = activePreferredProvider
        val first = container.ottSourceResolver.resolveProgressive(
            sources = rawSources,
            preferredLanguage = prefLang,
            onInitialPlayable = { initialBatch ->
                if (initialBatch.isNotEmpty() && playbackStarted.compareAndSet(false, true)) {
                    val chosenIdx = selectStreamIndexForPreference(initialBatch, prefLang, prefProvider)
                    withContext(Dispatchers.Main) {
                        _uiState.update {
                            it.copy(
                                isResolvingSources = false,
                                rankedStreams = initialBatch,
                                activeSourceIndex = chosenIdx,
                                fallbackAttemptCount = 0,
                                statusBanner = null,
                                fatalError = null,
                                errorDetails = emptyList(),
                            )
                        }
                        playerManager.playStream(
                            initialBatch[chosenIdx],
                            resumePositionMs = resumeAtMs,
                            preferredAudioLanguage = prefLang,
                        )
                    }
                }
            },
            onStreamsUpdated = { updatedBatch ->
                withContext(Dispatchers.Main) {
                    mergeStreamsIntoStatePreservingActive(updatedBatch, finishResolving = false)
                }
            },
        )
        if (first.playableStreams.isNotEmpty()) {
            container.ottCatalogRepository.cacheResolvedStreams(currentStreamCacheKey, first.playableStreams)
            if (playbackStarted.compareAndSet(false, true)) {
                val chosenIdx = selectStreamIndexForPreference(first.playableStreams, prefLang, prefProvider)
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            isResolvingSources = false,
                            rankedStreams = first.playableStreams,
                            activeSourceIndex = chosenIdx,
                            fallbackAttemptCount = 0,
                            statusBanner = null,
                            fatalError = null,
                            errorDetails = emptyList(),
                        )
                    }
                    playerManager.playStream(
                        first.playableStreams[chosenIdx],
                        resumePositionMs = resumeAtMs,
                        preferredAudioLanguage = prefLang,
                    )
                }
            }
            return first
        }
        kotlinx.coroutines.delay(250L)
        _uiState.update { it.copy(statusBanner = "Retrying stream servers...") }
        val retry = container.ottSourceResolver.resolveWithReport(rawSources)
        if (retry.playableStreams.isNotEmpty() && playbackStarted.compareAndSet(false, true)) {
            val chosenIdx = selectStreamIndexForPreference(retry.playableStreams, prefLang, prefProvider)
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        isResolvingSources = false,
                        rankedStreams = retry.playableStreams,
                        activeSourceIndex = chosenIdx,
                        fallbackAttemptCount = 0,
                        statusBanner = null,
                        fatalError = null,
                        errorDetails = emptyList(),
                    )
                }
                playerManager.playStream(
                    retry.playableStreams[chosenIdx],
                    resumePositionMs = resumeAtMs,
                    preferredAudioLanguage = prefLang,
                )
            }
        }
        return retry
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
            val finalList = if (currentActiveUrl != null && updated.none { it.resolvedUrl == currentActiveUrl }) {
                (listOfNotNull(currentActive) + updated).distinctBy { it.resolvedUrl.trim() }
            } else {
                updated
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
            )
        }
    }

    fun refreshSources() {
        container.ottCatalogRepository.invalidateResolvedStreams(currentStreamCacheKey)
        val raw = container.ottCatalogRepository.findMediaByIdOrTitle(currentMediaId, _uiState.value.title)
            ?.sourcesForEpisode(currentEpisodeId)
            ?.ifEmpty { activeRawSources }
            ?: activeRawSources
        if (raw.isEmpty()) {
            _uiState.update {
                it.copy(
                    isResolvingSources = false,
                    fatalError = "No playable sources found.",
                    errorDetails = listOf("This title has 0 configured video URLs."),
                )
            }
            return
        }
        val resumeAt = playerManager.lastSavedPositionMs
        _uiState.update {
            it.copy(
                isResolvingSources = true,
                fatalError = null,
                errorDetails = emptyList(),
                statusBanner = "Refreshing streams...",
            )
        }
        viewModelScope.launch {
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
        playerManager.playStream(active, resumePositionMs = playerManager.lastSavedPositionMs)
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
                    )
                }
            }
            return
        }

        isWaitingForNetworkReconnect = false
        val failedSourceName = activeStream?.source?.providerName ?: "Source"
        runtimeFailureLog.add("$failedSourceName: $reason")

        val nextIndex = current.activeSourceIndex + 1
        val nextAttemptCount = current.fallbackAttemptCount + 1

        if (nextAttemptCount <= MAX_AUTO_FALLBACK_ATTEMPTS && nextIndex < current.rankedStreams.size) {
            val backup = current.rankedStreams[nextIndex]
            _uiState.update {
                it.copy(
                    activeSourceIndex = nextIndex,
                    fallbackAttemptCount = nextAttemptCount,
                    statusBanner = "Auto-switched to ${backup.source.providerName} (${backup.qualityLabel})",
                    fatalError = null,
                    errorDetails = runtimeFailureLog.toList(),
                )
            }
            playerManager.playStream(backup, resumePositionMs = playerManager.lastSavedPositionMs)
        } else if (playedFromCache && !hasAttemptedLiveReResolve) {
            // Cached presigned CDN links can expire; silently evict and fetch fresh stream URLs once
            hasAttemptedLiveReResolve = true
            playedFromCache = false
            container.ottCatalogRepository.invalidateResolvedStreams(currentStreamCacheKey)
            val rawSources = container.ottCatalogRepository.findMediaByIdOrTitle(currentMediaId, _uiState.value.title)
                ?.sourcesForEpisode(currentEpisodeId)
                ?.ifEmpty { activeRawSources }
                ?: activeRawSources
            if (rawSources.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        isResolvingSources = true,
                        statusBanner = "Refreshing stream links...",
                        fatalError = null,
                    )
                }
                viewModelScope.launch {
                    val report = container.ottSourceResolver.resolveWithReport(rawSources)
                    val freshRanked = report.playableStreams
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
                        playerManager.playStream(freshRanked.first(), resumePositionMs = playerManager.lastSavedPositionMs)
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
