
package com.snv.ottplayer.presentation.components

import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompassCalibration
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.snv.ottplayer.domain.model.Channel
import com.snv.ottplayer.domain.model.PlaylistProvider
import com.snv.ottplayer.domain.model.ProviderSyncStatus
import com.snv.ottplayer.domain.model.ProviderType
import com.snv.ottplayer.presentation.player.NavTab
import com.snv.ottplayer.presentation.player.SnvCategorySelection
import com.snv.ottplayer.presentation.player.SnvCategoryType
import com.snv.ottplayer.presentation.theme.SnvColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

/**
 * Cinema Studio Chrome Palette for Top Navbar, Server Picker, Glass Rails & Browse Hub.
 * Ensures crisp 10-foot TV contrast and zero color clash with HomeScreen / Dashboard / Guide.
 */
private object CinemaChromePalette {
    val SurfaceModal = Color(0xFA141416)
    val SurfaceGlass = Color(0xF5111113)
    val SurfaceRaised = Color(0xFF1D1D22)
    val BrowseTop = Color(0xFF16161A)
    val BrowseMid = Color(0xFF101013)
    val BrowseBottom = Color(0xFF08080A)

    val PlatinumPill = Color(0xFFFFFFFF)
    val PlatinumInk = Color(0xFF0B0B0E)
    val BrandAccent = Color(0xFFE50914)
    val WarmGold = Color(0xFFFBBF24)
    val LiveEmerald = Color(0xFF34D399)

    val TextPrimary = Color(0xFFFAFAFA)
    val TextSecondary = Color(0xFFA1A1AA)
    val TextMuted = Color(0xFF71717A)

    val Hairline = Color(0xFF26262C)
    val HairlineStrong = Color(0xFF34343D)
}

/**
 * Top bar modeled on sleek Cinema TV interfaces:
 * - Left: SNV TV wordmark | IST live clock + date
 * - Center (wide): Segmented pill switcher (`Live TV`, `Guide`, `Shows`) with crisp platinum active pill
 * - Right: Server selector dropdown -> Category trigger (wide) -> Search toggle -> Settings gear
 */
