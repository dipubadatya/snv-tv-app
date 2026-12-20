package com.snv.ottplayer.ott.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.snv.ottplayer.AppContainer
import com.snv.ottplayer.ott.model.EpisodeItem
import com.snv.ottplayer.ott.model.MediaType
import com.snv.ottplayer.ott.model.OttPlayerLaunchPayload
import com.snv.ottplayer.ott.model.UnifiedMedia
import com.snv.ottplayer.player.config.DeviceCapabilityDetector
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MovieDetailUiState(
    val media: UnifiedMedia? = null,
    val relatedMedia: List<UnifiedMedia> = emptyList(),
    val isSavedInList: Boolean = false,
    val resumePositionMs: Long = 0L,
    val selectedSeason: Int = 1,
    val seasons: List<Int> = emptyList(),
    val episodesForSelectedSeason: List<EpisodeItem> = emptyList(),
    val isResolvingBestSource: Boolean = false,
    val resolutionStatusText: String = "Finding best source...",
    val resolutionError: String? = null,
    val resolutionFailureDetails: List<String> = emptyList(),
    val readyToLaunchPayload: OttPlayerLaunchPayload? = null,
)

class MovieDetailViewModel(
    application: Application,
    private val container: AppContainer,
) : AndroidViewModel(application) {

    val isTvDevice: Boolean = DeviceCapabilityDetector.detect(application).isTv

    private val _uiState = MutableStateFlow(MovieDetailUiState())
    val uiState: StateFlow<MovieDetailUiState> = _uiState.asStateFlow()

    private var resolveJob: Job? = null

    fun loadMedia(mediaId: String) {
        val loaded = container.ottCatalogRepository.getMediaById(mediaId)
        if (loaded == null) {
            _uiState.update { it.copy(resolutionError = "Content unavailable.") }
            return
        }
        val seasons = loaded.episodes.map { it.season }.distinct().sorted()
        val firstSeason = seasons.firstOrNull() ?: 1
        val eps = loaded.episodes.filter { it.season == firstSeason }.sortedBy { it.episode }
        val related = container.ottCatalogRepository.getCachedCatalog()
            .asSequence()
            .filter { it.id != loaded.id && (it.type == loaded.type || it.genres.any { g -> g in loaded.genres }) }
            .take(10)
            .toList()
        val isSaved = mediaId in container.ottWatchProgressStore.savedIds.value
        val resumeMs = container.ottWatchProgressStore.getResumePositionMs(mediaId, eps.firstOrNull()?.id)

        _uiState.value = MovieDetailUiState(
            media = loaded,
            relatedMedia = related,
            isSavedInList = isSaved,
            resumePositionMs = resumeMs,
            selectedSeason = firstSeason,
            seasons = seasons,
            episodesForSelectedSeason = eps,
        )

        viewModelScope.launch {
            val enriched = container.ottCatalogRepository.enrichMediaDetailsIfNeeded(mediaId)
            if (enriched != null && enriched != _uiState.value.media) {
                val updatedSeasons = enriched.episodes.map { it.season }.distinct().sorted()
                val updatedSelectedSeason = updatedSeasons.firstOrNull() ?: 1
                val updatedEps = enriched.episodes.filter { it.season == updatedSelectedSeason }.sortedBy { it.episode }
                _uiState.update { cur ->
                    cur.copy(
                        media = enriched,
                        seasons = updatedSeasons,
                        selectedSeason = updatedSelectedSeason,
                        episodesForSelectedSeason = updatedEps,
                    )
                }
            }
        }
    }

    fun toggleSavedInList() {
        val media = _uiState.value.media ?: return
        val savedNow = container.ottWatchProgressStore.toggleSaved(media.id)
        _uiState.update { it.copy(isSavedInList = savedNow) }
    }

    fun selectSeason(season: Int) {
        val media = _uiState.value.media ?: return
        val eps = media.episodes.filter { it.season == season }.sortedBy { it.episode }
        _uiState.update {
            it.copy(
                selectedSeason = season,
                episodesForSelectedSeason = eps,
            )
        }
    }

    fun playBestSource(episode: EpisodeItem? = null) {
        val initialMedia = _uiState.value.media ?: return
        val needsSeriesEnrich = episode == null &&
            (initialMedia.type == MediaType.SERIES || initialMedia.type == MediaType.ANIME) &&
            initialMedia.episodes.isEmpty()

        val initialSources = initialMedia.sourcesForEpisode(episode?.id)
        if (initialSources.isEmpty() && !needsSeriesEnrich) {
            _uiState.update {
                it.copy(
                    resolutionError = "No playable sources found for this title.",
                    resolutionFailureDetails = listOf("This title has 0 configured HTTP stream or metadata URLs."),
                )
            }
            return
        }

        resolveJob?.cancel()
        _uiState.update {
            it.copy(
                isResolvingBestSource = true,
                resolutionStatusText = if (needsSeriesEnrich) {
                    "Fetching episodes & scanning best stream..."
                } else {
                    "Scanning ${initialSources.size} source${if (initialSources.size == 1) "" else "s"} in parallel..."
                },
                resolutionError = null,
                resolutionFailureDetails = emptyList(),
                readyToLaunchPayload = null,
            )
        }

        resolveJob = viewModelScope.launch {
            var activeMedia = initialMedia
            var activeEpisode = episode
            if (needsSeriesEnrich) {
                val enriched = container.ottCatalogRepository.enrichMediaDetailsIfNeeded(initialMedia.id)
                if (enriched != null) {
                    activeMedia = enriched
                    val updatedSeasons = enriched.episodes.map { it.season }.distinct().sorted()
                    val firstSeason = updatedSeasons.firstOrNull() ?: 1
                    val updatedEps = enriched.episodes.filter { it.season == firstSeason }.sortedBy { it.episode }
                    activeEpisode = updatedEps.firstOrNull()
                    _uiState.update { cur ->
                        cur.copy(
                            media = enriched,
                            seasons = updatedSeasons,
                            selectedSeason = firstSeason,
                            episodesForSelectedSeason = updatedEps,
                        )
                    }
                }
            }

            val candidateSources = activeMedia.sourcesForEpisode(activeEpisode?.id)
            if (candidateSources.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isResolvingBestSource = false,
                        resolutionError = "No playable sources found for this title.",
                        resolutionFailureDetails = listOf("This title has 0 configured HTTP stream or metadata URLs."),
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    resolutionStatusText = "Scanning ${candidateSources.size} source${if (candidateSources.size == 1) "" else "s"} in parallel...",
                )
            }

            val report = container.ottSourceResolver.resolveWithReport(sources = candidateSources)
            val ranked = report.playableStreams
            if (ranked.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isResolvingBestSource = false,
                        resolutionError = "No playable HTTP video stream was returned.",
                        resolutionFailureDetails = report.failureReasons.ifEmpty {
                            listOf("All tested sources timed out or returned non-video payloads.")
                        },
                    )
                }
                return@launch
            }

            val cacheKey = buildStreamCacheKey(activeMedia.id, activeEpisode?.id)
            container.ottCatalogRepository.cacheResolvedStreams(cacheKey, ranked)
            val resumeMs = container.ottWatchProgressStore.getResumePositionMs(activeMedia.id, activeEpisode?.id)

            val subtitle = if (activeEpisode != null) {
                "S${activeEpisode.season} · E${activeEpisode.episode} · ${activeEpisode.title}"
            } else {
                listOfNotNull(
                    activeMedia.year?.toString(),
                    activeMedia.genres.firstOrNull(),
                ).joinToString(" · ")
            }

            _uiState.update {
                it.copy(
                    isResolvingBestSource = false,
                    readyToLaunchPayload = OttPlayerLaunchPayload(
                        mediaId = activeMedia.id,
                        title = activeMedia.title,
                        subtitle = subtitle,
                        episodeId = activeEpisode?.id,
                        resumePositionMs = resumeMs,
                        rankedStreams = ranked,
                        rawSources = candidateSources,
                    ),
                )
            }
        }
    }

    fun cancelResolution() {
        resolveJob?.cancel()
        resolveJob = null
        _uiState.update { it.copy(isResolvingBestSource = false) }
    }

    fun consumeLaunchPayload() {
        _uiState.update { it.copy(readyToLaunchPayload = null) }
    }

    fun dismissError() {
        _uiState.update { it.copy(resolutionError = null, resolutionFailureDetails = emptyList()) }
    }

    companion object {
        fun buildStreamCacheKey(mediaId: String, episodeId: String?): String =
            if (episodeId.isNullOrBlank()) mediaId else "${mediaId}__$episodeId"
    }

    class Factory(
        private val app: Application,
        private val container: AppContainer,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MovieDetailViewModel(app, container) as T
        }
    }
}
