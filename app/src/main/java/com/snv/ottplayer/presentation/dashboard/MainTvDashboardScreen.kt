package com.snv.ottplayer.presentation.dashboard

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.snv.ottplayer.data.remote.DashboardCoverUrls
import com.snv.ottplayer.ott.model.UnifiedMedia
import com.snv.ottplayer.ott.ui.OttCoilImageLoader
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Custom dashboard card artwork URLs (replace any link with your own PNG/JPG/WebP URL).
 * Can also be overridden dynamically via `playlist-config.json -> dashboard_covers`.
 */
object DashboardCoverConfig {
    const val LIVE_TV_IMAGE_URL =
        "https://images.unsplash.com/photo-1489599849927-2ee91cede3ba?auto=format&fit=crop&w=600&q=80"
    const val TV_GUIDE_IMAGE_URL = ""
    const val MOVIES_IMAGE_URL =
        "https://image.tmdb.org/t/p/w500/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg"
    const val ANIME_IMAGE_URL =
        "https://image.tmdb.org/t/p/w500/wrCVHdkBlkWdJUZPGRBWcZxStZY.jpg"
    const val KIDS_IMAGE_URL =
        "https://image.tmdb.org/t/p/w500/vpnVM9B6NMmQpWeZvzLvDESb2QY.jpg"
    const val SETTINGS_IMAGE_URL = ""
}

private object CinemaLauncherPalette {
    // Netflix Profile Selector Inspired Deep Garnet-Crimson into Pure Obsidian Backdrop
    val BackdropCrimsonGlow = Color(0xFF430A13)
    val BackdropBurgundyMid = Color(0xFF1E0509)
    val BackdropTop = Color(0xFF28070D)
    val BackdropMid = Color(0xFF110407)
    val BackdropFloor = Color(0xFF060406)

    // Brand Cinema Wordmark Accent
    val BrandAccent = Color(0xFFE50914)

    // Card Surfaces & Focus Ring
    val TileFocusedBorder = Color(0xFFFFFFFF)
    val TileFocusedGlow = Color(0x47FFFFFF)
    val TileUnfocusedBorder = Color(0x2EFFFFFF)

    // Editorial Neutrals
    val TextPrimary = Color(0xFFFAFAFA)
    val TextSecondary = Color(0xFFD4D4D8)
    val TextMuted = Color(0xFF94949E)
    val StatusOnline = Color(0xFF34D399)
    val StatusOffline = Color(0xFFF59E0B)
}

private val TileEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private enum class NetworkTransportState {
    WIFI,
    ETHERNET,
    CELLULAR,
    OFFLINE,
}

private enum class LauncherSectionKind {
    LIVE_TV,
    TV_GUIDE,
    MOVIES_SERIES,
    ANIME,
    KIDS,
    SETTINGS,
}

