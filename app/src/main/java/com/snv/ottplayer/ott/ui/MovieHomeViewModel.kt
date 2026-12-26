package com.snv.ottplayer.ott.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.snv.ottplayer.AppContainer
import com.snv.ottplayer.ott.data.DynamicCatalogRow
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
    KDRAMA("K-Dramas"),
    ANIME("Anime"),
    KIDS("Kids"),
    LIVE_TV("Live TV"),
    DISCOVER("Discover"),
    MY_LIST("Library"),
}

enum class OttHomeCategoryFilter(val label: String, val apiKey: String) {
    ALL("All", "all"),
    MOVIES("Movies", "movie"),
    SERIES("Series", "series"),
    KDRAMA("K-Dramas", "kdrama"),
    ANIME("Anime", "anime"),
    KIDS("Kids", "kids"),
}

enum class DiscoverCountryOption(val code: String, val label: String) {
    ALL("ALL", "All Countries"),
    INDIA("IN", "India"),
    USA("US", "USA"),
    JAPAN("JP", "Japan"),
    KOREA("KR", "Korea"),
    UK("GB", "UK"),
}

enum class DiscoverSortOption(val apiSort: String, val label: String) {
    POPULAR("popular", "Popular"),
    TOP_RATED("top_rated", "Top Rated"),
    NEWEST("newest", "Newest"),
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

data class SectionBrowseState(
    val rowKey: String,
    val title: String,
    val items: List<UnifiedMedia> = emptyList(),
    val discoverCategory: String? = null,
    val discoverCountry: String = "ALL",
    val discoverGenre: String = "All",
    val discoverSort: String = "popular",
    val loadMoreTypes: Set<MediaType>? = null,
    val currentPage: Int = 1,
    val totalPages: Int = 10,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val canLoadMore: Boolean = true,
)

data class MovieHomeUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val activeTab: OttHomeTab = OttHomeTab.HOME,
    val activeCategory: OttHomeCategoryFilter = OttHomeCategoryFilter.ALL,
    val activeGenre: String = "All",
    val discoverCountry: DiscoverCountryOption = DiscoverCountryOption.ALL,
    val discoverSort: DiscoverSortOption = DiscoverSortOption.POPULAR,
    val activeTabSubFilter: String = "All",
    val availableTabSubFilters: List<String> = emptyList(),
    val activeLiveGroup: String = "All",
    val availableGenres: List<String> = listOf("All"),
    val availableLiveGroups: List<String> = listOf("All"),
    val searchQuery: String = "",
    val heroItems: List<UnifiedMedia> = emptyList(),
    val continueWatching: List<VodWatchProgressItem> = emptyList(),
    val providerOptions: List<OttProviderOption> = emptyList(),
    val selectedProviderKey: String? = null,
    val selectedProviderItems: List<UnifiedMedia> = emptyList(),
    val dynamicCatalogRows: List<DynamicCatalogRow> = emptyList(),
    val isLoadingDynamicCatalog: Boolean = false,
    val trendingRow: List<UnifiedMedia> = emptyList(),
    val featuredMoviesRow: List<UnifiedMedia> = emptyList(),
    val featuredSeriesRow: List<UnifiedMedia> = emptyList(),
    val indianTvRow: List<UnifiedMedia> = emptyList(),
    val kdramasRow: List<UnifiedMedia> = emptyList(),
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
    val indianKidsCartoonsRow: List<UnifiedMedia> = emptyList(),
    val moviesRow: List<UnifiedMedia> = emptyList(),
    val seriesRow: List<UnifiedMedia> = emptyList(),
    val kdramaTabRow: List<UnifiedMedia> = emptyList(),
    val animeRow: List<UnifiedMedia> = emptyList(),
    val animeTrendingRow: List<UnifiedMedia> = emptyList(),
    val animeHindiDubRow: List<UnifiedMedia> = emptyList(),
    val animePopularRow: List<UnifiedMedia> = emptyList(),
    val animeTopRatedRow: List<UnifiedMedia> = emptyList(),
    val animeNewRow: List<UnifiedMedia> = emptyList(),
    val animeActionRow: List<UnifiedMedia> = emptyList(),
    val animeFantasyRow: List<UnifiedMedia> = emptyList(),
    val animeComedyRow: List<UnifiedMedia> = emptyList(),
    val animeMoviesRow: List<UnifiedMedia> = emptyList(),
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
    val isLoadingDiscover: Boolean = false,
    val isLoadingMoreDiscover: Boolean = false,
    val canLoadMoreDiscover: Boolean = false,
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
    private val discoverCountryFlow = MutableStateFlow(DiscoverCountryOption.ALL)
    private val discoverSortFlow = MutableStateFlow(DiscoverSortOption.POPULAR)
    private val tabSubFilterFlow = MutableStateFlow<Map<OttHomeTab, String>>(emptyMap())
    private val liveGroupFilterFlow = MutableStateFlow("All")
    private val searchQueryFlow = MutableStateFlow("")
    private val selectedProviderFlow = MutableStateFlow<String?>(null)
    private val activeWatchlistIdFlow = MutableStateFlow("")
    private val watchlistFilterFlow = MutableStateFlow(WatchlistFilterMode.ALL)
    private val _providerBrowseState = MutableStateFlow<ProviderBrowseState?>(null)
    val providerBrowseState: StateFlow<ProviderBrowseState?> = _providerBrowseState
    private val _sectionBrowseState = MutableStateFlow<SectionBrowseState?>(null)
    val sectionBrowseState: StateFlow<SectionBrowseState?> = _sectionBrowseState
    private val discoverLiveFlow = MutableStateFlow(DiscoverLiveSnapshot())
    private val metaFlow = MutableStateFlow(
        MetaSnapshot(isLoading = container.ottCatalogRepository.getCachedCatalog().isEmpty()),
    )
    private var remoteSearchJob: Job? = null
    private var discoverFetchJob: Job? = null
    private var providerLoadJob: Job? = null
    private var sectionLoadJob: Job? = null
    private var catalogRefreshJob: Job? = null
    private var kdramaNextPage: Int = 3
    private var kdramaTotalPages: Int = 20

