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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.snv.ottplayer.OttApplication
import com.snv.ottplayer.ott.data.OttImageUrlHelper
import com.snv.ottplayer.ott.model.MediaType
import com.snv.ottplayer.ott.model.UnifiedMedia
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

                BackHandler(enabled = state.activeTab != OttHomeTab.HOME) {
                    viewModel.selectTab(OttHomeTab.HOME)
                }

                MovieHomeScreenContent(
                    state = state,
                    isTv = viewModel.isTvDevice,
                    onBack = { finish() },
                    onRefresh = { viewModel.refreshCatalog(forceRefresh = true) },
                    onSelectTab = viewModel::selectTab,
                    onSelectCategory = viewModel::selectCategory,
                    onSelectGenre = viewModel::selectGenre,
                    onSelectLiveGroup = viewModel::selectLiveGroup,
                    onSelectProvider = viewModel::selectProvider,
                    onSearchChange = viewModel::setSearchQuery,
                    onOpenDetail = { media -> openDetail(media) },
                    onDirectPlayMedia = { media -> openPlayerDirectly(media) },
                    onResumeContinue = { item -> resumeFromContinueWatching(item) },
                    onLoadMore = { tab -> viewModel.loadMoreForTab(tab) },
                )
            }
        }
    }

    private fun openDetail(media: UnifiedMedia) {
        if (media.type == MediaType.LIVE_TV) {
            openPlayerDirectly(media)
            return
        }
        val intent = Intent(this, MovieDetailActivity::class.java).apply {
            putExtra(MovieDetailActivity.EXTRA_MEDIA_ID, media.id)
            putExtra(MovieDetailActivity.EXTRA_MEDIA_TITLE, media.title)
        }
        startActivity(intent)
    }

    private fun openPlayerDirectly(media: UnifiedMedia) {
        if (media.episodes.isNotEmpty() || (media.type == MediaType.SERIES && media.sources.isEmpty())) {
            openDetail(media)
            return
        }
        val subtitle = if (media.type == MediaType.LIVE_TV) {
            media.channelGroup.ifBlank { "Live TV" }
        } else {
            listOfNotNull(media.year?.toString(), media.genres.firstOrNull()).joinToString(" · ")
        }
        val intent = Intent(this, MoviePlayerActivity::class.java).apply {
            putExtra(MoviePlayerActivity.EXTRA_MEDIA_ID, media.id)
            putExtra(MoviePlayerActivity.EXTRA_TITLE, media.title)
            putExtra(MoviePlayerActivity.EXTRA_SUBTITLE, subtitle)
        }
        startActivity(intent)
    }

    private fun resumeFromContinueWatching(item: VodWatchProgressItem) {
        val intent = Intent(this, MoviePlayerActivity::class.java).apply {
            putExtra(MoviePlayerActivity.EXTRA_MEDIA_ID, item.mediaId)
            putExtra(MoviePlayerActivity.EXTRA_EPISODE_ID, item.episodeId)
            putExtra(MoviePlayerActivity.EXTRA_TITLE, item.title)
            putExtra(MoviePlayerActivity.EXTRA_SUBTITLE, item.subtitle)
            putExtra(MoviePlayerActivity.EXTRA_RESUME_MS, item.positionMs)
        }
        startActivity(intent)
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
    onSelectLiveGroup: (String) -> Unit,
    onSelectProvider: (String?) -> Unit,
    onSearchChange: (String) -> Unit,
    onOpenDetail: (UnifiedMedia) -> Unit,
    onDirectPlayMedia: (UnifiedMedia) -> Unit,
    onResumeContinue: (VodWatchProgressItem) -> Unit,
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
        val bottomPadForBar = if (isWide) 32.dp else 102.dp

        when {
            state.isLoading && state.totalUniqueCount == 0 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                ) {
                    OttHeaderToolbar(
                        isWide = isWide,
                        activeTab = state.activeTab,
                        onBack = onBack,
                        onRefresh = onRefresh,
                        onSelectTab = onSelectTab,
                    )
                    MovieCatalogSkeleton(cardWidth = cardWidth)
                }
            }

            state.errorMessage != null && state.totalUniqueCount == 0 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                ) {
                    OttHeaderToolbar(
                        isWide = isWide,
                        activeTab = state.activeTab,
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
                            Text(
                                text = state.errorMessage,
                                color = OttStudioPalette.TextSecondary,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center,
                            )
                            OttPrimaryButton(
                                label = "Retry",
                                icon = Icons.Outlined.Refresh,
                                onClick = onRefresh,
                            )
                        }
                    }
                }
            }

            state.activeTab == OttHomeTab.DISCOVER -> {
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
                    onSearchChange = onSearchChange,
                    onOpenDetail = onOpenDetail,
                )
            }

            state.activeTab == OttHomeTab.LIVE_TV -> {
                LiveTvOttScreenContent(
                    channels = state.filteredLiveTvChannels,
                    groups = state.availableLiveGroups,
                    activeGroup = state.activeLiveGroup,
                    isWide = isWide,
                    bottomPad = bottomPadForBar,
                    onBack = onBack,
                    onRefresh = onRefresh,
                    onSelectTab = onSelectTab,
                    onSelectGroup = onSelectLiveGroup,
                    onPlayChannel = onDirectPlayMedia,
                )
            }

            state.activeTab == OttHomeTab.MY_LIST -> {
                StrictGridScreenContent(
                    title = "My List",
                    items = state.savedItems,
                    emptyText = "Save movies or series from any detail page to build your personal watchlist.",
                    isWide = isWide,
                    cardWidth = cardWidth,
                    bottomPad = bottomPadForBar,
                    activeTab = state.activeTab,
                    onBack = onBack,
                    onRefresh = onRefresh,
                    onSelectTab = onSelectTab,
                    onOpenDetail = onOpenDetail,
                    isLoadingMore = false,
                    onLoadMore = {},
                )
            }

            state.activeTab == OttHomeTab.MOVIES ||
                state.activeTab == OttHomeTab.SERIES ||
                state.activeTab == OttHomeTab.ANIME ||
                state.activeTab == OttHomeTab.KIDS -> {
                val (strictTitle, strictList, emptyMsg) = when (state.activeTab) {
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
                    activeTab = state.activeTab,
                    onBack = onBack,
                    onRefresh = onRefresh,
                    onSelectTab = onSelectTab,
                    onOpenDetail = onOpenDetail,
                    isLoadingMore = state.isLoadingMore,
                    canLoadMore = state.canLoadMore,
                    onLoadMore = { onLoadMore(state.activeTab) },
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
                                        OttContinueWatchingCard(
                                            item = cw,
                                            cardWidth = cwWidth,
                                            onClick = { onResumeContinue(cw) },
                                        )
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
                            )
                        }
                    }

                    val organizedHomeRows = listOf(
                        Triple("row_trending", "Trending Now", state.trendingRow),
                        Triple("row_featured_movies", "Featured Movies", state.featuredMoviesRow),
                        Triple("row_featured_series", "Featured Series", state.featuredSeriesRow),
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
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!isWide) {
            FloatingBottomNavPill(
                activeTab = state.activeTab,
                onSelectTab = onSelectTab,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            )
        }
    }
}