private data class LauncherTileItem(
    val id: String,
    val kind: LauncherSectionKind,
    val title: String,
    val subtitle: String,
    val coverUrl: String,
    val badgeLabel: String,
    val fallbackGradient: List<Color>,
    val accentTint: Color,
    val onActivate: () -> Unit,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun MainTvDashboardScreen(
    overlayModalOpen: Boolean = false,
    coverOverrides: DashboardCoverUrls = DashboardCoverUrls(),
    loadTrendingHero: suspend () -> List<UnifiedMedia> = { emptyList() },
    onNavigateToLiveTv: () -> Unit,
    onNavigateToMovies: () -> Unit = {},
    onNavigateToAnime: () -> Unit = onNavigateToMovies,
    onNavigateToKids: () -> Unit = onNavigateToMovies,
    onNavigateToShows: () -> Unit = {},
    onNavigateToGuide: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onExitApp: () -> Unit,
) {
    val context = LocalContext.current

    // Smooth 280ms fade-in from black on mount
    val fadeInAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        fadeInAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        )
    }

    var trendingHeroItems by remember { mutableStateOf<List<UnifiedMedia>>(emptyList()) }
    LaunchedEffect(Unit) {
        trendingHeroItems = runCatching { loadTrendingHero() }.getOrDefault(emptyList())
    }

    val networkState = rememberNetworkTransportStatus(context)

    var focusedTileIndex by remember { mutableIntStateOf(0) }
    var exitDialogOpen by remember { mutableStateOf(false) }

    val tileRequesters = remember { List(5) { FocusRequester() } }

    val dashboardTiles = remember(
        coverOverrides,
        onNavigateToLiveTv,
        onNavigateToMovies,
        onNavigateToAnime,
        onNavigateToKids,
        onNavigateToSettings,
    ) {
        listOf(
            LauncherTileItem(
                id = "live_tv",
                kind = LauncherSectionKind.LIVE_TV,
                title = "Live TV",
                subtitle = "",
                coverUrl = coverOverrides.liveTvUrl.ifBlank { DashboardCoverConfig.LIVE_TV_IMAGE_URL },
                badgeLabel = "LIVE",
                fallbackGradient = listOf(Color(0xFFDC2626), Color(0xFF7F1D1D)),
                accentTint = Color(0xFFE50914),
                onActivate = onNavigateToLiveTv,
            ),
            LauncherTileItem(
                id = "ott",
                kind = LauncherSectionKind.MOVIES_SERIES,
                title = "OTT",
                subtitle = "",
                coverUrl = coverOverrides.moviesUrl.ifBlank { DashboardCoverConfig.MOVIES_IMAGE_URL },
                badgeLabel = "OTT",
                fallbackGradient = listOf(Color(0xFF10B981), Color(0xFF065F46)),
                accentTint = Color(0xFF34D399),
                onActivate = onNavigateToMovies,
            ),
            LauncherTileItem(
                id = "anime",
                kind = LauncherSectionKind.ANIME,
                title = "Anime",
                subtitle = "",
                coverUrl = coverOverrides.animeUrl.ifBlank { DashboardCoverConfig.ANIME_IMAGE_URL },
                badgeLabel = "DUB",
                fallbackGradient = listOf(Color(0xFF8B5CF6), Color(0xFF4C1D95)),
                accentTint = Color(0xFFA78BFA),
                onActivate = onNavigateToAnime,
            ),
            LauncherTileItem(
                id = "kids",
                kind = LauncherSectionKind.KIDS,
                title = "Kids",
                subtitle = "",
                coverUrl = coverOverrides.kidsUrl.ifBlank { DashboardCoverConfig.KIDS_IMAGE_URL },
                badgeLabel = "kids",
                fallbackGradient = listOf(Color(0xFFEC4899), Color(0xFF6D28D9)),
                accentTint = Color(0xFFF43F5E),
                onActivate = onNavigateToKids,
            ),
            LauncherTileItem(
                id = "settings",
                kind = LauncherSectionKind.SETTINGS,
                title = "Settings",
                subtitle = "",
                coverUrl = coverOverrides.settingsUrl.ifBlank { DashboardCoverConfig.SETTINGS_IMAGE_URL },
                badgeLabel = "",
                fallbackGradient = listOf(Color(0xFF4B4D54), Color(0xFF36383E)),
                accentTint = Color(0xFF94A3B8),
                onActivate = onNavigateToSettings,
            ),
        )
    }

    // Auto-focus Tile 1 ("Live TV") on mount, and restore focus when exit dialog closes
    LaunchedEffect(Unit) {
        delay(40L)
        runCatching { tileRequesters[0].requestFocus() }
    }

    LaunchedEffect(overlayModalOpen, exitDialogOpen) {
        if (!overlayModalOpen && !exitDialogOpen) {
            delay(50L)
            runCatching { tileRequesters[focusedTileIndex.coerceIn(0, 4)].requestFocus() }
        }
    }

    BackHandler(enabled = !overlayModalOpen && !exitDialogOpen) {
        exitDialogOpen = true
    }

    val focusCenterRatio by animateFloatAsState(
        targetValue = 0.22f + (focusedTileIndex * 0.14f),
        animationSpec = tween(durationMillis = 220, easing = TileEase),
        label = "dashboardFloorFocusRatio",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF060406)),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = fadeInAlpha.value }
                .background(
                    Brush.verticalGradient(
                        0.00f to CinemaLauncherPalette.BackdropTop,
                        0.45f to CinemaLauncherPalette.BackdropBurgundyMid,
                        0.78f to CinemaLauncherPalette.BackdropMid,
                        1.00f to CinemaLauncherPalette.BackdropFloor,
                    ),
                )
                .drawBehind {
                    if (size.width <= 0f || size.height <= 0f) return@drawBehind
                    // Warm crimson studio glow above the selector row (Netflix reference look)
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                CinemaLauncherPalette.BackdropCrimsonGlow,
                                Color(0x28991B1B),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.50f, size.height * 0.22f),
                            radius = size.maxDimension * 0.62f,
                        ),
                    )
                    // Subtle white highlight beneath active focused square card
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.06f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * focusCenterRatio, size.height * 0.60f),
                            radius = size.maxDimension * 0.22f,
                        ),
                    )
                },
        ) {
            val screenW = maxWidth
            val screenH = maxHeight
            val isPortrait = screenH > screenW
            val isCompact = !isPortrait && screenH < 520.dp
            val topBarHeight = (screenH * 0.095f).coerceIn(50.dp, 82.dp)
            val outerMargin = if (isPortrait) {
                (screenW * 0.055f).coerceIn(18.dp, 36.dp)
            } else {
                (screenW * 0.055f).coerceIn(28.dp, 84.dp)
            }

            if (isPortrait) {
                PortraitNetflixSelectorDashboard(
                    screenW = screenW,
                    screenH = screenH,
                    networkState = networkState,
                    trendingItems = trendingHeroItems,
                    tiles = dashboardTiles,
                    focusedTileIndex = focusedTileIndex,
                    tileRequesters = tileRequesters,
                    onFocused = { idx -> focusedTileIndex = idx },
                    onRequestExit = { exitDialogOpen = true },
                )
            } else {
                val tileGap = (screenW * 0.020f).coerceIn(14.dp, 26.dp)
                val coverSize = (screenW * 0.125f).coerceIn(106.dp, 162.dp)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Minimal top bar (SNV TV crimson wordmark + clock + network icon)
                    MinimalDashboardTopBar(
                        height = topBarHeight,
                        horizontalPadding = outerMargin,
                        isCompact = isCompact,
                        isPortrait = false,
                        networkState = networkState,
                    )

                    // Centered Netflix-style selector stage
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = outerMargin, vertical = if (isCompact) 8.dp else 18.dp),
                    ) {
                        Text(
                            text = "Who's watching?",
                            color = CinemaLauncherPalette.TextPrimary,
                            fontSize = if (isCompact) 24.sp else 34.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = (-0.5).sp,
                            textAlign = TextAlign.Center,
                        )

                        Spacer(modifier = Modifier.height(if (isCompact) 20.dp else 34.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(tileGap),
                            verticalAlignment = Alignment.Top,
                        ) {
                            dashboardTiles.forEachIndexed { index, tile ->
                                DashboardLauncherTileSlot(
                                    tile = tile,
                                    index = index,
                                    isPortrait = false,
                                    isCompact = isCompact,
                                    tileWidth = coverSize,
                                    tileHeight = coverSize,
                                    isFocused = focusedTileIndex == index,
                                    tileRequesters = tileRequesters,
                                    onFocused = { focusedTileIndex = index },
                                    onRequestExit = { exitDialogOpen = true },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (exitDialogOpen) {
        DashboardExitConfirmDialog(
            onStay = { exitDialogOpen = false },
            onConfirmExit = {
                exitDialogOpen = false
                onExitApp()
            },
        )
    }
}

@Composable
private fun PortraitNetflixSelectorDashboard(
    screenW: Dp,
    screenH: Dp,
    networkState: NetworkTransportState,
    trendingItems: List<UnifiedMedia>,
    tiles: List<LauncherTileItem>,
    focusedTileIndex: Int,
    tileRequesters: List<FocusRequester>,
    onFocused: (Int) -> Unit,
    onRequestExit: () -> Unit,
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }

    var heroIdx by remember(trendingItems.size) { mutableIntStateOf(0) }
    LaunchedEffect(trendingItems.size) {
        if (trendingItems.size <= 1) return@LaunchedEffect
        while (true) {
            delay(5_000L)
            heroIdx = (heroIdx + 1) % trendingItems.size
        }
    }

    val heroHeight = (screenH * 0.49f).coerceIn(290.dp, 460.dp)
    val horizontalPad = (screenW * 0.065f).coerceIn(18.dp, 32.dp)
    val gridGap = 16.dp
    val tileSize = ((screenW - horizontalPad * 2 - gridGap * 2) / 3f).coerceIn(82.dp, 124.dp)
    val lowerSurface = Color(0xFF141519)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.00f to lowerSurface,
                    0.70f to lowerSurface,
                    1.00f to Color(0xFF0C0D11),
                ),
            )
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Purely decorative, non-clickable edge-to-edge TMDB Trending Hero showcase
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight),
        ) {
            val activeHero = trendingItems.getOrNull(heroIdx)
            Crossfade(
                targetState = activeHero,
                animationSpec = tween(durationMillis = 700),
                label = "portraitTrendingHeroCrossfade",
                modifier = Modifier.fillMaxSize(),
            ) { media ->
                Box(modifier = Modifier.fillMaxSize()) {
                    if (media != null) {
                        val artUrl = media.backdrop.ifBlank { media.poster }
                        if (artUrl.isNotBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(artUrl)
                                    .crossfade(260)
                                    .build(),
                                imageLoader = imageLoader,
                                contentDescription = media.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0xFF450B14), Color(0xFF1F070C), lowerSurface),
                                    ),
                                ),
                        )
                    }

                    // Smooth top and bottom gradients merging hero seamlessly into lower charcoal surface
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.00f to Color(0x99060608),
                                    0.24f to Color(0x18000000),
                                    0.55f to Color(0x38141519),
                                    0.85f to Color(0xDF141519),
                                    1.00f to lowerSurface,
                                ),
                            ),
                    )

                    if (media != null) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 14.dp),
                        ) {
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
                                        onError = { logoFailed = true },
                                        modifier = Modifier
                                            .widthIn(min = 120.dp, max = 230.dp)
                                            .heightIn(min = 40.dp, max = 78.dp),
                                    )
                                } else {
                                    Text(
                                        text = media.title,
                                        color = Color.White,
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            } else {
                                Text(
                                    text = media.title,
                                    color = Color.White,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            val trendCaption = buildList {
                                add("Trending Now")
                                media.year?.let { add(it.toString()) }
                                if (media.rating > 0.0) {
                                    add("★ ${String.format(Locale.US, "%.1f", media.rating)}")
                                }
                            }.joinToString(" · ")
                            Text(
                                text = trendCaption,
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Minimal translucent top status overlay (wordmark + network status)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = horizontalPad, vertical = 10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text(
                        text = "SNV",
                        color = CinemaLauncherPalette.TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp,
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(CinemaLauncherPalette.BrandAccent)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "TV",
                            color = Color.White,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp,
                        )
                    }
                }
                NetworkStatusPill(
                    networkState = networkState,
                    isCompact = true,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Choose your experience",
            color = Color.White.copy(alpha = 0.76f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(18.dp))

        // Row 1 (3 cards): Live TV, OTT, Anime
        Row(
            horizontalArrangement = Arrangement.spacedBy(gridGap, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.Top,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad),
        ) {
            for (idx in 0..2) {
                if (idx < tiles.size) {
                    DashboardLauncherTileSlot(
                        tile = tiles[idx],
                        index = idx,
                        isPortrait = true,
                        isCompact = true,
                        tileWidth = tileSize,
                        tileHeight = tileSize,
                        isFocused = focusedTileIndex == idx,
                        tileRequesters = tileRequesters,
                        onFocused = { onFocused(idx) },
                        onRequestExit = onRequestExit,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Row 2 (2 cards centered): Kids, Settings
        Row(
            horizontalArrangement = Arrangement.spacedBy(gridGap, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.Top,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad),
        ) {
            for (idx in 3..4) {
                if (idx < tiles.size) {
                    DashboardLauncherTileSlot(
                        tile = tiles[idx],
                        index = idx,
                        isPortrait = true,
                        isCompact = true,
                        tileWidth = tileSize,
                        tileHeight = tileSize,
                        isFocused = focusedTileIndex == idx,
                        tileRequesters = tileRequesters,
                        onFocused = { onFocused(idx) },
                        onRequestExit = onRequestExit,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DashboardLauncherTileSlot(
    tile: LauncherTileItem,
    index: Int,
    isPortrait: Boolean,
    isCompact: Boolean,
    tileWidth: Dp,
    tileHeight: Dp,
    isFocused: Boolean,
    tileRequesters: List<FocusRequester>,
    onFocused: () -> Unit,
    onRequestExit: () -> Unit,
) {
    val lastIndex = tileRequesters.lastIndex
    val leftTarget = when {
        isPortrait -> when (index) {
            0, 3 -> FocusRequester.Cancel
            else -> tileRequesters[index - 1]
        }
        index == 0 -> FocusRequester.Cancel
        else -> tileRequesters[index - 1]
    }
    val rightTarget = when {
        isPortrait -> when (index) {
            2, 4 -> FocusRequester.Cancel
            else -> tileRequesters[index + 1]
        }
        index == lastIndex -> FocusRequester.Cancel
        else -> tileRequesters[index + 1]
    }
    val upTarget = when {
        isPortrait -> when (index) {
            3 -> tileRequesters[0]
            4 -> tileRequesters[1]
            else -> FocusRequester.Cancel
        }
        else -> FocusRequester.Cancel
    }
    val downTarget = when {
        isPortrait -> when (index) {
            0 -> tileRequesters[3]
            1, 2 -> tileRequesters[4]
            else -> FocusRequester.Cancel
        }
        else -> FocusRequester.Cancel
    }

    CinemaLauncherTile(
        item = tile,
        width = tileWidth,
        height = tileHeight,
        isCompact = isCompact,
        isFocused = isFocused,
        modifier = Modifier
            .zIndex(if (isFocused) 1f else 0f)
            .focusRequester(tileRequesters[index])
            .focusProperties {
                left = leftTarget
                right = rightTarget
                up = upTarget
                down = downTarget
            }
            .onFocusChanged { state ->
                if (state.isFocused) {
                    onFocused()
                }
            }
            .onPreviewKeyEvent { ev ->
                val native = ev.nativeKeyEvent
                if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                when (native.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (leftTarget !== FocusRequester.Cancel) runCatching { leftTarget.requestFocus() }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (rightTarget !== FocusRequester.Cancel) runCatching { rightTarget.requestFocus() }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (upTarget !== FocusRequester.Cancel) runCatching { upTarget.requestFocus() }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (downTarget !== FocusRequester.Cancel) runCatching { downTarget.requestFocus() }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                    KeyEvent.KEYCODE_BUTTON_SELECT,
                    KeyEvent.KEYCODE_BUTTON_A,
                        -> {
                        tile.onActivate()
                        true
                    }
                    KeyEvent.KEYCODE_BACK,
                    KeyEvent.KEYCODE_ESCAPE,
                    KeyEvent.KEYCODE_BUTTON_B,
                        -> {
                        onRequestExit()
                        true
                    }
                    else -> false
                }
            }
            .focusable(),
    )
}

@Composable
private fun MinimalDashboardTopBar(
    height: Dp,
    horizontalPadding: Dp,
    isCompact: Boolean,
    isPortrait: Boolean,
    networkState: NetworkTransportState,
) {
    if (isPortrait) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "SNV",
                        color = CinemaLauncherPalette.TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp,
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(CinemaLauncherPalette.BrandAccent)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "TV",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.1.sp,
                        )
                    }
                }

                NetworkStatusPill(
                    networkState = networkState,
                    isCompact = true,
                )
            }

            DashboardClockText(
                isCompact = true,
                modifier = Modifier.align(Alignment.Start),
            )
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .padding(horizontal = horizontalPadding),
            contentAlignment = Alignment.Center,
        ) {
            // LEFT: Clean SNV TV Brand Wordmark with Cinema Accent Badge
            Row(
                modifier = Modifier.align(Alignment.CenterStart),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "SNV",
                    color = CinemaLauncherPalette.TextPrimary,
                    fontSize = if (isCompact) 19.sp else 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(CinemaLauncherPalette.BrandAccent)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "TV",
                        color = Color.White,
                        fontSize = if (isCompact) 11.sp else 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.1.sp,
                    )
                }
            }

            // CENTER: Real-Time Digital Clock & Date
            DashboardClockText(
                isCompact = isCompact,
                modifier = Modifier.align(Alignment.Center),
            )

            // RIGHT: Network Connectivity Status Pill
            NetworkStatusPill(
                networkState = networkState,
                isCompact = isCompact,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

/**
 * Crisp monochrome thin-stroke vector iconography drawn natively via Canvas to match
 * the exact clean minimal white line aesthetic of the SNV TV category cover fallbacks.
 */
@Composable
private fun TileSectionVectorIcon(
    kind: LauncherSectionKind,
    tint: Color,
    strokeDp: Dp = 2.0.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val strokePx = strokeDp.toPx()

        when (kind) {
            LauncherSectionKind.LIVE_TV -> {
                val screenW = w * 0.74f
                val screenH = h * 0.50f
                val left = (w - screenW) / 2f
                val top = h * 0.18f
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(left, top),
                    size = Size(screenW, screenH),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                    style = Stroke(width = strokePx),
                )
                val footY = top + screenH + h * 0.10f
                drawLine(
                    color = tint,
                    start = Offset(w * 0.50f, top + screenH),
                    end = Offset(w * 0.50f, footY),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.30f, footY),
                    end = Offset(w * 0.70f, footY),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
            }

            LauncherSectionKind.MOVIES_SERIES -> {
                val boxW = w * 0.70f
                val boxH = h * 0.56f
                val left = (w - boxW) / 2f
                val top = (h - boxH) / 2f
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(left, top),
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                    style = Stroke(width = strokePx),
                )
                val barY = top + boxH * 0.30f
                drawLine(
                    color = tint,
                    start = Offset(left, barY),
                    end = Offset(left + boxW, barY),
                    strokeWidth = strokePx,
                )
                val cx = w * 0.51f
                val cy = barY + (boxH * 0.70f) * 0.5f
                val triR = boxH * 0.19f
                val playPath = Path().apply {
                    moveTo(cx - triR * 0.55f, cy - triR * 0.85f)
                    lineTo(cx + triR * 0.90f, cy)
                    lineTo(cx - triR * 0.55f, cy + triR * 0.85f)
                    close()
                }
                drawPath(playPath, color = tint, style = Stroke(width = strokePx, cap = StrokeCap.Round))
            }

            LauncherSectionKind.ANIME -> {
                // Crisp 4-point sparkle star outline for Anime category
                val cx = w * 0.50f
                val cy = h * 0.50f
                val rOuter = w * 0.34f
                val rInner = w * 0.12f
                val starPath = Path().apply {
                    moveTo(cx, cy - rOuter)
                    lineTo(cx + rInner, cy - rInner)
                    lineTo(cx + rOuter, cy)
                    lineTo(cx + rInner, cy + rInner)
                    lineTo(cx, cy + rOuter)
                    lineTo(cx - rInner, cy + rInner)
                    lineTo(cx - rOuter, cy)
                    lineTo(cx - rInner, cy - rInner)
                    close()
                }
                drawPath(starPath, color = tint, style = Stroke(width = strokePx, cap = StrokeCap.Round))
            }

            LauncherSectionKind.KIDS -> {
                // Playful smiling face icon for Kids fallback artwork
                val cx = w * 0.50f
                val cy = h * 0.50f
                val faceR = w * 0.30f
                drawCircle(
                    color = tint,
                    radius = faceR,
                    center = Offset(cx, cy),
                    style = Stroke(width = strokePx),
                )
                drawCircle(
                    color = tint,
                    radius = w * 0.04f,
                    center = Offset(cx - faceR * 0.34f, cy - faceR * 0.18f),
                )
                drawCircle(
                    color = tint,
                    radius = w * 0.04f,
                    center = Offset(cx + faceR * 0.34f, cy - faceR * 0.18f),
                )
                drawArc(
                    color = tint,
                    startAngle = 20f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(cx - faceR * 0.44f, cy - faceR * 0.10f),
                    size = Size(faceR * 0.88f, faceR * 0.64f),
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }

            LauncherSectionKind.TV_GUIDE -> {
                val gap = w * 0.10f
                val cell = w * 0.27f
                val total = cell * 2f + gap
                val startX = (w - total) / 2f
                val startY = (h - total) / 2f
                val radius = CornerRadius(3.5.dp.toPx())
                for (r in 0..1) {
                    for (c in 0..1) {
                        drawRoundRect(
                            color = tint,
                            topLeft = Offset(startX + c * (cell + gap), startY + r * (cell + gap)),
                            size = Size(cell, cell),
                            cornerRadius = radius,
                            style = Stroke(width = strokePx),
                        )
                    }
                }
            }

            LauncherSectionKind.SETTINGS -> {
                val cx = w * 0.50f
                val cy = h * 0.50f
                val outerR = w * 0.27f
                val innerR = w * 0.12f
                drawCircle(
                    color = tint,
                    radius = outerR,
                    center = Offset(cx, cy),
                    style = Stroke(width = strokePx),
                )
                drawCircle(
                    color = tint,
                    radius = innerR,
                    center = Offset(cx, cy),
                    style = Stroke(width = strokePx),
                )
                for (i in 0 until 8) {
                    val angle = Math.toRadians(i * 45.0)
                    val p1 = Offset(
                        cx + cos(angle).toFloat() * (outerR + strokePx * 0.35f),
                        cy + sin(angle).toFloat() * (outerR + strokePx * 0.35f),
                    )
                    val p2 = Offset(
                        cx + cos(angle).toFloat() * (outerR + w * 0.085f),
                        cy + sin(angle).toFloat() * (outerR + w * 0.085f),
                    )
                    drawLine(
                        color = tint,
                        start = p1,
                        end = p2,
                        strokeWidth = strokePx * 1.15f,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}

@Composable
private fun CinemaLauncherTile(
    item: LauncherTileItem,
    width: Dp,
    height: Dp,
    isCompact: Boolean,
    isFocused: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }
    val shape = remember { RoundedCornerShape(14.dp) }
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            isFocused -> 1.08f
            isHovered -> 1.03f
            else -> 1.0f
        },
        animationSpec = tween(durationMillis = 190, easing = TileEase),
        label = "cinemaTileScale_${item.id}",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (isFocused) 1.0f else 0.0f,
        animationSpec = tween(durationMillis = 190, easing = TileEase),
        label = "cinemaTileGlow_${item.id}",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isFocused -> CinemaLauncherPalette.TileFocusedBorder
            isHovered -> Color.White.copy(alpha = 0.45f)
            else -> CinemaLauncherPalette.TileUnfocusedBorder
        },
        animationSpec = tween(durationMillis = 190),
        label = "cinemaTileBorder_${item.id}",
    )

    val shadowModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && isFocused) {
        Modifier.shadow(
            elevation = 22.dp,
            shape = shape,
            clip = false,
            ambientColor = CinemaLauncherPalette.TileFocusedGlow,
            spotColor = CinemaLauncherPalette.TileFocusedGlow,
        )
    } else {
        Modifier
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(width)
            .pointerHoverIcon(PointerIcon.Hand)
            .hoverable(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = item.onActivate,
            ),
    ) {
        Box(
            modifier = Modifier
                .width(width)
                .height(height)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .drawBehind {
                    if (glowAlpha > 0.01f) {
                        val cornerPx = 14.dp.toPx()
                        val spreadPx = 10.dp.toPx()
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.24f * glowAlpha),
                                    Color.Transparent,
                                ),
                                center = Offset(size.width * 0.5f, size.height * 0.55f),
                                radius = size.maxDimension * 0.80f,
                            ),
                            topLeft = Offset(-spreadPx, -spreadPx),
                            size = Size(size.width + spreadPx * 2f, size.height + spreadPx * 2f),
                            cornerRadius = CornerRadius(cornerPx + spreadPx * 0.4f),
                        )
                    }
                }
                .then(shadowModifier)
                .clip(shape)
                .background(
                    Brush.linearGradient(item.fallbackGradient),
                )
                .border(
                    width = if (isFocused) 2.5.dp else 1.dp,
                    color = borderColor,
                    shape = shape,
                ),
        ) {
            // Crisp category vector artwork fallback underneath cover image
            TileSectionVectorIcon(
                kind = item.kind,
                tint = Color.White.copy(alpha = 0.86f),
                strokeDp = if (isCompact) 2.2.dp else 2.6.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(if (isCompact) 42.dp else 54.dp),
            )

            if (item.coverUrl.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(item.coverUrl)
                        .crossfade(180)
                        .build(),
                    imageLoader = imageLoader,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Subtle bottom gradient vignette for contrast + unfocused dimming
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.00f to Color.Transparent,
                            0.65f to Color.Transparent,
                            1.00f to Color.Black.copy(alpha = 0.45f),
                        ),
                    ),
            )
            if (!isFocused && !isHovered) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.16f)),
                )
            }

            // Netflix-style compact bottom-right corner badge (e.g. LIVE / EPG / OTT / DUB / kids)
            if (item.badgeLabel.isNotBlank()) {
                val isBrightPill = item.kind == LauncherSectionKind.LIVE_TV || item.kind == LauncherSectionKind.KIDS
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(if (isCompact) 6.dp else 8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            when (item.kind) {
                                LauncherSectionKind.LIVE_TV -> CinemaLauncherPalette.BrandAccent
                                LauncherSectionKind.KIDS -> Color(0xFFE11D48)
                                else -> Color(0xCC0A0B10)
                            },
                        )
                        .border(
                            width = if (isBrightPill) 0.dp else 0.7.dp,
                            color = Color.White.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(4.dp),
                        )
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = item.badgeLabel,
                        color = Color.White,
                        fontSize = if (isCompact) 8.5.sp else 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(if (isCompact) 10.dp else 12.dp))

        Text(
            text = item.title,
            color = if (isFocused) CinemaLauncherPalette.TextPrimary else CinemaLauncherPalette.TextMuted,
            fontSize = if (isCompact) 13.sp else 15.sp,
            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
            letterSpacing = 0.2.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DashboardClockText(
    isCompact: Boolean,
    modifier: Modifier = Modifier,
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            val sleepMs = 1_000L - (nowMs % 1_000L)
            delay(sleepMs.coerceIn(250L, 1_000L))
        }
    }

    val formatted = remember(nowMs / 1_000L) {
        formatDashboardClockAndDate(nowMs)
    }

    Text(
        text = formatted,
        style = TextStyle(
            color = CinemaLauncherPalette.TextSecondary.copy(alpha = 0.92f),
            fontSize = if (isCompact) 13.sp else 15.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.3.sp,
            fontFeatureSettings = "tnum",
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun NetworkStatusPill(
    networkState: NetworkTransportState,
    isCompact: Boolean,
    modifier: Modifier = Modifier,
) {
    val (icon, contentDesc, tint) = when (networkState) {
        NetworkTransportState.ETHERNET -> Triple(
            Icons.Outlined.SettingsEthernet,
            "Ethernet connected",
            CinemaLauncherPalette.StatusOnline,
        )
        NetworkTransportState.WIFI -> Triple(
            Icons.Outlined.Wifi,
            "Wi-Fi connected",
            CinemaLauncherPalette.StatusOnline,
        )
        NetworkTransportState.CELLULAR -> Triple(
            Icons.Outlined.SignalCellularAlt,
            "Mobile data connected",
            CinemaLauncherPalette.StatusOnline,
        )
        NetworkTransportState.OFFLINE -> Triple(
            Icons.Outlined.WifiOff,
            "Offline",
            CinemaLauncherPalette.StatusOffline,
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(if (isCompact) 32.dp else 36.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = tint,
            modifier = Modifier.size(if (isCompact) 17.dp else 19.dp),
        )
    }
}

@Composable
private fun DashboardExitConfirmDialog(
    onStay: () -> Unit,
    onConfirmExit: () -> Unit,
) {
    val stayRequester = remember { FocusRequester() }
    val exitRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(30L)
        runCatching { stayRequester.requestFocus() }
    }

    Dialog(
        onDismissRequest = onStay,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BackHandler { onStay() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xB8050507))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onStay,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = Color(0xFF161618),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, Color(0xFF28282E)),
                shadowElevation = 24.dp,
                modifier = Modifier
                    .widthIn(min = 340.dp, max = 440.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "Exit SNV TV?",
                        color = CinemaLauncherPalette.TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Do you want to close SNV TV or stay on the dashboard?",
                        color = CinemaLauncherPalette.TextSecondary,
                        fontSize = 13.5.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(22.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ExitDialogButton(
                            label = "Stay",
                            isDestructive = false,
                            requester = stayRequester,
                            onMoveHorizontal = { runCatching { exitRequester.requestFocus() } },
                            onClick = onStay,
                            modifier = Modifier.weight(1f),
                        )
                        ExitDialogButton(
                            label = "Exit App",
                            isDestructive = true,
                            requester = exitRequester,
                            onMoveHorizontal = { runCatching { stayRequester.requestFocus() } },
                            onClick = onConfirmExit,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExitDialogButton(
    label: String,
    isDestructive: Boolean,
    requester: FocusRequester,
    onMoveHorizontal: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (focused) 1.05f else 1f,
        animationSpec = tween(durationMillis = 160, easing = TileEase),
        label = "exitDialogBtnScale",
    )

    val bgColor = when {
        focused && isDestructive -> Color(0xFFDC2626)
        focused -> Color.White
        else -> Color(0xFF232327)
    }
    val textColor = when {
        focused && isDestructive -> Color.White
        focused -> Color(0xFF0B0B0E)
        else -> CinemaLauncherPalette.TextPrimary.copy(alpha = 0.86f)
    }

    Box(
        modifier = modifier
            .height(44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(
                width = 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(12.dp),
            )
            .focusRequester(requester)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { ev ->
                val native = ev.nativeKeyEvent
                if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                when (native.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT,
                    KeyEvent.KEYCODE_DPAD_RIGHT,
                        -> {
                        onMoveHorizontal()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                        -> {
                        onClick()
                        true
                    }
                    else -> false
                }
            }
            .clickable(onClick = onClick)
            .focusable(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

private fun formatDashboardClockAndDate(ms: Long): String {
    val date = Date(ms)
    val timeFmt = SimpleDateFormat("hh:mm a", Locale.ENGLISH)
    val dateFmt = SimpleDateFormat("EEEE, dd MMM", Locale.ENGLISH)
    val timePart = timeFmt.format(date).uppercase(Locale.ENGLISH)
    val datePart = dateFmt.format(date)
    return "$timePart | $datePart"
}

@Composable
private fun rememberNetworkTransportStatus(context: Context): NetworkTransportState {
    var status by remember { mutableStateOf(readCurrentNetworkState(context)) }

    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            onDispose { }
        } else {
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    status = readCurrentNetworkState(context)
                }

                override fun onLost(network: Network) {
                    status = readCurrentNetworkState(context)
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    status = readCurrentNetworkState(context)
                }
            }
            runCatching { cm.registerDefaultNetworkCallback(callback) }
            onDispose {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }

    return status
}

private fun readCurrentNetworkState(context: Context): NetworkTransportState {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return NetworkTransportState.OFFLINE
    val active = cm.activeNetwork ?: return NetworkTransportState.OFFLINE
    val caps = cm.getNetworkCapabilities(active) ?: return NetworkTransportState.OFFLINE
    if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
        return NetworkTransportState.OFFLINE
    }
    return when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransportState.ETHERNET
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransportState.WIFI
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransportState.CELLULAR
        else -> NetworkTransportState.WIFI
    }
}