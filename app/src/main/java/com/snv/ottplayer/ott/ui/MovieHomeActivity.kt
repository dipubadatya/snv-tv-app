package com.snv.ottplayer.ott.ui

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import com.snv.ottplayer.presentation.theme.SnvOttTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged

class MovieHomeActivity : ComponentActivity() {
    private val viewModel: MovieHomeViewModel by viewModels {
        val app = application as OttApplication
        MovieHomeViewModel.Factory(app, app.container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        setContent {
            SnvOttTheme {
                val state by viewModel.uiState.collectAsState()
                val providerBrowse by viewModel.providerBrowseState.collectAsState()
                var heldPosterMedia by remember { mutableStateOf<UnifiedMedia?>(null) }
                var heldContinueItem by remember { mutableStateOf<VodWatchProgressItem?>(null) }
                var vanishingContinueId by remember { mutableStateOf<String?>(null) }

                BackHandler(enabled = providerBrowse != null || state.activeTab != OttHomeTab.HOME) {
                    if (providerBrowse != null) {
                        viewModel.closeProviderScreen()
                    } else {
                        viewModel.selectTab(OttHomeTab.HOME)
                    }
                }

                AnimatedContent(
                    targetState = providerBrowse != null,
                    transitionSpec = {
                        (fadeIn(tween(OttMotion.TAB_ENTER_MS, easing = OttMotion.DecelEasing)) +
                            slideInHorizontally(tween(OttMotion.TAB_ENTER_MS, easing = OttMotion.DecelEasing)) {
                                if (targetState) it / 24 else -it / 24
                            }).togetherWith(fadeOut(tween(OttMotion.TAB_EXIT_MS)))
                    },
                    label = "providerBrowseTransition",
                ) { showingProvider ->
                    val currentProvider = providerBrowse
                    if (showingProvider && currentProvider != null) {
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
                    } else {
                        MovieHomeScreenContent(
                        state = state,
                        isTv = viewModel.isTvDevice,
                        onBack = { finish() },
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
        val cardWidth = if (isWide) 146.dp else 114.dp
        val cwWidth = if (isWide) 256.dp else 208.dp
        val bottomPadForBar = if (isWide) 32.dp else 138.dp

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
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                        state.errorMessage?.let { msg ->
                            Text(
                                text = msg,
                                color = OttStudioPalette.TextSecondary,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                            OttPrimaryButton(
                                label = "Retry",
                                icon = Icons.Outlined.Refresh,
                                onClick = onRefresh,
                            )
                        }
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

            activeTab == OttHomeTab.MOVIES ||
                activeTab == OttHomeTab.SERIES ||
                activeTab == OttHomeTab.ANIME ||
                activeTab == OttHomeTab.KIDS -> {
                val (strictTitle, strictList, emptyMsg) = when (activeTab) {
                    OttHomeTab.MOVIES -> Triple("Movies", state.moviesRow, "No movies loaded from configured repositories.")
                    OttHomeTab.SERIES -> Triple("TV Series", state.seriesRow, "No TV series loaded from configured repositories.")
                    OttHomeTab.ANIME -> Triple("Anime", state.animeRow, "No anime titles loaded from configured repositories.")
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
                                    onPlayClick = onDirectPlayMedia,
                                    onMoreInfoClick = onOpenDetail,
                                )
                            } else {
                                Spacer(Modifier.height(84.dp))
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
                                )
                            }
                        }
                    }

                    val organizedHomeRows = listOf(
                        Triple("row_trending", "Trending Now", state.trendingRow),
                        Triple("row_featured_movies", "Featured Movies", state.featuredMoviesRow),
                        Triple("row_featured_series", "Featured Series", state.featuredSeriesRow),
                        Triple("row_indian_tv", "Indian TV Shows (CID, TMKOC & More)", state.indianTvRow),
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
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        CircleGlassIconBtn(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
        Text(
            text = "SNV CINEMA",
            color = OttStudioPalette.TextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.04.em,
        )
        if (isWide) {
            Spacer(Modifier.width(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(OttHomeTab.entries, key = { it.name }) { tab ->
                    val selected = activeTab == tab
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
                            ) { onSelectTab(tab) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = tab.label,
                            color = if (selected) OttStudioPalette.DarkInk else OttStudioPalette.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        } else {
            Spacer(Modifier.weight(1f))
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
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        CircleGlassIconBtn(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
        if (isWide) {
            Spacer(Modifier.width(4.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(OttHomeTab.entries, key = { it.name }) { tab ->
                    val selected = activeTab == tab
                    val interaction = remember { MutableInteractionSource() }
                    val focused by interaction.collectIsFocusedAsState()
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) OttStudioPalette.StarkWhite else Color(0x8814151B))
                            .border(
                                width = if (focused) 2.dp else 1.dp,
                                color = if (focused) Color.White else OttStudioPalette.BorderHairline,
                                shape = CircleShape,
                            )
                            .focusable(interactionSource = interaction)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                            ) { onSelectTab(tab) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = tab.label,
                            color = if (selected) OttStudioPalette.DarkInk else OttStudioPalette.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        } else {
            Spacer(Modifier.weight(1f))
            CircleGlassIconBtn(Icons.Outlined.Search, "Search", onOpenSearch)
        }
        OttAnimatedRefreshBtn(isRefreshing = isRefreshing, onClick = onRefresh)
    }
}

@Composable
private fun CinemaHeroCarousel(
    items: List<UnifiedMedia>,
    isWide: Boolean,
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

    val heroHeight = if (isWide) 460.dp else 430.dp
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
                        .fillMaxWidth(if (isWide) 0.62f else 1f)
                        .padding(horizontal = 20.dp, vertical = 16.dp),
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

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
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
                        if (media.rating > 0.0) {
                            ImdbRatingBadge(media.rating)
                        }
                        val subMeta = buildList {
                            if (media.runtimeMinutes > 0) add("${media.runtimeMinutes}m")
                            media.genres.take(2).forEach { add(it) }
                        }.joinToString(" · ")
                        if (subMeta.isNotBlank()) {
                            Text(
                                text = subMeta,
                                color = OttStudioPalette.TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        OttHeaderToolbar(
            isWide = isWide,
            activeTab = OttHomeTab.LIVE_TV,
            isRefreshing = isRefreshing,
            onBack = onBack,
            onRefresh = onRefresh,
            onSelectTab = onSelectTab,
        )
        OttSectionHeader(
            title = "Indian Live TV",
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(10.dp))
        if (groups.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
            Spacer(Modifier.height(12.dp))
        }

        if (channels.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp, vertical = bottomPad),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Add a Stremio TV catalog or type=\"m3u\" feed under ott.repositories in playlist-config.json to display Live TV channels here.",
                    color = OttStudioPalette.TextMuted,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            val minCellWidth = if (isWide) 210.dp else 152.dp
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = minCellWidth),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottomPad),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(
                    items = channels,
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        OttHeaderToolbar(
            isWide = isWide,
            activeTab = activeTab,
            isRefreshing = isRefreshing,
            onBack = onBack,
            onRefresh = onRefresh,
            onSelectTab = onSelectTab,
        )
        OttSectionHeader(
            title = title,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        )
        if (subFilters.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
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
                                width = if (focused && !selected) 2.dp else 1.dp,
                                color = if (focused && !selected) Color.White else OttStudioPalette.BorderHairline,
                                shape = CircleShape,
                            )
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
        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp, vertical = bottomPad),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = emptyText,
                    color = OttStudioPalette.TextMuted,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            val gridState = remember(activeTab) { LazyGridState() }
            if (activeTab != OttHomeTab.MY_LIST && canLoadMore) {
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
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = bottomPad),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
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

        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 20.dp),
        ) {
            Text(
                text = "Search",
                color = OttStudioPalette.TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                modifier = Modifier.fillMaxWidth(),
            )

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

            // Segmented Media Switcher (All / Movies / Series / Anime / Kids) - never clips labels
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
                // Country, Sort & Quick Genre Filter Row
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

                // Active Filter Pills + Clear all (clean removable tags when any filter active)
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
                            Text(
                                text = "Clear all",
                                color = OttStudioPalette.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onClearFilters)
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        val discoverGridState = rememberLazyGridState()
        val topResultId = state.discoverGrid.firstOrNull()?.id
        LaunchedEffect(state.searchQuery, state.activeCategory, state.activeGenre, state.discoverCountry, state.discoverSort, topResultId) {
            if (state.discoverGrid.isNotEmpty()) {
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

        if (state.isLoadingDiscover && state.discoverGrid.isEmpty()) {
            val gridCols = if (isWide) GridCells.Adaptive(minSize = cardWidth) else GridCells.Fixed(3)
            LazyVerticalGrid(
                columns = gridCols,
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = bottomPad),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(9) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.667f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF14161D)),
                    )
                }
            }
        } else if (state.discoverGrid.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = bottomPad),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (state.isSearchingRemote) "Searching catalog..." else "No matching movies or series found.",
                    color = OttStudioPalette.TextMuted,
                    fontSize = 14.sp,
                )
            }
        } else {
            val gridCols = if (isWide) GridCells.Adaptive(minSize = cardWidth) else GridCells.Fixed(3)
            LazyVerticalGrid(
                state = discoverGridState,
                columns = gridCols,
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = bottomPad),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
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
}

@Composable
private fun ActiveFilterChip(
    label: String,
    onRemove: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xFF1A1D26))
            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            .clickable(onClick = onRemove)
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

    // Distinct SNV TV Midnight Sapphire & Cyan Glass palette
    val dockSurface = Color(0xF00A0C12)
    val capsuleSurface = Color(0xE8161B28)
    val capsuleBorder = Color(0xFF2B3552)
    val snvIndigo = Color(0xFF6366F1)
    val snvSky = Color(0xFF38BDF8)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.background(
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.30f to Color(0xB8090B10),
                0.68f to dockSurface,
                1f to Color(0xFF090B10),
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
                color = Color(0xF2121622),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, capsuleBorder),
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
                                        Brush.horizontalGradient(listOf(snvIndigo, snvSky))
                                    } else {
                                        Brush.horizontalGradient(listOf(Color(0xFF1D2233), Color(0xFF1D2233)))
                                    },
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) Color.White.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.08f),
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
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Top Floating Row: Frosted Quick-Category Capsule + Circular Live TV Companion Orb
        if (showCategoryCapsule) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
            ) {
                Surface(
                    color = capsuleSurface,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, capsuleBorder),
                    shadowElevation = 0.dp,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                    ) {
                        val quickCaps = listOf(
                            OttHomeTab.SERIES to "TV",
                            OttHomeTab.MOVIES to "Movies",
                            OttHomeTab.ANIME to "Anime",
                        )
                        quickCaps.forEach { (tab, label) ->
                            val selected = activeTab == tab
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) snvIndigo.copy(alpha = 0.28f) else Color.Transparent,
                                    )
                                    .border(
                                        width = if (selected) 1.dp else 0.dp,
                                        color = if (selected) snvSky.copy(alpha = 0.55f) else Color.Transparent,
                                        shape = CircleShape,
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
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.86f),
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
                                .background(Color.White.copy(alpha = 0.16f)),
                        )

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { categoryTrayExpanded = !categoryTrayExpanded },
                        ) {
                            Icon(
                                imageVector = if (categoryTrayExpanded) Icons.Outlined.KeyboardArrowDown else Icons.Outlined.KeyboardArrowUp,
                                contentDescription = "More categories",
                                tint = Color.White.copy(alpha = 0.88f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                // Circular Live TV Quick-Jump Companion Button (matching floating right-side orb)
                val liveActive = activeTab == OttHomeTab.LIVE_TV
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    if (liveActive) snvIndigo else Color(0xFF192033),
                                    if (liveActive) snvSky else Color(0xFF121624),
                                ),
                            ),
                        )
                        .border(
                            width = if (liveActive) 1.5.dp else 1.dp,
                            color = if (liveActive) Color.White.copy(alpha = 0.65f) else capsuleBorder,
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
                                .background(snvSky),
                        )
                    }
                }
            }
        }

        // Bottom Docked Bar (Home / Search / Kids / My List with top horizon active glow bar)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xF50A0C12))
                .navigationBarsPadding(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.7.dp)
                    .background(Color.White.copy(alpha = 0.10f)),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .padding(horizontal = 8.dp),
            ) {
                val homeSelected = activeTab == OttHomeTab.HOME ||
                    activeTab == OttHomeTab.SERIES ||
                    activeTab == OttHomeTab.MOVIES ||
                    activeTab == OttHomeTab.ANIME
                val searchSelected = activeTab == OttHomeTab.DISCOVER
                val kidsSelected = activeTab == OttHomeTab.KIDS
                val listSelected = activeTab == OttHomeTab.MY_LIST

                SnvDockNavItem(
                    label = "Home",
                    icon = Icons.Outlined.Home,
                    selected = homeSelected,
                    accentStart = snvIndigo,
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
                    accentStart = snvIndigo,
                    accentEnd = snvSky,
                    onClick = {
                        categoryTrayExpanded = false
                        onSelectTab(OttHomeTab.DISCOVER)
                    },
                    modifier = Modifier.weight(1f),
                )
                SnvDockNavItem(
                    label = "Kids",
                    icon = Icons.Outlined.ChildCare,
                    selected = kidsSelected,
                    accentStart = snvIndigo,
                    accentEnd = snvSky,
                    onClick = {
                        categoryTrayExpanded = false
                        onSelectTab(OttHomeTab.KIDS)
                    },
                    modifier = Modifier.weight(1f),
                )
                // Unique SNV Gradient Orb My List item on right edge
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            categoryTrayExpanded = false
                            onSelectTab(OttHomeTab.MY_LIST)
                        },
                ) {
                    if (listSelected) {
                        Box(
                            modifier = Modifier
                                .width(34.dp)
                                .height(2.5.dp)
                                .clip(CircleShape)
                                .background(Brush.horizontalGradient(listOf(snvIndigo, snvSky))),
                        )
                        Spacer(Modifier.height(5.dp))
                    } else {
                        Spacer(Modifier.height(7.5.dp))
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(snvIndigo, snvSky),
                                ),
                            )
                            .border(
                                width = if (listSelected) 1.5.dp else 0.dp,
                                color = if (listSelected) Color.White else Color.Transparent,
                                shape = CircleShape,
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkBorder,
                            contentDescription = "Library",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "Library",
                        color = if (listSelected) Color.White else Color.White.copy(alpha = 0.56f),
                        fontSize = 11.sp,
                        fontWeight = if (listSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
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
) {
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
            Spacer(Modifier.height(5.dp))
        } else {
            Spacer(Modifier.height(7.5.dp))
        }
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) Color.White else Color.White.copy(alpha = 0.54f),
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.54f),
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OttStudioPalette.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        if (isWide) {
            OttHeaderToolbar(
                isWide = true,
                activeTab = state.activeTab,
                isRefreshing = state.isRefreshing,
                onBack = onBack,
                onRefresh = onRefresh,
                onSelectTab = onSelectTab,
            )
        } else {
            Spacer(Modifier.height(10.dp))
        }

        // Clean Editorial Library Header + Monochrome Action Icons
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
        ) {
            Text(
                text = "Library",
                color = OttStudioPalette.TextPrimary,
                fontSize = 30.sp,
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

        Spacer(Modifier.height(8.dp))

        // Clean Watchlist Switcher Pills (Selected = Solid White, Unselected = Subtle Dark Outline)
        if (state.watchlists.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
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
            Spacer(Modifier.height(14.dp))
        }

        // Sleek Segmented Filter Strip (All / To Watch / Completed)
        if (activeList != null && (state.savedItems.isNotEmpty() || activeList.mediaIds.isNotEmpty())) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .padding(horizontal = 20.dp)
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
            Spacer(Modifier.height(14.dp))
        }

        if (isEditMode && activeList != null && state.savedItems.isNotEmpty()) {
            Text(
                text = "Tap a title to toggle watched, or remove it from this list",
                color = OttStudioPalette.TextMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }

        // Watchlist Poster Grid or Reference-Matched Empty State Card
        if (activeList == null || state.savedItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF12141A))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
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
            val columns = if (isWide) GridCells.Adaptive(minSize = 148.dp) else GridCells.Fixed(3)
            LazyVerticalGrid(
                columns = columns,
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottomPad),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            // Top Back & Refresh Navigation Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                CircleGlassIconBtn(
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                )
                OttAnimatedRefreshBtn(
                    isRefreshing = providerState.isLoading,
                    onClick = onRefresh,
                )
            }

            // Platform Header: 64dp Icon + STREAMING ON / Provider Name / Region
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(64.dp)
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

            Spacer(Modifier.height(14.dp))

            // Segmented Media Type Switcher (Movies | Series)
            Row(
                modifier = Modifier
                    .padding(horizontal = 20.dp)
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

            Spacer(Modifier.height(14.dp))

            // Sort Chips (Popular | Top rated | Newest)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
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

            Spacer(Modifier.height(16.dp))

            // Full Catalog Poster Grid with Infinite Pagination
            if (providerState.isLoading && providerState.items.isEmpty()) {
                val shimmer = rememberOttShimmerBrush()
                LazyVerticalGrid(
                    columns = columns,
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(12, key = { "prov_skel_$it" }) {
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
                }
            } else if (providerState.items.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                ) {
                    Text(
                        text = "No ${providerState.mediaKind.label.lowercase()} found for ${providerState.provider.name}.",
                        color = OttStudioPalette.TextMuted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                val gridState = remember(
                    providerState.provider.key,
                    providerState.mediaKind,
                    providerState.sort,
                ) { LazyGridState() }

                val canPaginate = providerState.currentPage < providerState.totalPages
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

                LazyVerticalGrid(
                    state = gridState,
                    columns = columns,
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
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
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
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
                        tint = Color(0xFFFACC15),
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = String.format(java.util.Locale.US, "%.1f", media.rating),
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                media.year?.let { y ->
                    val prefix = if (media.rating > 0.0) "· " else ""
                    Text(
                        text = "$prefix$y",
                        color = Color.White.copy(alpha = 0.54f),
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
                Text(
                    text = "Show All",
                    color = OttStudioPalette.StarkWhite,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(OttStudioPalette.CardSurface)
                        .border(1.dp, OttStudioPalette.BorderHairline, CircleShape)
                        .clickable { onSelectProvider(null) }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(providers, key = { it.key }) { provider ->
                val selected = selectedKey == provider.key
                val interaction = remember { MutableInteractionSource() }
                val focused by interaction.collectIsFocusedAsState()

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .width(74.dp)
                        .focusable(interactionSource = interaction)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                        ) { onSelectProvider(provider.key) },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF0D0E12))
                            .border(
                                width = if (selected || focused) 2.dp else 1.dp,
                                color = when {
                                    focused || selected -> OttStudioPalette.StarkWhite
                                    else -> Color.White.copy(alpha = 0.12f)
                                },
                                shape = RoundedCornerShape(16.dp),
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
                                    .clip(RoundedCornerShape(16.dp)),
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
private fun MovieCategoryRow(
    title: String,
    items: List<UnifiedMedia>,
    cardWidth: Dp,
    onOpenDetail: (UnifiedMedia) -> Unit,
    onHoldPoster: (UnifiedMedia) -> Unit = {},
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OttSectionHeader(
            title = title,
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
            .background(Color(0x9914151B))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else OttStudioPalette.BorderStrong,
                shape = CircleShape,
            )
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
            tint = OttStudioPalette.StarkWhite,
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
