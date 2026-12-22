package com.snv.ottplayer.ott.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.snv.ottplayer.AppContainer
import com.snv.ottplayer.ott.data.OttCollections
import com.snv.ottplayer.ott.model.MediaType
import com.snv.ottplayer.ott.model.UnifiedMedia
import com.snv.ottplayer.ott.model.UserWatchlist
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

data class OttProviderOption(
    val key: String,
    val name: String,
    val shortBadge: String,
    val brandColorHex: Long,
    val logoUrl: String = "",
)

enum class ProviderMediaKind(val apiKind: String, val label: String) {
    MOVIES("movie", "Movies"),
    SERIES("tv", "Series"),
}

enum class ProviderSortOption(val apiSort: String, val label: String) {
    POPULAR("popular", "Popular"),
    TOP_RATED("top_rated", "Top rated"),
    NEWEST("newest", "Newest"),
}

enum class WatchlistFilterMode(val label: String) {
    ALL("All"),
    TO_WATCH("To Watch"),
    COMPLETED("Completed"),
}

data class ProviderBrowseState(
    val provider: OttProviderOption,
    val mediaKind: ProviderMediaKind = ProviderMediaKind.MOVIES,
    val sort: ProviderSortOption = ProviderSortOption.POPULAR,
    val region: String = "IN",
    val items: List<UnifiedMedia> = emptyList(),
    val currentPage: Int = 1,
    val totalPages: Int = 1,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
)

data class MovieHomeUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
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
    val providerOptions: List<OttProviderOption> = emptyList(),
    val selectedProviderKey: String? = null,
    val selectedProviderItems: List<UnifiedMedia> = emptyList(),
    val trendingRow: List<UnifiedMedia> = emptyList(),
    val featuredMoviesRow: List<UnifiedMedia> = emptyList(),
    val featuredSeriesRow: List<UnifiedMedia> = emptyList(),
    val popularMoviesRow: List<UnifiedMedia> = emptyList(),
    val popularSeriesRow: List<UnifiedMedia> = emptyList(),
    val newMovies2026Row: List<UnifiedMedia> = emptyList(),
    val newSeries2026Row: List<UnifiedMedia> = emptyList(),
    val bollywoodRow: List<UnifiedMedia> = emptyList(),
    val southIndianRow: List<UnifiedMedia> = emptyList(),
    val topDramasRow: List<UnifiedMedia> = emptyList(),
    val actionMoviesRow: List<UnifiedMedia> = emptyList(),
    val actionSeriesRow: List<UnifiedMedia> = emptyList(),
    val comedySeriesRow: List<UnifiedMedia> = emptyList(),
    val horrorSeriesRow: List<UnifiedMedia> = emptyList(),
    val scifiMoviesRow: List<UnifiedMedia> = emptyList(),
    val animationMoviesRow: List<UnifiedMedia> = emptyList(),
    val animationSeriesRow: List<UnifiedMedia> = emptyList(),
    val moviesRow: List<UnifiedMedia> = emptyList(),
    val seriesRow: List<UnifiedMedia> = emptyList(),
    val animeRow: List<UnifiedMedia> = emptyList(),
    val kidsRow: List<UnifiedMedia> = emptyList(),
    val liveTvChannels: List<UnifiedMedia> = emptyList(),
    val filteredLiveTvChannels: List<UnifiedMedia> = emptyList(),
    val discoverGrid: List<UnifiedMedia> = emptyList(),
    val savedItems: List<UnifiedMedia> = emptyList(),
    val savedIds: Set<String> = emptySet(),
    val completedIds: Set<String> = emptySet(),
    val watchlists: List<UserWatchlist> = emptyList(),
    val activeWatchlistId: String = "",
    val activeWatchlistFilter: WatchlistFilterMode = WatchlistFilterMode.ALL,
    val totalUniqueCount: Int = 0,
    val mergedDuplicatesSaved: Int = 0,
    val isLoadingMore: Boolean = false,
    val isSearchingRemote: Boolean = false,
    val canLoadMore: Boolean = true,
)

