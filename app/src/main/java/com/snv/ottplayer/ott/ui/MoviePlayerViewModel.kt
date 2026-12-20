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
import com.snv.ottplayer.ott.model.ResolvedMediaStream
import com.snv.ottplayer.ott.model.VodTrackOption
import com.snv.ottplayer.ott.model.VodWatchProgressItem
import com.snv.ottplayer.ott.player.OttVodPlayerManager
import com.snv.ottplayer.ott.player.VodPlayerTelemetry
import com.snv.ottplayer.player.config.DeviceCapabilityDetector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
    val playerManager = OttVodPlayerManager(application)
    val telemetry: StateFlow<VodPlayerTelemetry> = playerManager.telemetry

    private val _uiState = MutableStateFlow(MoviePlayerUiState())
    val uiState: StateFlow<MoviePlayerUiState> = _uiState.asStateFlow()

    private var currentMediaId: String = ""
    private var currentEpisodeId: String? = null
    private var initializedOnce = false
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
        val cachedRanked = container.ottCatalogRepository.getCachedResolvedStreams(cacheKey)
        val media = container.ottCatalogRepository.getMediaById(mediaId)
        val storedResume = if (initialResumeMs > 0L) {
            initialResumeMs
        } else {
            container.ottWatchProgressStore.getResumePositionMs(mediaId, episodeId)
        }

        val resolvedTitle = media?.title ?: fallbackTitle
        val resolvedSub = fallbackSubtitle.ifBlank {
            listOfNotNull(media?.year?.toString(), media?.genres?.firstOrNull()).joinToString(" · ")
        }

        if (!cachedRanked.isNullOrEmpty()) {
            _uiState.value = MoviePlayerUiState(
                title = resolvedTitle,
                subtitle = resolvedSub,
                rankedStreams = cachedRanked,
                activeSourceIndex = 0,
            )
            playerManager.playStream(cachedRanked.first(), resumePositionMs = storedResume)
            return
        }

        val rawSources = media?.sourcesForEpisode(episodeId).orEmpty()
        if (rawSources.isEmpty()) {
            _uiState.value = MoviePlayerUiState(
                title = resolvedTitle,
                subtitle = resolvedSub,
                fatalError = "No playable sources found.",
                errorDetails = listOf("This title has 0 configured video URLs."),
            )
            return
        }

        _uiState.value = MoviePlayerUiState(
            title = resolvedTitle,
            subtitle = resolvedSub,
            isResolvingSources = true,
            statusBanner = "Finding best source...",
        )

        viewModelScope.launch {
            val report = container.ottSourceResolver.resolveWithReport(rawSources)
            val ranked = report.playableStreams
            if (ranked.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isResolvingSources = false,
                        statusBanner = null,
                        fatalError = "All sources failed to resolve.",
                        errorDetails = report.failureReasons,
                    )
                }
                return@launch
            }
            container.ottCatalogRepository.cacheResolvedStreams(cacheKey, ranked)
            _uiState.update {
                it.copy(
                    isResolvingSources = false,
                    rankedStreams = ranked,
                    activeSourceIndex = 0,
                    fallbackAttemptCount = 0,
                    statusBanner = null,
                    fatalError = null,
                    errorDetails = emptyList(),
                )
            }
            playerManager.playStream(ranked.first(), resumePositionMs = storedResume)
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

    fun retryActiveOrFallback() {
        val streams = _uiState.value.rankedStreams
        val active = streams.getOrNull(_uiState.value.activeSourceIndex) ?: return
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
        val media = container.ottCatalogRepository.getMediaById(currentMediaId)
        val snap = _uiState.value
        container.ottWatchProgressStore.saveProgress(
            VodWatchProgressItem(
                mediaId = currentMediaId,
                episodeId = currentEpisodeId,
                title = snap.title.ifBlank { media?.title.orEmpty() },
                subtitle = snap.subtitle,
                backdrop = media?.backdrop.orEmpty(),
                poster = media?.poster.orEmpty(),
                positionMs = posMs,
                durationMs = durMs,
                updatedAtMs = System.currentTimeMillis(),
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