@Composable
fun SnvTopNavbar(
    isWideScreen: Boolean,
    showFullMeta: Boolean = isWideScreen,
    showCenterTabs: Boolean = false,
    showBrandMark: Boolean = true,
    showSettingsButton: Boolean = true,
    isCompactHeight: Boolean = false,
    nowMs: Long,
    selectedTab: NavTab,
    onSelectTab: (NavTab) -> Unit,
    providers: List<PlaylistProvider>,
    selectedProviderId: String?,
    providerStatuses: Map<String, ProviderSyncStatus> = emptyMap(),
    totalChannelsCount: Int,
    isPremiumUnlocked: Boolean = false,
    hasPremiumServers: Boolean = false,
    premiumServerIds: Set<String> = emptySet(),
    onSubmitPremiumCode: (code: String, onResult: (Boolean, String?) -> Unit) -> Unit = { _, cb -> cb(false, "Invalid Premium Code. Please try again.") },
    onSelectProvider: (String) -> Unit,
    onUpdateProvider: (
        providerId: String,
        name: String,
        url: String?,
        epgUrl: String?,
        username: String?,
        password: String?,
        macAddress: String?,
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onDeleteProvider: (String) -> Unit = {},
    onRefreshPlaylist: () -> Unit,
    onOpenAddSource: () -> Unit,
    isSyncing: Boolean,
    activeCategory: SnvCategorySelection,
    onOpenCategoriesDrawer: () -> Unit,
    searchQuery: String,
    searchTriggerCount: Int = 0,
    onSearchChange: (String) -> Unit,
    onSearchFocusChange: (Boolean) -> Unit = {},
    remindersCount: Int,
    onOpenSettings: () -> Unit,
    onBrandClick: (() -> Unit)? = null,
    topBarEntryRequester: FocusRequester? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    var serverMenuOpen by remember { mutableStateOf(false) }
    var searchExpanded by remember { mutableStateOf(searchQuery.isNotBlank()) }
    var focusSearchOnOpen by remember { mutableStateOf(false) }
    var searchFieldFocused by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(searchTriggerCount) {
        if (searchTriggerCount > 0) {
            focusSearchOnOpen = true
            searchExpanded = true
        }
    }

    LaunchedEffect(searchExpanded) {
        onSearchFocusChange(searchExpanded)
        if (searchExpanded && focusSearchOnOpen) {
            focusSearchOnOpen = false
            delay(60L)
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    val isAllServers = selectedProviderId == "all"
    val activeProvider = if (isAllServers) null else providers.firstOrNull { it.id == selectedProviderId } ?: providers.firstOrNull()
    val shortProviderLabel = remember(activeProvider, isAllServers) {
        when {
            isAllServers -> "All Servers"
            else -> activeProvider?.name?.trim()?.takeIf { it.isNotEmpty() } ?: "Sources"
        }
    }

    Surface(
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .statusBarsPadding()
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown) {
                        when (ev.key) {
                            Key.DirectionUp -> true
                            Key.DirectionDown -> {
                                if (!searchExpanded || searchFieldFocused) {
                                    onMoveDown?.invoke()
                                    onMoveDown != null
                                } else {
                                    false
                                }
                            }
                            else -> false
                        }
                    } else {
                        false
                    }
                },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(
                        when {
                            isCompactHeight -> 46.dp
                            isWideScreen -> 62.dp
                            else -> 54.dp
                        },
                    )
                    .padding(horizontal = if (showFullMeta) 24.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // LEFT: Brand + Inline IST Clock & Date
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (showBrandMark) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .then(
                                    if (!showCenterTabs && topBarEntryRequester != null) {
                                        Modifier.focusRequester(topBarEntryRequester)
                                    } else {
                                        Modifier
                                    },
                                )
                                .tvFocusable(shape = RoundedCornerShape(8.dp))
                                .clickable { onBrandClick?.invoke() ?: onSelectTab(NavTab.LIVE_TV) }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "SNV",
                                color = CinemaChromePalette.TextPrimary,
                                fontSize = if (isWideScreen) 19.sp else 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.4).sp,
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(CinemaChromePalette.BrandAccent)
                                    .padding(horizontal = 5.dp, vertical = 1.5.dp),
                            ) {
                                Text(
                                    text = "TV",
                                    color = Color.White,
                                    fontSize = if (isWideScreen) 10.sp else 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp,
                                )
                            }
                        }
                    }

                    if (showFullMeta) {
                        if (showBrandMark) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(16.dp)
                                    .background(CinemaChromePalette.HairlineStrong),
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = formatClockIST(nowMs),
                                color = CinemaChromePalette.TextPrimary,
                                fontSize = if (isCompactHeight) 13.sp else 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = formatDateIST(nowMs),
                                color = CinemaChromePalette.TextMuted,
                                fontSize = if (isCompactHeight) 11.sp else 12.5.sp,
                                modifier = Modifier.padding(bottom = 1.dp),
                            )
                        }
                    } else if (!showBrandMark) {
                        Text(
                            text = formatClockIST(nowMs),
                            color = CinemaChromePalette.TextSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                // CENTER: Segmented view tabs
                if (isWideScreen && showCenterTabs) {
                    Surface(
                        color = Color.White.copy(alpha = 0.06f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, CinemaChromePalette.Hairline),
                    ) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            NavTab.entries.forEach { tab ->
                                val active = tab == selectedTab
                                val pillBg by animateColorAsState(
                                    targetValue = if (active) CinemaChromePalette.PlatinumPill else Color.Transparent,
                                    animationSpec = tween(durationMillis = 160),
                                    label = "topNavBg",
                                )
                                val pillText by animateColorAsState(
                                    targetValue = if (active) CinemaChromePalette.PlatinumInk else CinemaChromePalette.TextSecondary,
                                    animationSpec = tween(durationMillis = 160),
                                    label = "topNavText",
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(pillBg)
                                        .then(
                                            if (active && topBarEntryRequester != null) {
                                                Modifier.focusRequester(topBarEntryRequester)
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .tvFocusable(shape = CircleShape)
                                        .clickable { onSelectTab(tab) }
                                        .padding(horizontal = 18.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = tab.label,
                                        color = pillText,
                                        fontSize = 13.5.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }

                // RIGHT: Server selector | Category button (wide) | Search | Settings icon
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (showFullMeta) 6.dp else 8.dp),
                ) {
                    // Server selector pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .widthIn(max = if (isWideScreen) 188.dp else 156.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.05f))
                            .border(1.dp, CinemaChromePalette.Hairline, RoundedCornerShape(8.dp))
                            .tvFocusable(shape = RoundedCornerShape(8.dp))
                            .clickable { serverMenuOpen = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.5.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isSyncing -> SnvColors.WarnAmber
                                        totalChannelsCount > 0 -> CinemaChromePalette.LiveEmerald
                                        else -> CinemaChromePalette.TextMuted
                                    },
                                ),
                        )
                        Text(
                            text = shortProviderLabel,
                            color = CinemaChromePalette.TextPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(
                            imageVector = Icons.Filled.ExpandMore,
                            contentDescription = "Choose server",
                            tint = CinemaChromePalette.TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }

                    // Desktop/TV Categories drawer trigger
                    if (isWideScreen) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .border(1.dp, CinemaChromePalette.Hairline, RoundedCornerShape(8.dp))
                                .tvFocusable(shape = RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenCategoriesDrawer)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = activeCategory.label,
                                color = CinemaChromePalette.TextPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                            Icon(
                                imageVector = Icons.Filled.ExpandMore,
                                contentDescription = "Open categories",
                                tint = CinemaChromePalette.TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    if (showFullMeta || isWideScreen) {
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .width(1.dp)
                                .height(16.dp)
                                .background(CinemaChromePalette.HairlineStrong),
                        )
                    }

                    // Search icon button
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                if (searchExpanded || searchQuery.isNotBlank()) CinemaChromePalette.PlatinumPill
                                else Color.White.copy(alpha = 0.05f),
                            )
                            .tvFocusable(shape = CircleShape)
                            .clickable {
                                if (!searchExpanded) {
                                    focusSearchOnOpen = true
                                }
                                searchExpanded = !searchExpanded
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = "Search channels",
                            tint = if (searchExpanded || searchQuery.isNotBlank()) CinemaChromePalette.PlatinumInk else CinemaChromePalette.TextPrimary,
                            modifier = Modifier.size(17.dp),
                        )
                    }

                    // Settings gear
                    if (showSettingsButton) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.05f))
                                .tvFocusable(shape = CircleShape)
                                .clickable(onClick = onOpenSettings),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Settings",
                                tint = CinemaChromePalette.TextPrimary,
                                modifier = Modifier.size(17.dp),
                            )
                            if (remindersCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(3.dp)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(CinemaChromePalette.LiveEmerald),
                                )
                            }
                        }
                    }
                }
            }

            // Expandable Navbar Search Strip (synchronous local buffer prevents IME keystroke drops)
            AnimatedVisibility(visible = searchExpanded) {
                var localNavQuery by remember { mutableStateOf(searchQuery) }
                var lastNavTypedMs by remember { mutableLongStateOf(0L) }
                val navKeyboardController = LocalSoftwareKeyboardController.current

                LaunchedEffect(searchQuery) {
                    if (searchQuery != localNavQuery && (SystemClock.uptimeMillis() - lastNavTypedMs) > 750L) {
                        localNavQuery = searchQuery
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isWideScreen) 24.dp else 14.dp)
                        .padding(bottom = 10.dp)
                        .clip(CircleShape)
                        .background(CinemaChromePalette.SurfaceRaised)
                        .border(
                            width = if (searchFieldFocused) 2.dp else 1.dp,
                            color = if (searchFieldFocused) Color.White else CinemaChromePalette.HairlineStrong,
                            shape = CircleShape,
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            runCatching { searchFocusRequester.requestFocus() }
                            navKeyboardController?.show()
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = CinemaChromePalette.TextSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                    BasicTextField(
                        value = localNavQuery,
                        onValueChange = { next ->
                            lastNavTypedMs = SystemClock.uptimeMillis()
                            localNavQuery = next
                            onSearchChange(next)
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { navKeyboardController?.hide() }),
                        textStyle = TextStyle(
                            color = CinemaChromePalette.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        cursorBrush = SolidColor(CinemaChromePalette.WarmGold),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(searchFocusRequester)
                            .onFocusChanged {
                                searchFieldFocused = it.hasFocus
                                onSearchFocusChange(it.hasFocus || searchExpanded)
                            }
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                                    if (localNavQuery.isNotEmpty()) {
                                        lastNavTypedMs = SystemClock.uptimeMillis()
                                        localNavQuery = ""
                                        onSearchChange("")
                                    } else {
                                        searchExpanded = false
                                    }
                                    true
                                } else {
                                    false
                                }
                            },
                        decorationBox = { inner ->
                            if (localNavQuery.isEmpty()) {
                                Text(
                                    text = "Search channel, number or show…",
                                    color = CinemaChromePalette.TextMuted,
                                    fontSize = 13.5.sp,
                                )
                            }
                            inner()
                        },
                    )
                    if (localNavQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Clear search",
                            tint = CinemaChromePalette.TextSecondary,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .tvFocusable(shape = CircleShape)
                                .clickable {
                                    lastNavTypedMs = SystemClock.uptimeMillis()
                                    localNavQuery = ""
                                    onSearchChange("")
                                }
                                .padding(2.dp),
                        )
                    }
                }
            }
        }
    }

    if (serverMenuOpen) {
        SnvChooseServerDialog(
            isWideScreen = isWideScreen,
            providers = providers,
            selectedProviderId = if (isAllServers) "all" else activeProvider?.id,
            providerStatuses = providerStatuses,
            totalChannelsCount = totalChannelsCount,
            isSyncing = isSyncing,
            isPremiumUnlocked = isPremiumUnlocked,
            hasPremiumServers = hasPremiumServers,
            premiumServerIds = premiumServerIds,
            onSubmitPremiumCode = onSubmitPremiumCode,
            onSelectProvider = { id ->
                onSelectProvider(id)
                serverMenuOpen = false
            },
            onUpdateProvider = onUpdateProvider,
            onDeleteProvider = onDeleteProvider,
            onRefresh = onRefreshPlaylist,
            onAddSource = {
                serverMenuOpen = false
                onOpenAddSource()
            },
            onDismiss = { serverMenuOpen = false },
        )
    }
}

