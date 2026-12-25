package com.snv.ottplayer.presentation.dashboard

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SettingsEthernet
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
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private object CinemaLauncherPalette {
    // Flagship Obsidian-Charcoal Studio Backdrop (Netflix / Apple TV+ / Linear inspired)
    val BackdropTop = Color(0xFF08080A)
    val BackdropMid = Color(0xFF0C0C0F)
    val BackdropFloor = Color(0xFF101014)

    // Centered Hero Billboard: Matte Charcoal-Graphite Studio Stage
    val StageLeft = Color(0xFF17171B)
    val StageMid = Color(0xFF141418)
    val StageRight = Color(0xFF1B1C22)
    val StageBorder = Color(0xFF28282F)

    // Brand Cinema Accent (replaces AI pink completely)
    val BrandAccent = Color(0xFFE50914)
    val BrandAmber = Color(0xFFF59E0B)

    // Focused Tile: Crisp Stark White Flagship Surface + Deep Obsidian Ink
    val TileFocusedTop = Color(0xFFFFFFFF)
    val TileFocusedMid = Color(0xFFF6F6F8)
    val TileFocusedBottom = Color(0xFFEAEAEF)
    val TileFocusedInk = Color(0xFF0B0B0E)
    val TileFocusedBorder = Color(0xFFFFFFFF)
    val TileFocusedGlow = Color(0x3DFFFFFF)

    // Unfocused Tile: Matte Studio Charcoal with Clean Hairline Rim
    val TileUnfocusedTop = Color(0xFF1D1D22)
    val TileUnfocusedMid = Color(0xFF17171B)
    val TileUnfocusedBottom = Color(0xFF121216)
    val TileUnfocusedHover = Color(0xFF24242A)
    val TileUnfocusedIcon = Color(0xFFE4E4E7)
    val TileUnfocusedText = Color(0xFFA1A1AA)
    val TileUnfocusedBorder = Color(0xFF2B2B32)

    // Editorial Neutrals
    val TextPrimary = Color(0xFFFAFAFA)
    val TextSecondary = Color(0xFFA1A1AA)
    val TextMuted = Color(0xFF71717A)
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
    MOVIES_SERIES,
    TV_SHOWS,
    TV_GUIDE,
    SETTINGS,
}

private data class LauncherTileItem(
    val id: String,
    val kind: LauncherSectionKind,
    val title: String,
    val subtitle: String,
    val eyebrow: String,
    val onActivate: () -> Unit,
)

