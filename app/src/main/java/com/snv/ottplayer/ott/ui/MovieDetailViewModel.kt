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
import com.snv.ottplayer.ott.model.SeasonMeta
import com.snv.ottplayer.ott.model.UnifiedMedia
import com.snv.ottplayer.ott.model.UserWatchlist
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
    val isCompleted: Boolean = false,
    val savedIds: Set<String> = emptySet(),
    val completedIds: Set<String> = emptySet(),
    val watchlists: List<UserWatchlist> = emptyList(),
    val resumePositionMs: Long = 0L,
    val selectedSeason: Int = 1,
    val seasons: List<Int> = emptyList(),
    val seasonItems: List<SeasonMeta> = emptyList(),
    val episodesForSelectedSeason: List<EpisodeItem> = emptyList(),
    val episodeRanges: List<IntRange> = emptyList(),
    val selectedEpisodeRangeIndex: Int = 0,
    val visibleEpisodes: List<EpisodeItem> = emptyList(),
    val isLoadingEpisodes: Boolean = false,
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
    private var seasonLoadJob: Job? = null

    init {
        viewModelScope.launch {
            container.ottWatchProgressStore.watchlists.collect { lists ->
                val currentId = _uiState.value.media?.id
                val allSaved = lists.flatMapTo(HashSet()) { it.mediaIds }
                _uiState.update { cur ->
                    cur.copy(
                        watchlists = lists,
                        savedIds = allSaved,
                        isSavedInList = currentId != null && currentId in allSaved,
                    )
                }
            }
        }
        viewModelScope.launch {
            container.ottWatchProgressStore.completedIds.collect { completed ->
                val currentId = _uiState.value.media?.id
                _uiState.update { cur ->
                    cur.copy(
                        completedIds = completed,
                        isCompleted = currentId != null && currentId in completed,
                    )
                }
            }
        }
    }

    fun loadMedia(mediaId: String) {
        val loaded = container.ottCatalogRepository.getMediaById(mediaId)
            ?: container.ottWatchProgressStore.savedMediaSnapshots.value[mediaId]?.also {
                container.ottCatalogRepository.putMediaIfAbsent(it)
            }
        if (loaded == null) {
            _uiState.update { it.copy(resolutionError = "Content unavailable.") }
            return
        }
        val seasonMetaList = buildSeasonMetaList(loaded)
        val seasons = seasonMetaList.map { it.seasonNumber }
        val firstSeason = seasons.firstOrNull { it >= 1 } ?: seasons.firstOrNull() ?: 1
        val eps = loaded.episodes.filter { it.season == firstSeason }.sortedBy { it.episode }
        val ranges = computeEpisodeRanges(eps.size)
        val related = container.ottCatalogRepository.getRecommendedForMedia(loaded)
        val listsNow = container.ottWatchProgressStore.watchlists.value
        val savedUnion = container.ottWatchProgressStore.savedIds.value
        val completedUnion = container.ottWatchProgressStore.completedIds.value
        val isSaved = mediaId in savedUnion
        val isDone = mediaId in completedUnion
        val firstEp = eps.firstOrNull()
        val resumeMs = container.ottWatchProgressStore.getResumePositionMs(
            mediaId = mediaId,
            episodeId = firstEp?.id,
            tmdbId = loaded.tmdbId,
            imdbId = loaded.imdbId,
            title = loaded.title,
            season = firstEp?.season ?: 0,
            episode = firstEp?.episode ?: 0,
        )

        _uiState.value = MovieDetailUiState(
            media = loaded,
            relatedMedia = related,
            isSavedInList = isSaved,
            isCompleted = isDone,
            savedIds = savedUnion,
            completedIds = completedUnion,
            watchlists = listsNow,
            resumePositionMs = resumeMs,
            selectedSeason = firstSeason,
            seasons = seasons,
            seasonItems = seasonMetaList,
            episodesForSelectedSeason = eps,
            episodeRanges = ranges,
            selectedEpisodeRangeIndex = 0,
            visibleEpisodes = sliceEpisodes(eps, ranges, 0),
            isLoadingDetails = loaded.type != MediaType.LIVE_TV &&
                (loaded.castMembers.isEmpty() || loaded.releaseStatus.isBlank() || loaded.logoUrl.isBlank()),
        )

        viewModelScope.launch {
            try {
                val enriched = container.ottCatalogRepository.enrichMediaDetailsIfNeeded(mediaId)
                if (enriched != null) {
                    val updatedMetaList = buildSeasonMetaList(enriched)
                    val updatedSeasons = updatedMetaList.map { it.seasonNumber }
                    val currentSelected = _uiState.value.selectedSeason
                    val updatedSelectedSeason = if (currentSelected in updatedSeasons) {
                        currentSelected
                    } else {
                        updatedSeasons.firstOrNull { it >= 1 } ?: updatedSeasons.firstOrNull() ?: 1
                    }
                    val updatedEps = enriched.episodes.filter { it.season == updatedSelectedSeason }.sortedBy { it.episode }
                    val updatedRanges = computeEpisodeRanges(updatedEps.size)
                    val updatedRelated = container.ottCatalogRepository.getRecommendedForMedia(enriched)
                    _uiState.update { cur ->
                        cur.copy(
                            media = enriched,
                            relatedMedia = if (updatedRelated.isNotEmpty()) updatedRelated else cur.relatedMedia,
                            seasons = updatedSeasons,
                            seasonItems = updatedMetaList,
                            selectedSeason = updatedSelectedSeason,
                            episodesForSelectedSeason = updatedEps,
                            episodeRanges = updatedRanges,
                            selectedEpisodeRangeIndex = 0,
                            visibleEpisodes = sliceEpisodes(updatedEps, updatedRanges, 0),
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
        val savedNow = container.ottWatchProgressStore.toggleSaved(media.id, media)
        _uiState.update { it.copy(isSavedInList = savedNow) }
    }

    fun toggleInWatchlist(watchlistId: String) {
        val media = _uiState.value.media ?: return
        container.ottWatchProgressStore.toggleInWatchlist(watchlistId, media)
    }

    fun createWatchlistAndAdd(name: String) {
        val media = _uiState.value.media ?: return
        val created = container.ottWatchProgressStore.createWatchlist(name) ?: return
        container.ottWatchProgressStore.addToWatchlist(created.id, media)
    }

    fun toggleCompleted() {
        val media = _uiState.value.media ?: return
        container.ottWatchProgressStore.toggleCompleted(media.id)
    }

    fun toggleSavedMedia(target: UnifiedMedia) {
        container.ottCatalogRepository.putMediaIfAbsent(target)
        container.ottWatchProgressStore.toggleSaved(target.id, target)
    }

    fun toggleCompletedMedia(mediaId: String) {
        container.ottWatchProgressStore.toggleCompleted(mediaId)
    }

    fun selectSeason(season: Int) {
        val media = _uiState.value.media ?: return
        val eps = media.episodes.filter { it.season == season }.sortedBy { it.episode }
        val ranges = computeEpisodeRanges(eps.size)
        val needsRemoteFetch = eps.isEmpty() || eps.none { it.stillUrl.isNotBlank() || it.airDate.isNotBlank() }

        _uiState.update {
            it.copy(
                selectedSeason = season,
                episodesForSelectedSeason = eps,
                episodeRanges = ranges,
                selectedEpisodeRangeIndex = 0,
                visibleEpisodes = sliceEpisodes(eps, ranges, 0),
                isLoadingEpisodes = needsRemoteFetch,
            )
        }

        if (needsRemoteFetch) {
            seasonLoadJob?.cancel()
            seasonLoadJob = viewModelScope.launch {
                val updated = runCatching {
                    container.ottCatalogRepository.loadSeasonEpisodesIfNeeded(media.id, season)
                }.getOrNull()
                val resolvedEps = updated?.episodes
                    ?.filter { it.season == season }
                    ?.sortedBy { it.episode }
                    ?: eps
                val resolvedRanges = computeEpisodeRanges(resolvedEps.size)
                _uiState.update { cur ->
                    if (cur.selectedSeason != season) return@update cur
                    cur.copy(
                        media = updated ?: cur.media,
                        episodesForSelectedSeason = resolvedEps,
                        episodeRanges = resolvedRanges,
                        selectedEpisodeRangeIndex = 0,
                        visibleEpisodes = sliceEpisodes(resolvedEps, resolvedRanges, 0),
                        isLoadingEpisodes = false,
                    )
                }
            }
        }
    }

    fun selectEpisodeRange(rangeIndex: Int) {
        _uiState.update { cur ->
            val safeIdx = rangeIndex.coerceIn(0, (cur.episodeRanges.size - 1).coerceAtLeast(0))
            cur.copy(
                selectedEpisodeRangeIndex = safeIdx,
                visibleEpisodes = sliceEpisodes(cur.episodesForSelectedSeason, cur.episodeRanges, safeIdx),
            )
        }
    }

    private fun buildSeasonMetaList(media: UnifiedMedia): List<SeasonMeta> {
        val byNum = LinkedHashMap<Int, SeasonMeta>()
        media.seasonsMeta.forEach { s ->
            byNum[s.seasonNumber] = s
        }
        val epCountsBySeason = media.episodes.groupingBy { it.season }.eachCount()
        epCountsBySeason.forEach { (sNum, count) ->
            val existing = byNum[sNum]
            if (existing == null) {
                byNum[sNum] = SeasonMeta(
                    seasonNumber = sNum,
                    name = if (sNum == 0) "Specials" else "Season $sNum",
                    posterUrl = media.poster,
                    episodeCount = count,
                )
            } else if (existing.episodeCount == 0) {
                byNum[sNum] = existing.copy(episodeCount = count)
            }
        }
        return byNum.values.sortedWith(
            compareBy<SeasonMeta> { if (it.seasonNumber == 0) Int.MAX_VALUE else it.seasonNumber },
        )
    }

    private fun computeEpisodeRanges(totalCount: Int, chunkSize: Int = 50): List<IntRange> {
        if (totalCount <= chunkSize) return emptyList()
        val ranges = mutableListOf<IntRange>()
        var start = 0
        while (start < totalCount) {
            val end = minOf(start + chunkSize - 1, totalCount - 1)
            ranges.add(start..end)
            start += chunkSize
        }
        return ranges
    }

    private fun sliceEpisodes(
        episodes: List<EpisodeItem>,
        ranges: List<IntRange>,
        rangeIdx: Int,
    ): List<EpisodeItem> {
        if (ranges.isEmpty()) return episodes
        val range = ranges.getOrNull(rangeIdx) ?: ranges.first()
        val safeEnd = minOf(range.last, episodes.lastIndex)
        if (range.first > safeEnd) return episodes
        return episodes.subList(range.first, safeEnd + 1)
    }

    fun playBestSource(episode: EpisodeItem? = null) {
        val activeMedia = _uiState.value.media ?: return
        val resumeMs = container.ottWatchProgressStore.getResumePositionMs(
            mediaId = activeMedia.id,
            episodeId = episode?.id,
            tmdbId = activeMedia.tmdbId,
            imdbId = activeMedia.imdbId,
            title = activeMedia.title,
            season = episode?.season ?: 0,
            episode = episode?.episode ?: 0,
        )
        val subtitle = if (episode != null) {
            "S${episode.season} E${episode.episode}  ${episode.title}"
        } else {
            ""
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