@Composable
private fun SnvChooseServerDialog(
    isWideScreen: Boolean,
    providers: List<PlaylistProvider>,
    selectedProviderId: String?,
    providerStatuses: Map<String, ProviderSyncStatus>,
    totalChannelsCount: Int,
    isSyncing: Boolean,
    isPremiumUnlocked: Boolean = false,
    hasPremiumServers: Boolean = false,
    premiumServerIds: Set<String> = emptySet(),
    onSubmitPremiumCode: (code: String, onResult: (Boolean, String?) -> Unit) -> Unit = { _, cb -> cb(false, "Invalid Premium Code. Please try again.") },
    onSelectProvider: (String) -> Unit,
    onUpdateProvider: (
        providerId: String,
        name: String,
        url: String?,
        epgUrl: String?,
        username: String?,
        password: String?,
        macAddress: String?,
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onDeleteProvider: (String) -> Unit = {},
    onRefresh: () -> Unit,
    onAddSource: () -> Unit,
    onDismiss: () -> Unit,
) {
    var editingProvider by remember { mutableStateOf<PlaylistProvider?>(null) }
    var deletingProvider by remember { mutableStateOf<PlaylistProvider?>(null) }
    var premiumCodeDialogOpen by remember { mutableStateOf(false) }
    var premiumDraftCode by remember { mutableStateOf("") }
    var premiumErrorMsg by remember { mutableStateOf<String?>(null) }
    var premiumSuccessOpen by remember { mutableStateOf(false) }
    val unlockButtonRequester = remember { FocusRequester() }
    val onlineCount = providers.count { p ->
        val st = providerStatuses[p.id]
        st?.online == true || (p.id == selectedProviderId && totalChannelsCount > 0)
    }
    val allCombinedCount = remember(providers, providerStatuses, totalChannelsCount, selectedProviderId) {
        if (selectedProviderId == "all" && totalChannelsCount > 0) {
            totalChannelsCount
        } else {
            providers.sumOf { providerStatuses[it.id]?.channelCount ?: 0 }
        }
    }
    val intFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    val maxDialogHeight = (LocalConfiguration.current.screenHeightDp * 0.78f).coerceIn(260f, 520f).dp
    val serverListState = rememberLazyListState()
    val selectedServerRequester = remember { FocusRequester() }
    val refreshServerRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        val selectedIdx = providers.indexOfFirst { it.id == selectedProviderId }
        if (selectedIdx > 0) {
            runCatching { serverListState.scrollToItem(selectedIdx) }
        }
        delay(50L)
        val ok = runCatching { selectedServerRequester.requestFocus() }.isSuccess
        if (!ok) {
            runCatching { refreshServerRequester.requestFocus() }
        }
    }
    LaunchedEffect(premiumSuccessOpen) {
        if (!premiumSuccessOpen && isPremiumUnlocked) {
            delay(80L)
            val ok = runCatching { selectedServerRequester.requestFocus() }.isSuccess
            if (!ok) {
                runCatching { refreshServerRequester.requestFocus() }
            }
        }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BackHandler { onDismiss() }
        val windowProvider = LocalView.current.parent as? DialogWindowProvider
        SideEffect {
            val win = windowProvider?.window ?: return@SideEffect
            runCatching {
                WindowCompat.setDecorFitsSystemWindows(win, false)
                WindowCompat.getInsetsController(win, win.decorView).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    win.isNavigationBarContrastEnforced = false
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.Back)) {
                        onDismiss()
                        true
                    } else {
                        false
                    }
                }
                .clickable(onClick = onDismiss)
                .systemBarsPadding()
                .displayCutoutPadding()
                .padding(
                    top = if (isWideScreen) 64.dp else 56.dp,
                    start = 12.dp,
                    end = if (isWideScreen) 80.dp else 12.dp,
                    bottom = 16.dp,
                ),
            contentAlignment = if (isWideScreen) Alignment.TopEnd else Alignment.TopCenter,
        ) {
            Surface(
                color = CinemaChromePalette.SurfaceModal,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, CinemaChromePalette.HairlineStrong),
                shadowElevation = 28.dp,
                modifier = Modifier
                    .then(if (isWideScreen) Modifier.width(380.dp) else Modifier.fillMaxWidth())
                    .heightIn(max = maxDialogHeight)
                    .clickable(enabled = false, onClick = {}),
            ) {
                Column {
                    // Header: "Choose server" + "X of Y online" | "Refresh" pill
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Choose server",
                                color = CinemaChromePalette.TextPrimary,
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "$onlineCount of ${providers.size.coerceAtLeast(1)} online",
                                color = CinemaChromePalette.TextMuted,
                                fontSize = 12.sp,
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF222228))
                                .border(1.dp, CinemaChromePalette.HairlineStrong, CircleShape)
                                .focusRequester(refreshServerRequester)
                                .tvFocusable(shape = CircleShape)
                                .clickable(enabled = !isSyncing, onClick = onRefresh)
                                .padding(horizontal = 12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh",
                                tint = CinemaChromePalette.TextPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (isSyncing) "Refreshing" else "Refresh",
                                color = CinemaChromePalette.TextPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    HorizontalDivider(color = CinemaChromePalette.Hairline)

                    // Server Rows (virtualized LazyColumn supports 100+ servers smoothly with D-Pad & scroll)
                    if (providers.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = if (isSyncing) {
                                    "Loading playlists..."
                                } else {
                                    "Unable to load playlists. Please check your connection."
                                },
                                color = CinemaChromePalette.TextSecondary,
                                fontSize = 13.sp,
                            )
                            if (!isSyncing) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color.White)
                                        .tvFocusable(shape = CircleShape)
                                        .clickable(onClick = onRefresh)
                                        .padding(horizontal = 16.dp, vertical = 7.dp),
                                ) {
                                    Text(
                                        text = "Retry",
                                        color = CinemaChromePalette.PlatinumInk,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            state = serverListState,
                            contentPadding = PaddingValues(8.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.weight(1f, fill = false),
                        ) {
                            itemsIndexed(providers, key = { _, p -> p.id }) { idx, p ->
                                val selected = p.id == selectedProviderId
                                val st = providerStatuses[p.id]
                                val cachedCount = st?.channelCount ?: 0
                                val effectiveCount = if (selected && totalChannelsCount > 0) totalChannelsCount else cachedCount
                                val isOnline = st?.online == true || effectiveCount > 0
                                val isChecking = st?.isSyncing == true || (selected && isSyncing && effectiveCount == 0)

                                val isCustom = !p.isRemoteManaged()
                                val isProServer = isPremiumUnlocked && p.id in premiumServerIds
                                val shortTag = when (p.type) {
                                    ProviderType.XTREAM_CODES -> "XC"
                                    ProviderType.STALKER_PORTAL -> "MAG"
                                    else -> when {
                                        isCustom -> "M3U"
                                        isProServer -> "PRO"
                                        else -> "FREE"
                                    }
                                }
                                val subText = when {
                                    isChecking -> "Checking…"
                                    isOnline && effectiveCount > 0 -> "Online · ${intFmt.format(effectiveCount)} channels"
                                    st?.online == false -> "Offline"
                                    isCustom -> p.url
                                    else -> "Ready"
                                }

                                ServerChoiceRow(
                                    name = p.name,
                                    badgeTag = shortTag,
                                    isProBadge = isProServer,
                                    subtitle = subText,
                                    selected = selected,
                                    online = isOnline,
                                    checking = isChecking,
                                    onEdit = if (isCustom) {
                                        { editingProvider = p }
                                    } else {
                                        null
                                    },
                                    onDelete = if (isCustom) {
                                        { deletingProvider = p }
                                    } else {
                                        null
                                    },
                                    modifier = if (selected) Modifier.focusRequester(selectedServerRequester) else Modifier,
                                    onClick = { onSelectProvider(p.id) },
                                )
                            }

                            if (providers.size > 1) {
                                item(key = "all_servers_row") {
                                    val selected = selectedProviderId == "all"
                                    val subText = if (allCombinedCount > 0) {
                                        "Online · ${intFmt.format(allCombinedCount)} channels"
                                    } else {
                                        "All active sources combined"
                                    }
                                    ServerChoiceRow(
                                        name = "All servers",
                                        badgeTag = "ALL",
                                        subtitle = subText,
                                        selected = selected,
                                        online = allCombinedCount > 0 || onlineCount > 0,
                                        checking = isSyncing && selected,
                                        onClick = { onSelectProvider("all") },
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = CinemaChromePalette.Hairline)

                    if (!isPremiumUnlocked && hasPremiumServers) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF1D1517))
                                .focusRequester(unlockButtonRequester)
                                .tvFocusable(shape = RoundedCornerShape(0.dp))
                                .clickable {
                                    premiumDraftCode = ""
                                    premiumErrorMsg = null
                                    premiumCodeDialogOpen = true
                                }
                                .padding(vertical = 12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = CinemaChromePalette.BrandAccent,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = "Unlock Premium",
                                color = CinemaChromePalette.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(CinemaChromePalette.BrandAccent)
                                    .padding(horizontal = 6.dp, vertical = 1.5.dp),
                            ) {
                                Text(
                                    text = "PRO",
                                    color = Color.White,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.6.sp,
                                )
                            }
                        }
                        HorizontalDivider(color = CinemaChromePalette.Hairline)
                    }

                    // Footer action to add custom M3U / Xtream / Stalker source
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF19191E))
                            .tvFocusable(shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
                            .clickable(onClick = onAddSource)
                            .padding(vertical = 13.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = CinemaChromePalette.TextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Add M3U / Xtream / Stalker",
                            color = CinemaChromePalette.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }

    editingProvider?.let { target ->
        if (!target.isRemoteManaged()) {
            SnvEditSourceModal(
                provider = target,
                onSave = { name, url, epgUrl, user, pass, mac ->
                    onUpdateProvider(target.id, name, url, epgUrl, user, pass, mac)
                    editingProvider = null
                },
                onDelete = {
                    onDeleteProvider(target.id)
                    editingProvider = null
                },
                onDismiss = { editingProvider = null },
            )
        }
    }

    deletingProvider?.let { target ->
        if (!target.isRemoteManaged()) {
            SnvDeleteSourceConfirmDialog(
                providerName = target.name,
                onConfirm = {
                    onDeleteProvider(target.id)
                    deletingProvider = null
                },
                onDismiss = { deletingProvider = null },
            )
        }
    }

    if (premiumCodeDialogOpen && premiumErrorMsg == null) {
        SnvPremiumCodeDialog(
            initialCode = premiumDraftCode,
            onSubmitCode = { entered ->
                premiumDraftCode = entered
                onSubmitPremiumCode(entered) { ok, error ->
                    if (ok) {
                        premiumDraftCode = ""
                        premiumCodeDialogOpen = false
                        premiumErrorMsg = null
                        premiumSuccessOpen = true
                    } else {
                        premiumErrorMsg = error ?: "Invalid Premium Code. Please try again."
                    }
                }
            },
            onDismiss = {
                premiumCodeDialogOpen = false
                premiumErrorMsg = null
            },
        )
    }

    premiumErrorMsg?.let { errText ->
        SnvPremiumErrorDialog(
            message = errText,
            onTryAgain = {
                premiumErrorMsg = null
                premiumCodeDialogOpen = true
            },
            onDismiss = {
                premiumErrorMsg = null
                premiumCodeDialogOpen = false
            },
        )
    }

    if (premiumSuccessOpen) {
        SnvPremiumUnlockedDialog(
            onDone = {
                premiumSuccessOpen = false
            },
        )
    }
}

