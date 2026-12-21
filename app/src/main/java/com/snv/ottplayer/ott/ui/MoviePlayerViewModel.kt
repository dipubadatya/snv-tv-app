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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MoviePlayerUiState(
    val title: String = "",
    val subtitle: String = "",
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
    }

    val isTvDevice: Boolean = DeviceCapabilityDetector.detect(application).isTv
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
    ) {
        currentMediaId = mediaId
        currentEpisodeId = episodeId

        val stateNow = _uiState.value
        val activeStream = stateNow.activeStream
        if (initializedOnce && activeStream != null) {
            playerManager.playStream(activeStream, resumePositionMs = playerManager.lastSavedPositionMs)
            return
        }

        initializedOnce = true
        val cacheKey = MovieDetailViewModel.buildStreamCacheKey(mediaId, episodeId)
        currentStreamCacheKey = cacheKey
        playedFromCache = false
        hasAttemptedLiveReResolve = false
        val cachedRanked = container.ottCatalogRepository.getCachedResolvedStreams(cacheKey)
        val media = container.ottCatalogRepository.findMediaByIdOrTitle(mediaId, fallbackTitle)
        val progressEntry = container.ottWatchProgressStore.getProgressItem(mediaId, episodeId)
        val storedResume = if (initialResumeMs > 0L) {
            initialResumeMs
        } else {
            progressEntry?.positionMs ?: container.ottWatchProgressStore.getResumePositionMs(mediaId, episodeId)
        }

        val resolvedTitle = media?.title ?: progressEntry?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle
        val resolvedSub = fallbackSubtitle.ifBlank {
            progressEntry?.subtitle?.takeIf { it.isNotBlank() }
                ?: listOfNotNull(media?.year?.toString(), media?.genres?.firstOrNull()).joinToString(" · ")
        }

        val immediateSources = media?.sourcesForEpisode(episodeId).orEmpty()
            .ifEmpty { progressEntry?.fallbackSources.orEmpty() }
        if (immediateSources.isNotEmpty()) {
            activeRawSources = immediateSources
        }

        if (!cachedRanked.isNullOrEmpty()) {
            playedFromCache = true
            _uiState.value = MoviePlayerUiState(
                title = resolvedTitle,
                subtitle = resolvedSub,
                rankedStreams = cachedRanked,
                activeSourceIndex = 0,
            )
            playerManager.playStream(cachedRanked.first(), resumePositionMs = storedResume)
            return
        }

        _uiState.value = MoviePlayerUiState(
            title = resolvedTitle,
            subtitle = resolvedSub,
            isResolvingSources = true,
            statusBanner = if (immediateSources.isEmpty()) "Finding streams..." else "Fetching sources...",
        )

        viewModelScope.launch {
            var activeMedia = media
            var activeEpisodeId = episodeId
            val needsEpisodeHydration = activeEpisodeId.isNullOrBlank() &&
                activeMedia != null &&
                (activeMedia.type == MediaType.SERIES || activeMedia.type == MediaType.ANIME) &&
                activeMedia.episodes.isEmpty()

            if (needsEpisodeHydration && activeMedia != null) {
                _uiState.update { it.copy(statusBanner = "Loading episode sources...") }
                val enriched = container.ottCatalogRepository.enrichMediaDetailsIfNeeded(activeMedia.id)
                if (enriched != null) {
                    activeMedia = enriched
                    val firstEp = enriched.episodes.minWithOrNull(compareBy({ it.season }, { it.episode }))
                    if (firstEp != null) {
                        activeEpisodeId = firstEp.id
                        currentEpisodeId = firstEp.id
                        currentStreamCacheKey = MovieDetailViewModel.buildStreamCacheKey(mediaId, firstEp.id)
                        _uiState.update { it.copy(subtitle = "S${firstEp.season} · E${firstEp.episode} · ${firstEp.title}") }
                    }
                }
            }

            val postEnrichSources = activeMedia?.sourcesForEpisode(activeEpisodeId).orEmpty()
                .ifEmpty { immediateSources }

            val rawSources = postEnrichSources.ifEmpty {
                container.ottCatalogRepository.recoverSourcesForPlayback(
                    mediaId = mediaId,
                    episodeId = activeEpisodeId,
                    title = resolvedTitle,
                    imdbId = progressEntry?.imdbId ?: activeMedia?.imdbId,
                    tmdbId = progressEntry?.tmdbId ?: activeMedia?.tmdbId,
                    mediaType = progressEntry?.mediaType ?: activeMedia?.type ?: MediaType.UNKNOWN,
                    storedSources = progressEntry?.fallbackSources.orEmpty(),
                )
            }
            if (rawSources.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isResolvingSources = false,
                        statusBanner = null,
                        fatalError = "No playable sources found.",
                        errorDetails = listOf("This title has 0 configured video URLs."),
                    )
                }
                return@launch
            }
            activeRawSources = rawSources
            val report = resolveProgressiveWithRetry(rawSources, resumeAtMs = storedResume)
            val ranked = report.playableStreams
            if (ranked.isEmpty()) {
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
            container.ottCatalogRepository.cacheResolvedStreams(currentStreamCacheKey, ranked)
            mergeStreamsIntoStatePreservingActive(ranked, finishResolving = true)
        }
    }

    private suspend fun resolveProgressiveWithRetry(
        rawSources: List<com.snv.ottplayer.ott.model.MediaSource>,
        resumeAtMs: Long,
    ): com.snv.ottplayer.ott.resolver.SourceResolver.SourceResolutionReport {
        val playbackStarted = java.util.concurrent.atomic.AtomicBoolean(false)
        val first = container.ottSourceResolver.resolveProgressive(
            sources = rawSources,
            onInitialPlayable = { initialBatch ->
                if (initialBatch.isNotEmpty() && playbackStarted.compareAndSet(false, true)) {
                    container.ottCatalogRepository.cacheResolvedStreams(currentStreamCacheKey, initialBatch)
                    withContext(Dispatchers.Main) {
                        _uiState.update {
                            it.copy(
                                isResolvingSources = false,
                                rankedStreams = initialBatch,
                                activeSourceIndex = 0,
                                fallbackAttemptCount = 0,
                                statusBanner = null,
                                fatalError = null,
                                errorDetails = emptyList(),
                            )
                        }
                        playerManager.playStream(initialBatch.first(), resumePositionMs = resumeAtMs)
                    }
                }
            },
            onStreamsUpdated = { updatedBatch ->
                container.ottCatalogRepository.cacheResolvedStreams(currentStreamCacheKey, updatedBatch)
                withContext(Dispatchers.Main) {
                    mergeStreamsIntoStatePreservingActive(updatedBatch, finishResolving = false)
                }
            },
        )
        if (first.playableStreams.isNotEmpty()) {
            if (playbackStarted.compareAndSet(false, true)) {
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            isResolvingSources = false,
                            rankedStreams = first.playableStreams,
                            activeSourceIndex = 0,
                            fallbackAttemptCount = 0,
                            statusBanner = null,
                            fatalError = null,
                            errorDetails = emptyList(),
                        )
                    }
                    playerManager.playStream(first.playableStreams.first(), resumePositionMs = resumeAtMs)
                }
            }
            return first
        }
        kotlinx.coroutines.delay(250L)
        _uiState.update { it.copy(statusBanner = "Retrying stream servers...") }
        val retry = container.ottSourceResolver.resolveWithReport(rawSources)
        if (retry.playableStreams.isNotEmpty() && playbackStarted.compareAndSet(false, true)) {
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        isResolvingSources = false,
                        rankedStreams = retry.playableStreams,
                        activeSourceIndex = 0,
                        fallbackAttemptCount = 0,
                        statusBanner = null,
                        fatalError = null,
                        errorDetails = emptyList(),
                    )
                }
                playerManager.playStream(retry.playableStreams.first(), resumePositionMs = resumeAtMs)
            }
        }
        return retry
    }

    private fun mergeStreamsIntoStatePreservingActive(
        updated: List<ResolvedMediaStream>,
        finishResolving: Boolean,
    ) {
        _uiState.update { cur ->
            val currentActiveUrl = cur.activeStream?.resolvedUrl
            val finalList = if (currentActiveUrl != null && updated.none { it.resolvedUrl == currentActiveUrl }) {
                (listOfNotNull(cur.activeStream) + updated).distinctBy { it.resolvedUrl.trim() }
            } else {
                updated
            }
            val preservedIdx = if (currentActiveUrl != null) {
                finalList.indexOfFirst { it.resolvedUrl == currentActiveUrl }.coerceAtLeast(0)
            } else {
                0
            }
            cur.copy(
                isResolvingSources = if (finishResolving) false else cur.isResolvingSources,
                rankedStreams = finalList,
                activeSourceIndex = preservedIdx,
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
        val resumeAt = playerManager.lastSavedPositionMs
        _uiState.update {
            it.copy(
                activeSourceIndex = index,
                fallbackAttemptCount = 0,
                fatalError = null,
                errorDetails = emptyList(),
                statusBanner = "Switched to ${streams[index].source.providerName} (${streams[index].qualityLabel})",
            )
        }
        playerManager.playStream(streams[index], resumePositionMs = resumeAt)
    }

    fun selectAudioTrack(option: VodTrackOption) {
        playerManager.selectAudioTrack(option)
        _uiState.update { it.copy(statusBanner = "Audio: ${option.label}") }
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

    fun cyclePlaybackSpeed() {
        val spd = playerManager.cyclePlaybackSpeed()
        val label = if (spd == 1.0f || spd == 2.0f) "${spd.toInt()}x" else "${spd}x"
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

    private fun handlePlaybackError(error: PlaybackException, reason: String) {
        val current = _uiState.value
        val failedSourceName = current.activeStream?.source?.providerName ?: "Source"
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
        val existingEntry = container.ottWatchProgressStore.getProgressItem(currentMediaId, currentEpisodeId)
        val persistedSources = (media?.sourcesForEpisode(currentEpisodeId).orEmpty()
            .ifEmpty { activeRawSources }
            .ifEmpty { existingEntry?.fallbackSources.orEmpty() })
            .distinctBy { it.playUrl.trim() }
            .take(8)
        container.ottWatchProgressStore.saveProgress(
            VodWatchProgressItem(
                mediaId = currentMediaId,
                episodeId = currentEpisodeId,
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
            ),
        )
    }

    fun onPauseOrStop() {
        playerManager.savePositionAndRelease()
    }

    override fun onCleared() {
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