    private data class DiscoverLiveSnapshot(
        val key: String = "",
        val items: List<UnifiedMedia> = emptyList(),
        val currentPage: Int = 1,
        val totalPages: Int = 1,
        val isLoading: Boolean = false,
        val isLoadingMore: Boolean = false,
    )

    private data class MetaSnapshot(
        val isLoading: Boolean = true,
        val isRefreshing: Boolean = false,
        val isLoadingMore: Boolean = false,
        val isSearchingRemote: Boolean = false,
        val errorMessage: String? = null,
        val mergedDuplicatesSaved: Int = 0,
        val exhaustedTabs: Set<OttHomeTab> = emptySet(),
        val dynamicRows: List<DynamicCatalogRow> = emptyList(),
        val isLoadingDynamicRows: Boolean = false,
    )

    private data class FilterSnapshot(
        val tab: OttHomeTab,
        val category: OttHomeCategoryFilter,
        val genre: String,
        val country: DiscoverCountryOption,
        val sort: DiscoverSortOption,
        val tabSubFilters: Map<OttHomeTab, String>,
        val liveGroup: String,
        val query: String,
        val providerKey: String?,
        val providerLogos: Map<String, String>,
        val discoverLive: DiscoverLiveSnapshot,
    )

    private data class PrimaryFilters(
        val tab: OttHomeTab,
        val category: OttHomeCategoryFilter,
        val genre: String,
        val country: DiscoverCountryOption,
        val sort: DiscoverSortOption,
    )

