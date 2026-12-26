package com.snv.ottplayer.ott.ui

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.snv.ottplayer.OttApplication
import com.snv.ottplayer.ott.data.OttImageUrlHelper
import com.snv.ottplayer.ott.model.MediaType
import com.snv.ottplayer.ott.model.UnifiedMedia
import com.snv.ottplayer.ott.model.UserWatchlist
import com.snv.ottplayer.ott.model.VodWatchProgressItem
import com.snv.ottplayer.presentation.theme.ScreenOrientationHelper
import com.snv.ottplayer.presentation.theme.SnvOttTheme
import com.snv.ottplayer.presentation.theme.TvRemoteFeedback
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MovieHomeActivity : ComponentActivity() {
    companion object {
        const val EXTRA_INITIAL_TAB = "initial_tab"
    }

    private val viewModel: MovieHomeViewModel by viewModels {
        val app = application as OttApplication
        MovieHomeViewModel.Factory(app, app.container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ScreenOrientationHelper.applyBrowseOrientation(this, viewModel.isTvDevice)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) {
            intent.getStringExtra(EXTRA_INITIAL_TAB)?.let { rawTab ->
                runCatching { OttHomeTab.valueOf(rawTab) }.getOrNull()?.let { targetTab ->
                    viewModel.selectTab(targetTab)
                }
            }
        }

        setContent {
            SnvOttTheme {
                val state by viewModel.uiState.collectAsState()
                val providerBrowse by viewModel.providerBrowseState.collectAsState()
                val sectionBrowse by viewModel.sectionBrowseState.collectAsState()
                var heldPosterMedia by remember { mutableStateOf<UnifiedMedia?>(null) }
                var heldContinueItem by remember { mutableStateOf<VodWatchProgressItem?>(null) }
                var vanishingContinueId by remember { mutableStateOf<String?>(null) }

                BackHandler(
                    enabled = sectionBrowse != null ||
                        providerBrowse != null ||
                        state.activeTab != OttHomeTab.HOME,
                ) {
                    when {
                        sectionBrowse != null -> viewModel.closeSectionScreen()
                        providerBrowse != null -> viewModel.closeProviderScreen()
                        else -> viewModel.selectTab(OttHomeTab.HOME)
                    }
                }

                val activeOverlayRoute = when {
                    sectionBrowse != null -> "section"
                    providerBrowse != null -> "provider"
                    else -> "home"
                }

                AnimatedContent(
                    targetState = activeOverlayRoute,
                    transitionSpec = {
                        val enteringDetailOverlay = targetState != "home"
                        (fadeIn(tween(OttMotion.TAB_ENTER_MS, easing = OttMotion.DecelEasing)) +
                            slideInHorizontally(tween(OttMotion.TAB_ENTER_MS, easing = OttMotion.DecelEasing)) {
                                if (enteringDetailOverlay) it / 24 else -it / 24
                            }).togetherWith(fadeOut(tween(OttMotion.TAB_EXIT_MS)))
                    },
                    label = "ottOverlayTransition",
                ) { route ->
                    val currentSection = sectionBrowse
                    val currentProvider = providerBrowse
                    when {
                        route == "section" && currentSection != null -> {
                            SectionBrowseScreenContent(
                                sectionState = currentSection,
                                isTv = viewModel.isTvDevice,
                                onBack = viewModel::closeSectionScreen,
                                onRefresh = viewModel::refreshSectionScreen,
                                onLoadMore = viewModel::loadMoreSection,
                                onOpenDetail = { media -> openDetail(media) },
                                onHoldPoster = { media -> heldPosterMedia = media },
                            )
                        }
                        route == "provider" && currentProvider != null -> {
                            ProviderBrowseScreenContent(
                                providerState = currentProvider,
                                isTv = viewModel.isTvDevice,
                                onBack = viewModel::closeProviderScreen,
                                onRefresh = viewModel::refreshProviderScreen,
                                onSelectMediaKind = viewModel::setProviderMediaKind,
                                onSelectSort = viewModel::setProviderSort,
                                onLoadMore = viewModel::loadMoreProviderPage,
                                onOpenDetail = { media -> openDetail(media) },
                                onHoldPoster = { media -> heldPosterMedia = media },
                            )
                        }
                        else -> {
                            MovieHomeScreenContent(
                                state = state,
                                isTv = viewModel.isTvDevice,
                                onBack = {
                                    if (state.activeTab != OttHomeTab.HOME) {
                                        viewModel.selectTab(OttHomeTab.HOME)
                                    } else {
                                        finish()
                                    }
                                },
                                onRefresh = { viewModel.refreshCatalog(forceRefresh = true) },
                                onSelectTab = viewModel::selectTab,
                                onSelectCategory = viewModel::selectCategory,
                                onSelectGenre = viewModel::selectGenre,
                                onSelectDiscoverCountry = viewModel::selectDiscoverCountry,
                                onSelectDiscoverSort = viewModel::selectDiscoverSort,
                                onClearDiscoverFilters = viewModel::clearAllDiscoverFilters,
                                onLoadMoreDiscover = viewModel::loadMoreDiscover,
                                onSelectTabSubFilter = viewModel::selectTabSubFilter,
                                onSelectLiveGroup = viewModel::selectLiveGroup,
                                onSelectProvider = viewModel::selectProvider,
                                onOpenSection = viewModel::openSectionScreen,
                                onSelectWatchlist = viewModel::selectWatchlist,
                                onSetWatchlistFilter = viewModel::setWatchlistFilter,
                                onCreateWatchlist = viewModel::createWatchlist,
                                onRenameWatchlist = viewModel::renameWatchlist,
                                onDeleteWatchlist = viewModel::deleteWatchlist,
                                onRemoveFromWatchlist = viewModel::removeFromWatchlist,
                                onToggleCompleted = viewModel::toggleCompleted,
                                onSearchChange = viewModel::setSearchQuery,
                                onOpenDetail = { media -> openDetail(media) },
                                onDirectPlayMedia = { media -> openPlayerDirectly(media) },
                                onResumeContinue = { item -> resumeFromContinueWatching(item) },
                                onHoldPoster = { media -> heldPosterMedia = media },
                                onHoldContinue = { item -> heldContinueItem = item },
                                vanishingContinueId = vanishingContinueId,
                                onVanishContinueComplete = { targetId ->
                                    viewModel.removeFromContinueWatching(targetId)
                                    if (vanishingContinueId == targetId) {
                                        vanishingContinueId = null
                                    }
                                },
                                onLoadMore = { tab -> viewModel.loadMoreForTab(tab) },
                            )
                        }
                    }
                }

                heldPosterMedia?.let { held ->
                    OttPosterContextMenuDialog(
                        media = held,
                        isInLibrary = held.id in state.savedIds,
                        isWatched = held.id in state.completedIds,
                        onToggleLibrary = { viewModel.toggleSaved(held) },
                        onToggleWatched = { viewModel.toggleCompleted(held.id) },
                        onDismiss = { heldPosterMedia = null },
                    )
                }

                heldContinueItem?.let { heldCw ->
                    OttContinueWatchingContextMenuDialog(
                        item = heldCw,
                        isWatched = heldCw.mediaId in state.completedIds,
                        onGoToDetails = { openContinueDetail(heldCw) },
                        onPlayManually = { resumeFromContinueWatching(heldCw, openSourcesSheet = true) },
                        onStartFromBeginning = { resumeFromContinueWatching(heldCw, forceFromBeginning = true) },
                        onToggleWatched = { viewModel.toggleCompleted(heldCw.mediaId) },
                        onRemove = { vanishingContinueId = heldCw.mediaId },
                        onDismiss = { heldContinueItem = null },
                    )
                }
            }
        }
    }

    private fun openDetail(media: UnifiedMedia) {
        if (media.type == MediaType.LIVE_TV) {
            openPlayerDirectly(media)
            return
        }
        viewModel.ensureMediaRegisteredForDetail(media)
        val intent = Intent(this, MovieDetailActivity::class.java).apply {
            putExtra(MovieDetailActivity.EXTRA_MEDIA_ID, media.id)
            putExtra(MovieDetailActivity.EXTRA_MEDIA_TITLE, media.title)
        }
        startActivity(intent)
        applySmoothOpenTransition()
    }

    private fun openPlayerDirectly(media: UnifiedMedia) {
        if (media.episodes.isNotEmpty() || (media.type == MediaType.SERIES && media.sources.isEmpty())) {
            openDetail(media)
            return
        }
        OttCoilImageLoader.trimMemory(aggressive = false)
        val subtitle = if (media.type == MediaType.LIVE_TV) {
            media.channelGroup.ifBlank { "Live TV" }
        } else {
            ""
        }
        val intent = Intent(this, MoviePlayerActivity::class.java).apply {
            putExtra(MoviePlayerActivity.EXTRA_MEDIA_ID, media.id)
            putExtra(MoviePlayerActivity.EXTRA_TITLE, media.title)
            putExtra(MoviePlayerActivity.EXTRA_SUBTITLE, subtitle)
        }
        startActivity(intent)
        applySmoothOpenTransition()
    }

    private fun resumeFromContinueWatching(
        item: VodWatchProgressItem,
        forceFromBeginning: Boolean = false,
        openSourcesSheet: Boolean = false,
    ) {
        OttCoilImageLoader.trimMemory(aggressive = false)
        val intent = Intent(this, MoviePlayerActivity::class.java).apply {
            putExtra(MoviePlayerActivity.EXTRA_MEDIA_ID, item.mediaId)
            putExtra(MoviePlayerActivity.EXTRA_EPISODE_ID, item.episodeId)
            putExtra(MoviePlayerActivity.EXTRA_TITLE, item.title)
            putExtra(MoviePlayerActivity.EXTRA_SUBTITLE, item.subtitle)
            putExtra(MoviePlayerActivity.EXTRA_RESUME_MS, if (forceFromBeginning) 0L else item.positionMs)
            putExtra(MoviePlayerActivity.EXTRA_START_FROM_BEGINNING, forceFromBeginning)
            putExtra(MoviePlayerActivity.EXTRA_OPEN_SOURCES_SHEET, openSourcesSheet)
        }
        startActivity(intent)
        applySmoothOpenTransition()
    }

    private fun openContinueDetail(item: VodWatchProgressItem) {
        viewModel.ensureContinueItemRegistered(item)
        val intent = Intent(this, MovieDetailActivity::class.java).apply {
            putExtra(MovieDetailActivity.EXTRA_MEDIA_ID, item.mediaId)
            putExtra(MovieDetailActivity.EXTRA_MEDIA_TITLE, item.title)
        }
        startActivity(intent)
        applySmoothOpenTransition()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        TvRemoteFeedback.onActivityDispatchKeyEvent(
            decorView = window?.decorView,
            event = event,
            isTextInputActive = TvRemoteFeedback.isSoftKeyboardLikelyOpen(this),
        )
        return super.dispatchKeyEvent(event)
    }

    override fun finish() {
        super.finish()
        applySmoothCloseTransition()
    }
}