@Composable
private fun ServerChoiceRow(
    name: String,
    badgeTag: String,
    isProBadge: Boolean = false,
    subtitle: String,
    selected: Boolean,
    online: Boolean,
    checking: Boolean,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val rowInteraction = remember { MutableInteractionSource() }
    val rowFocused by rowInteraction.collectIsFocusedAsState()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    selected -> CinemaChromePalette.PlatinumPill
                    rowFocused -> CinemaChromePalette.SurfaceRaised
                    else -> Color(0xFF19191E)
                },
            )
            .border(
                width = if (rowFocused || selected) 1.5.dp else 1.dp,
                color = when {
                    rowFocused -> Color.White
                    selected -> CinemaChromePalette.PlatinumPill
                    else -> CinemaChromePalette.Hairline
                },
                shape = RoundedCornerShape(12.dp),
            )
            .tvFocusable(shape = RoundedCornerShape(12.dp), scaleOnFocus = 1.02f)
            .clickable(
                interactionSource = rowInteraction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) CinemaChromePalette.PlatinumInk.copy(alpha = 0.08f)
                        else Color.White.copy(alpha = 0.07f),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                online -> CinemaChromePalette.LiveEmerald
                                checking -> SnvColors.WarnAmber
                                else -> SnvColors.WarnAmber
                            },
                        ),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = name,
                        color = if (selected) CinemaChromePalette.PlatinumInk else CinemaChromePalette.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                when {
                                    selected -> CinemaChromePalette.PlatinumInk.copy(alpha = 0.12f)
                                    isProBadge -> CinemaChromePalette.BrandAccent.copy(alpha = 0.22f)
                                    else -> Color.White.copy(alpha = 0.09f)
                                },
                            )
                            .padding(horizontal = 6.dp, vertical = 1.5.dp),
                    ) {
                        Text(
                            text = badgeTag,
                            color = when {
                                selected -> CinemaChromePalette.PlatinumInk
                                isProBadge -> Color(0xFFFF858D)
                                else -> CinemaChromePalette.TextSecondary
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp,
                        )
                    }
                }

                Text(
                    text = subtitle,
                    color = if (selected) CinemaChromePalette.PlatinumInk.copy(alpha = 0.72f)
                    else CinemaChromePalette.TextMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (onEdit != null) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) CinemaChromePalette.PlatinumInk.copy(alpha = 0.08f)
                            else Color.White.copy(alpha = 0.07f),
                        )
                        .tvFocusable(shape = CircleShape)
                        .clickable(onClick = onEdit),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Edit $name",
                        tint = if (selected) CinemaChromePalette.PlatinumInk else CinemaChromePalette.TextSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            if (onDelete != null) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) CinemaChromePalette.PlatinumInk.copy(alpha = 0.08f)
                            else Color.White.copy(alpha = 0.07f),
                        )
                        .tvFocusable(shape = CircleShape)
                        .clickable(onClick = onDelete),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete $name",
                        tint = if (selected) CinemaChromePalette.PlatinumInk else CinemaChromePalette.TextSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Selected",
                    tint = CinemaChromePalette.PlatinumInk,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

