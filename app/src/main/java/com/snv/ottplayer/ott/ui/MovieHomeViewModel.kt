package com.snv.ottplayer.ott.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.snv.ottplayer.AppContainer
import com.snv.ottplayer.ott.model.MediaType
import com.snv.ottplayer.ott.model.UnifiedMedia
import com.snv.ottplayer.ott.model.VodWatchProgressItem
import com.snv.ottplayer.player.config.DeviceCapabilityDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class OttHomeTab(val label: String) {
    HOME("Home"),
    MOVIES("Movies"),
    SERIES("TV Series"),
    ANIME("Anime"),
    KIDS("Kids"),
    LIVE_TV("Live TV"),
    DISCOVER("Discover"),
    MY_LIST("My List"),
}

enum class OttHomeCategoryFilter(val label: String) {
    ALL("All"),
    MOVIES("Movies"),
    SERIES("TV Series"),
    ANIME("Anime"),
    KIDS("Kids"),
}

data class MovieHomeUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val activeTab: OttHomeTab = OttHomeTab.HOME,
    val activeCategory: OttHomeCategoryFilter = OttHomeCategoryFilter.ALL,
    val activeGenre: String = "All",
    val activeLiveGroup: String = "All",
    val availableGenres: List<String> = listOf("All"),
    val availableLiveGroups: List<String> = listOf("All"),
    val searchQuery: String = "",
    val heroItems: List<UnifiedMedia> = emptyList(),
    val continueWatching: List<VodWatchProgressItem> = emptyList(),
    val trendingRow: List<UnifiedMedia> = emptyList(),
    val moviesRow: List<UnifiedMedia> = emptyList(),
    val seriesRow: List<UnifiedMedia> = emptyList(),
    val animeRow: List<UnifiedMedia> = emptyList(),
    val kidsRow: List<UnifiedMedia> = emptyList(),
    val liveTvChannels: List<UnifiedMedia> = emptyList(),
    val filteredLiveTvChannels: List<UnifiedMedia> = emptyList(),
    val discoverGrid: List<UnifiedMedia> = emptyList(),
    val savedItems: List<UnifiedMedia> = emptyList(),
    val savedIds: Set<String> = emptySet(),
    val totalUniqueCount: Int = 0,
    val mergedDuplicatesSaved: Int = 0,
)