    private data class SecondaryFilters(
        val tabSubFilters: Map<OttHomeTab, String>,
        val liveGroup: String,
        val query: String,
        val providerKey: String?,
        val discoverLive: DiscoverLiveSnapshot,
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
            combine(activeTabFlow, categoryFilterFlow, genreFilterFlow, discoverCountryFlow, discoverSortFlow, ::PrimaryFilters),
            combine(tabSubFilterFlow, liveGroupFilterFlow, searchQueryFlow, selectedProviderFlow, discoverLiveFlow, ::SecondaryFilters),
            container.ottCatalogRepository.providerLogos,
        ) { pf, sf, provLogos ->
            FilterSnapshot(
                tab = pf.tab,
                category = pf.category,
                genre = pf.genre,
                country = pf.country,
                sort = pf.sort,
                tabSubFilters = sf.tabSubFilters,
                liveGroup = sf.liveGroup,
                query = sf.query,
                providerKey = sf.providerKey,
                providerLogos = provLogos,
                discoverLive = sf.discoverLive,
            )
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
        val discoverGenres = listOf(
            "All",
            "Indian TV",
            "K-Dramas",
            "Animation",
            "Comedy",
            "Crime",
            "Action",
            "Drama",
            "Horror",
            "Sci-Fi",
            "Family",
        )

        val currentDiscoverKey = "${filters.category.apiKey}|${filters.country.code}|${filters.genre}|${filters.sort.apiSort}"
        val useLiveDiscover = cleanQuery.isEmpty() &&
            filters.discoverLive.key == currentDiscoverKey &&
            filters.discoverLive.items.isNotEmpty()

        val categoryFiltered = when (filters.category) {
            OttHomeCategoryFilter.ALL -> vodOnly
            OttHomeCategoryFilter.MOVIES -> moviesStrict
            OttHomeCategoryFilter.SERIES -> seriesStrict + animeStrict.filter { it.genres.any { g -> g.contains("Animation", true) } }
            OttHomeCategoryFilter.KDRAMA -> seriesStrict.filter {
                OttCollections.KDRAMA in it.collections ||
                    it.originCountry.contains("KR", true) ||
                    it.originalLanguage.equals("KO", true)
            }
            OttHomeCategoryFilter.ANIME -> animeStrict
            OttHomeCategoryFilter.KIDS -> kidsStrict + vodOnly.filter { it.genres.any { g -> g.contains("Animation", true) || g.contains("Kids", true) } }
        }.distinctBy { it.id }

        val countryFiltered = if (filters.country == DiscoverCountryOption.ALL) {
            categoryFiltered
        } else {
            val cc = filters.country.code
            categoryFiltered.filter { media ->
                media.originCountry.contains(cc, ignoreCase = true) ||
                    (cc == "IN" && (OttCollections.INDIAN_TV_SHOWS in media.collections ||
                        OttCollections.BOLLYWOOD_HINDI in media.collections ||
                        OttCollections.SOUTH_INDIAN in media.collections ||
                        OttCollections.INDIAN_KIDS_CARTOONS in media.collections ||
                        media.originalLanguage.uppercase(java.util.Locale.US) in setOf("HI", "TA", "TE", "ML", "KN", "BN", "MR", "PA"))) ||
                    (cc == "JP" && media.originalLanguage.equals("JA", true)) ||
                    (cc == "KR" && media.originalLanguage.equals("KO", true))
            }
        }

        val genreFiltered = when {
            filters.genre.equals("All", ignoreCase = true) -> countryFiltered
            filters.genre.equals("Indian TV", ignoreCase = true) -> countryFiltered.filter { media ->
                OttCollections.INDIAN_TV_SHOWS in media.collections ||
                    media.originCountry.contains("IN", true) ||
                    media.originalLanguage.equals("HI", true)
            }
            filters.genre.equals("K-Dramas", ignoreCase = true) -> countryFiltered.filter { media ->
                OttCollections.KDRAMA in media.collections ||
                    media.originCountry.contains("KR", true) ||
                    media.originalLanguage.equals("KO", true)
            }
            filters.genre.equals("Horror", ignoreCase = true) -> countryFiltered.filter { media ->
                media.genres.any { it.contains("Horror", true) || it.contains("Mystery", true) }
            }
            else -> countryFiltered.filter { media ->
                media.genres.any { it.contains(filters.genre, ignoreCase = true) }
            }
        }

        val discoverList = when {
            cleanQuery.isNotEmpty() -> {
                com.snv.ottplayer.ott.data.OttSearchMatcher.filterAndSort(countryFiltered, cleanQuery)
            }
            useLiveDiscover -> filters.discoverLive.items
            else -> genreFiltered
                .filter { it.poster.isNotBlank() }
                .sortedWith(
                    when (filters.sort) {
                        DiscoverSortOption.TOP_RATED -> compareByDescending<UnifiedMedia> { it.rating }.thenByDescending { it.voteCount ?: 0 }
                        DiscoverSortOption.NEWEST -> compareByDescending<UnifiedMedia> { it.year ?: 0 }.thenByDescending { it.rating }
                        DiscoverSortOption.POPULAR -> compareByDescending<UnifiedMedia> { it.isTrending }
                            .thenByDescending { it.voteCount ?: 0 }
                            .thenByDescending { it.rating }
                    },
                )
        }

        val subFiltersForActiveTab = when (filters.tab) {
            OttHomeTab.MOVIES -> listOf("All", "Bollywood Hindi", "South Indian", "Action", "Comedy", "Animation", "Sci-Fi", "Horror")
            OttHomeTab.SERIES -> listOf("All", "K-Dramas", "Indian TV", "Comedy", "Crime & Mystery", "Drama", "Action", "Animation", "Sci-Fi", "2026 New")
            OttHomeTab.KDRAMA -> listOf("All", "Popular", "Top Rated", "2026 New", "Romance & Drama", "Comedy", "Action", "Crime & Mystery")
            OttHomeTab.ANIME -> listOf("All", "Popular", "Action", "Comedy", "Fantasy", "Sci-Fi", "Hindi & Kids")
            OttHomeTab.KIDS -> listOf("All", "Indian Cartoons", "Animation Movies", "Animation Series", "Family")
            else -> emptyList()
        }
        val activeSubFilter = filters.tabSubFilters[filters.tab] ?: "All"

        fun applySubFilter(list: List<UnifiedMedia>, filter: String, extraPool: List<UnifiedMedia> = emptyList()): List<UnifiedMedia> {
            val f = filter.trim()
            if (f.equals("All", true) || f.isBlank()) return list
            return when (f) {
                "K-Dramas" -> (list + extraPool).distinctBy { it.id }.filter {
                    it.type == MediaType.SERIES && (OttCollections.KDRAMA in it.collections ||
                        it.originCountry.contains("KR", true) ||
                        it.originalLanguage.equals("KO", true))
                }
                "Indian TV" -> (list + extraPool).distinctBy { it.id }.filter {
                    it.type == MediaType.SERIES && (OttCollections.INDIAN_TV_SHOWS in it.collections ||
                        it.originCountry.contains("IN", true) ||
                        it.originalLanguage.equals("HI", true))
                }
                "Indian Cartoons" -> (list + extraPool).distinctBy { it.id }.filter {
                    OttCollections.INDIAN_KIDS_CARTOONS in it.collections ||
                        it.originCountry.contains("IN", true) ||
                        it.originalLanguage.equals("HI", true)
                }
                "Bollywood Hindi" -> list.filter {
                    OttCollections.BOLLYWOOD_HINDI in it.collections || it.originalLanguage.equals("HI", true)
                }
                "South Indian" -> list.filter {
                    OttCollections.SOUTH_INDIAN in it.collections ||
                        it.originalLanguage.uppercase(java.util.Locale.US) in setOf("TA", "TE", "ML", "KN")
                }
                "Crime & Mystery" -> list.filter {
                    it.genres.any { g -> g.contains("Crime", true) || g.contains("Mystery", true) || g.contains("Thriller", true) }
                }
                "Hindi & Kids" -> (list + extraPool).distinctBy { it.id }.filter {
                    it.type == MediaType.KIDS || OttCollections.INDIAN_KIDS_CARTOONS in it.collections ||
                        it.originalLanguage.equals("HI", true)
                }
                "Animation Movies" -> (list + extraPool).distinctBy { it.id }.filter {
                    it.type == MediaType.MOVIE || (it.type == MediaType.KIDS && OttCollections.ANIMATION_MOVIES in it.collections)
                }
                "Animation Series" -> (list + extraPool).distinctBy { it.id }.filter {
                    it.type == MediaType.SERIES || it.type == MediaType.ANIME || OttCollections.ANIMATION_SERIES in it.collections
                }
                "Animation" -> (list + extraPool).distinctBy { it.id }.filter {
                    it.genres.any { g -> g.contains("Animation", true) } || it.type == MediaType.ANIME
                }
                "2026 New" -> list.filter { (it.year ?: 0) >= 2025 }.sortedByDescending { it.year ?: 0 }
                "Popular" -> list.sortedByDescending { it.voteCount ?: 0 }
                "Top Rated" -> list.sortedByDescending { it.rating }
                "Romance & Drama" -> list.filter {
                    it.genres.any { g -> g.contains("Drama", true) || g.contains("Romance", true) }
                }
                else -> list.filter { it.genres.any { g -> g.contains(f, true) } }
            }
        }

        val kdramaStrict = seriesStrict
            .filter {
                OttCollections.KDRAMA in it.collections ||
                    it.originCountry.contains("KR", true) ||
                    it.originalLanguage.equals("KO", true)
            }
            .distinctBy { it.id }

        val filteredMoviesTab = applySubFilter(moviesStrict, filters.tabSubFilters[OttHomeTab.MOVIES] ?: "All", vodOnly)
        val filteredSeriesTab = applySubFilter(seriesStrict, filters.tabSubFilters[OttHomeTab.SERIES] ?: "All", vodOnly)
        val filteredKdramaTab = applySubFilter(kdramaStrict, filters.tabSubFilters[OttHomeTab.KDRAMA] ?: "All", vodOnly)
        val filteredAnimeTab = applySubFilter(animeStrict, filters.tabSubFilters[OttHomeTab.ANIME] ?: "All", kidsStrict)
        val filteredKidsTab = applySubFilter(kidsStrict, filters.tabSubFilters[OttHomeTab.KIDS] ?: "All", vodOnly)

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
            OttHomeTab.KDRAMA -> kdramaStrict
            OttHomeTab.ANIME -> animeStrict
            OttHomeTab.KIDS -> kidsStrict
            else -> trendingStrict.ifEmpty { vodOnly }
        }
        val hero = heroPool
            .filter { it.backdrop.isNotBlank() || it.poster.isNotBlank() }
            .sortedWith(
                compareByDescending<UnifiedMedia> { it.logoUrl.isNotBlank() }
                    .thenByDescending { it.isTrending }
                    .thenByDescending { it.backdrop.isNotBlank() }
                    .thenByDescending { it.rating },
            )
            .take(7)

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
            discoverCountry = filters.country,
            discoverSort = filters.sort,
            activeTabSubFilter = activeSubFilter,
            availableTabSubFilters = subFiltersForActiveTab,
            activeLiveGroup = filters.liveGroup,
            availableGenres = discoverGenres,
            availableLiveGroups = liveGroups,
            searchQuery = filters.query,
            heroItems = hero,
            continueWatching = continueList.take(10),
            providerOptions = providersList,
            selectedProviderKey = activeProvKey,
            selectedProviderItems = activeProvItems,
            dynamicCatalogRows = meta.dynamicRows,
            isLoadingDynamicCatalog = meta.isLoadingDynamicRows,
            trendingRow = trendingStrict,
            featuredMoviesRow = byCollection(OttCollections.FEATURED_MOVIES) {
                moviesStrict.sortedByDescending { it.rating }.take(18)
            },
            featuredSeriesRow = byCollection(OttCollections.FEATURED_SERIES) {
                seriesStrict.sortedByDescending { it.rating }.take(18)
            },
            indianTvRow = byCollection(OttCollections.INDIAN_TV_SHOWS) {
                seriesStrict.filter {
                    it.originCountry.contains("IN", true) || it.originalLanguage.equals("HI", true)
                }.take(20)
            },
            kdramasRow = byCollection(OttCollections.KDRAMA) {
                seriesStrict.filter {
                    it.originCountry.contains("KR", true) || it.originalLanguage.equals("KO", true)
                }.take(20)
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
            indianKidsCartoonsRow = byCollection(OttCollections.INDIAN_KIDS_CARTOONS) {
                (kidsStrict + animeStrict).filter {
                    it.originCountry.contains("IN", true) || it.originalLanguage.equals("HI", true)
                }.take(20)
            },
            moviesRow = filteredMoviesTab,
            seriesRow = filteredSeriesTab,
            kdramaTabRow = filteredKdramaTab,
            animeRow = filteredAnimeTab,
            animeTrendingRow = animeStrict
                .filter { it.poster.isNotBlank() }
                .sortedWith(compareByDescending<UnifiedMedia> { it.isTrending }.thenByDescending { it.rating })
                .take(20),
            animeHindiDubRow = (animeStrict + kidsStrict)
                .filter {
                    it.poster.isNotBlank() && (
                        it.originalLanguage.equals("HI", true) ||
                            it.originCountry.contains("IN", true) ||
                            OttCollections.INDIAN_KIDS_CARTOONS in it.collections ||
                            it.sources.any { s ->
                                s.providerName.contains("hindi", true) ||
                                    s.providerName.contains("cncverse", true) ||
                                    s.providerName.contains("animesalt", true) ||
                                    s.providerName.contains("animedekho", true)
                            }
                        )
                }
                .distinctBy { it.id }
                .take(20),
            animePopularRow = animeStrict
                .filter { it.poster.isNotBlank() }
                .sortedByDescending { it.voteCount ?: 0 }
                .take(20),
            animeTopRatedRow = animeStrict
                .filter { it.poster.isNotBlank() && it.rating >= 6.8 }
                .sortedByDescending { it.rating }
                .take(20),
            animeNewRow = animeStrict
                .filter { it.poster.isNotBlank() && (it.year ?: 0) >= 2024 }
                .sortedByDescending { it.year ?: 0 }
                .take(20),
            animeActionRow = animeStrict
                .filter { it.poster.isNotBlank() && it.genres.any { g -> g.contains("Action", true) || g.contains("Adventure", true) } }
                .take(20),
            animeFantasyRow = animeStrict
                .filter { it.poster.isNotBlank() && it.genres.any { g -> g.contains("Fantasy", true) || g.contains("Sci-Fi", true) || g.contains("Supernatural", true) } }
                .take(20),
            animeComedyRow = animeStrict
                .filter { it.poster.isNotBlank() && it.genres.any { g -> g.contains("Comedy", true) || g.contains("Drama", true) } }
                .take(20),
            animeMoviesRow = vodOnly
                .filter {
                    it.poster.isNotBlank() &&
                        it.type == MediaType.MOVIE &&
                        it.originalLanguage.equals("JA", true) &&
                        it.genres.any { g -> g.contains("Animation", true) }
                }
                .take(20),
            kidsRow = filteredKidsTab,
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
            isLoadingDiscover = filters.discoverLive.isLoading,
            isLoadingMoreDiscover = filters.discoverLive.isLoadingMore,
            canLoadMoreDiscover = useLiveDiscover && filters.discoverLive.currentPage < filters.discoverLive.totalPages,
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
                    val dynItems = metaFlow.value.dynamicRows.flatMap { it.items }
                    rawItemsFlow.value = if (dynItems.isNotEmpty()) {
                        (updated + dynItems).distinctBy { it.id }
                    } else {
                        updated
                    }
                    metaFlow.update { it.copy(isLoading = false, errorMessage = null) }
                }
            }
        }
        viewModelScope.launch {
            container.ottCatalogRepository.configVersion.collect { ver ->
                if (ver > 0L) {
                    val freshDyn = runCatching {
                        container.ottCatalogRepository.loadDynamicHomeRows(forceRefresh = true)
                    }.getOrNull().orEmpty()
                    val manifestOnly = freshDyn.filter { it.rowId.startsWith("dyn_") }
                    metaFlow.update { it.copy(dynamicRows = manifestOnly) }
                    if (manifestOnly.isNotEmpty()) {
                        val existingIds = rawItemsFlow.value.map { it.id }.toSet()
                        val newDynItems = manifestOnly.flatMap { it.items }.filter { it.id !in existingIds }
                        if (newDynItems.isNotEmpty()) {
                            rawItemsFlow.value = (rawItemsFlow.value + newDynItems).distinctBy { it.id }
                        }
                    }
                }
            }
        }
        refreshCatalog(forceRefresh = false)
    }

    fun selectTab(tab: OttHomeTab) {
        activeTabFlow.value = tab
        if (tab == OttHomeTab.DISCOVER && discoverLiveFlow.value.items.isEmpty()) {
            triggerDiscoverFetch(page = 1, append = false)
        } else if (tab == OttHomeTab.ANIME) {
            viewModelScope.launch {
                container.ottCatalogRepository.enrichAnimeHeroLogos()
            }
        } else if (tab == OttHomeTab.KDRAMA && uiState.value.kdramaTabRow.size < 25) {
            loadMoreForTab(OttHomeTab.KDRAMA)
        }
    }

    fun selectCategory(category: OttHomeCategoryFilter) {
        categoryFilterFlow.value = category
        triggerDiscoverFetch(page = 1, append = false)
    }

    fun selectGenre(genre: String) {
        genreFilterFlow.value = genre
        if (genre.equals("Indian TV", ignoreCase = true)) {
            if (categoryFilterFlow.value == OttHomeCategoryFilter.ALL) {
                categoryFilterFlow.value = OttHomeCategoryFilter.SERIES
            }
            discoverCountryFlow.value = DiscoverCountryOption.INDIA
        } else if (genre.equals("K-Dramas", ignoreCase = true)) {
            if (categoryFilterFlow.value == OttHomeCategoryFilter.ALL) {
                categoryFilterFlow.value = OttHomeCategoryFilter.SERIES
            }
            discoverCountryFlow.value = DiscoverCountryOption.KOREA
        }
        triggerDiscoverFetch(page = 1, append = false)
    }

    fun selectDiscoverCountry(country: DiscoverCountryOption) {
        discoverCountryFlow.value = country
        triggerDiscoverFetch(page = 1, append = false)
    }

    fun selectDiscoverSort(sort: DiscoverSortOption) {
        discoverSortFlow.value = sort
        triggerDiscoverFetch(page = 1, append = false)
    }

    fun clearAllDiscoverFilters() {
        categoryFilterFlow.value = OttHomeCategoryFilter.ALL
        discoverCountryFlow.value = DiscoverCountryOption.ALL
        genreFilterFlow.value = "All"
        discoverSortFlow.value = DiscoverSortOption.POPULAR
        triggerDiscoverFetch(page = 1, append = false)
    }

    fun selectTabSubFilter(filter: String) {
        val tab = activeTabFlow.value
        tabSubFilterFlow.update { it + (tab to filter) }
    }

    fun loadMoreDiscover() {
        val cur = discoverLiveFlow.value
        if (cur.isLoading || cur.isLoadingMore || cur.currentPage >= cur.totalPages) return
        triggerDiscoverFetch(page = cur.currentPage + 1, append = true)
    }

    private fun triggerDiscoverFetch(page: Int, append: Boolean) {
        if (searchQueryFlow.value.isNotBlank()) return
        val cat = categoryFilterFlow.value
        val country = discoverCountryFlow.value
        val genre = genreFilterFlow.value
        val sort = discoverSortFlow.value
        val key = "${cat.apiKey}|${country.code}|$genre|${sort.apiSort}"

        if (!append) {
            discoverLiveFlow.update { it.copy(key = key, isLoading = true, isLoadingMore = false) }
        } else {
            discoverLiveFlow.update { it.copy(isLoadingMore = true) }
        }

        discoverFetchJob?.cancel()
        discoverFetchJob = viewModelScope.launch {
            val res = container.ottCatalogRepository.discoverCatalogPage(
                category = cat.apiKey,
                countryCode = country.code,
                genreName = genre,
                sortKey = sort.apiSort,
                page = page,
            )
            discoverLiveFlow.update { cur ->
                if (cur.key != key) return@update cur
                val mergedItems = if (append) {
                    (cur.items + res.items).distinctBy { it.id }
                } else {
                    res.items
                }
                cur.copy(
                    items = mergedItems,
                    currentPage = page,
                    totalPages = res.totalPages,
                    isLoading = false,
                    isLoadingMore = false,
                )
            }
        }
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

    private data class SectionFetchParams(
        val collectionTag: String? = null,
        val discoverCategory: String? = null,
        val discoverCountry: String = "ALL",
        val discoverGenre: String = "All",
        val discoverSort: String = "popular",
        val loadMoreTypes: Set<MediaType>? = null,
    )

    private fun resolveSectionParams(rowKey: String): SectionFetchParams = when (rowKey) {
        "row_trending" -> SectionFetchParams(
            discoverCategory = "all",
            discoverSort = "popular",
        )
        "row_featured_movies" -> SectionFetchParams(
            collectionTag = OttCollections.FEATURED_MOVIES,
            discoverCategory = "movie",
            discoverSort = "top_rated",
        )
        "row_featured_series" -> SectionFetchParams(
            collectionTag = OttCollections.FEATURED_SERIES,
            discoverCategory = "series",
            discoverSort = "top_rated",
        )
        "row_indian_tv" -> SectionFetchParams(
            collectionTag = OttCollections.INDIAN_TV_SHOWS,
            discoverCategory = "series",
            discoverCountry = "IN",
            discoverSort = "popular",
        )
        "row_kdramas" -> SectionFetchParams(
            collectionTag = OttCollections.KDRAMA,
            discoverCategory = "series",
            discoverCountry = "KR",
            discoverSort = "popular",
            loadMoreTypes = setOf(MediaType.SERIES),
        )
        "row_popular_movies" -> SectionFetchParams(
            collectionTag = OttCollections.POPULAR_MOVIES,
            discoverCategory = "movie",
            discoverSort = "popular",
        )
        "row_popular_series" -> SectionFetchParams(
            collectionTag = OttCollections.POPULAR_SERIES,
            discoverCategory = "series",
            discoverSort = "popular",
        )
        "row_new_movies_2026" -> SectionFetchParams(
            collectionTag = OttCollections.NEW_MOVIES_2026,
            discoverCategory = "movie",
            discoverSort = "newest",
        )
        "row_new_series_2026" -> SectionFetchParams(
            collectionTag = OttCollections.NEW_SERIES_2026,
            discoverCategory = "series",
            discoverSort = "newest",
        )
        "row_bollywood_hindi" -> SectionFetchParams(
            collectionTag = OttCollections.BOLLYWOOD_HINDI,
            discoverCategory = "movie",
            discoverCountry = "IN",
            discoverSort = "popular",
        )
        "row_south_indian" -> SectionFetchParams(
            collectionTag = OttCollections.SOUTH_INDIAN,
            discoverCategory = "movie",
            discoverCountry = "IN",
            discoverSort = "top_rated",
        )
        "row_top_dramas" -> SectionFetchParams(
            collectionTag = OttCollections.TOP_DRAMAS,
            discoverCategory = "series",
            discoverGenre = "Drama",
            discoverSort = "top_rated",
        )
        "row_action_movies" -> SectionFetchParams(
            collectionTag = OttCollections.ACTION_MOVIES,
            discoverCategory = "movie",
            discoverGenre = "Action",
            discoverSort = "popular",
        )
        "row_action_series" -> SectionFetchParams(
            collectionTag = OttCollections.ACTION_SERIES,
            discoverCategory = "series",
            discoverGenre = "Action",
            discoverSort = "popular",
        )
        "row_comedy_series" -> SectionFetchParams(
            collectionTag = OttCollections.COMEDY_SERIES,
            discoverCategory = "series",
            discoverGenre = "Comedy",
            discoverSort = "popular",
        )
        "row_horror_series" -> SectionFetchParams(
            collectionTag = OttCollections.HORROR_SERIES,
            discoverCategory = "series",
            discoverGenre = "Horror",
            discoverSort = "popular",
        )
        "row_scifi_movies" -> SectionFetchParams(
            collectionTag = OttCollections.SCIFI_MOVIES,
            discoverCategory = "movie",
            discoverGenre = "Sci-Fi",
            discoverSort = "popular",
        )
        "row_animation_movies" -> SectionFetchParams(
            collectionTag = OttCollections.ANIMATION_MOVIES,
            discoverCategory = "movie",
            discoverGenre = "Animation",
            discoverSort = "popular",
        )
        "row_animation_series" -> SectionFetchParams(
            collectionTag = OttCollections.ANIMATION_SERIES,
            discoverCategory = "series",
            discoverGenre = "Animation",
            discoverSort = "popular",
        )
        "row_indian_kids_cartoons" -> SectionFetchParams(
            collectionTag = OttCollections.INDIAN_KIDS_CARTOONS,
            discoverCategory = "kids",
            discoverCountry = "IN",
            discoverSort = "popular",
            loadMoreTypes = setOf(MediaType.KIDS, MediaType.ANIME),
        )
        "row_anime", "row_anime_trending", "row_anime_popular" -> SectionFetchParams(
            discoverCategory = "anime",
            discoverSort = "popular",
            loadMoreTypes = setOf(MediaType.ANIME),
        )
        "row_anime_hindi" -> SectionFetchParams(
            discoverCategory = "anime",
            discoverCountry = "IN",
            discoverSort = "popular",
            loadMoreTypes = setOf(MediaType.ANIME, MediaType.KIDS),
        )
        "row_anime_top_rated" -> SectionFetchParams(
            discoverCategory = "anime",
            discoverSort = "top_rated",
            loadMoreTypes = setOf(MediaType.ANIME),
        )
        "row_anime_new" -> SectionFetchParams(
            discoverCategory = "anime",
            discoverSort = "newest",
            loadMoreTypes = setOf(MediaType.ANIME),
        )
        "row_anime_action" -> SectionFetchParams(
            discoverCategory = "anime",
            discoverGenre = "Action",
            discoverSort = "popular",
            loadMoreTypes = setOf(MediaType.ANIME),
        )
        "row_anime_fantasy" -> SectionFetchParams(
            discoverCategory = "anime",
            discoverGenre = "Sci-Fi",
            discoverSort = "popular",
            loadMoreTypes = setOf(MediaType.ANIME),
        )
        "row_anime_comedy" -> SectionFetchParams(
            discoverCategory = "anime",
            discoverGenre = "Comedy",
            discoverSort = "popular",
            loadMoreTypes = setOf(MediaType.ANIME),
        )
        "row_anime_movies" -> SectionFetchParams(
            discoverCategory = "movie",
            discoverCountry = "JP",
            discoverGenre = "Animation",
            discoverSort = "popular",
        )
        "row_kids" -> SectionFetchParams(
            discoverCategory = "kids",
            discoverSort = "popular",
            loadMoreTypes = setOf(MediaType.KIDS),
        )
        else -> SectionFetchParams(
            loadMoreTypes = setOf(MediaType.MOVIE, MediaType.SERIES, MediaType.ANIME),
        )
    }

    fun openSectionScreen(
        rowKey: String,
        title: String,
        initialItems: List<UnifiedMedia>,
    ) {
        val params = resolveSectionParams(rowKey)
        val extraMatches = params.collectionTag?.let { tag ->
            rawItemsFlow.value.filter { it.type != MediaType.LIVE_TV && tag in it.collections }
        }.orEmpty()
        val seedItems = (initialItems + extraMatches)
            .filter { it.type != MediaType.LIVE_TV && it.poster.isNotBlank() }
            .distinctBy { it.id }

        _sectionBrowseState.value = SectionBrowseState(
            rowKey = rowKey,
            title = title,
            items = seedItems,
            discoverCategory = params.discoverCategory,
            discoverCountry = params.discoverCountry,
            discoverGenre = params.discoverGenre,
            discoverSort = params.discoverSort,
            loadMoreTypes = params.loadMoreTypes,
            currentPage = 1,
            totalPages = if (params.discoverCategory != null) 12 else 1,
            isLoading = params.discoverCategory != null && seedItems.size < 30,
            isLoadingMore = false,
            canLoadMore = params.discoverCategory != null || params.loadMoreTypes != null,
        )
        if (params.discoverCategory != null) {
            fetchSectionDiscoverPage(rowKey = rowKey, page = 1, append = true)
        }
    }

    fun closeSectionScreen() {
        sectionLoadJob?.cancel()
        _sectionBrowseState.value = null
    }

    fun refreshSectionScreen() {
        val current = _sectionBrowseState.value ?: return
        if (current.isLoading) return
        if (current.discoverCategory != null) {
            _sectionBrowseState.value = current.copy(isLoading = true, isLoadingMore = false)
            fetchSectionDiscoverPage(rowKey = current.rowKey, page = 1, append = true)
        } else {
            refreshCatalog(forceRefresh = true)
        }
    }

    fun loadMoreSection() {
        val current = _sectionBrowseState.value ?: return
        if (current.isLoading || current.isLoadingMore || !current.canLoadMore) return
        if (current.discoverCategory != null && current.currentPage < current.totalPages) {
            val nextPage = current.currentPage + 1
            _sectionBrowseState.value = current.copy(isLoadingMore = true)
            fetchSectionDiscoverPage(rowKey = current.rowKey, page = nextPage, append = true)
            return
        }
        val extraTypes = current.loadMoreTypes
        if (extraTypes != null) {
            _sectionBrowseState.value = current.copy(isLoadingMore = true)
            sectionLoadJob?.cancel()
            sectionLoadJob = viewModelScope.launch {
                val prevCount = _sectionBrowseState.value?.items?.size ?: 0
                val expanded = container.ottCatalogRepository.loadMoreCatalogForTypes(extraTypes)
                if (expanded.isNotEmpty()) {
                    rawItemsFlow.value = expanded
                }
                val newMatches = expanded.filter { it.type in extraTypes && it.poster.isNotBlank() }
                _sectionBrowseState.update { cur ->
                    if (cur == null || cur.rowKey != current.rowKey) return@update cur
                    val combined = (cur.items + newMatches).distinctBy { it.id }
                    cur.copy(
                        items = combined,
                        isLoading = false,
                        isLoadingMore = false,
                        canLoadMore = combined.size > prevCount,
                    )
                }
            }
        }
    }

    private fun fetchSectionDiscoverPage(rowKey: String, page: Int, append: Boolean) {
        val snapshot = _sectionBrowseState.value ?: return
        val category = snapshot.discoverCategory ?: return
        sectionLoadJob?.cancel()
        sectionLoadJob = viewModelScope.launch {
            val res = container.ottCatalogRepository.discoverCatalogPage(
                category = category,
                countryCode = snapshot.discoverCountry,
                genreName = snapshot.discoverGenre,
                sortKey = snapshot.discoverSort,
                page = page,
            )
            _sectionBrowseState.update { cur ->
                if (cur == null || cur.rowKey != rowKey) return@update cur
                val combined = if (append) {
                    (cur.items + res.items).distinctBy { it.id }
                } else {
                    res.items
                }
                cur.copy(
                    items = combined,
                    currentPage = page,
                    totalPages = res.totalPages.coerceAtLeast(page),
                    isLoading = false,
                    isLoadingMore = false,
                    canLoadMore = page < res.totalPages || (cur.loadMoreTypes != null && res.items.isNotEmpty()),
                )
            }
        }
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

    fun toggleSaved(media: UnifiedMedia): Boolean {
        container.ottCatalogRepository.putMediaIfAbsent(media)
        return container.ottWatchProgressStore.toggleSaved(media.id, media)
    }

    fun ensureContinueItemRegistered(item: VodWatchProgressItem) {
        val existing = container.ottCatalogRepository.findMediaByIdOrTitle(item.mediaId, item.title)
        if (existing != null) return
        val fallback = UnifiedMedia(
            id = item.mediaId,
            title = item.title,
            year = item.year,
            poster = item.poster.ifBlank { item.backdrop },
            backdrop = item.backdrop.ifBlank { item.poster },
            type = if (item.mediaType != MediaType.UNKNOWN) {
                item.mediaType
            } else if (item.season > 0 || item.episode > 0 || !item.episodeId.isNullOrBlank()) {
                MediaType.SERIES
            } else {
                MediaType.MOVIE
            },
            imdbId = item.imdbId,
            tmdbId = item.tmdbId,
            sources = item.fallbackSources.toMutableList(),
        )
        container.ottCatalogRepository.putMediaIfAbsent(fallback)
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
            metaFlow.update { it.copy(isLoadingDynamicRows = true) }
            val dynamicJob = launch {
                try {
                    val dynRows = container.ottCatalogRepository.loadDynamicHomeRows(forceRefresh = forceRefresh)
                    val manifestOnlyRows = dynRows.filter { it.rowId.startsWith("dyn_") }
                    if (manifestOnlyRows.isNotEmpty()) {
                        val existingIds = rawItemsFlow.value.map { it.id }.toSet()
                        val newDynItems = manifestOnlyRows.flatMap { it.items }.filter { it.id !in existingIds }
                        if (newDynItems.isNotEmpty()) {
                            rawItemsFlow.value = (rawItemsFlow.value + newDynItems).distinctBy { it.id }
                        }
                    }
                    metaFlow.update { it.copy(dynamicRows = manifestOnlyRows, isLoadingDynamicRows = false) }
                } catch (_: Throwable) {
                    metaFlow.update { it.copy(isLoadingDynamicRows = false) }
                }
            }
            try {
                val outcome = container.ottCatalogRepository.loadMergedCatalog(forceRefresh = forceRefresh)
                if (outcome.items.isNotEmpty() || !hasExistingContent) {
                    val dynItems = metaFlow.value.dynamicRows.flatMap { it.items }
                    rawItemsFlow.value = if (dynItems.isNotEmpty()) {
                        (outcome.items + dynItems).distinctBy { it.id }
                    } else {
                        outcome.items
                    }
                }
                metaFlow.update { cur ->
                    cur.copy(
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        errorMessage = if (outcome.items.isEmpty() && !hasExistingContent) outcome.errorMessage else null,
                        mergedDuplicatesSaved = (outcome.rawItemCount - outcome.items.size).coerceAtLeast(0),
                    )
                }
            } catch (_: Throwable) {
                metaFlow.update { it.copy(isLoading = false, isRefreshing = false) }
            }
            dynamicJob.join()
        }
    }

    fun loadMoreForTab(tab: OttHomeTab) {
        if (metaFlow.value.isLoadingMore || tab in metaFlow.value.exhaustedTabs) return
        if (tab == OttHomeTab.KDRAMA) {
            if (kdramaNextPage > kdramaTotalPages) {
                metaFlow.update { it.copy(exhaustedTabs = it.exhaustedTabs + OttHomeTab.KDRAMA) }
                return
            }
            metaFlow.update { it.copy(isLoadingMore = true) }
            viewModelScope.launch {
                val res = container.ottCatalogRepository.discoverCatalogPage(
                    category = "kdrama",
                    countryCode = "KR",
                    genreName = "All",
                    sortKey = "popular",
                    page = kdramaNextPage,
                )
                kdramaTotalPages = res.totalPages.coerceAtLeast(1)
                if (res.items.isNotEmpty()) {
                    kdramaNextPage++
                    val merged = com.snv.ottplayer.ott.dedup.DeduplicationMerger.merge(rawItemsFlow.value + res.items)
                    rawItemsFlow.value = merged
                }
                metaFlow.update { current ->
                    current.copy(
                        isLoadingMore = false,
                        exhaustedTabs = if (res.items.isEmpty() || kdramaNextPage > kdramaTotalPages) {
                            current.exhaustedTabs + OttHomeTab.KDRAMA
                        } else {
                            current.exhaustedTabs
                        },
                    )
                }
            }
            return
        }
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