@Composable
private fun OttHeaderToolbar(
    isWide: Boolean,
    activeTab: OttHomeTab,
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
        CircleGlassIconBtn(Icons.Outlined.Refresh, "Refresh", onRefresh)
    }
}

@Composable
private fun OttFloatingTopOverlay(
    isWide: Boolean,
    activeTab: OttHomeTab,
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
        CircleGlassIconBtn(Icons.Outlined.Refresh, "Refresh", onRefresh)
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
            onBack = onBack,
            onRefresh = onRefresh,
            onSelectTab = onSelectTab,
        )
        OttSectionHeader(
            title = "Indian Live TV",
            trailingCount = "${channels.size} live",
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
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectTab: (OttHomeTab) -> Unit,
    onOpenDetail: (UnifiedMedia) -> Unit,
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
            onBack = onBack,
            onRefresh = onRefresh,
            onSelectTab = onSelectTab,
        )
        OttSectionHeader(
            title = title,
            trailingCount = "${items.size} titles",
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        )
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
    onSearchChange: (String) -> Unit,
    onOpenDetail: (UnifiedMedia) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        OttHeaderToolbar(
            isWide = isWide,
            activeTab = state.activeTab,
            onBack = onBack,
            onRefresh = onRefresh,
            onSelectTab = onSelectTab,
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 20.dp),
        ) {
            OttSectionHeader(
                title = "Discover",
                trailingCount = "${state.discoverGrid.size} titles",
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
                                    text = "Search movies, series, anime, kids...",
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

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(OttHomeCategoryFilter.entries, key = { it.name }) { cat ->
                    val active = state.activeCategory == cat
                    val interaction = remember { MutableInteractionSource() }
                    val focused by interaction.collectIsFocusedAsState()
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) OttStudioPalette.StarkWhite else OttStudioPalette.CardSurface)
                            .border(
                                width = if (focused && !active) 2.dp else 1.dp,
                                color = if (focused && !active) Color.White else OttStudioPalette.BorderHairline,
                                shape = CircleShape,
                            )
                            .focusable(interactionSource = interaction)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                            ) { onSelectCategory(cat) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = cat.label,
                            color = if (active) OttStudioPalette.DarkInk else OttStudioPalette.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (state.availableGenres.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.availableGenres, key = { it }) { genre ->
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
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = genre,
                            color = if (active) OttStudioPalette.DarkInk else OttStudioPalette.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (state.discoverGrid.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = bottomPad),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No matching movies or series found.",
                    color = OttStudioPalette.TextMuted,
                    fontSize = 14.sp,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = cardWidth),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = bottomPad),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(
                    items = state.discoverGrid,
                    key = { "disc_${it.id}" },
                    contentType = { "poster" },
                ) { media ->
                    OttPosterCard(
                        media = media,
                        cardWidth = cardWidth,
                        onClick = { onOpenDetail(media) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingBottomNavPill(
    activeTab: OttHomeTab,
    onSelectTab: (OttHomeTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = OttStudioPalette.NavBarGlass,
        shape = CircleShape,
        border = BorderStroke(1.dp, OttStudioPalette.BorderStrong),
        shadowElevation = 0.dp,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
        ) {
            val items = listOf(
                Triple(OttHomeTab.HOME, Icons.Outlined.Home, "Home"),
                Triple(OttHomeTab.MOVIES, Icons.Outlined.Movie, "Movies"),
                Triple(OttHomeTab.SERIES, Icons.Outlined.Tv, "Series"),
                Triple(OttHomeTab.ANIME, Icons.Outlined.AutoAwesome, "Anime"),
                Triple(OttHomeTab.KIDS, Icons.Outlined.ChildCare, "Kids"),
                Triple(OttHomeTab.LIVE_TV, Icons.Outlined.LiveTv, "Live"),
                Triple(OttHomeTab.DISCOVER, Icons.Outlined.Search, "Search"),
            )
            items.forEach { (tab, icon, shortLabel) ->
                val selected = activeTab == tab
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) OttStudioPalette.StarkWhite else Color.Transparent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelectTab(tab) }
                        .padding(
                            horizontal = if (selected) 12.dp else 10.dp,
                            vertical = 9.dp,
                        ),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = tab.label,
                        tint = if (selected) OttStudioPalette.DarkInk else OttStudioPalette.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    if (selected) {
                        Text(
                            text = shortLabel,
                            color = OttStudioPalette.DarkInk,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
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
                trailingCount = if (selectedKey != null) "Filtered" else "${providers.size}",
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
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OttSectionHeader(
            title = title,
            trailingCount = "${items.size}",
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
                )
            }
        }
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