/**
 * Screen 2: MAIN TV DASHBOARD (MagentaTV Studio Launcher)
 *
 * - Deep obsidian-midnight studio backdrop with soft reflective floor & subtle magenta glow
 * - Minimal top bar: SNV TV wordmark + real-time digital clock/date + network status pill
 * - Centered Hero Stage with magenta-plum to midnight-slate lighting that smoothly crossfades
 *   as D-pad focus moves across Live TV, TV Shows, TV Guide, and Settings
 * - Overlapping 4-tile bottom dock with solid Magenta active tile & smoky frosted charcoal-slate inactive tiles
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun MainTvDashboardScreen(
    overlayModalOpen: Boolean = false,
    onNavigateToLiveTv: () -> Unit,
    onNavigateToMovies: () -> Unit = {},
    onNavigateToShows: () -> Unit,
    onNavigateToGuide: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onExitApp: () -> Unit,
) {
    val context = LocalContext.current

    // Smooth 300ms fade-in from black on mount
    val fadeInAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        fadeInAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        )
    }

    val networkState = rememberNetworkTransportStatus(context)

    var focusedTileIndex by remember { mutableIntStateOf(0) }
    var exitDialogOpen by remember { mutableStateOf(false) }

    val tileRequesters = remember { List(5) { FocusRequester() } }

    val launcherTiles = remember(
        onNavigateToLiveTv,
        onNavigateToMovies,
        onNavigateToShows,
        onNavigateToGuide,
        onNavigateToSettings,
    ) {
        listOf(
            LauncherTileItem(
                id = "live_tv",
                kind = LauncherSectionKind.LIVE_TV,
                title = "Live TV",
                subtitle = "Live Indian & regional channels with instant channel zapping and seamless playback",
                eyebrow = "SNV TV LIVE BROADCAST",
                onActivate = onNavigateToLiveTv,
            ),
            LauncherTileItem(
                id = "movies_series",
                kind = LauncherSectionKind.MOVIES_SERIES,
                title = "Movies & Series",
                subtitle = "On-demand movies, web series & anime with multi-source auto best-stream playback",
                eyebrow = "SNV CINEMA ON DEMAND",
                onActivate = onNavigateToMovies,
            ),
            LauncherTileItem(
                id = "tv_shows",
                kind = LauncherSectionKind.TV_SHOWS,
                title = "TV Shows",
                subtitle = "Featured prime-time dramas, series, cinema premieres and live match schedules",
                eyebrow = "SNV TV ORIGINAL",
                onActivate = onNavigateToShows,
            ),
            LauncherTileItem(
                id = "tv_guide",
                kind = LauncherSectionKind.TV_GUIDE,
                title = "TV Guide",
                subtitle = "Complete electronic program timeline with up-next listings and quick show reminders",
                eyebrow = "PROGRAM SCHEDULE",
                onActivate = onNavigateToGuide,
            ),
            LauncherTileItem(
                id = "settings",
                kind = LauncherSectionKind.SETTINGS,
                title = "Settings",
                subtitle = "Manage playlist sources, stream engine preferences, display scaling and DNS",
                eyebrow = "SYSTEM PREFERENCES",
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

    val activeTile = launcherTiles[focusedTileIndex.coerceIn(0, launcherTiles.lastIndex)]
    val focusCenterRatio by animateFloatAsState(
        targetValue = when (focusedTileIndex) {
            0 -> 0.22f
            1 -> 0.36f
            2 -> 0.50f
            3 -> 0.64f
            else -> 0.78f
        },
        animationSpec = tween(durationMillis = 220, easing = TileEase),
        label = "dashboardFloorFocusRatio",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = fadeInAlpha.value }
                .background(
                    Brush.verticalGradient(
                        0.00f to CinemaLauncherPalette.BackdropTop,
                        0.64f to CinemaLauncherPalette.BackdropMid,
                        1.00f to CinemaLauncherPalette.BackdropFloor,
                    ),
                )
                .drawBehind {
                    if (size.width <= 0f || size.height <= 0f) return@drawBehind
                    // Subtle overhead neutral studio ambient + restrained warm cinema edge
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0x18FFFFFF),
                                Color(0x12E50914),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.48f, size.height * 0.34f),
                            radius = size.maxDimension * 0.56f,
                        ),
                    )
                    // Crisp dark studio floor vignette
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.74f to Color.Transparent,
                            0.90f to Color(0xFF0A0A0D),
                            1.00f to Color(0xFF050507),
                        ),
                    )
                    // Soft white spotlight reflection beneath the active focused tile
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.08f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * focusCenterRatio, size.height * 0.89f),
                            radius = size.maxDimension * 0.24f,
                        ),
                    )
                }
                .windowInsetsPadding(WindowInsets.safeDrawing),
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
                val portraitTileGap = 14.dp
                val portraitAvailableW = (screenW - outerMargin * 2 - portraitTileGap).coerceAtLeast(200.dp)
                val tileWidth = (portraitAvailableW / 2f).coerceIn(136.dp, 220.dp)
                val tileHeight = (tileWidth * 0.92f).coerceIn(124.dp, 196.dp)
                val heroHeight = (screenH * 0.31f).coerceIn(190.dp, 280.dp)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = outerMargin, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    MinimalDashboardTopBar(
                        height = topBarHeight,
                        horizontalPadding = 0.dp,
                        isCompact = true,
                        isPortrait = true,
                        networkState = networkState,
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    HeroBackdropStage(
                        activeTile = activeTile,
                        isCompact = true,
                        isPortrait = true,
                        tileHeight = tileHeight,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(heroHeight),
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Column(
                        verticalArrangement = Arrangement.spacedBy(portraitTileGap),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        for (rowIndex in 0..1) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(portraitTileGap),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                for (colIndex in 0..1) {
                                    val index = rowIndex * 2 + colIndex
                                    DashboardLauncherTileSlot(
                                        tile = launcherTiles[index],
                                        index = index,
                                        isPortrait = true,
                                        isCompact = true,
                                        tileWidth = tileWidth,
                                        tileHeight = tileHeight,
                                        isFocused = focusedTileIndex == index,
                                        tileRequesters = tileRequesters,
                                        onFocused = { focusedTileIndex = index },
                                        onRequestExit = { exitDialogOpen = true },
                                    )
                                }
                            }
                        }
                        if (launcherTiles.size > 4) {
                            DashboardLauncherTileSlot(
                                tile = launcherTiles[4],
                                index = 4,
                                isPortrait = true,
                                isCompact = true,
                                tileWidth = tileWidth * 2 + portraitTileGap,
                                tileHeight = (tileHeight * 0.72f).coerceAtLeast(88.dp),
                                isFocused = focusedTileIndex == 4,
                                tileRequesters = tileRequesters,
                                onFocused = { focusedTileIndex = 4 },
                                onRequestExit = { exitDialogOpen = true },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                }
            } else {
                val tileGap = (screenW * 0.014f).coerceIn(10.dp, 18.dp)
                val tileWidth = (screenW * 0.122f).coerceIn(104.dp, 168.dp)
                val tileHeight = (tileWidth * 1.12f).coerceIn(116.dp, 192.dp)

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // =============================================================
                    // MINIMAL TOP BAR (Brand + Clock + Network Pill)
                    // =============================================================
                    MinimalDashboardTopBar(
                        height = topBarHeight,
                        horizontalPadding = outerMargin,
                        isCompact = isCompact,
                        isPortrait = false,
                        networkState = networkState,
                    )

                    // =============================================================
                    // CENTER HERO STAGE + OVERLAPPING FLOATING LAUNCHER TILE DOCK
                    // =============================================================
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = outerMargin),
                        contentAlignment = Alignment.Center,
                    ) {
                        // Centered 16:9 Cinema Billboard behind the overlapping bottom tile dock
                        HeroBackdropStage(
                            activeTile = activeTile,
                            isCompact = isCompact,
                            isPortrait = false,
                            tileHeight = tileHeight,
                            modifier = Modifier
                                .fillMaxWidth(0.74f)
                                .height((screenH * 0.62f).coerceIn(230.dp, 500.dp))
                                .align(Alignment.TopCenter),
                        )

                        // Overlapping Horizontal Floating Tile Dock
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = if (isCompact) 32.dp else 56.dp),
                            horizontalArrangement = Arrangement.spacedBy(tileGap),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            launcherTiles.forEachIndexed { index, tile ->
                                DashboardLauncherTileSlot(
                                    tile = tile,
                                    index = index,
                                    isPortrait = false,
                                    isCompact = isCompact,
                                    tileWidth = tileWidth,
                                    tileHeight = tileHeight,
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
        isPortrait && index == 4 -> FocusRequester.Cancel
        isPortrait -> if (index % 2 == 0) FocusRequester.Cancel else tileRequesters[index - 1]
        index == 0 -> FocusRequester.Cancel
        else -> tileRequesters[index - 1]
    }
    val rightTarget = when {
        isPortrait && index == 4 -> FocusRequester.Cancel
        isPortrait -> if (index % 2 == 1) FocusRequester.Cancel else tileRequesters[index + 1]
        index == lastIndex -> FocusRequester.Cancel
        else -> tileRequesters[index + 1]
    }
    val upTarget = when {
        isPortrait && index == 4 -> tileRequesters[2]
        isPortrait && index >= 2 -> tileRequesters[index - 2]
        else -> FocusRequester.Cancel
    }
    val downTarget = when {
        isPortrait && index < 2 -> tileRequesters[index + 2]
        isPortrait && index in 2..3 && lastIndex >= 4 -> tileRequesters[4]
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
                        if (isPortrait) {
                            if (index in 1..3 && index % 2 == 1) runCatching { tileRequesters[index - 1].requestFocus() }
                        } else if (index > 0) {
                            runCatching { tileRequesters[index - 1].requestFocus() }
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (isPortrait) {
                            if (index < 4 && index % 2 == 0) runCatching { tileRequesters[index + 1].requestFocus() }
                        } else if (index < lastIndex) {
                            runCatching { tileRequesters[index + 1].requestFocus() }
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (isPortrait && index == 4) {
                            runCatching { tileRequesters[2].requestFocus() }
                        } else if (isPortrait && index >= 2) {
                            runCatching { tileRequesters[index - 2].requestFocus() }
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (isPortrait && index < 2) {
                            runCatching { tileRequesters[index + 2].requestFocus() }
                        } else if (isPortrait && index in 2..3 && lastIndex >= 4) {
                            runCatching { tileRequesters[4].requestFocus() }
                        }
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

@Composable
private fun HeroBackdropStage(
    activeTile: LauncherTileItem,
    isCompact: Boolean,
    isPortrait: Boolean,
    tileHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val stageShape = remember { RoundedCornerShape(14.dp) }

    Box(
        modifier = modifier
            .clip(stageShape)
            .background(
                Brush.horizontalGradient(
                    0.00f to CinemaLauncherPalette.StageLeft,
                    0.50f to CinemaLauncherPalette.StageMid,
                    1.00f to CinemaLauncherPalette.StageRight,
                ),
            )
            .drawBehind {
                // Restrained cinema-red top-left ember (editorial Netflix/JioTV studio feel)
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x2AE50914),
                            Color(0x10B91C1C),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.16f, size.height * 0.28f),
                        radius = size.maxDimension * 0.54f,
                    ),
                )
                // Subtle cool studio key-light on the right
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x1CFFFFFF),
                            Color(0x0A94A3B8),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.78f, size.height * 0.26f),
                        radius = size.maxDimension * 0.50f,
                    ),
                )
                // Bottom scrim so floating white/charcoal tiles stay high-contrast
                drawRect(
                    brush = Brush.verticalGradient(
                        0.00f to Color.Transparent,
                        0.66f to Color(0x5209090B),
                        1.00f to Color(0xEA08080A),
                    ),
                )
            }
            .border(
                width = 1.dp,
                color = CinemaLauncherPalette.StageBorder,
                shape = stageShape,
            )
            .padding(
                start = if (isPortrait) 22.dp else if (isCompact) 28.dp else 46.dp,
                end = if (isPortrait) 20.dp else if (isCompact) 24.dp else 42.dp,
                top = if (isPortrait) 20.dp else if (isCompact) 20.dp else 32.dp,
                bottom = if (isPortrait) 20.dp else (tileHeight * 0.54f).coerceAtLeast(72.dp),
            ),
    ) {
        AnimatedContent(
            targetState = activeTile,
            transitionSpec = {
                (fadeIn(tween(220)) + slideInHorizontally(tween(240, easing = TileEase)) { it / 20 })
                    .togetherWith(fadeOut(tween(150)) + slideOutHorizontally(tween(160)) { -it / 20 })
            },
            label = "heroSectionAnimatedContent",
            modifier = Modifier.fillMaxSize(),
        ) { tile ->
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.CenterStart,
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(if (isCompact || isPortrait) 5.dp else 8.dp),
                    modifier = Modifier.fillMaxWidth(if (isPortrait) 0.78f else 0.64f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        if (tile.kind == LauncherSectionKind.LIVE_TV) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(CinemaLauncherPalette.BrandAccent),
                            )
                        }
                        Text(
                            text = tile.eyebrow,
                            color = CinemaLauncherPalette.TextSecondary,
                            fontSize = if (isCompact || isPortrait) 9.5.sp else 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.6.sp,
                            maxLines = 1,
                        )
                    }

                    Text(
                        text = tile.title.uppercase(Locale.ENGLISH),
                        color = CinemaLauncherPalette.TextPrimary,
                        fontSize = if (isPortrait) 25.sp else if (isCompact) 28.sp else 40.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Text(
                        text = tile.subtitle,
                        color = CinemaLauncherPalette.TextSecondary.copy(alpha = 0.90f),
                        fontSize = if (isCompact || isPortrait) 11.5.sp else 14.sp,
                        fontWeight = FontWeight.Normal,
                        lineHeight = if (isCompact || isPortrait) 16.sp else 20.sp,
                        maxLines = if (isPortrait) 3 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Subtle oversized architectural watermark emblem on the right
                TileSectionVectorIcon(
                    kind = tile.kind,
                    tint = Color.White.copy(alpha = if (isPortrait) 0.065f else 0.085f),
                    strokeDp = 1.4.dp,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = if (isPortrait) 2.dp else if (isCompact) 12.dp else 28.dp)
                        .size(if (isPortrait) 72.dp else if (isCompact) 88.dp else 128.dp),
                )
            }
        }
    }
}

/**
 * Crisp monochrome thin-stroke vector iconography drawn natively via Canvas to match
 * the exact clean minimal white line aesthetic of the MagentaTV reference tiles.
 */
