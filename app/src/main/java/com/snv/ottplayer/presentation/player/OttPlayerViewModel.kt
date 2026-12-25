
package com.snv.ottplayer.presentation.player

import android.app.Application
import android.content.Context
import android.view.SurfaceView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.snv.ottplayer.AppContainer
import com.snv.ottplayer.BuildConfig
import com.snv.ottplayer.data.filter.IndianChannelProcessor
import com.snv.ottplayer.data.parser.EpgChannelMatcher
import com.snv.ottplayer.data.remote.AppUpdateInfo
import com.snv.ottplayer.data.remote.OtaDownloadState
import com.snv.ottplayer.data.remote.OtaUpdateManager
import com.snv.ottplayer.data.remote.ParsedRemoteConfig
import com.snv.ottplayer.data.remote.RemoteConfigLoadResult
import com.snv.ottplayer.data.remote.RemotePlaylistConfigLoader
import com.snv.ottplayer.domain.model.AudioExtensionMode
import com.snv.ottplayer.domain.model.BitratePreference
import com.snv.ottplayer.domain.model.Category
import com.snv.ottplayer.domain.model.Channel
import com.snv.ottplayer.domain.model.DohProvider
import com.snv.ottplayer.domain.model.EpgProgram
import com.snv.ottplayer.domain.model.ExtractorQualityMode
import com.snv.ottplayer.domain.model.ManagedSyncDiff
import com.snv.ottplayer.domain.model.PlaybackTelemetry
import com.snv.ottplayer.domain.model.PlaybackTrackInfo
import com.snv.ottplayer.domain.model.PlayerConfig
import com.snv.ottplayer.domain.model.PlayerEngineKind
import com.snv.ottplayer.domain.model.PlaylistProvider
import com.snv.ottplayer.domain.model.ProviderSyncStatus
import com.snv.ottplayer.domain.model.VideoResizeMode
import com.snv.ottplayer.domain.model.WatchHistoryEntry
import com.snv.ottplayer.player.config.DeviceCapabilityDetector
import com.snv.ottplayer.player.config.DeviceProfile
import com.snv.ottplayer.player.config.NetworkSpeedClass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class AppScreen {
    DASHBOARD,
    HOME_SHELL,
}

enum class NavTab(val label: String) {
    LIVE_TV("Live TV"),
    GUIDE("Guide"),
    DISCOVER("Shows"),
}

enum class SnvCategoryType {
    ALL,
    FAVORITES,
    RECENT,
    LANGUAGE,
    GENRE,
}

data class SnvCategorySelection(
    val type: SnvCategoryType = SnvCategoryType.LANGUAGE,
    val value: String = "Hindi",
    val label: String = "Hindi",
)

fun buildSnvQuickCategories(
    availableLanguages: List<String>,
    availableGenres: List<String>,
): List<SnvCategorySelection> = buildList {
    add(SnvCategorySelection(SnvCategoryType.ALL, "all", "All"))

    listOf("Odia", "Hindi").forEach { lang ->
        if (lang in availableLanguages) {
            add(SnvCategorySelection(SnvCategoryType.LANGUAGE, lang, lang))
        }
    }

    listOf(
        "Kids",
        "Entertainment",
        "Sports",
        "Infotainment",
        "News",
        "Movies",
        "Music",
        "Devotional",
    ).forEach { genre ->
        if (genre in availableGenres) {
            add(SnvCategorySelection(SnvCategoryType.GENRE, genre, genre))
        }
    }

    val priorityLangs = setOf("Odia", "Hindi", "Telugu", "English")
    listOf("Telugu", "English").forEach { lang ->
        if (lang in availableLanguages) {
            add(SnvCategorySelection(SnvCategoryType.LANGUAGE, lang, lang))
        }
    }
    availableLanguages.forEach { lang ->
        if (lang !in priorityLangs) {
            add(SnvCategorySelection(SnvCategoryType.LANGUAGE, lang, lang))
        }
    }

    add(SnvCategorySelection(SnvCategoryType.FAVORITES, "favorites", "Favourites"))
}

enum class MobilePanel {
    CHANNELS,
    SCHEDULE,
}

@Serializable
data class SnvReminder(
    val id: String,
    val channelId: String,
    val channelName: String,
    val channelLogo: String = "",
    val title: String,
    val startMs: Long,
    val stopMs: Long,
    val category: String = "",
)