class MovieHomeViewModel(
    application: Application,
    private val container: AppContainer,
) : AndroidViewModel(application) {

    val isTvDevice: Boolean = DeviceCapabilityDetector.detect(application).isTv

    private val rawItemsFlow = MutableStateFlow(container.ottCatalogRepository.getCachedCatalog())
    private val activeTabFlow = MutableStateFlow(OttHomeTab.HOME)
    private val categoryFilterFlow = MutableStateFlow(OttHomeCategoryFilter.ALL)
    private val genreFilterFlow = MutableStateFlow("All")
    private val liveGroupFilterFlow = MutableStateFlow("All")
    private val searchQueryFlow = MutableStateFlow("")
    private val selectedProviderFlow = MutableStateFlow<String?>(null)
    private val activeWatchlistIdFlow = MutableStateFlow("")
    private val watchlistFilterFlow = MutableStateFlow(WatchlistFilterMode.ALL)
    private val _providerBrowseState = MutableStateFlow<ProviderBrowseState?>(null)
    val providerBrowseState: StateFlow<ProviderBrowseState?> = _providerBrowseState
    private val metaFlow = MutableStateFlow(
        MetaSnapshot(isLoading = container.ottCatalogRepository.getCachedCatalog().isEmpty()),
    )
    private var remoteSearchJob: Job? = null
    private var providerLoadJob: Job? = null
    private var catalogRefreshJob: Job? = null

    private data class MetaSnapshot(
        val isLoading: Boolean = true,
        val isRefreshing: Boolean = false,
        val isLoadingMore: Boolean = false,
        val isSearchingRemote: Boolean = false,
        val errorMessage: String? = null,
        val mergedDuplicatesSaved: Int = 0,
        val exhaustedTabs: Set<OttHomeTab> = emptySet(),
    )

    private data class FilterSnapshot(
        val tab: OttHomeTab,
        val category: OttHomeCategoryFilter,
        val genre: String,
        val liveGroup: String,
        val query: String,
        val providerKey: String?,
        val providerLogos: Map<String, String>,
    )

    private data class PrimaryFilters(
        val tab: OttHomeTab,
        val category: OttHomeCategoryFilter,
        val genre: String,
        val liveGroup: String,
    )

    private data class WatchlistSnapshot(
        val watchlists: List<UserWatchlist>,
        val savedIds: Set<String>,
        val completedIds: Set<String>,
        val savedSnapshots: Map<String, UnifiedMedia>,
        val activeListId: String,
        val filter: WatchlistFilterMode,
    )

    private val watchlistCombinedFlow = combine(
        container.ottWatchProgressStore.watchlists,
        container.ottWatchProgressStore.savedIds,
        container.ottWatchProgressStore.completedIds,
        container.ottWatchProgressStore.savedMediaSnapshots,
        combine(activeWatchlistIdFlow, watchlistFilterFlow) { a, f -> a to f },
    ) { lists, savedIds, completedIds, snapshots, (activeId, filter) ->
        WatchlistSnapshot(lists, savedIds, completedIds, snapshots, activeId, filter)
    }

    val uiState: StateFlow<MovieHomeUiState> = combine(
        rawItemsFlow,
        combine(
            combine(activeTabFlow, categoryFilterFlow, genreFilterFlow, liveGroupFilterFlow, ::PrimaryFilters),
            searchQueryFlow,
            selectedProviderFlow,
            container.ottCatalogRepository.providerLogos,
        ) { pf, q, provKey, provLogos ->
            FilterSnapshot(pf.tab, pf.category, pf.genre, pf.liveGroup, q, provKey, provLogos)
        },
        container.ottWatchProgressStore.continueWatching,
        watchlistCombinedFlow,
        metaFlow,
    ) { items, filters, continueList, wlSnap, meta ->
        val validItems = items.filter { it.type != MediaType.UNKNOWN }
        val vodOnly = validItems.filter { it.type != MediaType.LIVE_TV }
        val liveOnly = validItems.filter { it.type == MediaType.LIVE_TV }

        // Strict category separation: Movies=MOVIE, TV Series=SERIES, Anime=ANIME, Kids=KIDS
        val moviesStrict = vodOnly.filter { it.type == MediaType.MOVIE }
        val seriesStrict = vodOnly.filter { it.type == MediaType.SERIES }
        val animeStrict = vodOnly.filter { it.type == MediaType.ANIME }
        val kidsStrict = vodOnly.filter { it.type == MediaType.KIDS }

        val preferredGroupOrder = listOf(
            "Kids",
            "Sports",
            "Movies",
            "News",
            "Entertainment",
            "Music",
            "Devotional",
            "Infotainment",
            "Regional",
            "General",
        )
        val rawGroups = liveOnly.map { it.channelGroup.ifBlank { "General" } }.distinct()
        val orderedGroups = preferredGroupOrder.filter { p -> rawGroups.any { it.equals(p, true) } } +
            rawGroups.filter { r -> preferredGroupOrder.none { it.equals(r, true) } }.sorted()
        val liveGroups = listOf("All") + orderedGroups.distinct()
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
                .filter { it.poster.isNotBlank() }
                .sortedWith(
                    compareByDescending<UnifiedMedia> { it.isTrending }
                        .thenByDescending { it.voteCount ?: 0 }
                        .thenByDescending { it.rating }
                        .thenByDescending { it.year ?: 0 },
                )
        } else {
            com.snv.ottplayer.ott.data.OttSearchMatcher.filterAndSort(genreFiltered, cleanQuery)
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

        fun byCollection(tag: String, fallback: () -> List<UnifiedMedia>): List<UnifiedMedia> =
            vodOnly.filter { tag in it.collections && it.poster.isNotBlank() }
                .ifEmpty { fallback().filter { it.poster.isNotBlank() }.take(20) }

        val providersList = listOf(
            OttProviderOption(OttCollections.PROV_NETFLIX, "Netflix", "N", 0xFFE50914, filters.providerLogos[OttCollections.PROV_NETFLIX].orEmpty()),
            OttProviderOption(OttCollections.PROV_PRIME, "Prime Video", "prime", 0xFF00A8E1, filters.providerLogos[OttCollections.PROV_PRIME].orEmpty()),
            OttProviderOption(OttCollections.PROV_HOTSTAR, "JioHotstar", "★", 0xFF1D4ED8, filters.providerLogos[OttCollections.PROV_HOTSTAR].orEmpty()),
            OttProviderOption(OttCollections.PROV_APPLE_TV, "Apple TV+", "tv", 0xFF1D1E24, filters.providerLogos[OttCollections.PROV_APPLE_TV].orEmpty()),
            OttProviderOption(OttCollections.PROV_SONYLIV, "SonyLIV", "LIV", 0xFF312E81, filters.providerLogos[OttCollections.PROV_SONYLIV].orEmpty()),
            OttProviderOption(OttCollections.PROV_CRUNCHYROLL, "Crunchyroll", "CR", 0xFFF47521, filters.providerLogos[OttCollections.PROV_CRUNCHYROLL].orEmpty()),
        )
        val activeProvKey = filters.providerKey
        val activeProvItems = if (!activeProvKey.isNullOrBlank()) {
            vodOnly.filter { activeProvKey in it.collections && it.poster.isNotBlank() }
        } else {
            emptyList()
        }

        val activeWatchlist = wlSnap.watchlists.firstOrNull { it.id == wlSnap.activeListId }
            ?: wlSnap.watchlists.firstOrNull()
        val vodById = vodOnly.associateBy { it.id }
        val rawWatchlistMedia = activeWatchlist?.mediaIds?.mapNotNull { id ->
            vodById[id] ?: wlSnap.savedSnapshots[id]
        }.orEmpty()
        val filteredWatchlistMedia = when (wlSnap.filter) {
            WatchlistFilterMode.ALL -> rawWatchlistMedia
            WatchlistFilterMode.TO_WATCH -> rawWatchlistMedia.filter { it.id !in wlSnap.completedIds }
            WatchlistFilterMode.COMPLETED -> rawWatchlistMedia.filter { it.id in wlSnap.completedIds }
        }

        MovieHomeUiState(
            isLoading = meta.isLoading,
            isRefreshing = meta.isRefreshing,
            errorMessage = meta.errorMessage,
            activeTab = filters.tab,
            activeCategory = filters.category,
            activeGenre = filters.genre,
            activeLiveGroup = filters.liveGroup,
            availableGenres = genresSet.toList(),
            availableLiveGroups = liveGroups,
            searchQuery = filters.query,
            heroItems = hero,
            continueWatching = continueList.take(10),
            providerOptions = providersList,
            selectedProviderKey = activeProvKey,
            selectedProviderItems = activeProvItems,
            trendingRow = trendingStrict,
            featuredMoviesRow = byCollection(OttCollections.FEATURED_MOVIES) {
                moviesStrict.sortedByDescending { it.rating }.take(18)
            },
            featuredSeriesRow = byCollection(OttCollections.FEATURED_SERIES) {
                seriesStrict.sortedByDescending { it.rating }.take(18)
            },
            popularMoviesRow = byCollection(OttCollections.POPULAR_MOVIES) {
                moviesStrict.take(20)
            },
            popularSeriesRow = byCollection(OttCollections.POPULAR_SERIES) {
                seriesStrict.take(20)
            },
            newMovies2026Row = byCollection(OttCollections.NEW_MOVIES_2026) {
                moviesStrict.filter { (it.year ?: 0) >= 2025 }.sortedByDescending { it.year ?: 0 }
            },
            newSeries2026Row = byCollection(OttCollections.NEW_SERIES_2026) {
                seriesStrict.filter { (it.year ?: 0) >= 2025 }.sortedByDescending { it.year ?: 0 }
            },
            bollywoodRow = byCollection(OttCollections.BOLLYWOOD_HINDI) {
                vodOnly.filter {
                    it.originalLanguage.equals("HI", true) ||
                        it.title.contains("Hindi", true) ||
                        it.originCountry.contains("IN", true)
                }
            },
            southIndianRow = byCollection(OttCollections.SOUTH_INDIAN) {
                vodOnly.filter {
                    it.originalLanguage.uppercase(java.util.Locale.US) in setOf("TA", "TE", "ML", "KN")
                }
            },
            topDramasRow = byCollection(OttCollections.TOP_DRAMAS) {
                vodOnly.filter { it.genres.any { g -> g.contains("Drama", true) } }.sortedByDescending { it.rating }
            },
            actionMoviesRow = byCollection(OttCollections.ACTION_MOVIES) {
                moviesStrict.filter { it.genres.any { g -> g.contains("Action", true) } }
            },
            actionSeriesRow = byCollection(OttCollections.ACTION_SERIES) {
                seriesStrict.filter { it.genres.any { g -> g.contains("Action", true) } }
            },
            comedySeriesRow = byCollection(OttCollections.COMEDY_SERIES) {
                seriesStrict.filter { it.genres.any { g -> g.contains("Comedy", true) } }
            },
            horrorSeriesRow = byCollection(OttCollections.HORROR_SERIES) {
                seriesStrict.filter {
                    it.genres.any { g -> g.contains("Horror", true) || g.contains("Mystery", true) || g.contains("Thriller", true) }
                }
            },
            scifiMoviesRow = byCollection(OttCollections.SCIFI_MOVIES) {
                moviesStrict.filter {
                    it.genres.any { g -> g.contains("Sci-Fi", true) || g.contains("Science Fiction", true) }
                }
            },
            animationMoviesRow = byCollection(OttCollections.ANIMATION_MOVIES) {
                (moviesStrict + kidsStrict).filter { it.genres.any { g -> g.contains("Animation", true) } }
            },
            animationSeriesRow = byCollection(OttCollections.ANIMATION_SERIES) {
                (seriesStrict + animeStrict + kidsStrict).filter {
                    it.type != MediaType.MOVIE && (it.genres.any { g -> g.contains("Animation", true) } || it.type == MediaType.ANIME)
                }
            },
            moviesRow = moviesStrict,
            seriesRow = seriesStrict,
            animeRow = animeStrict,
            kidsRow = kidsStrict,
            liveTvChannels = liveOnly,
            filteredLiveTvChannels = filteredLive,
            discoverGrid = discoverList,
            savedItems = filteredWatchlistMedia,
            savedIds = wlSnap.savedIds,
            completedIds = wlSnap.completedIds,
            watchlists = wlSnap.watchlists,
            activeWatchlistId = activeWatchlist?.id.orEmpty(),
            activeWatchlistFilter = wlSnap.filter,
            totalUniqueCount = validItems.size,
            mergedDuplicatesSaved = meta.mergedDuplicatesSaved,
            isLoadingMore = meta.isLoadingMore,
            isSearchingRemote = meta.isSearchingRemote,
            canLoadMore = filters.tab != OttHomeTab.MY_LIST && filters.tab !in meta.exhaustedTabs,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = MovieHomeUiState(),
        )

    init {
        viewModelScope.launch {
            container.ottCatalogRepository.catalogUpdates.collect { updated ->
                if (updated.isNotEmpty() && updated != rawItemsFlow.value) {
                    rawItemsFlow.value = updated
                    metaFlow.update { it.copy(isLoading = false, errorMessage = null) }
                }
            }
        }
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

    fun selectProvider(providerKey: String?) {
        if (providerKey.isNullOrBlank()) {
            closeProviderScreen()
            selectedProviderFlow.value = null
            return
        }
        openProviderScreen(providerKey)
    }

    fun openProviderScreen(providerKey: String) {
        val option = uiState.value.providerOptions.firstOrNull { it.key == providerKey } ?: return
        val defaultRegion = when (providerKey) {
            OttCollections.PROV_CRUNCHYROLL, OttCollections.PROV_APPLE_TV -> "US"
            else -> "IN"
        }
        _providerBrowseState.value = ProviderBrowseState(
            provider = option,
            mediaKind = ProviderMediaKind.MOVIES,
            sort = ProviderSortOption.POPULAR,
            region = defaultRegion,
            isLoading = true,
        )
        fetchProviderPage(page = 1, append = false)
    }

    fun closeProviderScreen() {
        providerLoadJob?.cancel()
        _providerBrowseState.value = null
    }

    fun setProviderMediaKind(kind: ProviderMediaKind) {
        val current = _providerBrowseState.value ?: return
        if (current.mediaKind == kind) return
        _providerBrowseState.value = current.copy(
            mediaKind = kind,
            items = emptyList(),
            currentPage = 1,
            totalPages = 1,
            isLoading = true,
            isLoadingMore = false,
        )
        fetchProviderPage(page = 1, append = false)
    }

    fun setProviderSort(sort: ProviderSortOption) {
        val current = _providerBrowseState.value ?: return
        if (current.sort == sort) return
        _providerBrowseState.value = current.copy(
            sort = sort,
            items = emptyList(),
            currentPage = 1,
            totalPages = 1,
            isLoading = true,
            isLoadingMore = false,
        )
        fetchProviderPage(page = 1, append = false)
    }

    fun refreshProviderScreen() {
        val current = _providerBrowseState.value ?: return
        if (current.isLoading) return
        _providerBrowseState.value = current.copy(
            currentPage = 1,
            totalPages = 1,
            isLoading = true,
            isLoadingMore = false,
        )
        fetchProviderPage(page = 1, append = false)
    }

    fun loadMoreProviderPage() {
        val current = _providerBrowseState.value ?: return
        if (current.isLoading || current.isLoadingMore || current.currentPage >= current.totalPages) return
        val nextPage = current.currentPage + 1
        _providerBrowseState.value = current.copy(isLoadingMore = true)
        fetchProviderPage(page = nextPage, append = true)
    }

    private fun fetchProviderPage(page: Int, append: Boolean) {
        val snapshot = _providerBrowseState.value ?: return
        providerLoadJob?.cancel()
        providerLoadJob = viewModelScope.launch {
            val result = container.ottCatalogRepository.loadProviderCatalogPage(
                providerKey = snapshot.provider.key,
                mediaKind = snapshot.mediaKind.apiKind,
                sortKey = snapshot.sort.apiSort,
                page = page,
            )
            _providerBrowseState.update { cur ->
                if (cur == null ||
                    cur.provider.key != snapshot.provider.key ||
                    cur.mediaKind != snapshot.mediaKind ||
                    cur.sort != snapshot.sort
                ) {
                    return@update cur
                }
                val combinedItems = if (append) {
                    (cur.items + result.items).distinctBy { it.id }
                } else {
                    result.items
                }
                cur.copy(
                    region = result.effectiveRegion,
                    items = combinedItems,
                    currentPage = page,
                    totalPages = result.totalPages,
                    isLoading = false,
                    isLoadingMore = false,
                )
            }
        }
    }

    fun toggleSaved(mediaId: String) {
        container.ottWatchProgressStore.toggleSaved(mediaId)
    }

    fun selectWatchlist(watchlistId: String) {
        activeWatchlistIdFlow.value = watchlistId
    }

    fun setWatchlistFilter(filter: WatchlistFilterMode) {
        watchlistFilterFlow.value = filter
    }

    fun createWatchlist(name: String) {
        val created = container.ottWatchProgressStore.createWatchlist(name) ?: return
        activeWatchlistIdFlow.value = created.id
    }

    fun renameWatchlist(watchlistId: String, newName: String) {
        container.ottWatchProgressStore.renameWatchlist(watchlistId, newName)
    }

    fun deleteWatchlist(watchlistId: String) {
        container.ottWatchProgressStore.deleteWatchlist(watchlistId)
        if (activeWatchlistIdFlow.value == watchlistId) {
            activeWatchlistIdFlow.value = container.ottWatchProgressStore.watchlists.value.firstOrNull()?.id.orEmpty()
        }
    }

    fun removeFromWatchlist(watchlistId: String, mediaId: String) {
        container.ottWatchProgressStore.removeFromWatchlist(watchlistId, mediaId)
    }

    fun toggleCompleted(mediaId: String) {
        container.ottWatchProgressStore.toggleCompleted(mediaId)
    }

    fun removeFromContinueWatching(mediaId: String) {
        container.ottWatchProgressStore.removeFromContinueWatching(mediaId)
    }

    fun ensureMediaRegisteredForDetail(media: UnifiedMedia) {
        container.ottCatalogRepository.putMediaIfAbsent(media)
    }

    fun setSearchQuery(query: String) {
        searchQueryFlow.value = query
        remoteSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length >= 2) {
            remoteSearchJob = viewModelScope.launch {
                delay(150L)
                metaFlow.update { it.copy(isSearchingRemote = true) }
                try {
                    val remoteHits = container.ottCatalogRepository.searchRemoteCatalogsProgressive(trimmed) { fastHits ->
                        if (fastHits.isNotEmpty()) {
                            mergeSearchHitsIntoState(fastHits)
                            metaFlow.update { it.copy(isSearchingRemote = false) }
                        }
                    }
                    if (remoteHits.isNotEmpty()) {
                        mergeSearchHitsIntoState(remoteHits)
                    }
                } finally {
                    metaFlow.update { it.copy(isSearchingRemote = false) }
                }
            }
        } else {
            metaFlow.update { it.copy(isSearchingRemote = false) }
        }
    }

    private fun mergeSearchHitsIntoState(hits: List<UnifiedMedia>) {
        val existing = rawItemsFlow.value
        val existingIds = existing.map { it.id }.toSet()
        val newOnes = hits.filter { it.id !in existingIds }
        if (newOnes.isNotEmpty()) {
            rawItemsFlow.value = existing + newOnes
        }
    }

    fun refreshCatalog(forceRefresh: Boolean = true) {
        if (forceRefresh && catalogRefreshJob?.isActive == true) return
        val hasExistingContent = rawItemsFlow.value.isNotEmpty()
        if (!hasExistingContent) {
            metaFlow.update {
                it.copy(
                    isLoading = true,
                    isRefreshing = forceRefresh,
                    errorMessage = null,
                    exhaustedTabs = emptySet(),
                )
            }
        } else if (forceRefresh) {
            // Non-blocking refresh: keep UI visible with spinning icon so there's zero flicker or blank screen
            metaFlow.update {
                it.copy(
                    isRefreshing = true,
                    errorMessage = null,
                    exhaustedTabs = emptySet(),
                )
            }
        }
        catalogRefreshJob?.cancel()
        catalogRefreshJob = viewModelScope.launch {
            try {
                val outcome = container.ottCatalogRepository.loadMergedCatalog(forceRefresh = forceRefresh)
                if (outcome.items.isNotEmpty() || !hasExistingContent) {
                    rawItemsFlow.value = outcome.items
                }
                metaFlow.value = MetaSnapshot(
                    isLoading = false,
                    isRefreshing = false,
                    isLoadingMore = false,
                    errorMessage = if (outcome.items.isEmpty() && !hasExistingContent) outcome.errorMessage else null,
                    mergedDuplicatesSaved = (outcome.rawItemCount - outcome.items.size).coerceAtLeast(0),
                )
            } catch (_: Throwable) {
                metaFlow.update { it.copy(isLoading = false, isRefreshing = false) }
            }
        }
    }

    fun loadMoreForTab(tab: OttHomeTab) {
        if (metaFlow.value.isLoadingMore || tab in metaFlow.value.exhaustedTabs) return
        val targetTypes = when (tab) {
            OttHomeTab.MOVIES -> setOf(MediaType.MOVIE)
            OttHomeTab.SERIES -> setOf(MediaType.SERIES)
            OttHomeTab.ANIME -> setOf(MediaType.ANIME)
            OttHomeTab.KIDS -> setOf(MediaType.KIDS)
            else -> setOf(MediaType.MOVIE, MediaType.SERIES, MediaType.ANIME, MediaType.KIDS)
        }
        val previousCountForTab = rawItemsFlow.value.count { it.type in targetTypes }
        metaFlow.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            val expanded = container.ottCatalogRepository.loadMoreCatalogForTypes(targetTypes)
            if (expanded.isNotEmpty()) {
                rawItemsFlow.value = expanded
            }
            val newCountForTab = expanded.count { it.type in targetTypes }
            metaFlow.update { current ->
                current.copy(
                    isLoadingMore = false,
                    exhaustedTabs = if (newCountForTab <= previousCountForTab) {
                        current.exhaustedTabs + tab
                    } else {
                        current.exhaustedTabs
                    },
                )
            }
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