/**
 * Collapsible Glassmorphic Sidebar for TV, Desktop, Tablet, and Mobile Landscape.
 */
@Composable
fun SnvGlassNavigationRail(
    selectedTab: NavTab,
    expanded: Boolean,
    isCompactHeight: Boolean,
    remindersCount: Int,
    onToggleExpand: () -> Unit,
    onSelectTab: (NavTab) -> Unit,
    onOpenCategories: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val railEase = remember { CubicBezierEasing(0.16f, 1.0f, 0.3f, 1.0f) }
    val collapsedWidth = if (isCompactHeight) 60.dp else 68.dp
    val targetWidth = if (expanded) 210.dp else collapsedWidth
    val widthDp by animateDpAsState(
        targetValue = targetWidth,
        animationSpec = tween(durationMillis = 280, easing = railEase),
        label = "glassSidebarWidth",
    )

    Box(
        modifier = modifier
            .width(widthDp)
            .fillMaxHeight()
            .statusBarsPadding()
            .padding(
                start = if (isCompactHeight) 8.dp else 14.dp,
                top = if (isCompactHeight) 8.dp else 14.dp,
                bottom = if (isCompactHeight) 8.dp else 16.dp,
            ),
    ) {
        Surface(
            color = CinemaChromePalette.SurfaceGlass,
            shape = RoundedCornerShape(if (isCompactHeight) 18.dp else 22.dp),
            border = BorderStroke(1.dp, CinemaChromePalette.HairlineStrong),
            shadowElevation = 20.dp,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (isCompactHeight) 6.dp else 8.dp, vertical = if (isCompactHeight) 8.dp else 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally,
            ) {
                // TOP: Brand mark + Expand toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (expanded) Arrangement.SpaceBetween else Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .tvFocusable(shape = RoundedCornerShape(14.dp), scaleOnFocus = 1.03f)
                        .clickable(onClick = onToggleExpand)
                        .padding(horizontal = if (expanded) 10.dp else 0.dp, vertical = 8.dp),
                ) {
                    AnimatedVisibility(
                        visible = expanded,
                        enter = fadeIn(tween(180)) + expandHorizontally(),
                        exit = fadeOut(tween(110)) + shrinkHorizontally(),
                    ) {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = CinemaChromePalette.TextPrimary)) {
                                    append("SNV")
                                }
                                withStyle(SpanStyle(fontWeight = FontWeight.Normal, color = CinemaChromePalette.WarmGold)) {
                                    append(" TV")
                                }
                            },
                            fontSize = 16.sp,
                            letterSpacing = (-0.3).sp,
                            maxLines = 1,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, CinemaChromePalette.Hairline, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (expanded) {
                                Icons.AutoMirrored.Filled.KeyboardArrowLeft
                            } else {
                                Icons.AutoMirrored.Filled.KeyboardArrowRight
                            },
                            contentDescription = if (expanded) "Collapse sidebar" else "Expand sidebar",
                            tint = CinemaChromePalette.TextPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // MIDDLE: Primary Destinations
                Column(
                    verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 4.dp else 6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    GlassRailItem(
                        label = "Live TV",
                        icon = Icons.Filled.Tv,
                        active = selectedTab == NavTab.LIVE_TV,
                        expanded = expanded,
                        compact = isCompactHeight,
                        onClick = { onSelectTab(NavTab.LIVE_TV) },
                    )
                    GlassRailItem(
                        label = "TV Guide",
                        icon = Icons.Filled.CalendarMonth,
                        active = selectedTab == NavTab.GUIDE,
                        expanded = expanded,
                        compact = isCompactHeight,
                        onClick = { onSelectTab(NavTab.GUIDE) },
                    )
                    GlassRailItem(
                        label = "Shows",
                        icon = Icons.Filled.Movie,
                        active = selectedTab == NavTab.DISCOVER,
                        expanded = expanded,
                        compact = isCompactHeight,
                        onClick = { onSelectTab(NavTab.DISCOVER) },
                    )
                    GlassRailItem(
                        label = "Categories",
                        icon = Icons.Filled.Layers,
                        active = false,
                        expanded = expanded,
                        compact = isCompactHeight,
                        onClick = onOpenCategories,
                    )
                }

                // BOTTOM: Settings with reminder indicator dot
                GlassRailItem(
                    label = "Settings",
                    icon = Icons.Filled.Settings,
                    active = false,
                    expanded = expanded,
                    compact = isCompactHeight,
                    showBadgeDot = remindersCount > 0,
                    onClick = onOpenSettings,
                )
            }
        }
    }
}