@Composable
private fun TileSectionVectorIcon(
    kind: LauncherSectionKind,
    tint: Color,
    strokeDp: Dp = 1.9.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val strokePx = strokeDp.toPx()

        when (kind) {
            LauncherSectionKind.LIVE_TV -> {
                // Exact minimal flatscreen TV silhouette from "TV" tile in reference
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
                // Clean pedestal stem & horizontal base foot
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
                // Cinema clapperboard / film reel outline matching the monochrome icon aesthetic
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

            LauncherSectionKind.TV_SHOWS -> {
                // Exact rounded play-frame icon matching "Streaming" tile in reference
                val boxW = w * 0.68f
                val boxH = h * 0.50f
                val left = (w - boxW) / 2f
                val top = (h - boxH) / 2f
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(left, top),
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(5.dp.toPx()),
                    style = Stroke(width = strokePx),
                )
                val triR = boxH * 0.24f
                val cx = w * 0.51f
                val cy = h * 0.50f
                val playPath = Path().apply {
                    moveTo(cx - triR * 0.55f, cy - triR * 0.80f)
                    lineTo(cx + triR * 0.85f, cy)
                    lineTo(cx - triR * 0.55f, cy + triR * 0.80f)
                    close()
                }
                drawPath(playPath, color = tint, style = Stroke(width = strokePx, cap = StrokeCap.Round))
            }

            LauncherSectionKind.TV_GUIDE -> {
                // Exact 2x2 rounded-square grid icon matching "Apps" tile in reference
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
                // Clean minimal geometric gear outline with thin strokes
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
    val shape = remember { RoundedCornerShape(12.dp) }
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            isFocused -> 1.06f
            isHovered -> 1.02f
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
            isHovered -> Color(0xFF42424A)
            else -> CinemaLauncherPalette.TileUnfocusedBorder
        },
        animationSpec = tween(durationMillis = 190),
        label = "cinemaTileBorder_${item.id}",
    )

    val shadowModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && isFocused) {
        Modifier.shadow(
            elevation = 20.dp,
            shape = shape,
            clip = false,
            ambientColor = CinemaLauncherPalette.TileFocusedGlow,
            spotColor = CinemaLauncherPalette.TileFocusedGlow,
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .drawBehind {
                if (glowAlpha > 0.01f) {
                    val cornerPx = 12.dp.toPx()
                    val spreadPx = 12.dp.toPx()
                    val offsetYPx = 8.dp.toPx()
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.22f * glowAlpha),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.55f + offsetYPx),
                            radius = size.maxDimension * 0.80f,
                        ),
                        topLeft = Offset(-spreadPx, -spreadPx * 0.25f + offsetYPx),
                        size = Size(size.width + spreadPx * 2f, size.height + spreadPx * 1.25f),
                        cornerRadius = CornerRadius(cornerPx + spreadPx * 0.4f),
                    )
                }
            }
            .then(shadowModifier)
            .clip(shape)
            .background(
                brush = when {
                    isFocused -> Brush.verticalGradient(
                        0.00f to CinemaLauncherPalette.TileFocusedTop,
                        0.55f to CinemaLauncherPalette.TileFocusedMid,
                        1.00f to CinemaLauncherPalette.TileFocusedBottom,
                    )
                    isHovered -> Brush.verticalGradient(
                        0.00f to CinemaLauncherPalette.TileUnfocusedHover,
                        1.00f to CinemaLauncherPalette.TileUnfocusedMid,
                    )
                    else -> Brush.verticalGradient(
                        0.00f to CinemaLauncherPalette.TileUnfocusedTop,
                        0.52f to CinemaLauncherPalette.TileUnfocusedMid,
                        1.00f to CinemaLauncherPalette.TileUnfocusedBottom,
                    )
                },
            )
            .border(
                width = if (isFocused) 1.5.dp else 1.dp,
                color = borderColor,
                shape = shape,
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .hoverable(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = item.onActivate,
            )
            .padding(
                horizontal = if (isCompact) 10.dp else 14.dp,
                vertical = if (isCompact) 11.dp else 14.dp,
            ),
    ) {
        if (item.kind == LauncherSectionKind.LIVE_TV) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(CinemaLauncherPalette.BrandAccent),
            )
        }

        // Crisp monochrome centered vector icon (dark ink on white focused tile, off-white on charcoal)
        TileSectionVectorIcon(
            kind = item.kind,
            tint = if (isFocused) CinemaLauncherPalette.TileFocusedInk else CinemaLauncherPalette.TileUnfocusedIcon,
            strokeDp = if (isCompact) 1.8.dp else 2.1.dp,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = if (isCompact) 14.dp else 18.dp)
                .size(if (isCompact) 36.dp else 44.dp),
        )

        // Crisp bottom-centered single-line title label
        Text(
            text = item.title,
            color = if (isFocused) CinemaLauncherPalette.TileFocusedInk else CinemaLauncherPalette.TileUnfocusedText,
            fontSize = if (isCompact) 11.5.sp else 13.sp,
            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
            letterSpacing = 0.15.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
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
    val (icon, label, tint) = when (networkState) {
        NetworkTransportState.ETHERNET -> Triple(
            Icons.Outlined.SettingsEthernet,
            "Ethernet",
            CinemaLauncherPalette.StatusOnline,
        )
        NetworkTransportState.WIFI -> Triple(
            Icons.Outlined.Wifi,
            "Wi-Fi",
            CinemaLauncherPalette.StatusOnline,
        )
        NetworkTransportState.CELLULAR -> Triple(
            Icons.Outlined.Wifi,
            "Online",
            CinemaLauncherPalette.StatusOnline,
        )
        NetworkTransportState.OFFLINE -> Triple(
            Icons.Outlined.WifiOff,
            "Offline",
            CinemaLauncherPalette.StatusOffline,
        )
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
            .padding(horizontal = if (isCompact) 9.dp else 11.dp, vertical = 5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(tint),
        )
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(if (isCompact) 14.dp else 16.dp),
        )
        Text(
            text = label,
            color = CinemaLauncherPalette.TextSecondary,
            fontSize = if (isCompact) 11.sp else 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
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