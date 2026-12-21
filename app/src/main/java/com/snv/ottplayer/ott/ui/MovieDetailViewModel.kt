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
import kotlinx.coroutines.delay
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
    val isLoadingDetails: Boolean = false,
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
        val related = container.ottCatalogRepository.getRecommendedForMedia(loaded)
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
            isLoadingDetails = loaded.type != MediaType.LIVE_TV &&
                (loaded.castMembers.isEmpty() || loaded.releaseStatus.isBlank() || loaded.logoUrl.isBlank()),
        )

        viewModelScope.launch {
            try {
                val enriched = container.ottCatalogRepository.enrichMediaDetailsIfNeeded(mediaId)
                if (enriched != null) {
                    val updatedSeasons = enriched.episodes.map { it.season }.distinct().sorted()
                    val updatedSelectedSeason = updatedSeasons.firstOrNull() ?: 1
                    val updatedEps = enriched.episodes.filter { it.season == updatedSelectedSeason }.sortedBy { it.episode }
                    val updatedRelated = container.ottCatalogRepository.getRecommendedForMedia(enriched)
                    _uiState.update { cur ->
                        cur.copy(
                            media = enriched,
                            relatedMedia = if (updatedRelated.isNotEmpty()) updatedRelated else cur.relatedMedia,
                            seasons = updatedSeasons,
                            selectedSeason = updatedSelectedSeason,
                            episodesForSelectedSeason = updatedEps,
                            isLoadingDetails = false,
                        )
                    }
                } else {
                    _uiState.update { it.copy(isLoadingDetails = false) }
                }
            } catch (_: Throwable) {
                _uiState.update { it.copy(isLoadingDetails = false) }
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
        val activeMedia = _uiState.value.media ?: return
        val resumeMs = container.ottWatchProgressStore.getResumePositionMs(activeMedia.id, episode?.id)
        val subtitle = if (episode != null) {
            "S${episode.season} · E${episode.episode} · ${episode.title}"
        } else {
            listOfNotNull(
                activeMedia.year?.toString(),
                activeMedia.genres.firstOrNull(),
            ).joinToString(" · ")
        }

        // Launch player immediately so source fetching & connecting progress display directly inside the video player
        _uiState.update {
            it.copy(
                isResolvingBestSource = false,
                resolutionError = null,
                resolutionFailureDetails = emptyList(),
                readyToLaunchPayload = OttPlayerLaunchPayload(
                    mediaId = activeMedia.id,
                    title = activeMedia.title,
                    subtitle = subtitle,
                    episodeId = episode?.id,
                    resumePositionMs = resumeMs,
                    rankedStreams = emptyList(),
                    rawSources = activeMedia.sourcesForEpisode(episode?.id),
                ),
            )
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