@Composable
private fun MovieHomeScreenContent(
    state: MovieHomeUiState,
    isTv: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectTab: (OttHomeTab) -> Unit,
    onSelectCategory: (OttHomeCategoryFilter) -> Unit,
    onSelectGenre: (String) -> Unit,
    onSelectDiscoverCountry: (DiscoverCountryOption) -> Unit,
    onSelectDiscoverSort: (DiscoverSortOption) -> Unit,
    onClearDiscoverFilters: () -> Unit,
    onLoadMoreDiscover: () -> Unit,
    onSelectTabSubFilter: (String) -> Unit,
    onSelectLiveGroup: (String) -> Unit,
    onSelectProvider: (String?) -> Unit,
    onOpenSection: (String, String, List<UnifiedMedia>) -> Unit = { _, _, _ -> },
    onSelectWatchlist: (String) -> Unit,
    onSetWatchlistFilter: (WatchlistFilterMode) -> Unit,
    onCreateWatchlist: (String) -> Unit,
    onRenameWatchlist: (String, String) -> Unit,
    onDeleteWatchlist: (String) -> Unit,
    onRemoveFromWatchlist: (String, String) -> Unit,
    onToggleCompleted: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onOpenDetail: (UnifiedMedia) -> Unit,
    onDirectPlayMedia: (UnifiedMedia) -> Unit,
    onResumeContinue: (VodWatchProgressItem) -> Unit,
    onHoldPoster: (UnifiedMedia) -> Unit = {},
    onHoldContinue: (VodWatchProgressItem) -> Unit = {},
    vanishingContinueId: String? = null,
    onVanishContinueComplete: (String) -> Unit = {},
    onLoadMore: (OttHomeTab) -> Unit,
) {
    val context = LocalContext.current

    // Preload first 10 posters per row into Coil RGB_565 cache as soon as rows update
    LaunchedEffect(state.trendingRow) { OttCoilImageLoader.preloadPosters(context, state.trendingRow, 10) }
    LaunchedEffect(state.moviesRow) { OttCoilImageLoader.preloadPosters(context, state.moviesRow, 10) }
    LaunchedEffect(state.seriesRow) { OttCoilImageLoader.preloadPosters(context, state.seriesRow, 10) }
    LaunchedEffect(state.animeRow) { OttCoilImageLoader.preloadPosters(context, state.animeRow, 10) }
    LaunchedEffect(state.kidsRow) { OttCoilImageLoader.preloadPosters(context, state.kidsRow, 10) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(OttStudioPalette.Background),
    ) {
        val isWide = isTv || maxWidth >= 680.dp
        val isCompactLandscape = maxWidth > maxHeight && maxHeight < 560.dp
        val heroHeight = when {
            isCompactLandscape -> (maxHeight * 0.78f).coerceIn(250.dp, 325.dp)
            isWide -> 420.dp
            else -> 420.dp
        }
        val cardWidth = if (isWide) 146.dp else 114.dp
        val cwWidth = if (isWide) 256.dp else 208.dp
        val bottomPadForBar = if (isWide) 28.dp else 138.dp

        AnimatedContent(
            targetState = Triple(
                state.activeTab,
                state.isLoading && state.totalUniqueCount == 0,
                state.errorMessage != null && state.totalUniqueCount == 0,
            ),
            transitionSpec = {
                (fadeIn(tween(OttMotion.TAB_ENTER_MS, easing = OttMotion.DecelEasing)) +
                    slideInVertically(tween(OttMotion.TAB_ENTER_MS, easing = OttMotion.DecelEasing)) { it / 48 })
                    .togetherWith(fadeOut(tween(OttMotion.TAB_EXIT_MS)))
            },
            label = "ottHomeTabTransition",
            modifier = Modifier.fillMaxSize(),
        ) { (activeTab, showInitialSkeleton, showInitialError) ->
        when {
            showInitialSkeleton -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                ) {
                    OttHeaderToolbar(
                        isWide = isWide,
                        activeTab = state.activeTab,
                        isRefreshing = state.isRefreshing,
                        onBack = onBack,
                        onRefresh = onRefresh,
                        onSelectTab = onSelectTab,
                    )
                    MovieCatalogSkeleton(cardWidth = cardWidth)
                }
            }

            showInitialError -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                ) {
                    OttHeaderToolbar(
                        isWide = isWide,
                        activeTab = state.activeTab,
                        isRefreshing = state.isRefreshing,
                        onBack = onBack,
                        onRefresh = onRefresh,
                        onSelectTab = onSelectTab,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        OttCompactErrorCard(
                            title = "Unable to Load Catalog",
                            message = state.errorMessage ?: "Please check your connection and try again.",
                            primaryLabel = "Retry",
                            onPrimaryClick = onRefresh,
                        )
                    }
                }
            }

            activeTab == OttHomeTab.DISCOVER -> {
                DiscoverScreenContent(
                    state = state,
                    isWide = isWide,
                    cardWidth = cardWidth,
                    bottomPad = bottomPadForBar,
                    onBack = onBack,
                    onRefresh = onRefresh,
                    onSelectTab = onSelectTab,
                    onSelectCategory = onSelectCategory,
                    onSelectGenre = onSelectGenre,
                    onSelectCountry = onSelectDiscoverCountry,
                    onSelectSort = onSelectDiscoverSort,
                    onClearFilters = onClearDiscoverFilters,
                    onLoadMoreDiscover = onLoadMoreDiscover,
                    onSearchChange = onSearchChange,
                    onOpenDetail = onOpenDetail,
                    onHoldPoster = onHoldPoster,
                )
            }

            activeTab == OttHomeTab.LIVE_TV -> {
                LiveTvOttScreenContent(
                    channels = state.filteredLiveTvChannels,
                    groups = state.availableLiveGroups,
                    activeGroup = state.activeLiveGroup,
                    isWide = isWide,
                    isRefreshing = state.isRefreshing,
                    bottomPad = bottomPadForBar,
                    onBack = onBack,
                    onRefresh = onRefresh,
                    onSelectTab = onSelectTab,
                    onSelectGroup = onSelectLiveGroup,
                    onPlayChannel = onDirectPlayMedia,
                )
            }

            activeTab == OttHomeTab.MY_LIST -> {
                WatchlistScreenContent(
                    state = state,
                    isWide = isWide,
                    bottomPad = bottomPadForBar,
                    onBack = onBack,
                    onRefresh = onRefresh,
                    onSelectTab = onSelectTab,
                    onSelectWatchlist = onSelectWatchlist,
                    onSetWatchlistFilter = onSetWatchlistFilter,
                    onCreateWatchlist = onCreateWatchlist,
                    onRenameWatchlist = onRenameWatchlist,
                    onDeleteWatchlist = onDeleteWatchlist,
                    onRemoveFromWatchlist = onRemoveFromWatchlist,
                    onToggleCompleted = onToggleCompleted,
                    onOpenDetail = onOpenDetail,
                    onHoldPoster = onHoldPoster,
                )
            }

            activeTab == OttHomeTab.ANIME -> {
                AnimeShowcaseScreenContent(
                    state = state,
                    isWide = isWide,
                    heroHeight = heroHeight,
                    cardWidth = cardWidth,
                    bottomPad = bottomPadForBar,
                    onBack = onBack,
                    onRefresh = onRefresh,
                    onOpenSearch = { onSelectTab(OttHomeTab.DISCOVER) },
                    onSelectTab = onSelectTab,
                    onDirectPlayMedia = onDirectPlayMedia,
                    onOpenDetail = onOpenDetail,
                    onHoldPoster = onHoldPoster,
                    onOpenSection = onOpenSection,
                    onLoadMoreAnime = { onLoadMore(OttHomeTab.ANIME) },
                )
            }

            activeTab == OttHomeTab.MOVIES ||
                activeTab == OttHomeTab.SERIES ||
                activeTab == OttHomeTab.KDRAMA ||
                activeTab == OttHomeTab.KIDS -> {
                val (strictTitle, strictList, emptyMsg) = when (activeTab) {
                    OttHomeTab.MOVIES -> Triple("Movies", state.moviesRow, "No movies loaded from configured repositories.")
                    OttHomeTab.SERIES -> Triple("TV Series", state.seriesRow, "No TV series loaded from configured repositories.")
                    OttHomeTab.KDRAMA -> Triple("K-Dramas", state.kdramaTabRow, "No K-Dramas loaded yet. Tap Refresh to load Korean shows.")
                    else -> Triple("Kids & Family", state.kidsRow, "No kids or family titles loaded from configured repositories.")
                }
                StrictGridScreenContent(
                    title = strictTitle,
                    items = strictList,
                    emptyText = emptyMsg,
                    isWide = isWide,
                    cardWidth = cardWidth,
                    bottomPad = bottomPadForBar,
                    activeTab = activeTab,
                    isRefreshing = state.isRefreshing,
                    subFilters = state.availableTabSubFilters,
                    activeSubFilter = state.activeTabSubFilter,
                    onSelectSubFilter = onSelectTabSubFilter,
                    onBack = onBack,
                    onRefresh = onRefresh,
                    onSelectTab = onSelectTab,
                    onOpenDetail = onOpenDetail,
                    onHoldPoster = onHoldPoster,
                    isLoadingMore = state.isLoadingMore,
                    canLoadMore = state.canLoadMore,
                    onLoadMore = { onLoadMore(activeTab) },
                )
            }

            else -> {
                // HOME Feed: Hero Banner + Continue Watching + Strict Quick Tabs + Strict Rows
                LazyColumn(
                    contentPadding = PaddingValues(bottom = bottomPadForBar),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(key = "cinema_hero_stage") {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (state.heroItems.isNotEmpty()) {
                                CinemaHeroCarousel(
                                    items = state.heroItems,
                                    isWide = isWide,
                                    heroHeight = heroHeight,
                                    onPlayClick = onDirectPlayMedia,
                                    onMoreInfoClick = onOpenDetail,
                                )
                            } else {
                                Spacer(Modifier.height(74.dp))
                            }
                            OttFloatingTopOverlay(
                                isWide = isWide,
                                activeTab = state.activeTab,
                                isRefreshing = state.isRefreshing,
                                onBack = onBack,
                                onRefresh = onRefresh,
                                onOpenSearch = { onSelectTab(OttHomeTab.DISCOVER) },
                                onSelectTab = onSelectTab,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .statusBarsPadding(),
                            )
                        }
                    }

                    if (state.continueWatching.isNotEmpty()) {
                        item(key = "row_continue_watching") {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                OttSectionHeader(
                                    title = "Continue Watching",
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    items(
                                        items = state.continueWatching,
                                        key = { it.mediaId },
                                        contentType = { "cw_card" },
                                    ) { cw ->
                                        val isVanishing = vanishingContinueId == cw.mediaId
                                        OttDustVanishContainer(
                                            isVanishing = isVanishing,
                                            targetWidth = cwWidth,
                                            onVanishComplete = { onVanishContinueComplete(cw.mediaId) },
                                        ) {
                                            OttContinueWatchingCard(
                                                item = cw,
                                                cardWidth = cwWidth,
                                                onClick = { if (!isVanishing) onResumeContinue(cw) },
                                                onLongClick = { if (!isVanishing) onHoldContinue(cw) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Strict Category Jump Bar on Home
                    item(key = "home_strict_tab_bar") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val quickTabs = listOf(
                                OttHomeTab.HOME to "All",
                                OttHomeTab.MOVIES to "Movies",
                                OttHomeTab.SERIES to "TV Series",
                                OttHomeTab.KDRAMA to "K-Dramas",
                                OttHomeTab.ANIME to "Anime",
                                OttHomeTab.KIDS to "Kids",
                                OttHomeTab.LIVE_TV to "Live TV",
                                OttHomeTab.MY_LIST to "My List",
                            )
                            items(quickTabs, key = { it.first.name }) { (tab, label) ->
                                val selected = state.activeTab == tab
                                val interaction = remember { MutableInteractionSource() }
                                val focused by interaction.collectIsFocusedAsState()
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(
                                            if (selected) {
                                                Brush.horizontalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE6EEFF)))
                                            } else {
                                                Brush.horizontalGradient(listOf(OttStudioPalette.CardSurface, OttStudioPalette.CardSurface))
                                            },
                                        )
                                        .border(
                                            width = if (focused) 2.dp else 1.dp,
                                            color = if (focused) Color.White else OttStudioPalette.BorderHairline,
                                            shape = CircleShape,
                                        )
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .focusable(interactionSource = interaction)
                                        .clickable(
                                            interactionSource = interaction,
                                            indication = null,
                                        ) { onSelectTab(tab) }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) OttStudioPalette.DarkInk else OttStudioPalette.TextSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    if (state.providerOptions.isNotEmpty()) {
                        item(key = "row_providers") {
                            OttProvidersRail(
                                providers = state.providerOptions,
                                selectedKey = state.selectedProviderKey,
                                isWide = isWide,
                                onSelectProvider = onSelectProvider,
                            )
                        }
                    }

                    if (!state.selectedProviderKey.isNullOrBlank() && state.selectedProviderItems.isNotEmpty()) {
                        val provName = state.providerOptions
                            .firstOrNull { it.key == state.selectedProviderKey }
                            ?.name
                            ?: "Platform"
                        item(key = "row_selected_provider_${state.selectedProviderKey}") {
                            MovieCategoryRow(
                                title = "$provName Highlights",
                                items = state.selectedProviderItems,
                                cardWidth = cardWidth,
                                onOpenDetail = onOpenDetail,
                                onHoldPoster = onHoldPoster,
                                onSeeAllClick = {
                                    onSelectProvider(state.selectedProviderKey)
                                },
                            )
                        }
                    }

                    // Dynamic AIOMetadata / Manifest Catalog Rows on top (with non-blocking skeleton shimmer while loading)
                    if (state.isLoadingDynamicCatalog && state.dynamicCatalogRows.isEmpty()) {
                        item(key = "row_dynamic_skeleton") {
                            MovieCategoryRowSkeleton(cardWidth = cardWidth)
                        }
                    }
                    state.dynamicCatalogRows.forEach { dynRow ->
                        if (dynRow.items.isNotEmpty()) {
                            item(key = dynRow.rowId) {
                                MovieCategoryRow(
                                    title = dynRow.title,
                                    items = dynRow.items,
                                    cardWidth = cardWidth,
                                    onOpenDetail = onOpenDetail,
                                    onHoldPoster = onHoldPoster,
                                    onSeeAllClick = {
                                        onOpenSection(dynRow.rowId, dynRow.title, dynRow.items)
                                    },
                                )
                            }
                        }
                    }

                    val organizedHomeRows = listOf(
                        Triple("row_trending", "Trending Now", state.trendingRow),
                        Triple("row_featured_movies", "Featured Movies", state.featuredMoviesRow),
                        Triple("row_featured_series", "Featured Series", state.featuredSeriesRow),
                        Triple("row_indian_tv", "Indian TV Shows (CID, TMKOC & More)", state.indianTvRow),
                        Triple("row_kdramas", "K-Dramas & Korean Hits", state.kdramasRow),
                        Triple("row_new_movies_2026", "New Movies 2026", state.newMovies2026Row),
                        Triple("row_new_series_2026", "New Series 2026", state.newSeries2026Row),
                        Triple("row_bollywood_hindi", "Bollywood & Hindi Hits", state.bollywoodRow),
                        Triple("row_south_indian", "South Indian & Hindi Dubbed", state.southIndianRow),
                        Triple("row_popular_movies", "Popular Movies", state.popularMoviesRow),
                        Triple("row_popular_series", "Popular Series", state.popularSeriesRow),
                        Triple("row_top_dramas", "Top Rated Dramas", state.topDramasRow),
                        Triple("row_action_movies", "Action Movies", state.actionMoviesRow),
                        Triple("row_action_series", "Action Series", state.actionSeriesRow),
                        Triple("row_comedy_series", "Comedy Series", state.comedySeriesRow),
                        Triple("row_horror_series", "Horror & Mystery Series", state.horrorSeriesRow),
                        Triple("row_scifi_movies", "Sci-Fi Movies", state.scifiMoviesRow),
                        Triple("row_animation_movies", "Animation Movies", state.animationMoviesRow),
                        Triple("row_animation_series", "Animation Series", state.animationSeriesRow),
                        Triple("row_indian_kids_cartoons", "Hindi Cartoons & Kids", state.indianKidsCartoonsRow),
                        Triple("row_anime", "Anime", state.animeRow),
                        Triple("row_kids", "Kids & Family", state.kidsRow),
                    )
                    organizedHomeRows.forEach { (rowKey, rowTitle, rowItems) ->
                        if (rowItems.isNotEmpty()) {
                            item(key = rowKey) {
                                MovieCategoryRow(
                                    title = rowTitle,
                                    items = rowItems,
                                    cardWidth = cardWidth,
                                    onOpenDetail = onOpenDetail,
                                    onHoldPoster = onHoldPoster,
                                    onSeeAllClick = {
                                        onOpenSection(rowKey, rowTitle, rowItems)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        }

        if (!isWide) {
            SnvTwoTierBottomNavigation(
                activeTab = state.activeTab,
                showCategoryCapsule = state.searchQuery.isBlank(),
                onSelectTab = onSelectTab,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun OttWideCapsuleNav(
    activeTab: OttHomeTab,
    onSelectTab: (OttHomeTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val navTabs = remember {
        listOf(
            OttHomeTab.HOME to Icons.Outlined.Home,
            OttHomeTab.MOVIES to Icons.Outlined.Movie,
            OttHomeTab.SERIES to Icons.Outlined.Tv,
            OttHomeTab.KDRAMA to Icons.Outlined.FavoriteBorder,
            OttHomeTab.ANIME to Icons.Outlined.AutoAwesome,
            OttHomeTab.KIDS to Icons.Outlined.ChildCare,
            OttHomeTab.LIVE_TV to Icons.Outlined.LiveTv,
            OttHomeTab.MY_LIST to Icons.Outlined.BookmarkBorder,
        )
    }
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier,
    ) {
        Surface(
            color = Color(0xC8121520),
            shape = CircleShape,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
            shadowElevation = 0.dp,
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(navTabs, key = { it.first.name }) { (tab, icon) ->
                    val selected = activeTab == tab
                    val interaction = remember { MutableInteractionSource() }
                    val focused by interaction.collectIsFocusedAsState()
                    val hovered by interaction.collectIsHoveredAsState()
                    val scale by animateFloatAsState(
                        targetValue = if (focused) 1.04f else 1f,
                        animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
                        label = "wideNavScale_${tab.name}",
                    )
                    val label = if (tab == OttHomeTab.SERIES) "Series" else tab.label
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .clip(CircleShape)
                            .background(
                                when {
                                    selected -> OttStudioPalette.StarkWhite
                                    hovered -> Color.White.copy(alpha = 0.12f)
                                    else -> Color.Transparent
                                },
                            )
                            .border(
                                width = if (focused) 2.dp else 0.dp,
                                color = if (focused) Color(0xFF38BDF8) else Color.Transparent,
                                shape = CircleShape,
                            )
                            .pointerHoverIcon(PointerIcon.Hand)
                            .hoverable(interaction)
                            .focusable(interactionSource = interaction)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                            ) { onSelectTab(tab) }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) OttStudioPalette.DarkInk else OttStudioPalette.TextSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = label,
                            color = if (selected) OttStudioPalette.DarkInk else OttStudioPalette.TextPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OttHeaderToolbar(
    isWide: Boolean,
    activeTab: OttHomeTab,
    isRefreshing: Boolean = false,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectTab: (OttHomeTab) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = if (isWide) 8.dp else 12.dp),
    ) {
        CircleGlassIconBtn(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
        if (isWide && activeTab == OttHomeTab.HOME) {
            OttWideCapsuleNav(
                activeTab = activeTab,
                onSelectTab = onSelectTab,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        CircleGlassIconBtn(
            icon = Icons.Outlined.Search,
            contentDescription = "Search",
            activeHighlighted = activeTab == OttHomeTab.DISCOVER,
            onClick = { onSelectTab(OttHomeTab.DISCOVER) },
        )
        OttAnimatedRefreshBtn(isRefreshing = isRefreshing, onClick = onRefresh)
    }
}

@Composable
private fun OttScrollableSubpageTopBar(
    activeTab: OttHomeTab,
    isRefreshing: Boolean = false,
    showSearch: Boolean = true,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSearch: () -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 6.dp),
    ) {
        CircleGlassIconBtn(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
        Spacer(Modifier.weight(1f))
        if (showSearch) {
            CircleGlassIconBtn(
                icon = Icons.Outlined.Search,
                contentDescription = "Search",
                activeHighlighted = activeTab == OttHomeTab.DISCOVER,
                onClick = onOpenSearch,
            )
        }
        OttAnimatedRefreshBtn(isRefreshing = isRefreshing, onClick = onRefresh)
    }
}

@Composable
private fun OttFloatingTopOverlay(
    isWide: Boolean,
    activeTab: OttHomeTab,
    isRefreshing: Boolean = false,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSearch: () -> Unit,
    onSelectTab: (OttHomeTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (isWide) 24.dp else 18.dp, vertical = if (isWide) 12.dp else 12.dp),
    ) {
        CircleGlassIconBtn(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
        if (isWide && activeTab == OttHomeTab.HOME) {
            CircleGlassIconBtn(
                icon = Icons.Outlined.Search,
                contentDescription = "Search",
                activeHighlighted = false,
                onClick = onOpenSearch,
            )
            OttWideCapsuleNav(
                activeTab = activeTab,
                onSelectTab = onSelectTab,
                modifier = Modifier.weight(1f),
            )
            OttTopClockBadge()
        } else {
            Spacer(Modifier.weight(1f))
            CircleGlassIconBtn(
                icon = Icons.Outlined.Search,
                contentDescription = "Search",
                activeHighlighted = activeTab == OttHomeTab.DISCOVER,
                onClick = onOpenSearch,
            )
        }
        OttAnimatedRefreshBtn(isRefreshing = isRefreshing, onClick = onRefresh)
    }
}

@Composable
private fun OttTopClockBadge() {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            val sleepMs = (60_000L - (nowMs % 60_000L)).coerceIn(5_000L, 60_000L)
            delay(sleepMs)
        }
    }
    val timeText = remember(nowMs / 60_000L) {
        SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date(nowMs))
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0x99121520))
            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            text = timeText,
            color = OttStudioPalette.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(11.dp)
                .background(Color.White.copy(alpha = 0.22f)),
        )
        Text(
            text = "SNV TV",
            color = OttStudioPalette.TextSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
        )
    }
}

@Composable
private fun CinemaHeroCarousel(
    items: List<UnifiedMedia>,
    isWide: Boolean,
    heroHeight: Dp = if (isWide) 420.dp else 420.dp,
    onPlayClick: (UnifiedMedia) -> Unit,
    onMoreInfoClick: (UnifiedMedia) -> Unit,
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }
    val pagerState = rememberPagerState(pageCount = { items.size })

    LaunchedEffect(items.size) {
        if (items.size <= 1) return@LaunchedEffect
        while (true) {
            delay(6_000L)
            val next = (pagerState.currentPage + 1) % items.size
            pagerState.animateScrollToPage(next)
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight),
        ) { page ->
            val media = items[page]
            val artUrl = OttImageUrlHelper.optimizeBackdrop(media.backdrop.ifBlank { media.poster })
            Box(modifier = Modifier.fillMaxSize()) {
                if (artUrl.isNotBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(artUrl)
                            .crossfade(200)
                            .bitmapConfig(android.graphics.Bitmap.Config.RGB_565)
                            .build(),
                        imageLoader = imageLoader,
                        contentDescription = media.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (isWide) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    0.00f to Color(0xEC07080C),
                                    0.38f to Color(0xAE07080C),
                                    0.70f to Color(0x2807080C),
                                    1.00f to Color.Transparent,
                                ),
                            ),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color(0x88090A0D),
                                0.35f to Color(0x22090A0D),
                                0.72f to Color(0xCC090A0D),
                                1f to OttStudioPalette.Background,
                            ),
                        ),
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(if (isWide) 0.56f else 1f)
                        .padding(horizontal = if (isWide) 28.dp else 20.dp, vertical = 18.dp),
                ) {
                    val typeLabel = when (media.type) {
                        MediaType.MOVIE -> "MOVIE"
                        MediaType.SERIES -> "SERIES"
                        MediaType.ANIME -> "ANIME"
                        MediaType.KIDS -> "KIDS"
                        MediaType.LIVE_TV -> "LIVE TV"
                        MediaType.UNKNOWN -> ""
                    }
                    val eyebrow = buildList {
                        add("#${page + 1} TRENDING")
                        if (typeLabel.isNotEmpty()) add(typeLabel)
                        media.year?.let { add(it.toString()) }
                    }.joinToString(" · ")

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(OttStudioPalette.BrandRed),
                        )
                        Text(
                            text = eyebrow,
                            color = OttStudioPalette.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.08.em,
                            maxLines = 1,
                        )
                    }

                    if (media.logoUrl.isNotBlank()) {
                        var logoFailed by remember(media.id, media.logoUrl) { mutableStateOf(false) }
                        if (!logoFailed) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(media.logoUrl)
                                    .crossfade(200)
                                    .build(),
                                imageLoader = imageLoader,
                                contentDescription = media.title,
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.BottomStart,
                                onError = { logoFailed = true },
                                modifier = Modifier
                                    .widthIn(min = 120.dp, max = if (isWide) 290.dp else 230.dp)
                                    .heightIn(min = 42.dp, max = if (isWide) 92.dp else 76.dp),
                            )
                        } else {
                            Text(
                                text = media.title,
                                color = OttStudioPalette.StarkWhite,
                                fontSize = if (isWide) 32.sp else 26.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.02).em,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        Text(
                            text = media.title,
                            color = OttStudioPalette.StarkWhite,
                            fontSize = if (isWide) 32.sp else 26.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.02).em,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    val metaLine = buildList {
                        when (media.type) {
                            MediaType.MOVIE -> add("Movie")
                            MediaType.SERIES, MediaType.ANIME -> add("Series")
                            MediaType.KIDS -> add("Kids")
                            else -> Unit
                        }
                        if (media.runtimeMinutes > 0) add("${media.runtimeMinutes}m")
                        media.year?.let { add(it.toString()) }
                        if (media.genres.isNotEmpty() && media.runtimeMinutes <= 0) {
                            addAll(media.genres.take(2))
                        }
                    }.joinToString(" · ")
                    if (metaLine.isNotBlank()) {
                        Text(
                            text = metaLine,
                            color = OttStudioPalette.TextSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (media.rating > 0.0 || media.certification.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (media.rating > 0.0) {
                                ImdbRatingBadge(media.rating)
                            }
                            if (media.certification.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(5.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = media.certification,
                                        color = OttStudioPalette.StarkWhite,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    if (media.synopsis.isNotBlank()) {
                        Text(
                            text = media.synopsis,
                            color = OttStudioPalette.TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(Modifier.height(2.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OttPrimaryButton(
                            label = "Play",
                            icon = Icons.Outlined.PlayArrow,
                            filledWhite = true,
                            onClick = { onPlayClick(media) },
                        )
                        OttPrimaryButton(
                            label = "More Info",
                            icon = Icons.Outlined.Info,
                            filledWhite = false,
                            onClick = { onMoreInfoClick(media) },
                        )
                    }
                }
            }
        }

        if (items.size > 1) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(
                    6.dp,
                    if (isWide) Alignment.End else Alignment.CenterHorizontally,
                ),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isWide) 28.dp else 20.dp, vertical = 6.dp),
            ) {
                repeat(items.size) { idx ->
                    val active = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .width(if (active) 22.dp else 6.dp)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(if (active) OttStudioPalette.StarkWhite else OttStudioPalette.BorderStrong),
                    )
                }
            }
        }
    }
}

@Composable
private fun AnimeShowcaseScreenContent(
    state: MovieHomeUiState,
    isWide: Boolean,
    heroHeight: Dp,
    cardWidth: Dp,
    bottomPad: Dp,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSearch: () -> Unit,
    onSelectTab: (OttHomeTab) -> Unit,
    onDirectPlayMedia: (UnifiedMedia) -> Unit,
    onOpenDetail: (UnifiedMedia) -> Unit,
    onHoldPoster: (UnifiedMedia) -> Unit,
    onOpenSection: (String, String, List<UnifiedMedia>) -> Unit,
    onLoadMoreAnime: () -> Unit,
) {
    val dynamicAnimeRows = remember(state.dynamicCatalogRows) {
        state.dynamicCatalogRows.filter { dyn ->
            dyn.items.isNotEmpty() && (
                dyn.catalogType.equals("anime", ignoreCase = true) ||
                    dyn.title.contains("kitsu", ignoreCase = true) ||
                    dyn.title.contains("anime", ignoreCase = true)
                )
        }
    }
    val hasDynamicTrending = dynamicAnimeRows.any {
        it.title.contains("trending", ignoreCase = true) || it.title.contains("kitsu", ignoreCase = true)
    }

    val animeRows = remember(
        dynamicAnimeRows,
        hasDynamicTrending,
        state.animeTrendingRow,
        state.animeHindiDubRow,
        state.animePopularRow,
        state.animeTopRatedRow,
        state.animeNewRow,
        state.animeActionRow,
        state.animeFantasyRow,
        state.animeComedyRow,
        state.animeMoviesRow,
        state.animeRow,
    ) {
        buildList {
            dynamicAnimeRows.forEach { dyn ->
                add(Triple(dyn.rowId, dyn.title, dyn.items))
            }
            if (!hasDynamicTrending && state.animeTrendingRow.isNotEmpty()) {
                add(Triple("row_anime_trending", "Kitsu Trending", state.animeTrendingRow))
            }
            if (state.animeHindiDubRow.isNotEmpty()) {
                add(Triple("row_anime_hindi", "Hindi Dub Anime & Cartoons", state.animeHindiDubRow))
            }
            if (state.animePopularRow.isNotEmpty()) {
                add(Triple("row_anime_popular", "Popular Anime", state.animePopularRow))
            }
            if (state.animeTopRatedRow.isNotEmpty()) {
                add(Triple("row_anime_top_rated", "Top Rated Anime", state.animeTopRatedRow))
            }
            if (state.animeNewRow.isNotEmpty()) {
                add(Triple("row_anime_new", "New Anime", state.animeNewRow))
            }
            if (state.animeActionRow.isNotEmpty()) {
                add(Triple("row_anime_action", "Action & Shonen", state.animeActionRow))
            }
            if (state.animeFantasyRow.isNotEmpty()) {
                add(Triple("row_anime_fantasy", "Fantasy & Supernatural", state.animeFantasyRow))
            }
            if (state.animeComedyRow.isNotEmpty()) {
                add(Triple("row_anime_comedy", "Comedy & Drama", state.animeComedyRow))
            }
            if (state.animeMoviesRow.isNotEmpty()) {
                add(Triple("row_anime_movies", "Anime Movies", state.animeMoviesRow))
            }
            if (isEmpty() && state.animeRow.isNotEmpty()) {
                add(Triple("row_anime", "All Anime", state.animeRow))
            }
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(listState, animeRows.size, state.isLoadingMore, state.canLoadMore) {
        snapshotFlow {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && last >= total - 2
        }
            .distinctUntilChanged()
            .collect { nearBottom ->
                if (nearBottom && !state.isLoadingMore && state.canLoadMore) {
                    onLoadMoreAnime()
                }
            }
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(22.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "anime_hero_stage") {
            Box(modifier = Modifier.fillMaxWidth()) {
                if (state.heroItems.isNotEmpty()) {
                    CinemaHeroCarousel(
                        items = state.heroItems,
                        isWide = isWide,
                        heroHeight = heroHeight,
                        onPlayClick = onDirectPlayMedia,
                        onMoreInfoClick = onOpenDetail,
                    )
                } else {
                    Spacer(Modifier.height(74.dp))
                }
                OttFloatingTopOverlay(
                    isWide = isWide,
                    activeTab = OttHomeTab.ANIME,
                    isRefreshing = state.isRefreshing,
                    onBack = onBack,
                    onRefresh = onRefresh,
                    onOpenSearch = onOpenSearch,
                    onSelectTab = onSelectTab,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding(),
                )
            }
        }

        if (animeRows.isEmpty()) {
            item(key = "anime_empty_state") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    OttCompactErrorCard(
                        title = "No Anime Loaded Yet",
                        message = "Tap Refresh to sync Kitsu & Anime catalogs.",
                        primaryLabel = "Refresh",
                        onPrimaryClick = onRefresh,
                    )
                }
            }
        } else {
            animeRows.forEach { (rowKey, rowTitle, rowItems) ->
                item(key = "anime_$rowKey") {
                    MovieCategoryRow(
                        title = rowTitle,
                        items = rowItems,
                        cardWidth = cardWidth,
                        onOpenDetail = onOpenDetail,
                        onHoldPoster = onHoldPoster,
                        onSeeAllClick = {
                            onOpenSection(rowKey, rowTitle, rowItems)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveTvOttScreenContent(
    channels: List<UnifiedMedia>,
    groups: List<String>,
    activeGroup: String,
    isWide: Boolean,
    isRefreshing: Boolean,
    bottomPad: Dp,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectTab: (OttHomeTab) -> Unit,
    onSelectGroup: (String) -> Unit,
    onPlayChannel: (UnifiedMedia) -> Unit,
) {
    var channelQuery by remember { mutableStateOf("") }

    val displayedChannels = remember(channels, channelQuery) {
        val q = channelQuery.trim()
        if (q.isEmpty()) {
            channels
        } else {
            channels.filter { ch ->
                ch.title.contains(q, ignoreCase = true) ||
                    ch.channelGroup.contains(q, ignoreCase = true)
            }
        }
    }

    val gridState = rememberLazyGridState()
    val columns = if (isWide) GridCells.Adaptive(minSize = 200.dp) else GridCells.Fixed(2)

    LazyVerticalGrid(
        state = gridState,
        columns = columns,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        item(
            key = "live_top_bar",
            span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
        ) {
            OttScrollableSubpageTopBar(
                activeTab = OttHomeTab.LIVE_TV,
                isRefreshing = isRefreshing,
                onBack = onBack,
                onRefresh = onRefresh,
                onOpenSearch = { onSelectTab(OttHomeTab.DISCOVER) },
            )
        }

        item(
            key = "live_hdr_title",
            span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
        ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Live TV",
                        color = OttStudioPalette.TextPrimary,
                        fontSize = if (isWide) 24.sp else 26.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.02).em,
                    )
                    if (displayedChannels.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF131822))
                                .border(1.dp, Color(0xFF263145), CircleShape)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(OttStudioPalette.Emerald),
                            )
                            Text(
                                text = "${displayedChannels.size} Channels",
                                color = OttStudioPalette.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            item(
                key = "live_hdr_search",
                span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF14161D))
                        .border(1.dp, OttStudioPalette.BorderHairline, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = OttStudioPalette.TextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                    BasicTextField(
                        value = channelQuery,
                        onValueChange = { channelQuery = it },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = OttStudioPalette.TextPrimary,
                            fontSize = 14.sp,
                        ),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(OttStudioPalette.StarkWhite),
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (channelQuery.isEmpty()) {
                                    Text(
                                        text = "Filter channels (Sports, News, Kids, Movies)...",
                                        color = OttStudioPalette.TextMuted,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                inner()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (channelQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear",
                            tint = OttStudioPalette.TextSecondary,
                            modifier = Modifier
                                .size(17.dp)
                                .clickable { channelQuery = "" },
                        )
                    }
                }
            }

            if (groups.size > 1) {
                item(
                    key = "live_hdr_groups",
                    span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(groups, key = { it }) { group ->
                            val selected = activeGroup.equals(group, ignoreCase = true)
                            val interaction = remember { MutableInteractionSource() }
                            val focused by interaction.collectIsFocusedAsState()
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) OttStudioPalette.StarkWhite else OttStudioPalette.CardSurface)
                                    .border(
                                        width = if (focused) 2.dp else 1.dp,
                                        color = if (focused) Color.White else OttStudioPalette.BorderHairline,
                                        shape = CircleShape,
                                    )
                                    .focusable(interactionSource = interaction)
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = null,
                                    ) { onSelectGroup(group) }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = group,
                                    color = if (selected) OttStudioPalette.DarkInk else OttStudioPalette.TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }

            if (displayedChannels.isEmpty()) {
                item(
                    key = "live_empty_card",
                    span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (channelQuery.isNotBlank()) {
                            OttCompactErrorCard(
                                title = "No Matching Channels",
                                message = "No live channels matched \"$channelQuery\".",
                                primaryLabel = "Clear Filter",
                                onPrimaryClick = { channelQuery = "" },
                            )
                        } else {
                            OttCompactErrorCard(
                                title = "No Live Channels Loaded",
                                message = "Configure a Live TV addon or M3U feed under ott.repositories, or tap Refresh Feeds.",
                                primaryLabel = "Refresh Feeds",
                                onPrimaryClick = onRefresh,
                            )
                        }
                    }
                }
            } else {
                items(
                    items = displayedChannels,
                    key = { "ott_live_${it.id}" },
                    contentType = { "live_channel" },
                ) { ch ->
                    OttLiveChannelCard(
                        channel = ch,
                        onClick = { onPlayChannel(ch) },
                    )
                }
            }
        }
}

@Composable
private fun StrictGridScreenContent(
    title: String,
    items: List<UnifiedMedia>,
    emptyText: String,
    isWide: Boolean,
    cardWidth: Dp,
    bottomPad: Dp,
    activeTab: OttHomeTab,
    isRefreshing: Boolean,
    subFilters: List<String> = emptyList(),
    activeSubFilter: String = "All",
    onSelectSubFilter: (String) -> Unit = {},
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectTab: (OttHomeTab) -> Unit,
    onOpenDetail: (UnifiedMedia) -> Unit,
    onHoldPoster: (UnifiedMedia) -> Unit = {},
    isLoadingMore: Boolean = false,
    canLoadMore: Boolean = false,
    onLoadMore: () -> Unit = {},
) {
    val gridState = remember(activeTab) { LazyGridState() }
    if (activeTab != OttHomeTab.MY_LIST && canLoadMore && items.isNotEmpty()) {
        LaunchedEffect(gridState, items.size, isLoadingMore, canLoadMore, activeTab) {
            snapshotFlow {
                val info = gridState.layoutInfo
                val total = info.totalItemsCount
                val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                total > 0 && lastVisible >= total - 8
            }
                .distinctUntilChanged()
                .collect { nearBottom ->
                    if (nearBottom && !isLoadingMore && canLoadMore) {
                        onLoadMore()
                    }
                }
        }
    }

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = cardWidth),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        item(
            key = "strict_top_bar_$activeTab",
            span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
        ) {
            OttScrollableSubpageTopBar(
                activeTab = activeTab,
                isRefreshing = isRefreshing,
                onBack = onBack,
                onRefresh = onRefresh,
                onOpenSearch = { onSelectTab(OttHomeTab.DISCOVER) },
            )
        }

        item(
            key = "strict_hdr_$activeTab",
            span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
        ) {
            OttSectionHeader(title = title)
        }

            if (subFilters.size > 1) {
                item(
                    key = "strict_subs_$activeTab",
                    span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(subFilters, key = { "${activeTab.name}_sub_$it" }) { sub ->
                            val selected = activeSubFilter.equals(sub, ignoreCase = true)
                            val interaction = remember { MutableInteractionSource() }
                            val focused by interaction.collectIsFocusedAsState()
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) OttStudioPalette.StarkWhite else OttStudioPalette.CardSurface)
                                    .border(
                                        width = if (focused) 2.dp else 1.dp,
                                        color = if (focused) Color(0xFF38BDF8) else OttStudioPalette.BorderHairline,
                                        shape = CircleShape,
                                    )
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .focusable(interactionSource = interaction)
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = null,
                                    ) { onSelectSubFilter(sub) }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = sub,
                                    color = if (selected) OttStudioPalette.DarkInk else OttStudioPalette.TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            if (items.isEmpty()) {
                item(
                    key = "strict_empty_$activeTab",
                    span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 36.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = emptyText,
                            color = OttStudioPalette.TextMuted,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                items(
                    items = items,
                    key = { "${title}_${it.id}" },
                    contentType = { "poster" },
                ) { media ->
                    OttPosterCard(
                        media = media,
                        cardWidth = cardWidth,
                        onClick = { onOpenDetail(media) },
                        onLongClick = { onHoldPoster(media) },
                    )
                }
                if (activeTab != OttHomeTab.MY_LIST && isLoadingMore) {
                    item(
                        key = "load_more_$title",
                        span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                        ) {
                            androidx.compose.material3.CircularProgressIndicator(
                                color = OttStudioPalette.StarkWhite,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Loading more titles...",
                                color = OttStudioPalette.TextMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
}

@Composable
private fun DiscoverScreenContent(
    state: MovieHomeUiState,
    isWide: Boolean,
    cardWidth: Dp,
    bottomPad: Dp,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectTab: (OttHomeTab) -> Unit,
    onSelectCategory: (OttHomeCategoryFilter) -> Unit,
    onSelectGenre: (String) -> Unit,
    onSelectCountry: (DiscoverCountryOption) -> Unit,
    onSelectSort: (DiscoverSortOption) -> Unit,
    onClearFilters: () -> Unit,
    onLoadMoreDiscover: () -> Unit,
    onSearchChange: (String) -> Unit,
    onOpenDetail: (UnifiedMedia) -> Unit,
    onHoldPoster: (UnifiedMedia) -> Unit = {},
) {
    var showCountryMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var localQuery by remember { mutableStateOf(state.searchQuery) }
    var lastTypedAtMs by remember { mutableLongStateOf(0L) }
    var searchFocused by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(state.searchQuery) {
        if (state.searchQuery != localQuery && (SystemClock.uptimeMillis() - lastTypedAtMs) > 750L) {
            localQuery = state.searchQuery
        }
    }

    val discoverGridState = rememberLazyGridState()
    LaunchedEffect(state.activeCategory, state.activeGenre, state.discoverCountry, state.discoverSort) {
        if (discoverGridState.firstVisibleItemIndex > 1) {
            discoverGridState.scrollToItem(0)
        }
    }

    if (state.searchQuery.isBlank() && state.canLoadMoreDiscover) {
        LaunchedEffect(discoverGridState, state.discoverGrid.size, state.isLoadingMoreDiscover, state.canLoadMoreDiscover) {
            snapshotFlow {
                val info = discoverGridState.layoutInfo
                val total = info.totalItemsCount
                val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                total > 0 && lastVisible >= total - 8
            }
                .distinctUntilChanged()
                .collect { nearBottom ->
                    if (nearBottom && !state.isLoadingMoreDiscover && state.canLoadMoreDiscover) {
                        onLoadMoreDiscover()
                    }
                }
        }
    }

    val gridCols = if (isWide) GridCells.Adaptive(minSize = cardWidth) else GridCells.Fixed(3)

    LazyVerticalGrid(
        state = discoverGridState,
        columns = gridCols,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        item(
            key = "disc_top_bar",
            span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
        ) {
            OttScrollableSubpageTopBar(
                activeTab = state.activeTab,
                isRefreshing = state.isRefreshing,
                showSearch = false,
                onBack = onBack,
                onRefresh = onRefresh,
            )
        }

        item(
            key = "disc_search_header",
            span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Search",
                        color = OttStudioPalette.TextPrimary,
                        fontSize = if (isWide) 24.sp else 26.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(OttStudioPalette.CardSurface)
                            .border(
                                width = if (searchFocused) 2.dp else 1.dp,
                                color = if (searchFocused) OttStudioPalette.StarkWhite else OttStudioPalette.BorderHairline,
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                runCatching { searchFocusRequester.requestFocus() }
                                keyboardController?.show()
                            }
                            .padding(horizontal = 14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = OttStudioPalette.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                        BasicTextField(
                            value = localQuery,
                            onValueChange = { next ->
                                lastTypedAtMs = SystemClock.uptimeMillis()
                                localQuery = next
                                onSearchChange(next)
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                            textStyle = TextStyle(
                                color = OttStudioPalette.TextPrimary,
                                fontSize = 14.sp,
                            ),
                            cursorBrush = SolidColor(OttStudioPalette.StarkWhite),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (localQuery.isEmpty()) {
                                        Text(
                                            text = "Search movies, CID, TMKOC, shows, anime...",
                                            color = OttStudioPalette.TextMuted,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    inner()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(searchFocusRequester)
                                .onFocusChanged { searchFocused = it.hasFocus },
                        )
                        if (state.isSearchingRemote) {
                            androidx.compose.material3.CircularProgressIndicator(
                                color = OttStudioPalette.StarkWhite,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        if (localQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear",
                                tint = OttStudioPalette.TextSecondary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable {
                                        lastTypedAtMs = SystemClock.uptimeMillis()
                                        localQuery = ""
                                        onSearchChange("")
                                    },
                            )
                        }
                    }

                    if (localQuery.isBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(18.dp)
                                        .clip(CircleShape)
                                        .background(OttStudioPalette.StarkWhite),
                                )
                                Text(
                                    text = "Discover",
                                    color = OttStudioPalette.TextPrimary,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Text(
                                text = "Explore movies, Indian TV series, anime & kids animation",
                                color = OttStudioPalette.TextMuted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Segmented Media Switcher (All / Movies / Series / Anime / Kids)
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF12141B))
                            .border(1.dp, OttStudioPalette.BorderHairline, RoundedCornerShape(16.dp))
                            .padding(4.dp),
                    ) {
                        items(OttHomeCategoryFilter.entries, key = { it.name }) { cat ->
                            val active = state.activeCategory == cat
                            val interaction = remember { MutableInteractionSource() }
                            val focused by interaction.collectIsFocusedAsState()
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (active) OttStudioPalette.StarkWhite else Color.Transparent)
                                    .border(
                                        width = if (focused && !active) 1.5.dp else 0.dp,
                                        color = if (focused && !active) Color.White else Color.Transparent,
                                        shape = RoundedCornerShape(12.dp),
                                    )
                                    .focusable(interactionSource = interaction)
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = null,
                                    ) { onSelectCategory(cat) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = cat.label,
                                    color = if (active) OttStudioPalette.DarkInk else OttStudioPalette.TextSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    if (localQuery.isBlank()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            item(key = "disc_country_btn") {
                                Box {
                                    val countryActive = state.discoverCountry != DiscoverCountryOption.ALL
                                    val interaction = remember { MutableInteractionSource() }
                                    val focused by interaction.collectIsFocusedAsState()
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (countryActive) OttStudioPalette.StarkWhite.copy(alpha = 0.14f) else OttStudioPalette.CardSurface)
                                            .border(
                                                width = if (focused) 2.dp else 1.dp,
                                                color = if (focused || countryActive) Color.White.copy(alpha = if (focused) 1f else 0.35f) else OttStudioPalette.BorderHairline,
                                                shape = CircleShape,
                                            )
                                            .focusable(interactionSource = interaction)
                                            .clickable(interactionSource = interaction, indication = null) {
                                                showCountryMenu = true
                                            }
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Tune,
                                            contentDescription = null,
                                            tint = OttStudioPalette.TextPrimary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = "Country: ${state.discoverCountry.label}",
                                            color = OttStudioPalette.TextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                        )
                                        Icon(
                                            imageVector = Icons.Outlined.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = OttStudioPalette.TextSecondary,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                    androidx.compose.material3.DropdownMenu(
                                        expanded = showCountryMenu,
                                        onDismissRequest = { showCountryMenu = false },
                                        containerColor = Color(0xFF171A24),
                                    ) {
                                        DiscoverCountryOption.entries.forEach { option ->
                                            androidx.compose.material3.DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = option.label,
                                                        color = if (state.discoverCountry == option) Color.White else OttStudioPalette.TextSecondary,
                                                        fontWeight = if (state.discoverCountry == option) FontWeight.Bold else FontWeight.Normal,
                                                    )
                                                },
                                                onClick = {
                                                    showCountryMenu = false
                                                    onSelectCountry(option)
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            item(key = "disc_sort_btn") {
                                Box {
                                    val interaction = remember { MutableInteractionSource() }
                                    val focused by interaction.collectIsFocusedAsState()
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(OttStudioPalette.CardSurface)
                                            .border(
                                                width = if (focused) 2.dp else 1.dp,
                                                color = if (focused) Color.White else OttStudioPalette.BorderHairline,
                                                shape = CircleShape,
                                            )
                                            .focusable(interactionSource = interaction)
                                            .clickable(interactionSource = interaction, indication = null) {
                                                showSortMenu = true
                                            }
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                    ) {
                                        Text(
                                            text = state.discoverSort.label,
                                            color = OttStudioPalette.TextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Icon(
                                            imageVector = Icons.Outlined.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = OttStudioPalette.TextSecondary,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                    androidx.compose.material3.DropdownMenu(
                                        expanded = showSortMenu,
                                        onDismissRequest = { showSortMenu = false },
                                        containerColor = Color(0xFF171A24),
                                    ) {
                                        DiscoverSortOption.entries.forEach { sortOpt ->
                                            androidx.compose.material3.DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = sortOpt.label,
                                                        color = if (state.discoverSort == sortOpt) Color.White else OttStudioPalette.TextSecondary,
                                                        fontWeight = if (state.discoverSort == sortOpt) FontWeight.Bold else FontWeight.Normal,
                                                    )
                                                },
                                                onClick = {
                                                    showSortMenu = false
                                                    onSelectSort(sortOpt)
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            items(state.availableGenres, key = { "disc_g_$it" }) { genre ->
                                val active = state.activeGenre.equals(genre, ignoreCase = true)
                                val interaction = remember { MutableInteractionSource() }
                                val focused by interaction.collectIsFocusedAsState()
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (active) OttStudioPalette.StarkWhite else OttStudioPalette.CardSurface)
                                        .border(
                                            width = if (focused) 2.dp else 1.dp,
                                            color = if (focused) Color.White else OttStudioPalette.BorderHairline,
                                            shape = CircleShape,
                                        )
                                        .focusable(interactionSource = interaction)
                                        .clickable(
                                            interactionSource = interaction,
                                            indication = null,
                                        ) { onSelectGenre(genre) }
                                        .padding(horizontal = 13.dp, vertical = 7.dp),
                                ) {
                                    Text(
                                        text = genre,
                                        color = if (active) OttStudioPalette.DarkInk else OttStudioPalette.TextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        val hasActiveFilters = state.discoverCountry != DiscoverCountryOption.ALL ||
                            state.activeGenre != "All" ||
                            state.activeCategory != OttHomeCategoryFilter.ALL ||
                            state.discoverSort != DiscoverSortOption.POPULAR
                        if (hasActiveFilters) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (state.discoverCountry != DiscoverCountryOption.ALL) {
                                    item(key = "tag_country") {
                                        ActiveFilterChip(
                                            label = state.discoverCountry.label,
                                            onRemove = { onSelectCountry(DiscoverCountryOption.ALL) },
                                        )
                                    }
                                }
                                if (state.activeCategory != OttHomeCategoryFilter.ALL) {
                                    item(key = "tag_category") {
                                        ActiveFilterChip(
                                            label = state.activeCategory.label,
                                            onRemove = { onSelectCategory(OttHomeCategoryFilter.ALL) },
                                        )
                                    }
                                }
                                if (state.activeGenre != "All") {
                                    item(key = "tag_genre") {
                                        ActiveFilterChip(
                                            label = state.activeGenre,
                                            onRemove = { onSelectGenre("All") },
                                        )
                                    }
                                }
                                if (state.discoverSort != DiscoverSortOption.POPULAR) {
                                    item(key = "tag_sort") {
                                        ActiveFilterChip(
                                            label = state.discoverSort.label,
                                            onRemove = { onSelectSort(DiscoverSortOption.POPULAR) },
                                        )
                                    }
                                }
                                item(key = "tag_clear_all") {
                                    val clearInteraction = remember { MutableInteractionSource() }
                                    val clearFocused by clearInteraction.collectIsFocusedAsState()
                                    Text(
                                        text = "Clear all",
                                        color = OttStudioPalette.TextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .border(
                                                width = if (clearFocused) 1.5.dp else 0.dp,
                                                color = if (clearFocused) Color.White else Color.Transparent,
                                                shape = CircleShape,
                                            )
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .focusable(interactionSource = clearInteraction)
                                            .clickable(
                                                interactionSource = clearInteraction,
                                                indication = null,
                                                onClick = onClearFilters,
                                            )
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (state.isLoadingDiscover && state.discoverGrid.isEmpty()) {
                items(9, key = { "disc_skel_$it" }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.667f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF14161D)),
                    )
                }
            } else if (state.discoverGrid.isEmpty()) {
                item(
                    key = "disc_empty",
                    span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (state.isSearchingRemote) "Searching catalog..." else "No matching movies or series found.",
                            color = OttStudioPalette.TextMuted,
                            fontSize = 14.sp,
                        )
                    }
                }
            } else {
                items(
                    items = state.discoverGrid,
                    key = { "disc_${it.id}" },
                    contentType = { "poster" },
                ) { media ->
                    ProviderGridPosterCard(
                        media = media,
                        onClick = { onOpenDetail(media) },
                        onLongClick = { onHoldPoster(media) },
                    )
                }
                if (state.isLoadingMoreDiscover) {
                    item(
                        key = "disc_load_more",
                        span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                        ) {
                            androidx.compose.material3.CircularProgressIndicator(
                                color = OttStudioPalette.StarkWhite,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Loading more...",
                                color = OttStudioPalette.TextMuted,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
        }
}

@Composable
private fun ActiveFilterChip(
    label: String,
    onRemove: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xFF1A1D26))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.25f),
                shape = CircleShape,
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .focusable(interactionSource = interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onRemove)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
        Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = "Remove",
            tint = Color.White.copy(alpha = 0.72f),
            modifier = Modifier.size(13.dp),
        )
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SnvTwoTierBottomNavigation(
    activeTab: OttHomeTab,
    showCategoryCapsule: Boolean,
    onSelectTab: (OttHomeTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    var categoryTrayExpanded by remember { mutableStateOf(false) }

    // Feather-light Obsidian, Electric Indigo & Cyan Glass palette (zero heavy blur/overdraw)
    val dockTopWash = Color(0xCC090B12)
    val dockSurface = Color(0xF50A0C14)
    val dockDeep = Color(0xFA07090F)
    val trayBorder = Brush.linearGradient(
        listOf(
            Color(0x667C6CF6),
            Color(0x38FFFFFF),
            Color(0x5538BDF8),
        ),
    )
    val snvIris = Color(0xFF7C6CF6)
    val snvIndigo = Color(0xFF6E6FF2)
    val snvSky = Color(0xFF38BDF8)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.background(
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.28f to dockTopWash,
                0.68f to dockSurface,
                1f to dockDeep,
            ),
        ),
    ) {
        // Expandable full Category Shelf triggered by the chevron (^) inside the floating capsule
        AnimatedVisibility(
            visible = showCategoryCapsule && categoryTrayExpanded,
            enter = fadeIn(tween(180)) + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut(tween(140)) + shrinkVertically(shrinkTowards = Alignment.Bottom),
        ) {
            Surface(
                color = Color(0xF50E111B),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, trayBorder),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .widthIn(max = 360.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(12.dp),
                ) {
                    val trayTabs = listOf(
                        OttHomeTab.HOME to "All",
                        OttHomeTab.SERIES to "TV Series",
                        OttHomeTab.MOVIES to "Movies",
                        OttHomeTab.KDRAMA to "K-Dramas",
                        OttHomeTab.ANIME to "Anime",
                        OttHomeTab.KIDS to "Kids & Cartoons",
                        OttHomeTab.LIVE_TV to "Live TV",
                    )
                    trayTabs.forEach { (tab, label) ->
                        val selected = activeTab == tab
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (selected) {
                                        Brush.horizontalGradient(listOf(snvIris, snvIndigo, snvSky))
                                    } else {
                                        Brush.horizontalGradient(listOf(Color(0xFF171C2A), Color(0xFF141824)))
                                    },
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) Color.White.copy(alpha = 0.36f) else Color.White.copy(alpha = 0.09f),
                                    shape = CircleShape,
                                )
                                .clickable {
                                    categoryTrayExpanded = false
                                    onSelectTab(tab)
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = label,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.84f),
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Top Floating Row: Frosted Quick-Category Capsule (TV | Movies | Kids | ^) + Live TV Orb
        if (showCategoryCapsule) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xEB141826),
                                    Color(0xE8101420),
                                    Color(0xEB151A2A),
                                ),
                            ),
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color(0x558B95FF),
                                    Color(0x2838BDF8),
                                    Color(0x1AFFFFFF),
                                ),
                            ),
                            shape = CircleShape,
                        ),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                    ) {
                        val quickCaps = listOf(
                            OttHomeTab.SERIES to "TV",
                            OttHomeTab.MOVIES to "Movies",
                            OttHomeTab.KIDS to "Kids",
                        )
                        quickCaps.forEach { (tab, label) ->
                            val selected = activeTab == tab
                            val labelColor by animateColorAsState(
                                targetValue = if (selected) Color(0xFF0A0D16) else Color.White.copy(alpha = 0.80f),
                                animationSpec = tween(170),
                                label = "capLabel",
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) {
                                            Brush.horizontalGradient(
                                                listOf(Color(0xFFFFFFFF), Color(0xFFE6EEFF)),
                                            )
                                        } else {
                                            Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                        },
                                    )
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        categoryTrayExpanded = false
                                        onSelectTab(tab)
                                    }
                                    .padding(horizontal = 13.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = label,
                                    color = labelColor,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .width(1.dp)
                                .height(16.dp)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Transparent,
                                            Color.White.copy(alpha = 0.24f),
                                            Color.Transparent,
                                        ),
                                    ),
                                ),
                        )

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(
                                    if (categoryTrayExpanded) Color(0x286E6FF2) else Color.Transparent,
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { categoryTrayExpanded = !categoryTrayExpanded },
                        ) {
                            Icon(
                                imageVector = if (categoryTrayExpanded) Icons.Outlined.KeyboardArrowDown else Icons.Outlined.KeyboardArrowUp,
                                contentDescription = "More categories",
                                tint = if (categoryTrayExpanded) snvSky else Color.White.copy(alpha = 0.88f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                // Circular Live TV Quick-Jump Companion Orb
                val liveActive = activeTab == OttHomeTab.LIVE_TV
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    if (liveActive) snvIris else Color(0xFF171D30),
                                    if (liveActive) snvSky else Color(0xFF0E121E),
                                ),
                            ),
                        )
                        .border(
                            width = if (liveActive) 1.5.dp else 1.dp,
                            brush = if (liveActive) {
                                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.78f), snvSky))
                            } else {
                                Brush.linearGradient(listOf(Color(0x5A6E6FF2), Color(0x4538BDF8)))
                            },
                            shape = CircleShape,
                        )
                        .clickable {
                            categoryTrayExpanded = false
                            onSelectTab(if (liveActive) OttHomeTab.HOME else OttHomeTab.LIVE_TV)
                        },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LiveTv,
                        contentDescription = "Live TV",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp),
                    )
                    if (!liveActive) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(9.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF22D3EE)),
                        )
                    }
                }
            }
        }

        // Bottom Docked Bar (Home / Search / Anime / Library with subtle indigo-cyan glow bar)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xF20B0E17), Color(0xFA07090F)),
                    ),
                )
                .navigationBarsPadding(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                Color(0x426E6FF2),
                                Color(0x5538BDF8),
                                Color(0x28FFFFFF),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 8.dp),
            ) {
                val homeSelected = activeTab == OttHomeTab.HOME ||
                    activeTab == OttHomeTab.SERIES ||
                    activeTab == OttHomeTab.MOVIES ||
                    activeTab == OttHomeTab.KDRAMA ||
                    activeTab == OttHomeTab.KIDS
                val searchSelected = activeTab == OttHomeTab.DISCOVER
                val animeSelected = activeTab == OttHomeTab.ANIME
                val listSelected = activeTab == OttHomeTab.MY_LIST

                SnvDockNavItem(
                    label = "Home",
                    icon = Icons.Outlined.Home,
                    selected = homeSelected,
                    accentStart = snvIris,
                    accentEnd = snvSky,
                    onClick = {
                        categoryTrayExpanded = false
                        onSelectTab(OttHomeTab.HOME)
                    },
                    modifier = Modifier.weight(1f),
                )
                SnvDockNavItem(
                    label = "Search",
                    icon = Icons.Outlined.Search,
                    selected = searchSelected,
                    accentStart = snvIris,
                    accentEnd = snvSky,
                    onClick = {
                        categoryTrayExpanded = false
                        onSelectTab(OttHomeTab.DISCOVER)
                    },
                    modifier = Modifier.weight(1f),
                )
                SnvDockNavItem(
                    label = "Anime",
                    icon = Icons.Outlined.AutoAwesome,
                    selected = animeSelected,
                    accentStart = snvIris,
                    accentEnd = snvSky,
                    onClick = {
                        categoryTrayExpanded = false
                        onSelectTab(OttHomeTab.ANIME)
                    },
                    modifier = Modifier.weight(1f),
                )
                SnvDockNavItem(
                    label = "Library",
                    icon = Icons.Outlined.BookmarkBorder,
                    selected = listSelected,
                    accentStart = snvIris,
                    accentEnd = snvSky,
                    isLibraryBadge = true,
                    onClick = {
                        categoryTrayExpanded = false
                        onSelectTab(OttHomeTab.MY_LIST)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SnvDockNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accentStart: Color,
    accentEnd: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLibraryBadge: Boolean = false,
) {
    val contentTint by animateColorAsState(
        targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.56f),
        animationSpec = tween(170),
        label = "dockTint",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(2.5.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(accentStart, accentEnd))),
            )
            Spacer(Modifier.height(4.dp))
        } else {
            Spacer(Modifier.height(6.5.dp))
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(if (selected) 44.dp else 30.dp)
                .height(26.dp)
                .clip(CircleShape)
                .background(
                    when {
                        selected -> Brush.horizontalGradient(
                            listOf(
                                accentStart.copy(alpha = 0.28f),
                                accentEnd.copy(alpha = 0.22f),
                            ),
                        )
                        isLibraryBadge -> Brush.horizontalGradient(
                            listOf(
                                accentStart.copy(alpha = 0.14f),
                                accentEnd.copy(alpha = 0.12f),
                            ),
                        )
                        else -> Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                    },
                )
                .then(
                    if (selected) {
                        Modifier.border(
                            width = 0.8.dp,
                            brush = Brush.horizontalGradient(
                                listOf(
                                    accentStart.copy(alpha = 0.55f),
                                    accentEnd.copy(alpha = 0.45f),
                                ),
                            ),
                            shape = CircleShape,
                        )
                    } else {
                        Modifier
                    },
                ),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentTint,
                modifier = Modifier.size(if (isLibraryBadge) 18.dp else 21.dp),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = contentTint,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun WatchlistScreenContent(
    state: MovieHomeUiState,
    isWide: Boolean,
    bottomPad: Dp,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectTab: (OttHomeTab) -> Unit,
    onSelectWatchlist: (String) -> Unit,
    onSetWatchlistFilter: (WatchlistFilterMode) -> Unit,
    onCreateWatchlist: (String) -> Unit,
    onRenameWatchlist: (String, String) -> Unit,
    onDeleteWatchlist: (String) -> Unit,
    onRemoveFromWatchlist: (String, String) -> Unit,
    onToggleCompleted: (String) -> Unit,
    onOpenDetail: (UnifiedMedia) -> Unit,
    onHoldPoster: (UnifiedMedia) -> Unit = {},
) {
    val activeList: UserWatchlist? = state.watchlists.firstOrNull { it.id == state.activeWatchlistId }
        ?: state.watchlists.firstOrNull()
    var isEditMode by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<UserWatchlist?>(null) }
    var deleteTarget by remember { mutableStateOf<UserWatchlist?>(null) }

    val progressByMedia = remember(state.continueWatching) {
        state.continueWatching.associateBy { it.mediaId }
    }

    val columns = if (isWide) GridCells.Adaptive(minSize = 148.dp) else GridCells.Fixed(3)
    LazyVerticalGrid(
        columns = columns,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(OttStudioPalette.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        item(
            key = "wl_top_bar",
            span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
        ) {
            OttScrollableSubpageTopBar(
                activeTab = state.activeTab,
                isRefreshing = state.isRefreshing,
                onBack = onBack,
                onRefresh = onRefresh,
                onOpenSearch = { onSelectTab(OttHomeTab.DISCOVER) },
            )
        }

        item(
            key = "wl_hdr_main",
            span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
        ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Library",
                            color = OttStudioPalette.TextPrimary,
                            fontSize = if (isWide) 26.sp else 30.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.03).em,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            LibraryHeaderIconButton(
                                icon = Icons.Outlined.Add,
                                contentDescription = "New Watchlist",
                                onClick = { showCreateDialog = true },
                            )
                            if (activeList != null) {
                                LibraryHeaderIconButton(
                                    icon = Icons.Outlined.Edit,
                                    contentDescription = "Rename List",
                                    onClick = { renameTarget = activeList },
                                )
                                if (state.savedItems.isNotEmpty() || isEditMode) {
                                    LibraryHeaderIconButton(
                                        icon = if (isEditMode) Icons.Outlined.Check else Icons.Outlined.Tune,
                                        contentDescription = if (isEditMode) "Done Editing" else "Manage Items",
                                        isActive = isEditMode,
                                        onClick = { isEditMode = !isEditMode },
                                    )
                                }
                                LibraryHeaderIconButton(
                                    icon = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete List",
                                    tintColor = Color(0xFFF87171),
                                    onClick = { deleteTarget = activeList },
                                )
                            }
                        }
                    }

                    if (state.watchlists.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            items(state.watchlists, key = { it.id }) { wl ->
                                val selected = activeList?.id == wl.id
                                val interaction = remember { MutableInteractionSource() }
                                val focused by interaction.collectIsFocusedAsState()
                                val pressed by interaction.collectIsPressedAsState()
                                val scale by animateFloatAsState(
                                    targetValue = when {
                                        pressed -> OttMotion.PRESS_SCALE
                                        focused -> 1.04f
                                        else -> 1f
                                    },
                                    animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
                                    label = "wlPill_${wl.id}",
                                )
                                Box(
                                    modifier = Modifier
                                        .graphicsLayer {
                                            scaleX = scale
                                            scaleY = scale
                                        }
                                        .clip(CircleShape)
                                        .background(if (selected) OttStudioPalette.StarkWhite else Color(0xFF0D0E12))
                                        .border(
                                            width = if (focused) 1.5.dp else 1.dp,
                                            color = when {
                                                focused -> OttStudioPalette.StarkWhite
                                                selected -> OttStudioPalette.StarkWhite
                                                else -> Color.White.copy(alpha = 0.14f)
                                            },
                                            shape = CircleShape,
                                        )
                                        .focusable(interactionSource = interaction)
                                        .clickable(
                                            interactionSource = interaction,
                                            indication = null,
                                        ) { onSelectWatchlist(wl.id) }
                                        .padding(horizontal = 18.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = wl.name,
                                        color = if (selected) OttStudioPalette.DarkInk else OttStudioPalette.TextSecondary.copy(alpha = 0.68f),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    if (activeList != null && (state.savedItems.isNotEmpty() || activeList.mediaIds.isNotEmpty())) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF111319))
                                .border(1.dp, OttStudioPalette.BorderHairline, RoundedCornerShape(12.dp))
                                .padding(4.dp),
                        ) {
                            WatchlistFilterMode.entries.forEach { mode ->
                                val active = state.activeWatchlistFilter == mode
                                val interaction = remember { MutableInteractionSource() }
                                val focused by interaction.collectIsFocusedAsState()
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (active) Color(0xFF222531) else Color.Transparent)
                                        .border(
                                            width = if (focused && !active) 1.dp else 0.dp,
                                            color = if (focused && !active) Color.White.copy(alpha = 0.5f) else Color.Transparent,
                                            shape = RoundedCornerShape(9.dp),
                                        )
                                        .focusable(interactionSource = interaction)
                                        .clickable(
                                            interactionSource = interaction,
                                            indication = null,
                                        ) { onSetWatchlistFilter(mode) }
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                ) {
                                    Text(
                                        text = mode.label,
                                        color = if (active) OttStudioPalette.TextPrimary else OttStudioPalette.TextMuted,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    if (isEditMode && activeList != null && state.savedItems.isNotEmpty()) {
                        Text(
                            text = "Tap a title to toggle watched, or remove it from this list",
                            color = OttStudioPalette.TextMuted,
                            fontSize = 12.sp,
                        )
                    }
                }
            }

            if (activeList == null || state.savedItems.isEmpty()) {
                item(
                    key = "wl_empty_card",
                    span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(OttStudioPalette.GlassFillBrush)
                            .border(1.dp, OttStudioPalette.SpecularRimBrush, RoundedCornerShape(18.dp))
                            .padding(horizontal = 22.dp, vertical = 22.dp),
                    ) {
                        val emptyHeadline = when {
                            activeList == null -> "Your library is empty"
                            state.activeWatchlistFilter == WatchlistFilterMode.COMPLETED -> "No completed titles yet"
                            state.activeWatchlistFilter == WatchlistFilterMode.TO_WATCH -> "All caught up"
                            else -> "Your library is empty"
                        }
                        val emptyBody = when {
                            activeList == null ->
                                "Create a list to organize saved movies, series, and anime."
                            state.activeWatchlistFilter == WatchlistFilterMode.COMPLETED ->
                                "Mark any title as watched from its card menu or hold any poster to track finished items here."
                            state.activeWatchlistFilter == WatchlistFilterMode.TO_WATCH ->
                                "Every saved title in \"${activeList.name}\" is already marked watched."
                            else ->
                                "Saved titles will appear here after you tap Save on a details screen or hold any poster."
                        }
                        Text(
                            text = emptyHeadline,
                            color = OttStudioPalette.TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = emptyBody,
                            color = OttStudioPalette.TextSecondary.copy(alpha = 0.62f),
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                        )
                        if (activeList == null) {
                            Spacer(Modifier.height(6.dp))
                            OttPrimaryButton(
                                label = "Create Watchlist",
                                icon = Icons.Outlined.Add,
                                onClick = { showCreateDialog = true },
                            )
                        }
                    }
                }
            } else {
                items(
                    items = state.savedItems,
                    key = { "wl_${activeList.id}_${it.id}" },
                    contentType = { "watchlist_poster" },
                ) { media ->
                    WatchlistPosterCard(
                        media = media,
                        isCompleted = media.id in state.completedIds,
                        progressFraction = progressByMedia[media.id]?.progressFraction ?: 0f,
                        isEditMode = isEditMode,
                        onOpen = { onOpenDetail(media) },
                        onLongClick = { onHoldPoster(media) },
                        onToggleCompleted = { onToggleCompleted(media.id) },
                        onRemove = { onRemoveFromWatchlist(activeList.id, media.id) },
                    )
                }
            }
        }

    if (showCreateDialog) {
        WatchlistNameInputDialog(
            title = "Create Watchlist",
            initialValue = "",
            confirmLabel = "Create",
            onConfirm = { name ->
                onCreateWatchlist(name)
                showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false },
        )
    }

    renameTarget?.let { target ->
        WatchlistNameInputDialog(
            title = "Rename Watchlist",
            initialValue = target.name,
            confirmLabel = "Save",
            onConfirm = { newName ->
                onRenameWatchlist(target.id, newName)
                renameTarget = null
            },
            onDismiss = { renameTarget = null },
        )
    }

    deleteTarget?.let { target ->
        Dialog(onDismissRequest = { deleteTarget = null }) {
            Surface(
                color = Color(0xFF0E1015),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                shadowElevation = 0.dp,
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(20.dp),
                ) {
                    Text(
                        text = "Delete \"${target.name}\"?",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "This removes the watchlist and its ${target.mediaIds.size} saved items from this list.",
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 13.sp,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF171922))
                                .clickable { deleteTarget = null },
                        ) {
                            Text("Cancel", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFDC2626))
                                .clickable {
                                    onDeleteWatchlist(target.id)
                                    deleteTarget = null
                                },
                        ) {
                            Text("Delete", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryHeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    isActive: Boolean = false,
    tintColor: Color = Color(0xFFC5C8D4),
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> OttMotion.PRESS_SCALE
            focused -> OttMotion.FOCUS_SCALE
            else -> 1f
        },
        animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
        label = "libHdrBtnScale",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(
                when {
                    isActive -> Color.White
                    focused -> Color.White.copy(alpha = 0.14f)
                    else -> Color.Transparent
                },
            )
            .border(
                width = if (focused) 1.5.dp else 0.dp,
                color = if (focused) Color.White else Color.Transparent,
                shape = CircleShape,
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isActive) OttStudioPalette.DarkInk else tintColor,
            modifier = Modifier.size(20.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WatchlistPosterCard(
    media: UnifiedMedia,
    isCompleted: Boolean,
    progressFraction: Float,
    isEditMode: Boolean,
    onOpen: () -> Unit,
    onLongClick: () -> Unit,
    onToggleCompleted: () -> Unit,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val posterUrl = remember(media.id, media.poster, media.backdrop) {
        OttImageUrlHelper.optimizePoster(media.poster.ifBlank { media.backdrop })
    }
    var isLoadingImg by remember(media.id, posterUrl) { mutableStateOf(posterUrl.isNotBlank()) }

    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> OttMotion.PRESS_SCALE
            focused -> OttMotion.FOCUS_SCALE
            else -> 1f
        },
        animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
        label = "wlCardScale_${media.id}",
    )
    val borderColor by animateColorAsState(
        targetValue = if (focused) Color.White else Color.White.copy(alpha = 0.08f),
        animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
        label = "wlCardBorder_${media.id}",
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (focused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .focusable(interactionSource = interaction)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = { if (isEditMode) onToggleCompleted() else onOpen() },
                onLongClick = if (isEditMode) {
                    null
                } else {
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick()
                    }
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.667f)
                .clip(RoundedCornerShape(12.dp))
                .background(OttStudioPalette.CardSurface)
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(12.dp),
                ),
        ) {
            if (posterUrl.isNotBlank()) {
                val req = remember(posterUrl) {
                    ImageRequest.Builder(context)
                        .data(posterUrl)
                        .crossfade(160)
                        .bitmapConfig(android.graphics.Bitmap.Config.RGB_565)
                        .allowHardware(true)
                        .build()
                }
                AsyncImage(
                    model = req,
                    imageLoader = imageLoader,
                    contentDescription = media.title,
                    contentScale = ContentScale.Crop,
                    onLoading = { isLoadingImg = true },
                    onSuccess = { isLoadingImg = false },
                    onError = { isLoadingImg = false },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (isLoadingImg && posterUrl.isNotBlank()) {
                OttShimmerBox(modifier = Modifier.fillMaxSize())
            }

            if (isCompleted) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xD40B0D12))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "Watched",
                        tint = OttStudioPalette.Emerald,
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        text = "Watched",
                        color = OttStudioPalette.TextPrimary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            if (isEditMode) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(0xDB180B0D))
                        .border(1.dp, Color(0xFFF87171).copy(alpha = 0.75f), CircleShape)
                        .clickable(onClick = onRemove),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Remove from watchlist",
                        tint = Color(0xFFF87171),
                        modifier = Modifier.size(15.dp),
                    )
                }
            }

            if (progressFraction > 0f && !isCompleted) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.25f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFraction)
                            .height(3.dp)
                            .background(OttStudioPalette.StarkWhite),
                    )
                }
            }
        }
        Text(
            text = media.title,
            color = OttStudioPalette.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 16.sp,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            media.year?.let {
                Text(
                    text = it.toString(),
                    color = OttStudioPalette.TextMuted,
                    fontSize = 11.sp,
                )
            }
            if (isCompleted) {
                Text(
                    text = "Watched",
                    color = OttStudioPalette.Emerald,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun WatchlistNameInputDialog(
    title: String,
    initialValue: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var textValue by remember(initialValue) { mutableStateOf(initialValue) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = Color(0xFF0E1015),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
            shadowElevation = 0.dp,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(20.dp),
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF14161D))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    if (textValue.isEmpty()) {
                        Text(
                            text = "e.g. Weekend Binge",
                            color = Color.White.copy(alpha = 0.42f),
                            fontSize = 14.sp,
                        )
                    }
                    BasicTextField(
                        value = textValue,
                        onValueChange = { textValue = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF171922))
                            .clickable(onClick = onDismiss),
                    ) {
                        Text("Cancel", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (textValue.isNotBlank()) Color.White else Color(0xFF232632))
                            .clickable(enabled = textValue.isNotBlank()) { onConfirm(textValue) },
                    ) {
                        Text(
                            text = confirmLabel,
                            color = if (textValue.isNotBlank()) Color.Black else Color.White.copy(alpha = 0.45f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderBrowseScreenContent(
    providerState: ProviderBrowseState,
    isTv: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectMediaKind: (ProviderMediaKind) -> Unit,
    onSelectSort: (ProviderSortOption) -> Unit,
    onLoadMore: () -> Unit,
    onOpenDetail: (UnifiedMedia) -> Unit,
    onHoldPoster: (UnifiedMedia) -> Unit = {},
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B0F)),
    ) {
        val isWide = isTv || maxWidth >= 680.dp
        val columns = if (isWide) GridCells.Adaptive(minSize = 148.dp) else GridCells.Fixed(3)

        val gridState = remember(
            providerState.provider.key,
            providerState.mediaKind,
            providerState.sort,
        ) { LazyGridState() }
        val canPaginate = providerState.currentPage < providerState.totalPages
        if (providerState.items.isNotEmpty() && canPaginate) {
            LaunchedEffect(gridState, providerState.items.size, providerState.isLoadingMore, canPaginate) {
                snapshotFlow {
                    val info = gridState.layoutInfo
                    val total = info.totalItemsCount
                    val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                    total > 0 && lastVisible >= total - 9
                }
                    .distinctUntilChanged()
                    .collect { nearBottom ->
                        if (nearBottom && !providerState.isLoadingMore && canPaginate) {
                            onLoadMore()
                        }
                    }
            }
        }

        LazyVerticalGrid(
            state = gridState,
            columns = columns,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            item(
                key = "prov_top_bar",
                span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
            ) {
                OttScrollableSubpageTopBar(
                    activeTab = OttHomeTab.HOME,
                    isRefreshing = providerState.isLoading,
                    showSearch = false,
                    onBack = onBack,
                    onRefresh = onRefresh,
                )
            }

            item(
                key = "prov_hdr_main",
                span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
            ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(if (isWide) 58.dp else 64.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF14161D))
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp)),
                            ) {
                                if (providerState.provider.logoUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(providerState.provider.logoUrl)
                                            .crossfade(180)
                                            .build(),
                                        imageLoader = imageLoader,
                                        contentDescription = providerState.provider.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(16.dp)),
                                    )
                                } else {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color(providerState.provider.brandColorHex).copy(alpha = 0.22f)),
                                    ) {
                                        Text(
                                            text = providerState.provider.shortBadge,
                                            color = Color(providerState.provider.brandColorHex),
                                            fontSize = if (providerState.provider.shortBadge.length <= 2) 24.sp else 14.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "STREAMING ON",
                                    color = Color.White.copy(alpha = 0.56f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.10.em,
                                )
                                Text(
                                    text = providerState.provider.name,
                                    color = Color.White,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Region: ${providerState.region}",
                                    color = Color.White.copy(alpha = 0.56f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF14161D))
                                .padding(3.dp),
                        ) {
                            ProviderMediaKind.entries.forEach { kind ->
                                val selected = providerState.mediaKind == kind
                                val interaction = remember { MutableInteractionSource() }
                                val focused by interaction.collectIsFocusedAsState()
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) Color.White else Color.Transparent)
                                        .border(
                                            width = if (focused && !selected) 1.5.dp else 0.dp,
                                            color = if (focused && !selected) Color.White else Color.Transparent,
                                            shape = CircleShape,
                                        )
                                        .focusable(interactionSource = interaction)
                                        .clickable(
                                            interactionSource = interaction,
                                            indication = null,
                                        ) { onSelectMediaKind(kind) }
                                        .padding(horizontal = 20.dp, vertical = 9.dp),
                                ) {
                                    Text(
                                        text = kind.label,
                                        color = if (selected) Color.Black else Color.White.copy(alpha = 0.68f),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            items(ProviderSortOption.entries, key = { it.name }) { sortOpt ->
                                val selected = providerState.sort == sortOpt
                                val interaction = remember { MutableInteractionSource() }
                                val focused by interaction.collectIsFocusedAsState()
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) Color(0xFF1C1E26) else Color(0xFF0E1015))
                                        .border(
                                            width = if (selected || focused) 1.5.dp else 1.dp,
                                            color = if (selected || focused) Color.White else Color.White.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                        .focusable(interactionSource = interaction)
                                        .clickable(
                                            interactionSource = interaction,
                                            indication = null,
                                        ) { onSelectSort(sortOpt) }
                                        .padding(horizontal = 16.dp, vertical = 9.dp),
                                ) {
                                    Text(
                                        text = sortOpt.label,
                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }

                if (providerState.isLoading && providerState.items.isEmpty()) {
                    items(12, key = { "prov_skel_$it" }) {
                        val shimmer = rememberOttShimmerBrush()
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.667f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(shimmer),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.75f)
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(shimmer),
                            )
                        }
                    }
                } else if (providerState.items.isEmpty()) {
                    item(
                        key = "prov_empty",
                        span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                        ) {
                            Text(
                                text = "No ${providerState.mediaKind.label.lowercase()} found for ${providerState.provider.name}.",
                                color = OttStudioPalette.TextMuted,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    items(
                        items = providerState.items,
                        key = { "${providerState.provider.key}_${providerState.mediaKind.name}_${it.id}" },
                        contentType = { "provider_poster" },
                    ) { media ->
                        ProviderGridPosterCard(
                            media = media,
                            onClick = { onOpenDetail(media) },
                            onLongClick = { onHoldPoster(media) },
                        )
                    }

                    if (providerState.isLoadingMore) {
                        item(
                            key = "prov_loading_more",
                            span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp),
                            ) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Loading more titles...",
                                    color = OttStudioPalette.TextMuted,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProviderGridPosterCard(
    media: UnifiedMedia,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val posterUrl = remember(media.id, media.poster, media.backdrop) {
        OttImageUrlHelper.optimizePoster(media.poster.ifBlank { media.backdrop })
    }
    var isLoadingImg by remember(media.id, posterUrl) { mutableStateOf(posterUrl.isNotBlank()) }

    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> OttMotion.PRESS_SCALE
            focused -> OttMotion.FOCUS_SCALE
            else -> 1f
        },
        animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
        label = "provScale_${media.id}",
    )
    val borderColor by animateColorAsState(
        targetValue = if (focused) Color.White else Color.White.copy(alpha = 0.08f),
        animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
        label = "provBorder_${media.id}",
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (focused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .focusable(interactionSource = interaction)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick?.let { callback ->
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        callback()
                    }
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.667f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF14161D))
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(10.dp),
                ),
        ) {
            if (posterUrl.isNotBlank()) {
                val request = remember(posterUrl) {
                    ImageRequest.Builder(context)
                        .data(posterUrl)
                        .crossfade(160)
                        .bitmapConfig(android.graphics.Bitmap.Config.RGB_565)
                        .allowHardware(true)
                        .build()
                }
                AsyncImage(
                    model = request,
                    imageLoader = imageLoader,
                    contentDescription = media.title,
                    contentScale = ContentScale.Crop,
                    onLoading = { isLoadingImg = true },
                    onSuccess = { isLoadingImg = false },
                    onError = { isLoadingImg = false },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (isLoadingImg && posterUrl.isNotBlank()) {
                OttShimmerBox(modifier = Modifier.fillMaxSize())
            }
        }
        Text(
            text = media.title,
            color = OttStudioPalette.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.01).em,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 16.sp,
        )
        if (media.rating > 0.0 || media.year != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (media.rating > 0.0) {
                    Icon(
                        imageVector = Icons.Outlined.Star,
                        contentDescription = null,
                        tint = OttStudioPalette.ImdbYellow,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = String.format(java.util.Locale.US, "%.1f", media.rating),
                        color = OttStudioPalette.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                media.year?.let { y ->
                    val prefix = if (media.rating > 0.0) "· " else ""
                    Text(
                        text = "$prefix$y",
                        color = OttStudioPalette.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun OttProvidersRail(
    providers: List<OttProviderOption>,
    selectedKey: String?,
    isWide: Boolean = false,
    onSelectProvider: (String?) -> Unit,
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            OttSectionHeader(
                title = "Providers",
                modifier = Modifier.weight(1f),
            )
            if (selectedKey != null) {
                val resetInteraction = remember { MutableInteractionSource() }
                val resetFocused by resetInteraction.collectIsFocusedAsState()
                Text(
                    text = "Show All",
                    color = OttStudioPalette.StarkWhite,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(OttStudioPalette.CardSurface)
                        .border(
                            width = if (resetFocused) 2.dp else 1.dp,
                            color = if (resetFocused) Color.White else OttStudioPalette.BorderHairline,
                            shape = CircleShape,
                        )
                        .pointerHoverIcon(PointerIcon.Hand)
                        .focusable(interactionSource = resetInteraction)
                        .clickable(interactionSource = resetInteraction, indication = null) {
                            onSelectProvider(null)
                        }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(if (isWide) 18.dp else 14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(providers, key = { it.key }) { provider ->
                val selected = selectedKey == provider.key
                val interaction = remember { MutableInteractionSource() }
                val focused by interaction.collectIsFocusedAsState()
                val hovered by interaction.collectIsHoveredAsState()
                val itemScale by animateFloatAsState(
                    targetValue = if (focused) 1.09f else if (hovered) 1.04f else 1f,
                    animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
                    label = "provScale_${provider.key}",
                )
                val iconShape = if (isWide) CircleShape else RoundedCornerShape(16.dp)

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .width(if (isWide) 78.dp else 74.dp)
                        .zIndex(if (focused) 2f else 0f)
                        .graphicsLayer {
                            scaleX = itemScale
                            scaleY = itemScale
                        }
                        .pointerHoverIcon(PointerIcon.Hand)
                        .hoverable(interaction)
                        .focusable(interactionSource = interaction)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                        ) { onSelectProvider(provider.key) },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(if (isWide) 66.dp else 64.dp)
                            .clip(iconShape)
                            .background(Color(0xFF0D0E12))
                            .border(
                                width = if (selected || focused) 2.5.dp else 1.dp,
                                color = when {
                                    focused || selected -> OttStudioPalette.StarkWhite
                                    else -> Color.White.copy(alpha = 0.14f)
                                },
                                shape = iconShape,
                            ),
                    ) {
                        if (provider.logoUrl.isNotBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(provider.logoUrl)
                                    .crossfade(180)
                                    .build(),
                                imageLoader = imageLoader,
                                contentDescription = provider.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(iconShape),
                            )
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(provider.brandColorHex).copy(alpha = 0.18f)),
                            ) {
                                Text(
                                    text = provider.shortBadge,
                                    color = Color(provider.brandColorHex),
                                    fontSize = if (provider.shortBadge.length <= 2) 22.sp else 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Text(
                        text = provider.name,
                        color = if (selected || focused) OttStudioPalette.TextPrimary else OttStudioPalette.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionBrowseScreenContent(
    sectionState: SectionBrowseState,
    isTv: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenDetail: (UnifiedMedia) -> Unit,
    onHoldPoster: (UnifiedMedia) -> Unit = {},
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B0F)),
    ) {
        val isWide = isTv || maxWidth >= 680.dp
        val columns = if (isWide) GridCells.Adaptive(minSize = 148.dp) else GridCells.Fixed(3)
        val gridState = rememberLazyGridState()

        if (sectionState.canLoadMore) {
            LaunchedEffect(gridState, sectionState.items.size, sectionState.isLoadingMore, sectionState.canLoadMore) {
                snapshotFlow {
                    val info = gridState.layoutInfo
                    val total = info.totalItemsCount
                    val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                    total > 0 && lastVisible >= total - 9
                }
                    .distinctUntilChanged()
                    .collect { nearBottom ->
                        if (nearBottom && !sectionState.isLoading && !sectionState.isLoadingMore && sectionState.canLoadMore) {
                            onLoadMore()
                        }
                    }
            }
        }

        LazyVerticalGrid(
            state = gridState,
            columns = columns,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            item(
                key = "sec_top_bar_${sectionState.rowKey}",
                span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
            ) {
                OttScrollableSubpageTopBar(
                    activeTab = OttHomeTab.HOME,
                    isRefreshing = sectionState.isLoading,
                    showSearch = false,
                    onBack = onBack,
                    onRefresh = onRefresh,
                )
            }

            item(
                key = "sec_hdr_${sectionState.rowKey}",
                span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
            ) {
                    Text(
                        text = sectionState.title,
                        color = OttStudioPalette.TextPrimary,
                        fontSize = if (isWide) 24.sp else 28.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.02).em,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (sectionState.items.isEmpty() && sectionState.isLoading) {
                    items(12, key = { "sec_skel_$it" }) {
                        val shimmer = rememberOttShimmerBrush()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(shimmer),
                        )
                    }
                } else if (sectionState.items.isEmpty()) {
                    item(
                        key = "sec_empty_${sectionState.rowKey}",
                        span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            OttCompactErrorCard(
                                title = "No Titles Found",
                                message = "Tap Refresh to reload ${sectionState.title}.",
                                primaryLabel = "Refresh",
                                onPrimaryClick = onRefresh,
                            )
                        }
                    }
                } else {
                    items(
                        items = sectionState.items,
                        key = { "sec_${sectionState.rowKey}_${it.id}" },
                        contentType = { "poster" },
                    ) { media ->
                        OttPosterCard(
                            media = media,
                            cardWidth = if (isWide) 148.dp else 112.dp,
                            onClick = { onOpenDetail(media) },
                            onLongClick = { onHoldPoster(media) },
                        )
                    }
                    if (sectionState.isLoadingMore) {
                        item(
                            key = "sec_load_more_${sectionState.rowKey}",
                            span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp),
                            ) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    color = OttStudioPalette.StarkWhite,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Loading more...",
                                    color = OttStudioPalette.TextMuted,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }
        }
    }
}

@Composable
private fun MovieCategoryRow(
    title: String,
    items: List<UnifiedMedia>,
    cardWidth: Dp,
    onOpenDetail: (UnifiedMedia) -> Unit,
    onHoldPoster: (UnifiedMedia) -> Unit = {},
    onSeeAllClick: (() -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OttSectionHeader(
            title = title,
            onSeeAllClick = onSeeAllClick,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(
                items = items,
                key = { "${title}_${it.id}" },
                contentType = { "poster" },
            ) { media ->
                OttPosterCard(
                    media = media,
                    cardWidth = cardWidth,
                    onClick = { onOpenDetail(media) },
                    onLongClick = { onHoldPoster(media) },
                )
            }
        }
    }
}

@Composable
private fun OttAnimatedRefreshBtn(
    isRefreshing: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val angle = if (isRefreshing) {
        val transition = rememberInfiniteTransition(label = "ott_refresh_spin")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "ott_refresh_deg",
        )
        animated
    } else {
        0f
    }

    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color(0x9914151B))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else OttStudioPalette.BorderStrong,
                shape = CircleShape,
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .focusable(interactionSource = interaction)
            .clickable(
                enabled = !isRefreshing,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Refresh,
            contentDescription = if (isRefreshing) "Refreshing" else "Refresh",
            tint = if (isRefreshing) Color.White.copy(alpha = 0.72f) else OttStudioPalette.StarkWhite,
            modifier = Modifier
                .size(19.dp)
                .graphicsLayer { rotationZ = angle },
        )
    }
}

@Composable
private fun CircleGlassIconBtn(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    activeHighlighted: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> OttMotion.PRESS_SCALE
            focused -> OttMotion.FOCUS_SCALE
            else -> 1f
        },
        animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
        label = "circleBtnScale",
    )
    Box(
        modifier = Modifier
            .size(40.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(if (activeHighlighted) OttStudioPalette.StarkWhite else Color(0x9914151B))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused || activeHighlighted) Color.White else OttStudioPalette.BorderStrong,
                shape = CircleShape,
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (activeHighlighted) OttStudioPalette.DarkInk else OttStudioPalette.StarkWhite,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun MovieCategoryRowSkeleton(cardWidth: Dp) {
    val shimmer = rememberOttShimmerBrush()
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
    ) {
        Box(
            modifier = Modifier
                .width(150.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(shimmer),
        )
        LazyRow(
            userScrollEnabled = false,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(6) {
                Box(
                    modifier = Modifier
                        .width(cardWidth)
                        .height(cardWidth * 1.5f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(shimmer),
                )
            }
        }
    }
}

@Composable
private fun MovieCatalogSkeleton(cardWidth: Dp) {
    val shimmer = rememberOttShimmerBrush()
    Column(
        verticalArrangement = Arrangement.spacedBy(24.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(shimmer),
        )
        LazyRow(
            userScrollEnabled = false,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(6) {
                Box(
                    modifier = Modifier
                        .width(cardWidth)
                        .height(cardWidth * 1.5f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(shimmer),
                )
            }
        }
    }
}

@Composable
private fun OttGridSkeleton(columnsCount: Int = 3) {
    val shimmer = rememberOttShimmerBrush()
    LazyVerticalGrid(
        columns = GridCells.Fixed(columnsCount.coerceAtLeast(2)),
        userScrollEnabled = false,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(columnsCount * 4) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(shimmer),
            )
        }
    }
}