class MovieHomeViewModel(
    application: Application,
    private val container: AppContainer,
) : AndroidViewModel(application) {

    val isTvDevice: Boolean = DeviceCapabilityDetector.detect(application).isTv

    private val rawItemsFlow = MutableStateFlow<List<UnifiedMedia>>(emptyList())
    private val activeTabFlow = MutableStateFlow(OttHomeTab.HOME)
    private val categoryFilterFlow = MutableStateFlow(OttHomeCategoryFilter.ALL)
    private val genreFilterFlow = MutableStateFlow("All")
    private val liveGroupFilterFlow = MutableStateFlow("All")
    private val searchQueryFlow = MutableStateFlow("")
    private val metaFlow = MutableStateFlow(MetaSnapshot())
    private var remoteSearchJob: Job? = null

    private data class MetaSnapshot(
        val isLoading: Boolean = true,
        val errorMessage: String? = null,
        val mergedDuplicatesSaved: Int = 0,
    )

    private data class FilterSnapshot(
        val tab: OttHomeTab,
        val category: OttHomeCategoryFilter,
        val genre: String,
        val liveGroup: String,
        val query: String,
    )

    private data class PrimaryFilters(
        val tab: OttHomeTab,
        val category: OttHomeCategoryFilter,
        val genre: String,
        val liveGroup: String,
    )

    val uiState: StateFlow<MovieHomeUiState> = combine(
        rawItemsFlow,
        combine(
            combine(activeTabFlow, categoryFilterFlow, genreFilterFlow, liveGroupFilterFlow, ::PrimaryFilters),
            searchQueryFlow,
        ) { pf, q ->
            FilterSnapshot(pf.tab, pf.category, pf.genre, pf.liveGroup, q)
        },
        container.ottWatchProgressStore.continueWatching,
        container.ottWatchProgressStore.savedIds,
        metaFlow,
    ) { items, filters, continueList, savedSet, meta ->
        val validItems = items.filter { it.type != MediaType.UNKNOWN }
        val vodOnly = validItems.filter { it.type != MediaType.LIVE_TV }
        val liveOnly = validItems.filter { it.type == MediaType.LIVE_TV }

        // Strict category separation: Movies=MOVIE, TV Series=SERIES, Anime=ANIME, Kids=KIDS
        val moviesStrict = vodOnly.filter { it.type == MediaType.MOVIE }
        val seriesStrict = vodOnly.filter { it.type == MediaType.SERIES }
        val animeStrict = vodOnly.filter { it.type == MediaType.ANIME }
        val kidsStrict = vodOnly.filter { it.type == MediaType.KIDS }

        val liveGroups = listOf("All") + liveOnly
            .map { it.channelGroup.ifBlank { "General" } }
            .distinct()
        val filteredLive = if (filters.liveGroup.equals("All", true)) {
            liveOnly
        } else {
            liveOnly.filter { it.channelGroup.equals(filters.liveGroup, ignoreCase = true) }
        }

        val cleanQuery = filters.query.trim()
        val genresSet = linkedSetOf("All")
        vodOnly.forEach { media ->
            media.genres.take(3).forEach { g ->
                if (g.isNotBlank() && genresSet.size < 16) genresSet.add(g)
            }
        }

        val categoryFiltered = when (filters.category) {
            OttHomeCategoryFilter.ALL -> vodOnly
            OttHomeCategoryFilter.MOVIES -> moviesStrict
            OttHomeCategoryFilter.SERIES -> seriesStrict
            OttHomeCategoryFilter.ANIME -> animeStrict
            OttHomeCategoryFilter.KIDS -> kidsStrict
        }

        val genreFiltered = if (filters.genre.equals("All", ignoreCase = true)) {
            categoryFiltered
        } else {
            categoryFiltered.filter { media ->
                media.genres.any { it.equals(filters.genre, ignoreCase = true) }
            }
        }

        val discoverList = if (cleanQuery.isEmpty()) {
            genreFiltered
        } else {
            genreFiltered.filter { media ->
                media.title.contains(cleanQuery, ignoreCase = true) ||
                    media.genres.any { it.contains(cleanQuery, ignoreCase = true) } ||
                    media.cast.any { it.contains(cleanQuery, ignoreCase = true) }
            }
        }

        // Trending quality gate: exclude adult, missing poster, missing synopsis, vote_count < 50
        val trendingStrict = vodOnly
            .filter { item ->
                !item.isAdult &&
                    item.poster.isNotBlank() &&
                    item.synopsis.isNotBlank() &&
                    (item.voteCount == null || item.voteCount >= 50) &&
                    (item.isTrending || item.rating >= 7.0)
            }
            .sortedByDescending { it.rating }

        val heroPool = when (filters.tab) {
            OttHomeTab.MOVIES -> moviesStrict
            OttHomeTab.SERIES -> seriesStrict
            OttHomeTab.ANIME -> animeStrict
            OttHomeTab.KIDS -> kidsStrict
            else -> trendingStrict.ifEmpty { vodOnly }
        }
        val hero = heroPool
            .filter { it.backdrop.isNotBlank() || it.poster.isNotBlank() }
            .sortedWith(compareByDescending<UnifiedMedia> { it.isTrending }.thenByDescending { it.rating })
            .take(6)

        MovieHomeUiState(
            isLoading = meta.isLoading,
            errorMessage = meta.errorMessage,
            activeTab = filters.tab,
            activeCategory = filters.category,
            activeGenre = filters.genre,
            activeLiveGroup = filters.liveGroup,
            availableGenres = genresSet.toList(),
            availableLiveGroups = liveGroups,
            searchQuery = filters.query,
            heroItems = hero,
            continueWatching = continueList,
            trendingRow = trendingStrict,
            moviesRow = moviesStrict,
            seriesRow = seriesStrict,
            animeRow = animeStrict,
            kidsRow = kidsStrict,
            liveTvChannels = liveOnly,
            filteredLiveTvChannels = filteredLive,
            discoverGrid = discoverList,
            savedItems = vodOnly.filter { it.id in savedSet },
            savedIds = savedSet,
            totalUniqueCount = validItems.size,
            mergedDuplicatesSaved = meta.mergedDuplicatesSaved,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = MovieHomeUiState(),
        )

    init {
        refreshCatalog(forceRefresh = false)
    }

    fun selectTab(tab: OttHomeTab) {
        activeTabFlow.value = tab
    }

    fun selectCategory(category: OttHomeCategoryFilter) {
        categoryFilterFlow.value = category
    }

    fun selectGenre(genre: String) {
        genreFilterFlow.value = genre
    }

    fun selectLiveGroup(group: String) {
        liveGroupFilterFlow.value = group
    }

    fun toggleSaved(mediaId: String) {
        container.ottWatchProgressStore.toggleSaved(mediaId)
    }

    fun setSearchQuery(query: String) {
        searchQueryFlow.value = query
        remoteSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length >= 3) {
            remoteSearchJob = viewModelScope.launch {
                delay(350L)
                val remoteHits = container.ottCatalogRepository.searchRemoteCatalogs(trimmed)
                if (remoteHits.isNotEmpty()) {
                    val existing = rawItemsFlow.value
                    val knownIds = existing.map { it.id }.toSet()
                    val newOnes = remoteHits.filter { it.id !in knownIds }
                    if (newOnes.isNotEmpty()) {
                        rawItemsFlow.value = existing + newOnes
                    }
                }
            }
        }
    }

    fun refreshCatalog(forceRefresh: Boolean = true) {
        metaFlow.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            val outcome = container.ottCatalogRepository.loadMergedCatalog(forceRefresh = forceRefresh)
            rawItemsFlow.value = outcome.items
            metaFlow.value = MetaSnapshot(
                isLoading = false,
                errorMessage = outcome.errorMessage,
                mergedDuplicatesSaved = (outcome.rawItemCount - outcome.items.size).coerceAtLeast(0),
            )
        }
    }

    class Factory(
        private val app: Application,
        private val container: AppContainer,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MovieHomeViewModel(app, container) as T
        }
    }
}