data class HomeUiState(
    val providers: List<PlaylistProvider> = emptyList(),
    val selectedProviderId: String? = null,
    val categories: List<Category> = emptyList(),
    val selectedCategoryId: String? = null,
    val allChannels: List<Channel> = emptyList(),
    val channels: List<Channel> = emptyList(),
    val availableLanguages: List<String> = IndianChannelProcessor.CANONICAL_LANGUAGES,
    val availableGenres: List<String> = IndianChannelProcessor.CANONICAL_GENRES,
    val selectedTab: NavTab = NavTab.LIVE_TV,
    val activeCategory: SnvCategorySelection = SnvCategorySelection(SnvCategoryType.LANGUAGE, "Hindi", "Hindi"),
    val subFilter: String = "All",
    val mobilePanel: MobilePanel = MobilePanel.CHANNELS,
    val theaterMode: Boolean = false,
    val isFullscreenPlayer: Boolean = false,
    val soundBoostPercent: Int = 100,
    val isMuted: Boolean = false,
    val reminders: List<SnvReminder> = emptyList(),
    val lastSyncAtMs: Long = 0L,
    val selectedLanguage: String? = null,
    val selectedGenre: String? = null,
    val onlyHd: Boolean = false,
    val favoriteIds: Set<String> = emptySet(),
    val history: List<WatchHistoryEntry> = emptyList(),
    val epgByChannelId: Map<String, List<EpgProgram>> = emptyMap(),
    val isEpgSyncing: Boolean = false,
    val searchQuery: String = "",
    val onlyFavorites: Boolean = false,
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
    val isMiniPlayer: Boolean = false,
    val providerStatuses: Map<String, ProviderSyncStatus> = emptyMap(),
    val isPremiumUnlocked: Boolean = false,
    val hasPremiumServers: Boolean = false,
    val premiumServerIds: Set<String> = emptySet(),
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class OttPlayerViewModel(
    application: Application,
    private val container: AppContainer,
) : AndroidViewModel(application) {

    companion object {
        private const val PREFS_NAME = "snv_ui_prefs_v1"
        private const val KEY_REMINDERS = "reminders_json"
        private const val KEY_LAST_CHANNEL_ID = "last_channel_id"
        private const val KEY_LAST_PROVIDER_ID = "last_provider_id"
        private val REMINDER_JSON = Json { ignoreUnknownKeys = true }
    }

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val playlistRepo = container.playlistRepository
    private val epgRepo = container.epgRepository
    private val watchRepo = container.watchStateRepository
    private val remoteConfigLoader = RemotePlaylistConfigLoader(application, container.baseHttpClient)
    private val otaUpdateManager = OtaUpdateManager(application, container.baseHttpClient)
    val playerController = container.createPlayerController(application)

    private val selectedProviderId = MutableStateFlow(prefs.getString(KEY_LAST_PROVIDER_ID, null))
    private val selectedCategoryId = MutableStateFlow<String?>(null)
    private val selectedTab = MutableStateFlow(NavTab.LIVE_TV)
    private val activeCategory = MutableStateFlow(
        SnvCategorySelection(SnvCategoryType.LANGUAGE, "Hindi", "Hindi"),
    )
    private val subFilter = MutableStateFlow("All")
    private val mobilePanel = MutableStateFlow(MobilePanel.CHANNELS)
    private val theaterMode = MutableStateFlow(false)
    private val isFullscreenPlayer = MutableStateFlow(false)
    private val soundBoostPercent = MutableStateFlow(100)
    private val isMuted = MutableStateFlow(false)
    private val remindersFlow = MutableStateFlow(loadPersistedReminders())
    private val lastSyncAtMs = MutableStateFlow(System.currentTimeMillis())

    private val selectedLanguage = MutableStateFlow<String?>("Hindi")
    private val selectedGenre = MutableStateFlow<String?>(null)
    private val onlyHd = MutableStateFlow(false)
    private val searchQuery = MutableStateFlow("")
    private val debouncedSearchQuery = searchQuery
        .debounce(110L)
        .distinctUntilChanged()
    private val onlyFavorites = MutableStateFlow(false)
    private val isSyncing = MutableStateFlow(false)
    private val isEpgSyncing = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val isMiniPlayer = MutableStateFlow(false)

    private val _currentScreen = MutableStateFlow(AppScreen.DASHBOARD)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _playerConfig = MutableStateFlow(PlayerConfig())
    val playerConfig: StateFlow<PlayerConfig> = _playerConfig.asStateFlow()

    private val _activeChannel = MutableStateFlow<Channel?>(null)
    val activeChannel: StateFlow<Channel?> = _activeChannel.asStateFlow()

    private val _availableAppUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableAppUpdate: StateFlow<AppUpdateInfo?> = _availableAppUpdate.asStateFlow()

    private val _otaDownloadState = MutableStateFlow<OtaDownloadState>(OtaDownloadState.Idle)
    val otaDownloadState: StateFlow<OtaDownloadState> = _otaDownloadState.asStateFlow()

    private var otaDownloadJob: Job? = null
    private var otaDismissedThisSession: Boolean = false

    private var latestRemoteConfig: ParsedRemoteConfig? = remoteConfigLoader.readCachedConfig()
    private val isPremiumUnlockedFlow = MutableStateFlow(remoteConfigLoader.isPremiumUnlocked())
    private val hasPremiumServersFlow = MutableStateFlow(
        latestRemoteConfig?.let { it.playlists.any { p -> p.isPremium } || it.premiumCode.isNotBlank() } ?: false,
    )
    private val premiumServerIdsFlow = MutableStateFlow(
        latestRemoteConfig?.playlists?.filter { it.isPremium }?.map { it.id }?.toSet().orEmpty(),
    )

    val telemetry: StateFlow<PlaybackTelemetry> = playerController.telemetry

    val deviceProfile: DeviceProfile
        get() = playerController.deviceProfile

    private var playJob: Job? = null
    private var startedChannelId: String? = null
    private val silentRefreshMutex = Mutex()
    private val epgWindowAnchorMs = MutableStateFlow(System.currentTimeMillis())

    private val providersFlow = playlistRepo.observeProviders()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val cachedChannelCountsFlow = playlistRepo.observeChannelCounts()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val providerStatusFlow = MutableStateFlow<Map<String, ProviderSyncStatus>>(emptyMap())

    private val activeProviderIdFlow = combine(providersFlow, selectedProviderId) { providers, chosen ->
        when {
            chosen == "all" && providers.isNotEmpty() -> "all"
            chosen != null && providers.any { it.id == chosen } -> chosen
            else -> providers.firstOrNull()?.id
        }
    }.distinctUntilChanged()

    private val categoriesFlow = activeProviderIdFlow.flatMapLatest { pid ->
        when {
            pid == null || pid == "all" -> flowOf(emptyList())
            else -> playlistRepo.observeCategories(pid)
        }
    }

    private val providerChannelsFlow = activeProviderIdFlow.flatMapLatest { pid ->
        when {
            pid == null -> flowOf(emptyList())
            pid == "all" -> playlistRepo.observeAllChannels()
            else -> playlistRepo.observeChannels(pid, null)
        }
    }

    private val favoritesFlow = watchRepo.observeFavoriteChannelIds()
    private val historyFlow = watchRepo.observeWatchHistory()

    private val epgAliasesFlow = epgRepo.observeChannelAliases()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val epgWindowFlow = epgWindowAnchorMs.flatMapLatest { now ->
        epgRepo.observeProgramsInWindow(
            fromMs = now - 2L * 3_600_000L,
            toMs = now + 18L * 3_600_000L,
        )
    }

    // Offload EPG channel matching & indexing to Default dispatcher so D-pad scrolling never drops frames
    private val epgIndexFlow = combine(
        providerChannelsFlow,
        epgAliasesFlow,
        epgWindowFlow,
    ) { channels, aliasMap, programs ->
        if (channels.isEmpty() || programs.isEmpty()) {
            emptyMap()
        } else {
            val byEpgId = programs.groupBy { it.channelId }
            val byLowerId = HashMap<String, List<EpgProgram>>(byEpgId.size)
            val byCompactId = HashMap<String, List<EpgProgram>>(byEpgId.size)
            byEpgId.forEach { (eid, progs) ->
                byLowerId.putIfAbsent(eid.trim().lowercase(), progs)
                val compact = EpgChannelMatcher.normalizeCompact(eid)
                if (compact.isNotEmpty()) byCompactId.putIfAbsent(compact, progs)
            }
            val result = HashMap<String, List<EpgProgram>>(channels.size)
            for (ch in channels) {
                val resolvedId = EpgChannelMatcher.resolveEpgChannelId(ch, aliasMap)
                val list = byEpgId[resolvedId]
                    ?: byLowerId[resolvedId.trim().lowercase()]
                    ?: ch.tvgId?.let { byEpgId[it] ?: byLowerId[it.trim().lowercase()] }
                    ?: ch.tvgName?.let { byEpgId[it] ?: byLowerId[it.trim().lowercase()] }
                    ?: byEpgId[ch.name]
                    ?: ch.tvgId?.let { byCompactId[EpgChannelMatcher.normalizeCompact(it)] }
                    ?: ch.tvgName?.let { byCompactId[EpgChannelMatcher.normalizeCompact(it)] }
                    ?: byCompactId[EpgChannelMatcher.normalizeCompact(ch.name)]
                if (!list.isNullOrEmpty()) {
                    result[ch.id] = list
                }
            }
            result
        }
    }.flowOn(Dispatchers.Default)

    private data class FilterCriteria(
        val tab: NavTab,
        val categorySelection: SnvCategorySelection,
        val subFilter: String,
        val onlyHd: Boolean,
        val onlyFavorites: Boolean,
        val rawSearchQuery: String,
        val debouncedQuery: String,
    )

    private val filterCriteriaFlow = combine(
        selectedTab,
        activeCategory,
        subFilter,
        onlyHd,
        onlyFavorites,
        searchQuery,
        debouncedSearchQuery,
    ) { arr ->
        FilterCriteria(
            tab = arr[0] as NavTab,
            categorySelection = arr[1] as SnvCategorySelection,
            subFilter = arr[2] as String,
            onlyHd = arr[3] as Boolean,
            onlyFavorites = arr[4] as Boolean,
            rawSearchQuery = arr[5] as String,
            debouncedQuery = arr[6] as String,
        )
    }

    private data class UiModeState(
        val mobilePanel: MobilePanel,
        val theaterMode: Boolean,
        val isFullscreenPlayer: Boolean,
        val soundBoostPercent: Int,
        val isMuted: Boolean,
        val reminders: List<SnvReminder>,
        val lastSyncAtMs: Long,
    )

    private val uiModeStateFlow = combine(
        mobilePanel,
        theaterMode,
        isFullscreenPlayer,
        soundBoostPercent,
        isMuted,
        remindersFlow,
        lastSyncAtMs,
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        UiModeState(
            mobilePanel = arr[0] as MobilePanel,
            theaterMode = arr[1] as Boolean,
            isFullscreenPlayer = arr[2] as Boolean,
            soundBoostPercent = arr[3] as Int,
            isMuted = arr[4] as Boolean,
            reminders = arr[5] as List<SnvReminder>,
            lastSyncAtMs = arr[6] as Long,
        )
    }

    private data class PremiumMeta(
        val unlocked: Boolean,
        val hasPremiumServers: Boolean,
        val premiumIds: Set<String>,
    )

    private val premiumMetaFlow = combine(
        isPremiumUnlockedFlow,
        hasPremiumServersFlow,
        premiumServerIdsFlow,
    ) { unlocked, hasPremium, premiumIds ->
        PremiumMeta(unlocked, hasPremium, premiumIds)
    }

    private data class SyncAndMeta(
        val syncing: Boolean,
        val epgSyncing: Boolean,
        val msg: String?,
        val mini: Boolean,
        val statuses: Map<String, ProviderSyncStatus>,
        val premiumMeta: PremiumMeta,
    )

    private val effectiveProviderStatusesFlow = combine(
        providersFlow,
        providerStatusFlow,
        cachedChannelCountsFlow,
    ) { providers, explicitMap, countsMap ->
        providers.associate { p ->
            val explicit = explicitMap[p.id]
            val cachedCount = countsMap[p.id] ?: 0
            p.id to ProviderSyncStatus(
                online = explicit?.online ?: (if (cachedCount > 0) true else null),
                channelCount = maxOf(explicit?.channelCount ?: 0, cachedCount),
                isSyncing = explicit?.isSyncing == true,
            )
        }
    }

    private val syncAndMetaFlow = combine(
        isSyncing,
        isEpgSyncing,
        statusMessage,
        isMiniPlayer,
        effectiveProviderStatusesFlow,
        premiumMetaFlow,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        SyncAndMeta(
            syncing = values[0] as Boolean,
            epgSyncing = values[1] as Boolean,
            msg = values[2] as String?,
            mini = values[3] as Boolean,
            statuses = values[4] as Map<String, ProviderSyncStatus>,
            premiumMeta = values[5] as PremiumMeta,
        )
    }

    private data class PrimaryData(
        val providers: List<PlaylistProvider>,
        val activePid: String?,
        val categories: List<Category>,
        val allChannels: List<Channel>,
    )

    private val primaryDataFlow = combine(
        providersFlow,
        activeProviderIdFlow,
        categoriesFlow,
        providerChannelsFlow,
    ) { providers, activePid, categories, allChannels ->
        PrimaryData(providers, activePid, categories, allChannels)
    }

    // Offload multi-criteria channel filtering & EPG show-title search to Default dispatcher
    val homeState: StateFlow<HomeUiState> = combine(
        primaryDataFlow,
        favoritesFlow,
        historyFlow,
        epgIndexFlow,
        filterCriteriaFlow,
        uiModeStateFlow,
        syncAndMetaFlow,
    ) { values ->
        val primary = values[0] as PrimaryData
        @Suppress("UNCHECKED_CAST")
        val favs = values[1] as Set<String>
        @Suppress("UNCHECKED_CAST")
        val history = values[2] as List<WatchHistoryEntry>
        @Suppress("UNCHECKED_CAST")
        val epgMap = values[3] as Map<String, List<EpgProgram>>
        val criteria = values[4] as FilterCriteria
        val ui = values[5] as UiModeState
        val meta = values[6] as SyncAndMeta

        val allChannels = primary.allChannels
        val nowMs = System.currentTimeMillis()

        // Search across channel name, number, language, genre, AND currently airing EPG program title
        val searchBase = if (criteria.debouncedQuery.isNotBlank()) {
            val q = criteria.debouncedQuery.trim().lowercase()
            allChannels.filter { ch ->
                val matchesChannel = ch.name.lowercase().contains(q) ||
                        (ch.number?.toString()?.contains(q) == true) ||
                        ch.language.lowercase().contains(q) ||
                        ch.genre.lowercase().contains(q)
                if (matchesChannel) {
                    true
                } else {
                    val liveProg = epgMap[ch.id]?.firstOrNull { it.isLiveAt(nowMs) }
                    liveProg?.title?.lowercase()?.contains(q) == true
                }
            }
        } else {
            allChannels
        }

        // Auto-fallback to ALL if default Hindi filter yields 0 on a non-Hindi custom playlist
        val resolvedCategory = if (
            criteria.categorySelection.type == SnvCategoryType.LANGUAGE &&
            criteria.categorySelection.value.equals("Hindi", ignoreCase = true) &&
            allChannels.isNotEmpty() &&
            allChannels.none { it.language.equals("Hindi", ignoreCase = true) }
        ) {
            SnvCategorySelection(SnvCategoryType.ALL, "all", "All channels")
        } else {
            criteria.categorySelection
        }

        val recentOrder = history.map { it.channelId }.distinct()
        val byId = searchBase.associateBy { it.id }

        val categoryFiltered = when {
            criteria.debouncedQuery.isNotBlank() -> searchBase
            resolvedCategory.type == SnvCategoryType.ALL -> searchBase
            resolvedCategory.type == SnvCategoryType.FAVORITES -> searchBase.filter { it.id in favs }
            resolvedCategory.type == SnvCategoryType.RECENT -> recentOrder.mapNotNull { byId[it] }
            resolvedCategory.type == SnvCategoryType.LANGUAGE ->
                searchBase.filter { it.language.equals(resolvedCategory.value, ignoreCase = true) }
            resolvedCategory.type == SnvCategoryType.GENRE ->
                IndianChannelProcessor.filterForGenreTab(searchBase, resolvedCategory.value)
            else -> searchBase
        }

        val subFiltered = categoryFiltered.filter { ch ->
            val subOk = if (criteria.subFilter.equals("All", ignoreCase = true)) {
                true
            } else if (resolvedCategory.type == SnvCategoryType.LANGUAGE) {
                ch.genre.equals(criteria.subFilter, ignoreCase = true)
            } else {
                ch.language.equals(criteria.subFilter, ignoreCase = true)
            }
            val hdOk = !criteria.onlyHd || ch.isHd
            val favOk = !criteria.onlyFavorites || ch.id in favs
            subOk && hdOk && favOk
        }

        val sortedChannels = when {
            resolvedCategory.type == SnvCategoryType.RECENT -> subFiltered
            resolvedCategory.type == SnvCategoryType.GENRE ->
                IndianChannelProcessor.sortChannelsByPriority(subFiltered, preferHindiOverEnglish = true)
            resolvedCategory.type == SnvCategoryType.ALL ->
                IndianChannelProcessor.sortChannelsByPriority(subFiltered, preferNationalLanguageOrder = true)
            else ->
                IndianChannelProcessor.sortChannelsByPriority(subFiltered)
        }

        val presentLangs = allChannels.map { it.language }.distinct()
        val orderedLangs = IndianChannelProcessor.CANONICAL_LANGUAGES.filter { it in presentLangs } +
                presentLangs.filter { it !in IndianChannelProcessor.CANONICAL_LANGUAGES }

        val presentGenres = allChannels.map { it.genre }.distinct()
        val orderedGenres = IndianChannelProcessor.CANONICAL_GENRES.filter { it in presentGenres } +
                presentGenres.filter { it !in IndianChannelProcessor.CANONICAL_GENRES }

        HomeUiState(
            providers = primary.providers,
            selectedProviderId = primary.activePid,
            categories = primary.categories,
            selectedCategoryId = if (resolvedCategory.type == SnvCategoryType.GENRE) resolvedCategory.value.lowercase() else null,
            allChannels = allChannels,
            channels = sortedChannels,
            availableLanguages = orderedLangs.ifEmpty { IndianChannelProcessor.CANONICAL_LANGUAGES },
            availableGenres = orderedGenres.ifEmpty { IndianChannelProcessor.CANONICAL_GENRES },
            selectedTab = criteria.tab,
            activeCategory = resolvedCategory,
            subFilter = criteria.subFilter,
            mobilePanel = ui.mobilePanel,
            theaterMode = ui.theaterMode,
            isFullscreenPlayer = ui.isFullscreenPlayer,
            soundBoostPercent = ui.soundBoostPercent,
            isMuted = ui.isMuted,
            reminders = ui.reminders,
            lastSyncAtMs = ui.lastSyncAtMs,
            selectedLanguage = if (resolvedCategory.type == SnvCategoryType.LANGUAGE) resolvedCategory.value else null,
            selectedGenre = if (resolvedCategory.type == SnvCategoryType.GENRE) resolvedCategory.value else null,
            onlyHd = criteria.onlyHd,
            favoriteIds = favs,
            history = history,
            epgByChannelId = epgMap,
            isEpgSyncing = meta.epgSyncing,
            searchQuery = criteria.rawSearchQuery,
            onlyFavorites = criteria.onlyFavorites,
            isSyncing = meta.syncing,
            statusMessage = meta.msg,
            isMiniPlayer = meta.mini,
            providerStatuses = meta.statuses,
            isPremiumUnlocked = meta.premiumMeta.unlocked,
            hasPremiumServers = meta.premiumMeta.hasPremiumServers,
            premiumServerIds = meta.premiumMeta.premiumIds,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    val activeNowNextEpg: StateFlow<List<EpgProgram>> = combine(
        _activeChannel,
        epgAliasesFlow,
        epgWindowAnchorMs,
    ) { ch, aliasMap, anchorNow ->
        Triple(ch, aliasMap, anchorNow)
    }.flatMapLatest { (ch, aliasMap, anchorNow) ->
        if (ch == null) {
            flowOf(emptyList())
        } else {
            val resolvedId = EpgChannelMatcher.resolveEpgChannelId(ch, aliasMap)
            epgRepo.observeNowNext(resolvedId, anchorNow)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        playerController.setChannelRefreshResolver { ch, prov ->
            playlistRepo.refreshPlayableChannel(ch, prov)
        }

        viewModelScope.launch {
            while (isActive) {
                if (_activeChannel.value != null && playerController.hasActivePlayer()) {
                    playerController.refreshTelemetry()
                }
                delay(1_000L)
            }
        }

        // Load remote playlist-config.json (or saved local cache) + EPG without blocking cached UI
        viewModelScope.launch {
            if (providersFlow.value.isEmpty()) {
                isSyncing.value = true
            }
            runCatching { applyRemoteConfigInternal() }
            val allProviders = playlistRepo.observeProviders().first()
            val savedPid = selectedProviderId.value
            val initialTarget = if (savedPid == "all" && allProviders.isNotEmpty()) {
                allProviders.first()
            } else {
                allProviders.firstOrNull { it.id == savedPid }
                    ?: allProviders.firstOrNull()
            }

            val checkedIds = mutableSetOf<String>()
            if (initialTarget != null) {
                if (savedPid != "all") {
                    selectedProviderId.value = initialTarget.id
                }
                val alreadyCached = (cachedChannelCountsFlow.value[initialTarget.id] ?: 0) > 0
                if (!alreadyCached) isSyncing.value = true
                checkedIds += initialTarget.id
                val ok = syncSingleProviderInternal(initialTarget)
                if (!ok && savedPid != "all" && !alreadyCached) {
                    for (alt in allProviders) {
                        if (alt.id !in checkedIds) {
                            checkedIds += alt.id
                            if (syncSingleProviderInternal(alt)) {
                                selectedProviderId.value = alt.id
                                prefs.edit().putString(KEY_LAST_PROVIDER_ID, alt.id).apply()
                                break
                            }
                        }
                    }
                }
            } else if (statusMessage.value.isNullOrBlank()) {
                statusMessage.value = "Unable to load playlists. Please check your connection."
            }
            isSyncing.value = false

            val now = System.currentTimeMillis()
            val existingPrograms = epgRepo.observeProgramsInWindow(now, now + 3_600_000L).first()
            if (existingPrograms.isEmpty()) {
                val activeEpgUrl = allProviders.firstOrNull { it.id == selectedProviderId.value }?.epgUrl
                refreshEpgGuide(activeEpgUrl)
            }

            // Let intro & initial playback settle smoothly before background probing remaining servers
            delay(1_200L)
            for (p in allProviders) {
                if (p.id !in checkedIds) {
                    syncSingleProviderInternal(p, silent = true)
                    delay(200L)
                }
            }
        }

        // Silent automatic background config, playlist & token refresh (zero UI interruption, zero spinner)
        viewModelScope.launch {
            while (isActive) {
                delay(18L * 60_000L)
                if (DeviceCapabilityDetector.detectNetworkSpeed(getApplication()) == NetworkSpeedClass.OFFLINE) {
                    continue
                }
                val diff = runCatching { applyRemoteConfigInternal() }.getOrDefault(ManagedSyncDiff())
                val providers = playlistRepo.observeProviders().first()
                if (providers.isEmpty()) continue
                val activePid = selectedProviderId.value
                val ordered = providers.sortedWith(
                    compareBy<PlaylistProvider>(
                        { if (it.id == activePid) 0 else 1 },
                        { if (it.id in diff.urlChangedIds || it.id in diff.newlyAddedIds) 0 else 1 },
                    ),
                )
                for (p in ordered) {
                    if (!isActive) break
                    if (p.type != com.snv.ottplayer.domain.model.ProviderType.M3U_TEXT) {
                        syncSingleProviderInternal(p, silent = true)
                        delay(2_500L)
                    }
                }
            }
        }

        // Silent periodic EPG window advancement, SQLite pruning, and background XMLTV refresh
        viewModelScope.launch {
            var cycle = 0
            while (isActive) {
                delay(60L * 60_000L)
                val now = System.currentTimeMillis()
                epgWindowAnchorMs.value = now
                runCatching { epgRepo.pruneExpired(now - 3L * 3_600_000L) }
                cycle++
                if (cycle % 3 == 0 &&
                    !isEpgSyncing.value &&
                    DeviceCapabilityDetector.detectNetworkSpeed(getApplication()) != NetworkSpeedClass.OFFLINE
                ) {
                    val activeEpgUrl = providersFlow.value
                        .firstOrNull { it.id == selectedProviderId.value }
                        ?.epgUrl
                    runCatching { epgRepo.importIndianEpgWithFallback(activeEpgUrl) }
                }
            }
        }
    }

    private suspend fun applyRemoteConfigInternal(
        cachedOverride: ParsedRemoteConfig? = null,
    ): ManagedSyncDiff {
        val loaded = if (cachedOverride != null) {
            RemoteConfigLoadResult(
                playlists = cachedOverride.playlists,
                appUpdate = cachedOverride.appUpdate,
                premiumCode = cachedOverride.premiumCode,
                fromLiveRemote = false,
                fetchFailed = false,
            )
        } else {
            remoteConfigLoader.loadActivePlaylists()
        }
        if (loaded.fetchFailed) {
            val remainingProviders = playlistRepo.observeProviders().first()
            if (remainingProviders.isEmpty()) {
                statusMessage.value = "Unable to load playlists. Please check your connection."
            }
            return ManagedSyncDiff()
        }

        statusMessage.value = null
        latestRemoteConfig = ParsedRemoteConfig(
            appUpdate = loaded.appUpdate,
            playlists = loaded.playlists,
            premiumCode = loaded.premiumCode,
        )

        // Re-validate premium access against the latest config's `premium_code` (revokes automatically if changed)
        playerController.isAutoReconnectEnabled = remoteConfigLoader.isAutoReconnectLiveTvEnabled()
        val premiumUnlocked = remoteConfigLoader.syncUnlockStatusWithConfigCode(loaded.premiumCode)
        isPremiumUnlockedFlow.value = premiumUnlocked
        hasPremiumServersFlow.value = loaded.playlists.any { it.isPremium } || loaded.premiumCode.isNotBlank()
        premiumServerIdsFlow.value = loaded.playlists.filter { it.isPremium }.map { it.id }.toSet()

        // Default view exposes ONLY type == "free"; unlocked view exposes ALL (free + premium) in ascending order
        val visibleManagedPlaylists = if (premiumUnlocked) {
            loaded.playlists
        } else {
            loaded.playlists.filter { !it.isPremium }
        }

        val prevManaged = remoteConfigLoader.getPreviouslyManagedIds()
        val diff = playlistRepo.syncManagedProviders(visibleManagedPlaylists, prevManaged)
        remoteConfigLoader.savePreviouslyManagedIds(loaded.playlists.map { it.id }.toSet())

        if (diff.removedIds.isNotEmpty()) {
            providerStatusFlow.value = providerStatusFlow.value - diff.removedIds
            if (_activeChannel.value?.providerId in diff.removedIds) {
                stopPlayback()
            }
            if (selectedProviderId.value in diff.removedIds) {
                val nextId = playlistRepo.observeProviders().first().firstOrNull()?.id
                selectedProviderId.value = nextId
                if (nextId != null) {
                    prefs.edit().putString(KEY_LAST_PROVIDER_ID, nextId).apply()
                }
            }
        }

        // Evaluate app_update from the already-fetched remote config (zero duplicate network calls)
        val candidateUpdate = loaded.appUpdate
        if (candidateUpdate != null && candidateUpdate.shouldPromptForVersion(BuildConfig.VERSION_CODE)) {
            if (!otaDismissedThisSession || candidateUpdate.forceUpdate) {
                _availableAppUpdate.value = candidateUpdate
            }
        } else if (_otaDownloadState.value !is OtaDownloadState.Downloading &&
            _otaDownloadState.value !is OtaDownloadState.NeedsInstallPermission &&
            _otaDownloadState.value !is OtaDownloadState.Installing
        ) {
            _availableAppUpdate.value = null
        }

        return diff
    }

    fun submitPremiumCode(
        rawCode: String,
        onResult: (success: Boolean, errorMessage: String?) -> Unit,
    ) {
        val normalizedInput = RemotePlaylistConfigLoader.normalizePremiumCode(rawCode)
        if (normalizedInput.isEmpty()) {
            onResult(false, "Invalid Premium Code. Please try again.")
            return
        }

        viewModelScope.launch {
            var resolvedConfig = latestRemoteConfig ?: remoteConfigLoader.readCachedConfig()
            if (resolvedConfig == null || resolvedConfig.premiumCode.isBlank()) {
                val fresh = runCatching { remoteConfigLoader.loadActivePlaylists() }.getOrNull()
                if (fresh != null && !fresh.fetchFailed) {
                    resolvedConfig = ParsedRemoteConfig(
                        appUpdate = fresh.appUpdate,
                        playlists = fresh.playlists,
                        premiumCode = fresh.premiumCode,
                    )
                    latestRemoteConfig = resolvedConfig
                }
            }

            val expectedCode = RemotePlaylistConfigLoader.normalizePremiumCode(
                resolvedConfig?.premiumCode.orEmpty(),
            )
            if (expectedCode.isNotEmpty() && normalizedInput == expectedCode) {
                remoteConfigLoader.savePremiumUnlocked(expectedCode)
                isPremiumUnlockedFlow.value = true
                val diff = runCatching { applyRemoteConfigInternal(cachedOverride = resolvedConfig) }
                    .getOrDefault(ManagedSyncDiff())
                onResult(true, null)

                val allNow = playlistRepo.observeProviders().first()
                val premiumIds = premiumServerIdsFlow.value
                val orderedPremium = allNow.filter { it.id in premiumIds }
                val currentPid = selectedProviderId.value
                val currentIsCustom = currentPid != null &&
                    allNow.firstOrNull { it.id == currentPid }?.isRemoteManaged() == false

                // If user was on a Free server, switch automatically to the first working Premium server (e.g. Server 1 or Server 2)
                var chosenPremiumId: String? = null
                val checkedIds = mutableSetOf<String>()
                if (!currentIsCustom && currentPid !in premiumIds && orderedPremium.isNotEmpty()) {
                    val cachedCounts = cachedChannelCountsFlow.value
                    val cachedWorking = orderedPremium.firstOrNull { (cachedCounts[it.id] ?: 0) > 0 }
                    if (cachedWorking != null) {
                        selectedProviderId.value = cachedWorking.id
                        prefs.edit().putString(KEY_LAST_PROVIDER_ID, cachedWorking.id).apply()
                    }
                    isSyncing.value = true

                    for (candidate in orderedPremium) {
                        checkedIds += candidate.id
                        val ok = syncSingleProviderInternal(candidate, silent = false)
                        if (ok) {
                            chosenPremiumId = candidate.id
                            if (selectedProviderId.value != candidate.id) {
                                selectedProviderId.value = candidate.id
                                prefs.edit().putString(KEY_LAST_PROVIDER_ID, candidate.id).apply()
                            }
                            lastSyncAtMs.value = System.currentTimeMillis()
                            refreshEpgGuide(candidate.epgUrl)
                            break
                        }
                    }
                    if (chosenPremiumId == null && selectedProviderId.value !in premiumIds) {
                        val fallbackId = orderedPremium.first().id
                        selectedProviderId.value = fallbackId
                        prefs.edit().putString(KEY_LAST_PROVIDER_ID, fallbackId).apply()
                    }
                    isSyncing.value = false
                }

                // Silently sync any remaining newly unlocked or empty servers in background
                for (p in allNow) {
                    if (p.id in checkedIds) continue
                    if (p.id in diff.newlyAddedIds || (providerStatusFlow.value[p.id]?.channelCount ?: 0) == 0) {
                        val silent = p.id != (chosenPremiumId ?: selectedProviderId.value)
                        syncSingleProviderInternal(p, silent = silent)
                    }
                }
            } else {
                onResult(false, "Invalid Premium Code. Please try again.")
            }
        }
    }

    fun lockPremiumAccess() {
        remoteConfigLoader.revokePremiumAccess()
        isPremiumUnlockedFlow.value = false
        viewModelScope.launch {
            applyRemoteConfigInternal(cachedOverride = latestRemoteConfig ?: remoteConfigLoader.readCachedConfig())
        }
    }

    fun startAppUpdateDownload() {
        val update = _availableAppUpdate.value ?: return
        if (_otaDownloadState.value is OtaDownloadState.Downloading) return
        otaDownloadJob?.cancel()
        otaDownloadJob = viewModelScope.launch {
            otaUpdateManager.downloadAndInstall(update, _otaDownloadState)
        }
    }

    fun retryAppUpdateDownload() {
        _otaDownloadState.value = OtaDownloadState.Idle
        startAppUpdateDownload()
    }

    fun openUnknownSourcesSettings() {
        otaUpdateManager.openUnknownSourcesSettings()
    }

    fun resumePendingApkInstall() {
        val apkFile = when (val st = _otaDownloadState.value) {
            is OtaDownloadState.NeedsInstallPermission -> st.apkFile
            is OtaDownloadState.Installing -> st.apkFile
            else -> return
        }
        if (!otaUpdateManager.canRequestPackageInstalls()) return
        viewModelScope.launch {
            _otaDownloadState.value = OtaDownloadState.Installing(apkFile)
            kotlinx.coroutines.delay(250L)
            if (!otaUpdateManager.launchApkInstaller(apkFile)) {
                _otaDownloadState.value = OtaDownloadState.Error("Download failed. Check connection.")
            }
        }
    }

    fun dismissAppUpdateForSession() {
        if (_availableAppUpdate.value?.forceUpdate == true) return
        if (_otaDownloadState.value is OtaDownloadState.Downloading) return
        otaDownloadJob?.cancel()
        otaDownloadJob = null
        otaDismissedThisSession = true
        _otaDownloadState.value = OtaDownloadState.Idle
        _availableAppUpdate.value = null
    }

    private suspend fun syncSingleProviderInternal(
        provider: PlaylistProvider,
        silent: Boolean = false,
    ): Boolean = silentRefreshMutex.withLock {
        val prevStatus = providerStatusFlow.value[provider.id]
        val prevCount = cachedChannelCountsFlow.value[provider.id] ?: prevStatus?.channelCount ?: 0
        if (!silent) {
            providerStatusFlow.value = providerStatusFlow.value + (
                provider.id to ProviderSyncStatus(
                    online = prevStatus?.online,
                    channelCount = prevCount,
                    isSyncing = true,
                )
            )
        }
        val result = runCatching { playlistRepo.syncProvider(provider) }
        val fetchedCount = result.getOrNull()
        val isOnline = fetchedCount != null && fetchedCount > 0
        val effectiveCount = fetchedCount ?: prevCount
        val nextStatus = ProviderSyncStatus(
            online = isOnline,
            channelCount = effectiveCount,
            isSyncing = false,
        )
        if (!silent || prevStatus != nextStatus) {
            providerStatusFlow.value = providerStatusFlow.value + (provider.id to nextStatus)
        }
        if (!silent && isOnline) {
            lastSyncAtMs.value = System.currentTimeMillis()
        }
        return@withLock isOnline
    }

    fun refreshDefaultIndianPlaylist() {
        viewModelScope.launch {
            isSyncing.value = true
            runCatching { applyRemoteConfigInternal() }
            val providers = playlistRepo.observeProviders().first()
            val primary = providers.firstOrNull { it.id == selectedProviderId.value }
                ?: providers.firstOrNull()
            if (primary != null) {
                syncSingleProviderInternal(primary)
            }
            isSyncing.value = false
        }
    }

    fun refreshEpgGuide(preferredUrl: String? = null) {
        if (isEpgSyncing.value) return
        viewModelScope.launch {
            isEpgSyncing.value = true
            runCatching {
                epgRepo.importIndianEpgWithFallback(preferredUrl)
                lastSyncAtMs.value = System.currentTimeMillis()
            }
            isEpgSyncing.value = false
        }
    }

    fun refreshChannelsAndGuide() {
        if (isSyncing.value) return
        viewModelScope.launch {
            isSyncing.value = true
            statusMessage.value = null
            runCatching { applyRemoteConfigInternal() }
            val providers = playlistRepo.observeProviders().first()
            if (providers.isEmpty()) {
                statusMessage.value = "Unable to load playlists. Please check your connection."
                isSyncing.value = false
                return@launch
            }
            val current = providers.firstOrNull { it.id == selectedProviderId.value }
            if (current != null) {
                syncSingleProviderInternal(current)
                refreshEpgGuide(current.epgUrl)
            } else {
                val fallbackFirst = providers.firstOrNull()
                if (fallbackFirst != null) syncSingleProviderInternal(fallbackFirst)
                refreshEpgGuide(fallbackFirst?.epgUrl)
            }
            isSyncing.value = false
            for (p in providers) {
                if (p.id != current?.id) {
                    syncSingleProviderInternal(p, silent = true)
                }
            }
        }
    }

    fun updateCustomProvider(
        providerId: String,
        name: String,
        url: String? = null,
        epgUrl: String? = null,
        username: String? = null,
        password: String? = null,
        macAddress: String? = null,
    ) {
        val existing = providersFlow.value.firstOrNull { it.id == providerId } ?: return
        if (existing.isRemoteManaged()) return

        val urlChanged = url != null && url.trim() != existing.url
        val epgChanged = epgUrl != null && epgUrl.trim().ifEmpty { null } != existing.epgUrl
        val credsChanged = (username != null && username.trim() != existing.username.orEmpty()) ||
            (password != null && password.trim() != existing.password.orEmpty()) ||
            (macAddress != null && macAddress.trim().ifEmpty { null } != existing.macAddress)
        val sourceChanged = urlChanged || epgChanged || credsChanged

        viewModelScope.launch {
            if (sourceChanged) {
                isSyncing.value = true
                statusMessage.value = null
            }
            runCatching {
                val updated = playlistRepo.updateCustomProvider(
                    providerId = providerId,
                    name = name,
                    url = url,
                    epgUrl = epgUrl,
                    username = username,
                    password = password,
                    macAddress = macAddress,
                )
                if (updated != null && sourceChanged) {
                    val count = playlistRepo.observeChannels(providerId, null).first().size
                    providerStatusFlow.value = providerStatusFlow.value + (
                        providerId to ProviderSyncStatus(
                            online = count > 0,
                            channelCount = count,
                            isSyncing = false,
                        )
                    )
                    lastSyncAtMs.value = System.currentTimeMillis()
                    statusMessage.value = null
                    updated.epgUrl?.let { refreshEpgGuide(it) }
                }
            }.onFailure {
                if (sourceChanged) {
                    statusMessage.value = "Unable to update playlist right now. Check URL or connection."
                }
            }
            if (sourceChanged) {
                isSyncing.value = false
            }
        }
    }

    fun deleteCustomProvider(providerId: String) {
        val target = providersFlow.value.firstOrNull { it.id == providerId } ?: return
        if (target.isRemoteManaged()) return
        if (_activeChannel.value?.providerId == providerId) {
            stopPlayback()
        }
        viewModelScope.launch {
            playlistRepo.deleteProvider(providerId)
            providerStatusFlow.value = providerStatusFlow.value - providerId
            if (selectedProviderId.value == providerId) {
                val fallback = playlistRepo.observeProviders().first().firstOrNull()?.id
                if (fallback != null) {
                    selectProvider(fallback)
                } else {
                    selectedProviderId.value = null
                    prefs.edit().remove(KEY_LAST_PROVIDER_ID).apply()
                }
            }
        }
    }

    fun selectTab(tab: NavTab) {
        selectedTab.value = tab
    }

    fun openLiveTv() {
        selectedTab.value = NavTab.LIVE_TV
        _currentScreen.value = AppScreen.HOME_SHELL
    }

    fun openTvShows() {
        selectedTab.value = NavTab.DISCOVER
        _currentScreen.value = AppScreen.HOME_SHELL
    }

    fun openTvGuide() {
        selectedTab.value = NavTab.GUIDE
        _currentScreen.value = AppScreen.HOME_SHELL
    }

    fun returnToDashboard() {
        stopPlayback()
        searchQuery.value = ""
        _currentScreen.value = AppScreen.DASHBOARD
    }

    fun selectCategorySelection(selection: SnvCategorySelection) {
        activeCategory.value = selection
        subFilter.value = "All"
        selectedLanguage.value = if (selection.type == SnvCategoryType.LANGUAGE) selection.value else null
        selectedGenre.value = if (selection.type == SnvCategoryType.GENRE) selection.value else null
        selectedCategoryId.value = if (selection.type == SnvCategoryType.GENRE) selection.value.lowercase() else null
        onlyFavorites.value = selection.type == SnvCategoryType.FAVORITES
    }

    fun setSubFilter(filter: String) {
        subFilter.value = filter
    }

    fun setMobilePanel(panel: MobilePanel) {
        mobilePanel.value = panel
    }

    fun toggleTheaterMode() {
        theaterMode.value = !theaterMode.value
    }

    fun setFullscreenPlayer(fullscreen: Boolean) {
        isFullscreenPlayer.value = fullscreen
    }

    fun cycleSoundBoost() {
        val levels = listOf(100, 150, 200, 300)
        val idx = levels.indexOf(soundBoostPercent.value)
        val next = levels[(idx + 1) % levels.size]
        soundBoostPercent.value = next
        playerController.setSoundBoost(next)
        if (isMuted.value) {
            isMuted.value = false
            playerController.setMuted(false)
        }
    }

    fun setSoundBoost(percent: Int) {
        val clamped = percent.coerceIn(100, 300)
        soundBoostPercent.value = clamped
        playerController.setSoundBoost(clamped)
        if (isMuted.value) {
            isMuted.value = false
            playerController.setMuted(false)
        }
    }

    fun toggleMute() {
        val next = !isMuted.value
        isMuted.value = next
        playerController.setMuted(next)
    }

    fun toggleReminder(channel: Channel, program: EpgProgram): Boolean {
        val id = "${channel.id}_${program.startTimeMs}"
        val current = remindersFlow.value
        val exists = current.any { it.id == id }
        val next = if (exists) {
            current.filterNot { it.id == id }
        } else {
            current + SnvReminder(
                id = id,
                channelId = channel.id,
                channelName = channel.name,
                channelLogo = channel.logoUrl.orEmpty(),
                title = program.title,
                startMs = program.startTimeMs,
                stopMs = program.endTimeMs,
                category = program.categories.firstOrNull().orEmpty(),
            )
        }
        remindersFlow.value = next
        persistReminders(next)
        return !exists
    }

    fun removeReminder(id: String) {
        val next = remindersFlow.value.filterNot { it.id == id }
        remindersFlow.value = next
        persistReminders(next)
    }

    fun ensureInitialChannelSelected() {
        if (_activeChannel.value != null) return
        val state = homeState.value
        val savedId = prefs.getString(KEY_LAST_CHANNEL_ID, null)
        val candidate = savedId?.let { id -> state.allChannels.firstOrNull { it.id == id } }
            ?: state.channels.firstOrNull()
            ?: state.allChannels.firstOrNull()
            ?: return
        _activeChannel.value = candidate
    }

    fun selectLanguageFilter(language: String?) {
        if (language == null) {
            selectCategorySelection(SnvCategorySelection(SnvCategoryType.ALL, "all", "All channels"))
        } else {
            selectCategorySelection(SnvCategorySelection(SnvCategoryType.LANGUAGE, language, language))
        }
    }

    fun selectGenreFilter(genre: String?) {
        if (genre == null) {
            selectCategorySelection(SnvCategorySelection(SnvCategoryType.ALL, "all", "All channels"))
        } else {
            selectCategorySelection(SnvCategorySelection(SnvCategoryType.GENRE, genre, genre))
        }
    }

    fun toggleHdFilter(onlyHdEnabled: Boolean) {
        onlyHd.value = onlyHdEnabled
    }

    fun openFilteredLiveTv(language: String? = null, genre: String? = null) {
        when {
            language != null -> selectLanguageFilter(language)
            genre != null -> selectGenreFilter(genre)
            else -> selectCategorySelection(SnvCategorySelection(SnvCategoryType.ALL, "all", "All channels"))
        }
        selectedTab.value = NavTab.LIVE_TV
    }

    fun selectProvider(providerId: String) {
        selectedProviderId.value = providerId
        subFilter.value = "All"
        prefs.edit().putString(KEY_LAST_PROVIDER_ID, providerId).apply()
        if (providerId != "all") {
            val target = providersFlow.value.firstOrNull { it.id == providerId } ?: return
            val cachedCount = cachedChannelCountsFlow.value[providerId] ?: 0
            if (cachedCount == 0) {
                viewModelScope.launch {
                    isSyncing.value = true
                    syncSingleProviderInternal(target)
                    isSyncing.value = false
                }
            }
        }
    }

    fun selectCategory(categoryId: String?) {
        selectedCategoryId.value = categoryId
        val label = categoryId?.replaceFirstChar { it.uppercase() }
        if (label != null) {
            selectGenreFilter(label)
        }
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun toggleFavoritesFilter() {
        val next = !onlyFavorites.value
        onlyFavorites.value = next
        if (next) {
            activeCategory.value = SnvCategorySelection(SnvCategoryType.FAVORITES, "favorites", "Favourites")
        } else if (activeCategory.value.type == SnvCategoryType.FAVORITES) {
            activeCategory.value = SnvCategorySelection(SnvCategoryType.ALL, "all", "All channels")
        }
    }

    fun toggleChannelFavorite(channel: Channel) {
        viewModelScope.launch {
            watchRepo.toggleFavorite(channel.id, channel.providerId)
        }
    }

    fun openChannel(channel: Channel) {
        isMiniPlayer.value = false
        selectedTab.value = NavTab.LIVE_TV
        _activeChannel.value = channel
        prefs.edit().putString(KEY_LAST_CHANNEL_ID, channel.id).apply()
    }

    fun minimizeToMiniPlayer() {
        isFullscreenPlayer.value = false
        if (_activeChannel.value != null) {
            isMiniPlayer.value = true
        }
    }

    fun expandFromMiniPlayer() {
        if (_activeChannel.value != null) {
            isMiniPlayer.value = false
            isFullscreenPlayer.value = true
        }
    }

    fun playChannel(channel: Channel, surfaceView: SurfaceView? = null) {
        _activeChannel.value = channel
        startedChannelId = channel.id
        prefs.edit()
            .putString(KEY_LAST_CHANNEL_ID, channel.id)
            .putString(KEY_LAST_PROVIDER_ID, channel.providerId)
            .apply()

        val provider = providersFlow.value.firstOrNull { it.id == channel.providerId }
        playJob?.cancel()
        playerController.prepareForChannelSwitch()
        playJob = viewModelScope.launch {
            val playable = runCatching {
                playlistRepo.resolvePlayableChannel(channel, provider)
            }.getOrDefault(channel)
            playerController.play(playable, provider, _playerConfig.value, surfaceView)
            playerController.setMuted(isMuted.value)
            watchRepo.recordWatchProgress(
                WatchHistoryEntry(
                    channelId = channel.id,
                    providerId = channel.providerId,
                    channelName = channel.name,
                    streamUrl = channel.streamUrl,
                    positionMs = 0L,
                    durationMs = 0L,
                ),
            )
        }
    }

    fun attachSurface(surfaceView: SurfaceView) {
        playerController.attachSurface(surfaceView)
    }

    fun bindSurfaceForChannel(channel: Channel, surfaceView: SurfaceView) {
        if (startedChannelId == channel.id && playerController.hasActivePlayer()) {
            playerController.attachSurface(surfaceView)
        } else {
            playChannel(channel, surfaceView)
        }
    }

    fun updateSurfaceLayout(width: Int, height: Int, resizeMode: VideoResizeMode) {
        playerController.updateSurfaceLayout(width, height, resizeMode)
    }

    fun zapChannel(delta: Int, surfaceView: SurfaceView?) {
        val list = homeState.value.channels.ifEmpty { homeState.value.allChannels }
        val current = _activeChannel.value ?: return
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == current.id }
        val nextIdx = if (idx < 0) 0 else ((idx + delta) % list.size + list.size) % list.size
        playChannel(list[nextIdx], surfaceView)
    }

    fun retryPlayback() {
        playerController.retryCurrent()
    }

    /**
     * Releases hardware MediaCodec decoders and player buffers immediately when switching to OTT
     * Movies & Series or leaving the app to prevent OOM and decoder exhaustion on low-RAM TVs.
     */
    fun releaseLivePlayerForNavigationOrBackground() {
        playJob?.cancel()
        val current = _activeChannel.value
        val snap = telemetry.value
        if (current != null && snap.positionMs > 0L) {
            viewModelScope.launch {
                watchRepo.recordWatchProgress(
                    WatchHistoryEntry(
                        channelId = current.id,
                        providerId = current.providerId,
                        channelName = current.name,
                        streamUrl = current.streamUrl,
                        positionMs = snap.positionMs,
                        durationMs = snap.durationMs,
                    ),
                )
            }
        }
        playerController.release()
        startedChannelId = null
        com.snv.ottplayer.presentation.components.ChannelLogoCache.trim(aggressive = false)
    }

    fun stopPlayback() {
        playJob?.cancel()
        val current = _activeChannel.value
        val snap = telemetry.value
        if (current != null && snap.positionMs > 0L) {
            viewModelScope.launch {
                watchRepo.recordWatchProgress(
                    WatchHistoryEntry(
                        channelId = current.id,
                        providerId = current.providerId,
                        channelName = current.name,
                        streamUrl = current.streamUrl,
                        positionMs = snap.positionMs,
                        durationMs = snap.durationMs,
                    ),
                )
            }
        }
        playerController.release()
        startedChannelId = null
        isMiniPlayer.value = false
        isFullscreenPlayer.value = false
        _activeChannel.value = null
    }

    fun togglePause(): Boolean = playerController.togglePause()

    fun seekTo(positionMs: Long) = playerController.seekTo(positionMs)

    fun seekBy(deltaMs: Long): Boolean = playerController.seekBy(deltaMs)

    fun seekToFraction(fraction: Float): Boolean = playerController.seekToFraction(fraction)

    fun selectTrack(track: PlaybackTrackInfo) = playerController.selectTrack(track)

    fun resetVideoQualityToAuto() = playerController.resetVideoQualityToAuto()

    fun cycleResizeMode() {
        val coreModes = listOf(VideoResizeMode.FIT, VideoResizeMode.FILL, VideoResizeMode.RATIO_16_9)
        val idx = coreModes.indexOf(_playerConfig.value.resizeMode)
        val next = coreModes[(idx + 1) % coreModes.size]
        _playerConfig.value = _playerConfig.value.copy(resizeMode = next)
    }

    fun setResizeMode(mode: VideoResizeMode) {
        _playerConfig.value = _playerConfig.value.copy(resizeMode = mode)
    }

    fun updateAudioDelay(deltaMs: Long) {
        val next = (_playerConfig.value.audioDelayMs + deltaMs).coerceIn(0L, 5_000L)
        _playerConfig.value = _playerConfig.value.copy(audioDelayMs = next)
        playerController.updateAudioDelayMs(next)
    }

    fun toggleTunneling(surfaceView: SurfaceView?) {
        val next = !_playerConfig.value.tunnelingEnabled
        _playerConfig.value = _playerConfig.value.copy(tunnelingEnabled = next)
        replayActiveIfPresent(surfaceView)
    }

    fun toggleSoftAudio(surfaceView: SurfaceView?) {
        val next = if (_playerConfig.value.audioExtensionMode == AudioExtensionMode.PREFER_SOFTWARE) {
            AudioExtensionMode.AUTO
        } else {
            AudioExtensionMode.PREFER_SOFTWARE
        }
        _playerConfig.value = _playerConfig.value.copy(audioExtensionMode = next)
        replayActiveIfPresent(surfaceView)
    }

    fun toggleAllowInsecureSsl(surfaceView: SurfaceView?) {
        val next = !_playerConfig.value.allowInsecureSsl
        _playerConfig.value = _playerConfig.value.copy(allowInsecureSsl = next)
        replayActiveIfPresent(surfaceView)
    }

    fun setEngineKind(kind: PlayerEngineKind, surfaceView: SurfaceView?) {
        _playerConfig.value = _playerConfig.value.copy(engine = kind)
        replayActiveIfPresent(surfaceView)
    }

    fun setDohProvider(doh: DohProvider, surfaceView: SurfaceView?) {
        _playerConfig.value = _playerConfig.value.copy(dohProvider = doh)
        replayActiveIfPresent(surfaceView)
    }

    fun setExtractorQuality(mode: ExtractorQualityMode, surfaceView: SurfaceView?) {
        _playerConfig.value = _playerConfig.value.copy(extractorQualityMode = mode)
        replayActiveIfPresent(surfaceView)
    }

    fun setBitratePreference(pref: BitratePreference, surfaceView: SurfaceView?) {
        _playerConfig.value = _playerConfig.value.copy(bitratePreference = pref)
        replayActiveIfPresent(surfaceView)
    }

    private fun replayActiveIfPresent(surfaceView: SurfaceView?) {
        val ch = _activeChannel.value ?: return
        playChannel(ch, surfaceView)
    }

    fun addM3uUrl(name: String, url: String, epgUrl: String? = null) {
        viewModelScope.launch {
            isSyncing.value = true
            statusMessage.value = null
            runCatching {
                val p = playlistRepo.addAndSyncM3uUrl(name, url, epgUrl)
                selectedProviderId.value = p.id
                prefs.edit().putString(KEY_LAST_PROVIDER_ID, p.id).apply()
                lastSyncAtMs.value = System.currentTimeMillis()
                statusMessage.value = null
                refreshEpgGuide(p.epgUrl)
            }.onFailure {
                statusMessage.value = "Unable to refresh channels right now. Check connection and try again."
            }
            isSyncing.value = false
        }
    }

    fun addXtream(name: String, serverUrl: String, user: String, pass: String) {
        viewModelScope.launch {
            isSyncing.value = true
            statusMessage.value = null
            runCatching {
                val p = playlistRepo.addAndSyncXtream(name, serverUrl, user, pass)
                selectedProviderId.value = p.id
                prefs.edit().putString(KEY_LAST_PROVIDER_ID, p.id).apply()
                lastSyncAtMs.value = System.currentTimeMillis()
                statusMessage.value = null
                refreshEpgGuide(p.epgUrl)
            }.onFailure {
                statusMessage.value = "Unable to connect to source. Please verify credentials."
            }
            isSyncing.value = false
        }
    }

    fun addStalker(name: String, portalUrl: String, mac: String?) {
        viewModelScope.launch {
            isSyncing.value = true
            statusMessage.value = null
            runCatching {
                val p = playlistRepo.addAndSyncStalker(name, portalUrl, mac)
                selectedProviderId.value = p.id
                prefs.edit().putString(KEY_LAST_PROVIDER_ID, p.id).apply()
                lastSyncAtMs.value = System.currentTimeMillis()
                statusMessage.value = null
                refreshEpgGuide(null)
            }.onFailure {
                statusMessage.value = "Unable to connect to portal right now."
            }
            isSyncing.value = false
        }
    }

    private fun loadPersistedReminders(): List<SnvReminder> {
        val raw = prefs.getString(KEY_REMINDERS, null) ?: return emptyList()
        return runCatching {
            REMINDER_JSON.decodeFromString<List<SnvReminder>>(raw)
        }.getOrDefault(emptyList())
    }

    private fun persistReminders(list: List<SnvReminder>) {
        runCatching {
            prefs.edit().putString(KEY_REMINDERS, REMINDER_JSON.encodeToString(list)).apply()
        }
    }

    override fun onCleared() {
        super.onCleared()
        otaDownloadJob?.cancel()
        playerController.destroy()
    }

    class Factory(
        private val application: Application,
        private val container: AppContainer,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
            return OttPlayerViewModel(application, container) as T
        }
    }
}