@Composable
private fun GlassRailItem(
    label: String,
    icon: ImageVector,
    active: Boolean,
    expanded: Boolean,
    compact: Boolean,
    showBadgeDot: Boolean = false,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val itemBg by animateColorAsState(
        targetValue = when {
            active -> CinemaChromePalette.PlatinumPill
            isFocused -> CinemaChromePalette.SurfaceRaised
            else -> Color.Transparent
        },
        animationSpec = tween(160),
        label = "railItemBg",
    )
    val itemTint by animateColorAsState(
        targetValue = when {
            active -> CinemaChromePalette.PlatinumInk
            isFocused -> CinemaChromePalette.TextPrimary
            else -> CinemaChromePalette.TextSecondary
        },
        animationSpec = tween(160),
        label = "railItemTint",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compact) 38.dp else 46.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(itemBg)
            .border(
                width = if (isFocused) 1.5.dp else 0.dp,
                color = if (isFocused) Color.White else Color.Transparent,
                shape = RoundedCornerShape(13.dp),
            )
            .tvFocusable(shape = RoundedCornerShape(13.dp), scaleOnFocus = 1.04f)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = if (expanded) Alignment.CenterStart else Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.spacedBy(12.dp) else Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (expanded) 13.dp else 0.dp),
        ) {
            Box {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = itemTint,
                    modifier = Modifier.size(if (compact) 18.dp else 20.dp),
                )
                if (showBadgeDot) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(CinemaChromePalette.LiveEmerald),
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(180)) + expandHorizontally(),
                exit = fadeOut(tween(110)) + shrinkHorizontally(),
            ) {
                Text(
                    text = label,
                    color = itemTint,
                    fontSize = 13.5.sp,
                    fontWeight = if (active || isFocused) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Mobile floating Bottom Glass Navigation Bar.
 */
@Composable
fun SnvMobileBottomNav(
    selectedTab: NavTab,
    onSelectTab: (NavTab) -> Unit,
    onOpenCategories: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 14.dp),
    ) {
        Surface(
            color = CinemaChromePalette.SurfaceGlass,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, CinemaChromePalette.HairlineStrong),
            shadowElevation = 20.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                BottomNavItem(
                    label = "Live TV",
                    icon = Icons.Filled.Tv,
                    selected = selectedTab == NavTab.LIVE_TV,
                    onClick = { onSelectTab(NavTab.LIVE_TV) },
                    modifier = Modifier.weight(1f),
                )
                BottomNavItem(
                    label = "Guide",
                    icon = Icons.Filled.CalendarMonth,
                    selected = selectedTab == NavTab.GUIDE,
                    onClick = { onSelectTab(NavTab.GUIDE) },
                    modifier = Modifier.weight(1f),
                )
                BottomNavItem(
                    label = "Shows",
                    icon = Icons.Filled.Movie,
                    selected = selectedTab == NavTab.DISCOVER,
                    onClick = { onSelectTab(NavTab.DISCOVER) },
                    modifier = Modifier.weight(1f),
                )
                BottomNavItem(
                    label = "Browse",
                    icon = Icons.Filled.Layers,
                    selected = false,
                    onClick = onOpenCategories,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val itemBg by animateColorAsState(
        targetValue = if (selected) CinemaChromePalette.PlatinumPill else Color.Transparent,
        animationSpec = tween(durationMillis = 160),
        label = "bottomNavBg",
    )
    val itemTint by animateColorAsState(
        targetValue = if (selected) CinemaChromePalette.PlatinumInk else CinemaChromePalette.TextSecondary,
        animationSpec = tween(durationMillis = 160),
        label = "bottomNavTint",
    )
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(13.dp))
            .background(itemBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = itemTint,
                modifier = Modifier.size(19.dp),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                color = itemTint,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

/**
 * Full-screen TV / PC / Mobile Browse Hub with crisp readability, native language script emblems,
 * warm studio backdrop, and clear 10-foot D-pad focus rings.
 */
@Composable
fun SnvCategorySidebarDialog(
    isWideScreen: Boolean,
    allChannels: List<Channel>,
    availableLanguages: List<String>,
    availableGenres: List<String>,
    favoriteIds: Set<String>,
    recentIds: List<String>,
    activeCategory: SnvCategorySelection,
    onSelectCategory: (SnvCategorySelection) -> Unit,
    onDismiss: () -> Unit,
) {
    val langCounts = remember(allChannels) {
        allChannels.groupingBy { it.language }.eachCount()
    }
    val genreCounts = remember(allChannels) {
        allChannels.groupingBy { it.genre }.eachCount()
    }
    val orderedLanguages = remember(availableLanguages) {
        val preferred = listOf("Odia", "Hindi", "Telugu", "English", "Tamil", "Kannada", "Malayalam", "Bengali")
        preferred.filter { p -> availableLanguages.any { it.equals(p, ignoreCase = true) } } +
                availableLanguages.filter { lang -> preferred.none { it.equals(lang, ignoreCase = true) } }
    }
    val orderedGenres = remember(availableGenres) {
        val preferred = listOf("Kids", "Entertainment", "Sports", "Infotainment", "News", "Movies", "Music", "Devotional")
        preferred.filter { p -> availableGenres.any { it.equals(p, ignoreCase = true) } } +
                availableGenres.filter { g -> preferred.none { it.equals(g, ignoreCase = true) } }
    }

    val drawerEase = remember { CubicBezierEasing(0.16f, 1.0f, 0.3f, 1.0f) }
    val visibleState = remember { MutableTransitionState(false).apply { targetState = true } }
    val animScope = rememberCoroutineScope()
    val dismissWithAnimation: () -> Unit = {
        animScope.launch {
            visibleState.targetState = false
            delay(200L)
            onDismiss()
        }
    }

    fun selectAndClose(sel: SnvCategorySelection) {
        onSelectCategory(sel)
        dismissWithAnimation()
    }

    Dialog(
        onDismissRequest = dismissWithAnimation,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val windowProvider = LocalView.current.parent as? DialogWindowProvider
        SideEffect {
            val win = windowProvider?.window ?: return@SideEffect
            runCatching {
                WindowCompat.setDecorFitsSystemWindows(win, false)
                WindowCompat.getInsetsController(win, win.decorView).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    win.isNavigationBarContrastEnforced = false
                }
            }
        }
        BackHandler { dismissWithAnimation() }
        AnimatedVisibility(
            visibleState = visibleState,
            enter = fadeIn(tween(260, easing = drawerEase)) + scaleIn(
                initialScale = 0.96f,
                animationSpec = tween(280, easing = drawerEase),
            ),
            exit = fadeOut(tween(180)) + scaleOut(
                targetScale = 0.96f,
                animationSpec = tween(180),
            ),
            modifier = Modifier.fillMaxSize(),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                CinemaChromePalette.BrowseTop,
                                CinemaChromePalette.BrowseMid,
                                CinemaChromePalette.BrowseBottom,
                            ),
                        ),
                    )
                    .drawBehind {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0x22EAB308), Color.Transparent),
                                center = Offset(size.width * 0.45f, size.height * 0.14f),
                                radius = size.maxDimension * 0.62f,
                            ),
                        )
                    }
                    .systemBarsPadding()
                    .displayCutoutPadding()
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.C)) {
                            dismissWithAnimation()
                            true
                        } else {
                            false
                        }
                    },
            ) {
                val initialBrowseFocus = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    delay(80L)
                    runCatching { initialBrowseFocus.requestFocus() }
                }
                val containerWidth = maxWidth
                val isMobilePortrait = !isWideScreen && containerWidth < 600.dp
                val gridCells = if (isMobilePortrait) {
                    GridCells.Fixed(if (containerWidth < 350.dp) 2 else 3)
                } else {
                    GridCells.Adaptive(minSize = 148.dp)
                }
                val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val hPad = if (isWideScreen) 32.dp else 14.dp

                Column(modifier = Modifier.fillMaxSize()) {
                    // Top bar: Browse header | Active filter badge | Close button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = hPad, vertical = if (isWideScreen) 18.dp else 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(
                                    text = "Browse",
                                    color = CinemaChromePalette.WarmGold,
                                    fontSize = if (isWideScreen) 20.sp else 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.2).sp,
                                )
                                Box(
                                    modifier = Modifier
                                        .width(56.dp)
                                        .height(2.5.dp)
                                        .clip(CircleShape)
                                        .background(CinemaChromePalette.WarmGold),
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .border(1.dp, CinemaChromePalette.HairlineStrong, CircleShape)
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = activeCategory.label,
                                    color = CinemaChromePalette.TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.09f))
                                .border(1.dp, CinemaChromePalette.HairlineStrong, CircleShape)
                                .tvFocusable(shape = CircleShape)
                                .clickable(onClick = dismissWithAnimation),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close browse",
                                tint = CinemaChromePalette.TextPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    // Multi-Section Square Card Grid
                    LazyVerticalGrid(
                        columns = gridCells,
                        contentPadding = PaddingValues(
                            start = hPad,
                            end = hPad,
                            top = 4.dp,
                            bottom = 36.dp + navBottomPad,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(if (isWideScreen) 14.dp else 10.dp),
                        verticalArrangement = Arrangement.spacedBy(if (isWideScreen) 14.dp else 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(initialBrowseFocus),
                    ) {
                        // 1. LIBRARY
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            SectionEyebrow("Library")
                        }
                        item(key = "lib_all") {
                            BrowseCategoryTile(
                                label = "All Channels",
                                count = allChannels.size,
                                gradientColors = listOf(Color(0xFF282420), Color(0xFF171513)),
                                icon = Icons.Filled.GridView,
                                scriptEmblem = null,
                                selected = activeCategory.type == SnvCategoryType.ALL,
                                compact = isMobilePortrait,
                                onClick = {
                                    selectAndClose(SnvCategorySelection(SnvCategoryType.ALL, "all", "All channels"))
                                },
                            )
                        }
                        item(key = "lib_fav") {
                            BrowseCategoryTile(
                                label = "Favourites",
                                count = favoriteIds.size,
                                gradientColors = listOf(Color(0xFF3A2D18), Color(0xFF1A140D)),
                                icon = Icons.Filled.Star,
                                scriptEmblem = null,
                                selected = activeCategory.type == SnvCategoryType.FAVORITES,
                                compact = isMobilePortrait,
                                onClick = {
                                    selectAndClose(SnvCategorySelection(SnvCategoryType.FAVORITES, "favorites", "Favourites"))
                                },
                            )
                        }
                        item(key = "lib_recent") {
                            BrowseCategoryTile(
                                label = "Recent",
                                count = recentIds.size,
                                gradientColors = listOf(Color(0xFF232833), Color(0xFF13161D)),
                                icon = Icons.Filled.History,
                                scriptEmblem = null,
                                selected = activeCategory.type == SnvCategoryType.RECENT,
                                compact = isMobilePortrait,
                                onClick = {
                                    selectAndClose(SnvCategorySelection(SnvCategoryType.RECENT, "recent", "Recently watched"))
                                },
                            )
                        }

                        // 2. GENRES & MOODS
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Spacer(Modifier.height(6.dp))
                            SectionEyebrow("Genres & Moods")
                        }
                        items(orderedGenres, key = { "genre_$it" }) { genre ->
                            val count = genreCounts[genre] ?: 0
                            BrowseCategoryTile(
                                label = genre,
                                count = count,
                                gradientColors = genreTilePalette(genre),
                                icon = genreVectorIcon(genre),
                                scriptEmblem = null,
                                selected = activeCategory.type == SnvCategoryType.GENRE &&
                                        activeCategory.value.equals(genre, ignoreCase = true),
                                compact = isMobilePortrait,
                                onClick = {
                                    selectAndClose(SnvCategorySelection(SnvCategoryType.GENRE, genre, genre))
                                },
                            )
                        }

                        // 3. LANGUAGES
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Spacer(Modifier.height(6.dp))
                            SectionEyebrow("Languages")
                        }
                        items(orderedLanguages, key = { "lang_$it" }) { lang ->
                            val count = langCounts[lang] ?: 0
                            BrowseCategoryTile(
                                label = lang,
                                count = count,
                                gradientColors = languageTilePalette(lang),
                                icon = Icons.Filled.Language,
                                scriptEmblem = languageScriptEmblem(lang),
                                selected = activeCategory.type == SnvCategoryType.LANGUAGE &&
                                        activeCategory.value.equals(lang, ignoreCase = true),
                                compact = isMobilePortrait,
                                onClick = {
                                    selectAndClose(SnvCategorySelection(SnvCategoryType.LANGUAGE, lang, lang))
                                },
                            )
                        }
                    }

                    if (isWideScreen) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.36f))
                                .padding(horizontal = hPad, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            Text("◄▲▼► Navigate", color = CinemaChromePalette.TextSecondary, fontSize = 12.sp)
                            Text("OK / Enter Select", color = CinemaChromePalette.TextSecondary, fontSize = 12.sp)
                            Text("Back / Esc Close", color = CinemaChromePalette.TextSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionEyebrow(title: String) {
    Text(
        text = title.uppercase(),
        color = CinemaChromePalette.TextSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.4.sp,
        modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
    )
}

@Composable
private fun BrowseCategoryTile(
    label: String,
    count: Int,
    gradientColors: List<Color>,
    icon: ImageVector,
    scriptEmblem: String?,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
) {
    val tileInteraction = remember { MutableInteractionSource() }
    val isFocused by tileInteraction.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.045f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "browseTileScale",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(if (compact) 1.0f else 1.06f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.linearGradient(colors = gradientColors))
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x12000000), Color(0x66000000)),
                    ),
                )
            }
            .border(
                width = when {
                    isFocused -> 2.5.dp
                    selected -> 2.dp
                    else -> 1.dp
                },
                color = when {
                    isFocused -> Color.White
                    selected -> CinemaChromePalette.WarmGold
                    else -> CinemaChromePalette.HairlineStrong
                },
                shape = RoundedCornerShape(14.dp),
            )
            .focusable(interactionSource = tileInteraction)
            .clickable(
                interactionSource = tileInteraction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
    ) {
        // Channel count badge in top-right corner
        if (count > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(if (compact) 6.dp else 8.dp)
                    .clip(CircleShape)
                    .background(if (selected) CinemaChromePalette.WarmGold else Color(0x88000000))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                Text(
                    text = count.toString(),
                    color = if (selected) CinemaChromePalette.PlatinumInk else CinemaChromePalette.TextPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // Centered Crisp Icon OR Native Script Language Emblem
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = if (compact) 10.dp else 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (!scriptEmblem.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 42.dp else 50.dp)
                        .clip(CircleShape)
                        .border(2.dp, Color.White.copy(alpha = 0.88f), CircleShape)
                        .background(Color.White.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = scriptEmblem,
                        color = CinemaChromePalette.TextPrimary,
                        fontSize = if (compact) 18.sp else 21.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = CinemaChromePalette.TextPrimary,
                    modifier = Modifier.size(if (compact) 32.dp else 42.dp),
                )
            }

            Spacer(Modifier.height(if (compact) 8.dp else 12.dp))

            Text(
                text = label,
                color = if (selected) CinemaChromePalette.WarmGold else CinemaChromePalette.TextPrimary,
                fontSize = if (compact) 12.5.sp else 14.sp,
                fontWeight = if (selected || isFocused) FontWeight.Bold else FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun languageScriptEmblem(lang: String): String = when (lang.lowercase()) {
    "hindi" -> "अ"
    "odia", "oriya" -> "ଓ"
    "telugu" -> "తె"
    "english" -> "Aa"
    "tamil" -> "அ"
    "kannada" -> "ಕ"
    "malayalam" -> "മ"
    "bengali" -> "অ"
    "marathi" -> "म"
    "gujarati" -> "ગ"
    "punjabi" -> "ਪ"
    "bhojpuri" -> "भ"
    "assamese" -> "অ"
    "urdu" -> "ا"
    else -> lang.take(2).uppercase()
}

private fun genreTilePalette(genre: String): List<Color> = when (genre.lowercase()) {
    "kids" -> listOf(Color(0xFF3E2647), Color(0xFF1B1022))
    "sports" -> listOf(Color(0xFF173B2B), Color(0xFF0A1D16))
    "movies" -> listOf(Color(0xFF3D1D24), Color(0xFF1C0C10))
    "news" -> listOf(Color(0xFF1B2E45), Color(0xFF0D1724))
    "music" -> listOf(Color(0xFF362244), Color(0xFF180E20))
    "devotional" -> listOf(Color(0xFF422C16), Color(0xFF1E1308))
    "infotainment" -> listOf(Color(0xFF14363D), Color(0xFF091A1E))
    "entertainment" -> listOf(Color(0xFF28231E), Color(0xFF141210))
    else -> listOf(Color(0xFF24211E), Color(0xFF141210))
}

private fun languageTilePalette(lang: String): List<Color> = when (lang.lowercase()) {
    "odia", "oriya" -> listOf(Color(0xFF173B3A), Color(0xFF0B1C1C))
    "hindi" -> listOf(Color(0xFF3B281B), Color(0xFF1A120C))
    "telugu" -> listOf(Color(0xFF1E2D45), Color(0xFF0E1624))
    "english" -> listOf(Color(0xFF282B3E), Color(0xFF12141E))
    "tamil" -> listOf(Color(0xFF3A1E2B), Color(0xFF1B0D14))
    "kannada" -> listOf(Color(0xFF3A3217), Color(0xFF1C1709))
    "malayalam" -> listOf(Color(0xFF193927), Color(0xFF0B1C12))
    "bengali" -> listOf(Color(0xFF2D2342), Color(0xFF140F1F))
    else -> listOf(Color(0xFF24211E), Color(0xFF141210))
}

private fun genreVectorIcon(genre: String): ImageVector = when (genre.lowercase()) {
    "entertainment" -> Icons.Filled.Tv
    "movies" -> Icons.Filled.Movie
    "sports" -> Icons.Filled.EmojiEvents
    "news" -> Icons.Filled.Newspaper
    "kids" -> Icons.Filled.ChildCare
    "music" -> Icons.Filled.MusicNote
    "devotional" -> Icons.Filled.LocalFireDepartment
    "infotainment" -> Icons.Filled.CompassCalibration
    "business" -> Icons.Filled.BusinessCenter
    "educational" -> Icons.Filled.School
    else -> Icons.Filled.Tv
}