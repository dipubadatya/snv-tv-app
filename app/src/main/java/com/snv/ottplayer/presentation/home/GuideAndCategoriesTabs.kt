
package com.snv.ottplayer.presentation.home

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewTimeline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.snv.ottplayer.data.filter.IndianChannelProcessor
import com.snv.ottplayer.domain.model.Channel
import com.snv.ottplayer.domain.model.EpgProgram
import com.snv.ottplayer.presentation.components.ChannelLogoImage
import com.snv.ottplayer.presentation.components.ShowArtworkImage
import com.snv.ottplayer.presentation.components.formatChannelNumberBadge
import com.snv.ottplayer.presentation.components.formatDurationShort
import com.snv.ottplayer.presentation.components.formatHourMarkIST
import com.snv.ottplayer.presentation.components.formatRemainingShort
import com.snv.ottplayer.presentation.components.formatStartsInShort
import com.snv.ottplayer.presentation.components.formatTimeIST
import com.snv.ottplayer.presentation.components.getProgressFraction
import com.snv.ottplayer.presentation.components.tvFocusable
import com.snv.ottplayer.presentation.player.SnvCategorySelection
import com.snv.ottplayer.presentation.player.SnvCategoryType
import com.snv.ottplayer.presentation.player.SnvReminder
import com.snv.ottplayer.presentation.theme.SnvColors
import com.snv.ottplayer.presentation.theme.snvGlassSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.min

private data class ProgramModalPayload(
    val channel: Channel,
    val program: EpgProgram,
)

private data class DiscoveryEntry(
    val channel: Channel,
    val prog: EpgProgram?,
    val subtitle: String,
)

private data class DiscoverySection(
    val title: String,
    val items: List<DiscoveryEntry>,
    val isHero: Boolean,
)

/**
 * Cinema Studio Palette for TV Guide, Shows Discovery & Schedule Panels
 * Harmonizes with the warm obsidian-espresso TV stage and crisp platinum focus rings.
 */
private object CinemaGuidePalette {
    val SurfaceStudio = Color(0xFF13110F)
    val RailSurface = Color(0xFF181513)
    val CardSurface = Color(0xFF1D1A17)
    val CardFocused = Color(0xFF282420)
    val Hairline = Color(0x1CFFFFFF)
    val HairlineStrong = Color(0x36FFFFFF)
    val WarmGold = Color(0xFFEAB308)
    val LiveEmerald = Color(0xFF10B981)
    val TextPrimary = Color(0xFFFAF8F5)
    val TextSecondary = Color(0xFFD6D0C8)
    val TextMuted = Color(0xFF968E84)
    val PlatinumPill = Color(0xFFF8FAFC)
    val PlatinumInk = Color(0xFF12100E)

    val LiveBlockBrush = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFF2E261F),
            Color(0xFF231E19),
            Color(0xFF1B1815),
        ),
    )

    val HeroStageMask = Brush.horizontalGradient(
        colorStops = arrayOf(
            0.00f to Color(0xFF110F0E),
            0.44f to Color(0xF5110F0E),
            0.72f to Color(0x99110F0E),
            1.00f to Color(0x24110F0E),
        ),
    )
}

/**
 * Universal Multi-Alias EPG Matcher: Guarantees EPG match for all Indian & JioTV aliases.
 */
private fun resolveProgramsForChannel(
    ch: Channel,
    epgMap: Map<String, List<EpgProgram>>,
): List<EpgProgram> {
    val cleanName = ch.name.lowercase().replace("[^a-z0-9]".toRegex(), "")
    val cleanTvgId = ch.tvgId?.lowercase()?.substringBefore('@')?.substringBefore(".in")?.replace("[^a-z0-9]".toRegex(), "")
    val cleanTvgName = ch.tvgName?.lowercase()?.replace("[^a-z0-9]".toRegex(), "")

    val candidateKeys = listOfNotNull(
        ch.id,
        ch.tvgId,
        ch.tvgName,
        ch.name,
        cleanTvgId,
        cleanTvgName,
        cleanName,
        ch.tvgId?.lowercase(),
        ch.name.lowercase(),
    )

    for (k in candidateKeys) {
        val found = epgMap[k]
        if (!found.isNullOrEmpty()) return found
    }
    return emptyList()
}

/**
 * Continuous STB Schedule Generator: Returns exact scheduled programs cleanly without fake filler blocks,
 * falling back to clean 2h broadcast blocks only when a channel has no EPG records yet.
 */
private fun getContinuousChannelTimeline(
    ch: Channel,
    rawPrograms: List<EpgProgram>,
    windowStartMs: Long,
    windowEndMs: Long,
): List<EpgProgram> {
    if (rawPrograms.isEmpty()) {
        val synthetic = mutableListOf<EpgProgram>()
        var cur = windowStartMs
        val step = 2 * 3600_000L
        while (cur < windowEndMs) {
            val nxt = min(cur + step, windowEndMs)
            synthetic.add(
                EpgProgram(
                    channelId = ch.id,
                    title = "${ch.name} Live",
                    subTitle = ch.genre,
                    description = "Regular ${ch.language} ${ch.genre} programming on ${ch.name}.",
                    startTimeMs = cur,
                    endTimeMs = nxt,
                    categories = listOf(ch.genre),
                ),
            )
            cur = nxt
        }
        return synthetic
    }

    val inWindow = rawPrograms
        .filter { it.endTimeMs > windowStartMs && it.startTimeMs < windowEndMs }
        .sortedBy { it.startTimeMs }

    if (inWindow.isEmpty()) {
        return listOf(
            EpgProgram(
                channelId = ch.id,
                title = "${ch.name} Live",
                description = "${ch.language} · ${ch.genre} transmission on ${ch.name}.",
                startTimeMs = windowStartMs,
                endTimeMs = windowEndMs,
                categories = listOf(ch.genre),
            ),
        )
    }

    return inWindow
}

/* ========================================================================= */
/* 1. TV GUIDE MATRIX & JIOTV PORTRAIT SCHEDULE (Zero-Lag Adaptive UI)       */
/* ========================================================================= */
@Composable
fun SnvTvGuideScreen(
    allChannels: List<Channel>,
    epgByChannelId: Map<String, List<EpgProgram>>,
    favoriteIds: Set<String>,
    activeChannelId: String?,
    activeCategory: SnvCategorySelection,
    quickCategories: List<SnvCategorySelection>,
    reminders: List<SnvReminder>,
    isWideScreen: Boolean,
    nowMs: Long,
    onSelectCategory: (SnvCategorySelection) -> Unit,
    onSelectChannel: (Channel) -> Unit,
    onToggleReminder: (Channel, EpgProgram) -> Unit,
) {
    var modalPayload by remember { mutableStateOf<ProgramModalPayload?>(null) }
    var preferMobileTimeline by remember { mutableStateOf(false) }

    val guideChannels = remember(allChannels, activeCategory, favoriteIds) {
        when (activeCategory.type) {
            SnvCategoryType.ALL ->
                IndianChannelProcessor.sortChannelsByPriority(allChannels, preferNationalLanguageOrder = true)
            SnvCategoryType.FAVORITES ->
                IndianChannelProcessor.sortChannelsByPriority(allChannels.filter { it.id in favoriteIds })
            SnvCategoryType.LANGUAGE ->
                IndianChannelProcessor.sortChannelsByPriority(
                    allChannels.filter { it.language.equals(activeCategory.value, ignoreCase = true) },
                )
            SnvCategoryType.GENRE ->
                IndianChannelProcessor.sortChannelsByPriority(
                    IndianChannelProcessor.filterForGenreTab(allChannels, activeCategory.value),
                    preferHindiOverEnglish = true,
                )
            else -> allChannels
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val containerW = maxWidth
        val containerH = maxHeight
        val isLandscape = containerW > containerH
        val isPortraitPhone = containerW < 600.dp && !isLandscape
        val isCompactHeight = containerH < 520.dp
        val isCompactRail = isPortraitPhone || containerW < 860.dp
        val useTimelineGrid = !isPortraitPhone || preferMobileTimeline

        // 10-hour lookahead timeline (-1h lookbehind to +9h ahead)
        val windowStartMs = remember(nowMs / 1_800_000L) {
            val halfHour = 1_800_000L
            ((nowMs / halfHour) * halfHour) - 3_600_000L
        }
        val totalMinutes = 10 * 60
        val windowEndMs = windowStartMs + totalMinutes * 60_000L
        val dpPerMin = when {
            isCompactRail -> 3.6f
            else -> 4.4f
        }
        val timelineWidthDp: Dp = (totalMinutes * dpPerMin).dp
        val leftColWidth: Dp = if (isCompactRail) 78.dp else 196.dp
        val rowHeight: Dp = when {
            isCompactHeight -> 68.dp
            isWideScreen -> 80.dp
            else -> 72.dp
        }

        val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val horizontalScroll = rememberScrollState()
        val density = LocalDensity.current
        val scope = rememberCoroutineScope()

        val nowOffsetDp = remember(nowMs, windowStartMs, dpPerMin) {
            val minDiff = ((nowMs - windowStartMs).coerceIn(0L, totalMinutes * 60_000L) / 60_000f)
            (minDiff * dpPerMin).dp
        }

        val jumpToNow: () -> Unit = {
            scope.launch {
                val px = with(density) { (nowOffsetDp - 110.dp).coerceAtLeast(0.dp).toPx().toInt() }
                horizontalScroll.animateScrollTo(px)
            }
        }

        LaunchedEffect(useTimelineGrid) {
            if (useTimelineGrid) {
                val px = with(density) { (nowOffsetDp - 110.dp).coerceAtLeast(0.dp).toPx().toInt() }
                horizontalScroll.scrollTo(px)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = if (isCompactHeight) 4.dp else 8.dp),
        ) {
            // Adaptive Header Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isWideScreen && !isCompactHeight) 24.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = null,
                            tint = CinemaGuidePalette.WarmGold,
                            modifier = Modifier.size(if (isCompactHeight) 17.dp else 20.dp),
                        )
                        Text(
                            text = "TV Guide",
                            color = CinemaGuidePalette.TextPrimary,
                            fontSize = if (isCompactHeight) 15.5.sp else 18.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.2).sp,
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = "${guideChannels.size} ch",
                                color = CinemaGuidePalette.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isPortraitPhone) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .border(1.dp, CinemaGuidePalette.Hairline, CircleShape)
                                    .clickable { preferMobileTimeline = !preferMobileTimeline }
                                    .padding(horizontal = 11.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = if (preferMobileTimeline) Icons.Filled.ViewAgenda else Icons.Filled.ViewTimeline,
                                    contentDescription = "Switch guide view",
                                    tint = CinemaGuidePalette.TextPrimary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = if (preferMobileTimeline) "Cards" else "Grid",
                                    color = CinemaGuidePalette.TextPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }

                        if (useTimelineGrid) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(CinemaGuidePalette.PlatinumPill)
                                    .tvFocusable(shape = CircleShape)
                                    .clickable(onClick = jumpToNow)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MyLocation,
                                    contentDescription = "Jump to now",
                                    tint = CinemaGuidePalette.PlatinumInk,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = "Now",
                                    color = CinemaGuidePalette.PlatinumInk,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }

                // Category Filter Pills Bar
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(quickCategories, key = { "guide_${it.type}_${it.value}" }) { cat ->
                        val active = cat.type == activeCategory.type && cat.value == activeCategory.value
                        val pillInteraction = remember { MutableInteractionSource() }
                        val pillFocused by pillInteraction.collectIsFocusedAsState()
                        val pillScale by animateFloatAsState(
                            targetValue = if (pillFocused) 1.045f else 1f,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "guidePillScale",
                        )

                        Box(
                            modifier = Modifier
                                .scale(pillScale)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        active -> CinemaGuidePalette.PlatinumPill
                                        pillFocused -> Color.White.copy(alpha = 0.22f)
                                        else -> Color.White.copy(alpha = 0.06f)
                                    },
                                )
                                .border(
                                    width = if (pillFocused) 1.5.dp else 1.dp,
                                    color = when {
                                        pillFocused -> Color.White
                                        active -> CinemaGuidePalette.PlatinumPill
                                        else -> CinemaGuidePalette.Hairline
                                    },
                                    shape = CircleShape,
                                )
                                .focusable(interactionSource = pillInteraction)
                                .clickable(
                                    interactionSource = pillInteraction,
                                    indication = LocalIndication.current,
                                ) { onSelectCategory(cat) }
                                .padding(
                                    horizontal = if (isCompactHeight) 13.dp else 15.dp,
                                    vertical = if (isCompactHeight) 5.dp else 7.dp,
                                ),
                        ) {
                            Text(
                                text = cat.label,
                                color = if (active) CinemaGuidePalette.PlatinumInk else CinemaGuidePalette.TextSecondary,
                                fontSize = if (isCompactHeight) 11.5.sp else 12.5.sp,
                                fontWeight = if (active || pillFocused) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(if (isCompactHeight) 6.dp else 10.dp))

            if (allChannels.isEmpty()) {
                SnvGuideSkeletonView(modifier = Modifier.weight(1f))
            } else if (!useTimelineGrid) {
                // PORTRAIT PHONE JIOTV CARD VIEW (Streaming Now Poster + Upcoming Shows)
                LazyColumn(
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 116.dp + navBottomPad),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    itemsIndexed(guideChannels, key = { _, ch -> ch.id }) { idx, ch ->
                        val isPlayingCh = ch.id == activeChannelId
                        val rawProgs = remember(epgByChannelId, ch.id, ch.tvgId) {
                            resolveProgramsForChannel(ch, epgByChannelId)
                        }
                        val liveProg = remember(rawProgs, nowMs) {
                            rawProgs.firstOrNull { it.isLiveAt(nowMs) }
                        }
                        val upcoming = remember(rawProgs, nowMs) {
                            rawProgs.filter { it.startTimeMs > nowMs }.sortedBy { it.startTimeMs }.take(5)
                        }

                        Surface(
                            color = CinemaGuidePalette.SurfaceStudio,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                width = if (isPlayingCh) 1.5.dp else 1.dp,
                                color = if (isPlayingCh) CinemaGuidePalette.LiveEmerald.copy(alpha = 0.75f) else CinemaGuidePalette.Hairline,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(13.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                // Channel Header Strip
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    ChannelLogoImage(
                                        logoUrl = ch.logoUrl,
                                        channelName = ch.name,
                                        shape = RoundedCornerShape(10.dp),
                                        backgroundColor = SnvColors.LogoPlateLight,
                                        padding = 4.dp,
                                        modifier = Modifier.size(38.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Text(
                                                text = ch.name,
                                                color = CinemaGuidePalette.TextPrimary,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (ch.isHd) {
                                                Box(
                                                    modifier = Modifier
                                                        .border(1.dp, CinemaGuidePalette.HairlineStrong, RoundedCornerShape(4.dp))
                                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                                ) {
                                                    Text(
                                                        text = "HD",
                                                        color = CinemaGuidePalette.TextSecondary,
                                                        fontSize = 8.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = "${ch.language} · ${ch.genre} · ${formatChannelNumberBadge(ch.number, idx)}",
                                            color = CinemaGuidePalette.TextMuted,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(CinemaGuidePalette.PlatinumPill)
                                            .clickable { onSelectChannel(ch) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PlayArrow,
                                            contentDescription = "Watch",
                                            tint = CinemaGuidePalette.PlatinumInk,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = "Watch",
                                            color = CinemaGuidePalette.PlatinumInk,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }

                                // Currently Streaming Show Card (with Show Image + Live Timing)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(CinemaGuidePalette.LiveBlockBrush)
                                        .border(1.dp, CinemaGuidePalette.WarmGold.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                        .clickable {
                                            if (liveProg != null) {
                                                modalPayload = ProgramModalPayload(ch, liveProg)
                                            } else {
                                                onSelectChannel(ch)
                                            }
                                        }
                                        .padding(10.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                                    ) {
                                        ShowArtworkImage(
                                            artworkUrl = liveProg?.iconUrl,
                                            fallbackLogoUrl = ch.logoUrl,
                                            title = liveProg?.title ?: ch.name,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.size(width = 90.dp, height = 54.dp),
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(CinemaGuidePalette.LiveEmerald)
                                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                                ) {
                                                    Text(
                                                        text = "ON NOW",
                                                        color = Color(0xFF04130D),
                                                        fontSize = 8.5.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                    )
                                                }
                                                if (liveProg != null) {
                                                    Text(
                                                        text = formatRemainingShort(liveProg.endTimeMs, nowMs),
                                                        color = Color.White.copy(alpha = 0.84f),
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Medium,
                                                    )
                                                }
                                            }
                                            Text(
                                                text = liveProg?.title ?: "${ch.name} Live Stream",
                                                color = Color.White,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (liveProg != null) {
                                                val pct = getProgressFraction(liveProg.startTimeMs, liveProg.endTimeMs, nowMs)
                                                Text(
                                                    text = "${formatTimeIST(liveProg.startTimeMs)} – ${formatTimeIST(liveProg.endTimeMs)}",
                                                    color = Color.White.copy(alpha = 0.72f),
                                                    fontSize = 11.sp,
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(3.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.White.copy(alpha = 0.22f)),
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxHeight()
                                                            .fillMaxWidth(pct)
                                                            .background(CinemaGuidePalette.WarmGold),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Upcoming Shows Strip (Clean horizontal cards with time + reminder)
                                if (upcoming.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "UPCOMING SHOWS",
                                            color = CinemaGuidePalette.TextMuted,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 0.7.sp,
                                        )
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            items(upcoming, key = { "${ch.id}_${it.startTimeMs}" }) { prog ->
                                                val isRem = reminders.any { it.id == "${ch.id}_${prog.startTimeMs}" }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier
                                                        .width(198.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(CinemaGuidePalette.CardSurface)
                                                        .border(1.dp, CinemaGuidePalette.Hairline, RoundedCornerShape(10.dp))
                                                        .clickable { modalPayload = ProgramModalPayload(ch, prog) }
                                                        .padding(horizontal = 9.dp, vertical = 8.dp),
                                                ) {
                                                    ShowArtworkImage(
                                                        artworkUrl = prog.iconUrl,
                                                        fallbackLogoUrl = null,
                                                        title = prog.title,
                                                        shape = RoundedCornerShape(6.dp),
                                                        modifier = Modifier.size(width = 44.dp, height = 34.dp),
                                                    )
                                                    Column(
                                                        modifier = Modifier.weight(1f),
                                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                                    ) {
                                                        Text(
                                                            text = prog.title,
                                                            color = CinemaGuidePalette.TextPrimary,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Text(
                                                            text = formatTimeIST(prog.startTimeMs),
                                                            color = CinemaGuidePalette.TextSecondary,
                                                            fontSize = 10.5.sp,
                                                        )
                                                    }
                                                    if (isRem) {
                                                        Icon(
                                                            imageVector = Icons.Filled.NotificationsActive,
                                                            contentDescription = "Reminded",
                                                            tint = CinemaGuidePalette.WarmGold,
                                                            modifier = Modifier.size(13.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // TIMELINE MATRIX VIEW (PC, Android TV, Tablet & Rotated Landscape Phone)
                Surface(
                    color = CinemaGuidePalette.SurfaceStudio,
                    shape = RoundedCornerShape(topStart = if (isCompactHeight) 14.dp else 18.dp, topEnd = if (isCompactHeight) 14.dp else 18.dp),
                    border = BorderStroke(1.dp, CinemaGuidePalette.Hairline),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = if (isWideScreen && !isCompactHeight) 24.dp else 0.dp),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Top Time Ruler Header Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (isCompactHeight) 36.dp else 42.dp)
                                .background(CinemaGuidePalette.RailSurface),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(leftColWidth)
                                    .fillMaxHeight()
                                    .padding(horizontal = if (isCompactRail) 8.dp else 14.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    text = if (isCompactRail) "CH" else "CHANNELS · IST",
                                    color = CinemaGuidePalette.TextMuted,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.7.sp,
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(CinemaGuidePalette.Hairline),
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .horizontalScroll(horizontalScroll),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(timelineWidthDp)
                                        .fillMaxHeight(),
                                ) {
                                    val slotCount = totalMinutes / 30
                                    for (i in 0 until slotCount) {
                                        val slotMs = windowStartMs + i * 1_800_000L
                                        val xDp = (i * 30 * dpPerMin).dp
                                        val isHour = i % 2 == 0
                                        Row(
                                            modifier = Modifier
                                                .offset(x = xDp)
                                                .width((30 * dpPerMin).dp)
                                                .fillMaxHeight(),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(1.dp)
                                                    .height(if (isHour) 12.dp else 7.dp)
                                                    .background(
                                                        if (isHour) CinemaGuidePalette.HairlineStrong else CinemaGuidePalette.Hairline,
                                                    ),
                                            )
                                            Text(
                                                text = formatHourMarkIST(slotMs),
                                                color = if (isHour) CinemaGuidePalette.TextSecondary else CinemaGuidePalette.TextMuted,
                                                fontSize = 10.5.sp,
                                                fontWeight = if (isHour) FontWeight.SemiBold else FontWeight.Normal,
                                                modifier = Modifier.padding(start = 6.dp),
                                            )
                                        }
                                    }

                                    // Compact Glowing NOW Pill on Ruler
                                    Box(
                                        modifier = Modifier
                                            .offset(x = (nowOffsetDp - 17.dp).coerceAtLeast(0.dp))
                                            .align(Alignment.CenterStart)
                                            .clip(CircleShape)
                                            .background(CinemaGuidePalette.WarmGold)
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = "NOW",
                                            color = CinemaGuidePalette.PlatinumInk,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = CinemaGuidePalette.Hairline)

                        // Virtualized Channel Rows + Synchronized Horizontal EPG Timeline
                        LazyColumn(
                            contentPadding = PaddingValues(
                                bottom = when {
                                    isWideScreen -> 24.dp + navBottomPad
                                    else -> 104.dp + navBottomPad
                                },
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            itemsIndexed(guideChannels, key = { _, ch -> ch.id }) { idx, ch ->
                                val isPlayingCh = ch.id == activeChannelId
                                val rawProgs = remember(epgByChannelId, ch.id, ch.tvgId) {
                                    resolveProgramsForChannel(ch, epgByChannelId)
                                }
                                val continuousPrograms = remember(rawProgs, windowStartMs, windowEndMs) {
                                    getContinuousChannelTimeline(ch, rawProgs, windowStartMs, windowEndMs)
                                }

                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(rowHeight),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        // Sticky Left Channel Column (Compact logo rail on small width, Full channel card on wide)
                                        val chInteraction = remember { MutableInteractionSource() }
                                        val chFocused by chInteraction.collectIsFocusedAsState()
                                        val chScale by animateFloatAsState(
                                            targetValue = if (chFocused) 1.02f else 1f,
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                            label = "guideChRailScale",
                                        )

                                        Box(
                                            modifier = Modifier
                                                .width(leftColWidth)
                                                .fillMaxHeight()
                                                .scale(chScale)
                                                .background(
                                                    when {
                                                        chFocused -> CinemaGuidePalette.CardFocused
                                                        isPlayingCh -> Color.White.copy(alpha = 0.08f)
                                                        else -> CinemaGuidePalette.RailSurface
                                                    },
                                                )
                                                .border(
                                                    width = if (chFocused) 1.5.dp else 0.dp,
                                                    color = if (chFocused) Color.White else Color.Transparent,
                                                    shape = RoundedCornerShape(8.dp),
                                                )
                                                .focusable(interactionSource = chInteraction)
                                                .clickable(
                                                    interactionSource = chInteraction,
                                                    indication = LocalIndication.current,
                                                ) { onSelectChannel(ch) },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (isPlayingCh) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.CenterStart)
                                                        .width(3.dp)
                                                        .fillMaxHeight(0.68f)
                                                        .background(CinemaGuidePalette.LiveEmerald),
                                                )
                                            }
                                            if (isCompactRail) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    ChannelLogoImage(
                                                        logoUrl = ch.logoUrl,
                                                        channelName = ch.name,
                                                        shape = RoundedCornerShape(9.dp),
                                                        backgroundColor = SnvColors.LogoPlateLight,
                                                        padding = 3.dp,
                                                        modifier = Modifier.size(38.dp),
                                                    )
                                                    Text(
                                                        text = ch.name,
                                                        color = CinemaGuidePalette.TextSecondary,
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.padding(horizontal = 4.dp),
                                                    )
                                                }
                                            } else {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(horizontal = 12.dp),
                                                ) {
                                                    ChannelLogoImage(
                                                        logoUrl = ch.logoUrl,
                                                        channelName = ch.name,
                                                        shape = RoundedCornerShape(9.dp),
                                                        backgroundColor = SnvColors.LogoPlateLight,
                                                        padding = 3.dp,
                                                        modifier = Modifier.size(38.dp),
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = ch.name,
                                                            color = CinemaGuidePalette.TextPrimary,
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                        ) {
                                                            Text(
                                                                text = formatChannelNumberBadge(ch.number, idx),
                                                                color = CinemaGuidePalette.TextMuted,
                                                                fontSize = 10.5.sp,
                                                            )
                                                            if (ch.isHd) {
                                                                Text(
                                                                    text = "HD",
                                                                    color = CinemaGuidePalette.TextSecondary,
                                                                    fontSize = 8.5.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                )
                                                            }
                                                            if (isPlayingCh) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .size(5.dp)
                                                                        .clip(CircleShape)
                                                                        .background(CinemaGuidePalette.LiveEmerald),
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .fillMaxHeight()
                                                .background(CinemaGuidePalette.Hairline),
                                        )

                                        // Horizontal Program Timeline Track
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .horizontalScroll(horizontalScroll),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(timelineWidthDp)
                                                    .fillMaxHeight(),
                                            ) {
                                                continuousPrograms.forEach { prog ->
                                                    val clippedStart = max(prog.startTimeMs, windowStartMs)
                                                    val clippedEnd = min(prog.endTimeMs, windowEndMs)
                                                    val startMin = (clippedStart - windowStartMs) / 60_000f
                                                    val durMin = max(12f, (clippedEnd - clippedStart) / 60_000f)
                                                    val offsetX = (startMin * dpPerMin).dp
                                                    val widthDp = (durMin * dpPerMin).dp

                                                    val isLive = prog.isLiveAt(nowMs)
                                                    val isPast = prog.endTimeMs <= nowMs
                                                    val isReminded = reminders.any { it.id == "${ch.id}_${prog.startTimeMs}" }
                                                    val showArt = isLive && widthDp >= 145.dp

                                                    val progInteraction = remember { MutableInteractionSource() }
                                                    val progFocused by progInteraction.collectIsFocusedAsState()
                                                    val progScale by animateFloatAsState(
                                                        targetValue = if (progFocused) 1.025f else 1f,
                                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                                        label = "guideProgScale",
                                                    )

                                                    Box(
                                                        modifier = Modifier
                                                            .offset(x = offsetX)
                                                            .width(widthDp)
                                                            .fillMaxHeight()
                                                            .padding(horizontal = 2.5.dp, vertical = 4.dp)
                                                            .scale(progScale)
                                                            .alpha(if (isPast && !progFocused) 0.45f else 1f)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .then(
                                                                when {
                                                                    progFocused -> Modifier.background(CinemaGuidePalette.CardFocused)
                                                                    isLive -> Modifier.background(CinemaGuidePalette.LiveBlockBrush)
                                                                    else -> Modifier.background(CinemaGuidePalette.CardSurface)
                                                                },
                                                            )
                                                            .border(
                                                                width = if (progFocused) 1.5.dp else 1.dp,
                                                                color = when {
                                                                    progFocused -> Color.White
                                                                    isLive -> CinemaGuidePalette.WarmGold.copy(alpha = 0.55f)
                                                                    else -> CinemaGuidePalette.Hairline
                                                                },
                                                                shape = RoundedCornerShape(10.dp),
                                                            )
                                                            .focusable(interactionSource = progInteraction)
                                                            .clickable(
                                                                interactionSource = progInteraction,
                                                                indication = LocalIndication.current,
                                                            ) { modalPayload = ProgramModalPayload(ch, prog) },
                                                    ) {
                                                        if (isLive && showArt) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                                            ) {
                                                                ShowArtworkImage(
                                                                    artworkUrl = prog.iconUrl,
                                                                    fallbackLogoUrl = ch.logoUrl,
                                                                    title = prog.title,
                                                                    shape = RoundedCornerShape(7.dp),
                                                                    modifier = Modifier
                                                                        .fillMaxHeight()
                                                                        .aspectRatio(16f / 10f),
                                                                )
                                                                Column(
                                                                    modifier = Modifier.weight(1f),
                                                                    verticalArrangement = Arrangement.Center,
                                                                ) {
                                                                    Text(
                                                                        text = prog.title,
                                                                        color = Color.White,
                                                                        fontSize = 12.5.sp,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis,
                                                                    )
                                                                    Spacer(Modifier.height(2.dp))
                                                                    Text(
                                                                        text = "${formatTimeIST(prog.startTimeMs)} – ${formatTimeIST(prog.endTimeMs)}",
                                                                        color = CinemaGuidePalette.WarmGold.copy(alpha = 0.90f),
                                                                        fontSize = 10.5.sp,
                                                                        fontWeight = FontWeight.Medium,
                                                                        maxLines = 1,
                                                                    )
                                                                }
                                                            }
                                                        } else {
                                                            Column(
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                                                verticalArrangement = Arrangement.Center,
                                                            ) {
                                                                Row(
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                                ) {
                                                                    Text(
                                                                        text = prog.title,
                                                                        color = if (isLive || progFocused) Color.White else CinemaGuidePalette.TextPrimary.copy(alpha = 0.92f),
                                                                        fontSize = 12.sp,
                                                                        fontWeight = if (isLive || progFocused) FontWeight.SemiBold else FontWeight.Medium,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis,
                                                                        modifier = Modifier.weight(1f, fill = false),
                                                                    )
                                                                    if (isReminded && !isLive) {
                                                                        Icon(
                                                                            imageVector = Icons.Filled.NotificationsActive,
                                                                            contentDescription = "Reminded",
                                                                            tint = CinemaGuidePalette.WarmGold,
                                                                            modifier = Modifier.size(11.dp),
                                                                        )
                                                                    }
                                                                }
                                                                Spacer(Modifier.height(3.dp))
                                                                Text(
                                                                    text = if (widthDp >= 120.dp) {
                                                                        "${formatTimeIST(prog.startTimeMs)} – ${formatTimeIST(prog.endTimeMs)}"
                                                                    } else {
                                                                        formatTimeIST(prog.startTimeMs)
                                                                    },
                                                                    color = if (isLive) CinemaGuidePalette.WarmGold.copy(alpha = 0.90f) else CinemaGuidePalette.TextMuted,
                                                                    fontSize = 10.5.sp,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                )
                                                            }
                                                        }
                                                    }
                                                }

                                                // Crisp Warm-Gold Vertical NOW Playhead Beam
                                                Box(
                                                    modifier = Modifier
                                                        .offset(x = nowOffsetDp)
                                                        .width(2.dp)
                                                        .fillMaxHeight()
                                                        .background(CinemaGuidePalette.WarmGold.copy(alpha = 0.90f)),
                                                )
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = CinemaGuidePalette.Hairline)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    modalPayload?.let { payload ->
        val reminded = reminders.any { it.id == "${payload.channel.id}_${payload.program.startTimeMs}" }
        SnvProgramDetailModal(
            channel = payload.channel,
            program = payload.program,
            nowMs = nowMs,
            isReminded = reminded,
            onWatch = {
                modalPayload = null
                onSelectChannel(payload.channel)
            },
            onToggleRemind = {
                onToggleReminder(payload.channel, payload.program)
            },
            onDismiss = { modalPayload = null },
        )
    }
}

/* ========================================================================= */
/* 2. SHOWS & DISCOVERY HUB (Apple TV+ / Cinema Studio Hero + Poster Rows)   */
/* ========================================================================= */
@Composable
fun SnvShowsDiscoveryScreen(
    allChannels: List<Channel>,
    epgByChannelId: Map<String, List<EpgProgram>>,
    reminders: List<SnvReminder>,
    isWideScreen: Boolean,
    nowMs: Long,
    onSelectChannel: (Channel) -> Unit,
    onToggleReminder: (Channel, EpgProgram) -> Unit,
) {
    var modalPayload by remember { mutableStateOf<ProgramModalPayload?>(null) }

    val discoveryData = remember(allChannels, epgByChannelId, nowMs) {
        val liveEntries = allChannels.map { ch ->
            val progs = resolveProgramsForChannel(ch, epgByChannelId)
            val live = progs.firstOrNull { it.isLiveAt(nowMs) }
            DiscoveryEntry(ch, live, live?.title ?: "${ch.name} Live")
        }

        val upcomingEntries = allChannels.mapNotNull { ch ->
            val progs = resolveProgramsForChannel(ch, epgByChannelId)
            val next = progs.firstOrNull { it.startTimeMs > nowMs }
            if (next != null) DiscoveryEntry(ch, next, next.title) else null
        }

        fun isMovieProg(p: EpgProgram?, ch: Channel): Boolean {
            if (p != null && p.categories.any { it.contains("movie", true) || it.contains("film", true) }) return true
            return ch.genre.equals("Movies", ignoreCase = true)
        }

        val sortedMovies = IndianChannelProcessor.sortChannelsByPriority(
            IndianChannelProcessor.filterForGenreTab(allChannels, "Movies"),
            preferHindiOverEnglish = true,
        )
        val moviesNow = (liveEntries.filter { isMovieProg(it.prog, it.channel) && (it.channel.language == "Hindi" || it.channel.language == "English") } +
                sortedMovies.map { DiscoveryEntry(it, null, "${it.language} Movies") })
            .distinctBy { it.channel.id }
            .take(18)

        val moviesSoon = upcomingEntries
            .filter { isMovieProg(it.prog, it.channel) }
            .distinctBy { "${it.channel.id}_${it.prog?.startTimeMs}" }
            .take(18)

        val odia = IndianChannelProcessor.sortChannelsByPriority(
            allChannels.filter { it.language.equals("Odia", true) },
        ).take(18).map { ch ->
            val progs = resolveProgramsForChannel(ch, epgByChannelId)
            val live = progs.firstOrNull { it.isLiveAt(nowMs) }
            DiscoveryEntry(ch, live, live?.title ?: "${ch.language} · ${ch.genre}")
        }

        val kids = IndianChannelProcessor.sortChannelsByPriority(
            IndianChannelProcessor.filterForGenreTab(allChannels, "Kids"),
            preferHindiOverEnglish = true,
        ).take(18).map { ch ->
            val progs = resolveProgramsForChannel(ch, epgByChannelId)
            val live = progs.firstOrNull { it.isLiveAt(nowMs) }
            DiscoveryEntry(ch, live, live?.title ?: "${ch.language} · Kids")
        }

        val hindi = IndianChannelProcessor.sortChannelsByPriority(
            allChannels.filter { it.language.equals("Hindi", true) },
        ).take(18).map { ch ->
            val progs = resolveProgramsForChannel(ch, epgByChannelId)
            val live = progs.firstOrNull { it.isLiveAt(nowMs) }
            DiscoveryEntry(ch, live, live?.title ?: "${ch.language} · ${ch.genre}")
        }

        val devotional = IndianChannelProcessor.sortChannelsByPriority(
            IndianChannelProcessor.filterForGenreTab(allChannels, "Devotional"),
            preferHindiOverEnglish = true,
        ).take(18).map { ch ->
            val progs = resolveProgramsForChannel(ch, epgByChannelId)
            val live = progs.firstOrNull { it.isLiveAt(nowMs) }
            DiscoveryEntry(ch, live, live?.title ?: "${ch.language} · Devotional")
        }

        val hero = moviesNow.firstOrNull()
            ?: liveEntries.firstOrNull()
            ?: allChannels.firstOrNull()?.let { DiscoveryEntry(it, null, "${it.language} · ${it.genre}") }

        listOfNotNull(
            hero?.let { DiscoverySection("Featured", listOf(it), true) },
            DiscoverySection("Movies on now", moviesNow, false),
            DiscoverySection("Movies starting soon", moviesSoon, false),
            DiscoverySection("Odia channels", odia, false),
            DiscoverySection("For kids", kids, false),
            DiscoverySection("Hindi shows", hindi, false),
            DiscoverySection("Devotional", devotional, false),
        ).filter { it.items.isNotEmpty() }
    }

    val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        contentPadding = PaddingValues(
            start = if (isWideScreen) 28.dp else 14.dp,
            end = if (isWideScreen) 28.dp else 14.dp,
            top = 14.dp,
            bottom = if (isWideScreen) 36.dp + navBottomPad else 116.dp + navBottomPad,
        ),
        verticalArrangement = Arrangement.spacedBy(24.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        val heroBlock = discoveryData.firstOrNull { it.isHero }
        if (heroBlock != null) {
            val hero = heroBlock.items.first()
            item {
                val ch = hero.channel
                val prog = hero.prog
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .snvGlassSurface(
                            shape = RoundedCornerShape(20.dp),
                            focused = false,
                            active = true,
                        ),
                ) {
                    // Right-aligned widescreen cinema artwork fading seamlessly into left dark stage
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxWidth(if (isWideScreen) 0.62f else 0.72f)
                            .height(if (isWideScreen) 236.dp else 196.dp),
                    ) {
                        ShowArtworkImage(
                            artworkUrl = prog?.iconUrl,
                            fallbackLogoUrl = ch.logoUrl,
                            title = prog?.title ?: ch.name,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    // Smooth directional cinema gradient mask so left title & logo stay 100% crisp
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(CinemaGuidePalette.HeroStageMask),
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(if (isWideScreen) 26.dp else 18.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(if (isWideScreen) 0.66f else 1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            // Channel Identity Badge
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                ChannelLogoImage(
                                    logoUrl = ch.logoUrl,
                                    channelName = ch.name,
                                    shape = RoundedCornerShape(8.dp),
                                    backgroundColor = SnvColors.LogoPlateLight,
                                    padding = 3.dp,
                                    modifier = Modifier.size(30.dp),
                                )
                                Text(
                                    text = ch.name.uppercase(),
                                    color = CinemaGuidePalette.TextPrimary.copy(alpha = 0.90f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(CinemaGuidePalette.LiveEmerald)
                                        .padding(horizontal = 8.dp, vertical = 2.5.dp),
                                ) {
                                    Text(
                                        text = "ON NOW",
                                        color = Color(0xFF04130D),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.4.sp,
                                    )
                                }
                            }

                            Text(
                                text = prog?.title ?: ch.name,
                                color = CinemaGuidePalette.TextPrimary,
                                fontSize = if (isWideScreen) 24.sp else 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.4).sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )

                            if (prog != null) {
                                Text(
                                    text = "${formatRemainingShort(prog.endTimeMs, nowMs)} · ${formatTimeIST(prog.startTimeMs)} – ${formatTimeIST(prog.endTimeMs)}",
                                    color = CinemaGuidePalette.LiveEmerald,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            if (!prog?.description.isNullOrBlank()) {
                                Text(
                                    text = prog!!.description!!,
                                    color = CinemaGuidePalette.TextSecondary,
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                val watchInteraction = remember { MutableInteractionSource() }
                                val watchFocused by watchInteraction.collectIsFocusedAsState()
                                val watchScale by animateFloatAsState(
                                    targetValue = if (watchFocused) 1.05f else 1f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "heroWatchScale",
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .scale(watchScale)
                                        .clip(CircleShape)
                                        .background(CinemaGuidePalette.PlatinumPill)
                                        .border(
                                            width = if (watchFocused) 2.dp else 0.dp,
                                            color = if (watchFocused) CinemaGuidePalette.WarmGold else Color.Transparent,
                                            shape = CircleShape,
                                        )
                                        .focusable(interactionSource = watchInteraction)
                                        .clickable(
                                            interactionSource = watchInteraction,
                                            indication = LocalIndication.current,
                                        ) { onSelectChannel(ch) }
                                        .padding(horizontal = 18.dp, vertical = 9.5.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        tint = CinemaGuidePalette.PlatinumInk,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "Watch now",
                                        color = CinemaGuidePalette.PlatinumInk,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }

                                if (prog != null && !prog.isLiveAt(nowMs)) {
                                    val isRem = reminders.any { it.id == "${ch.id}_${prog.startTimeMs}" }
                                    val remInteraction = remember { MutableInteractionSource() }
                                    val remFocused by remInteraction.collectIsFocusedAsState()

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (remFocused) CinemaGuidePalette.CardFocused else Color.White.copy(alpha = 0.08f))
                                            .border(
                                                width = if (remFocused) 1.5.dp else 1.dp,
                                                color = if (remFocused) Color.White else CinemaGuidePalette.HairlineStrong,
                                                shape = CircleShape,
                                            )
                                            .focusable(interactionSource = remInteraction)
                                            .clickable(
                                                interactionSource = remInteraction,
                                                indication = LocalIndication.current,
                                            ) { onToggleReminder(ch, prog) }
                                            .padding(horizontal = 15.dp, vertical = 9.5.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isRem) Icons.Filled.NotificationsActive else Icons.Filled.Notifications,
                                            contentDescription = null,
                                            tint = if (isRem) CinemaGuidePalette.WarmGold else CinemaGuidePalette.TextPrimary,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Text(
                                            text = if (isRem) "Reminded" else "Remind",
                                            color = CinemaGuidePalette.TextPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section Carousels
        discoveryData.filter { !it.isHero }.forEach { section ->
            item(key = section.title) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = section.title,
                        color = CinemaGuidePalette.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp,
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(
                            section.items,
                            key = { "${section.title}_${it.channel.id}_${it.prog?.startTimeMs ?: 0L}" },
                        ) { entry ->
                            val ch = entry.channel
                            val prog = entry.prog
                            val isLive = prog?.isLiveAt(nowMs) ?: true
                            val pct = if (prog != null && isLive) getProgressFraction(prog.startTimeMs, prog.endTimeMs, nowMs) else 0f

                            val cardInteraction = remember { MutableInteractionSource() }
                            val cardFocused by cardInteraction.collectIsFocusedAsState()
                            val cardScale by animateFloatAsState(
                                targetValue = if (cardFocused) 1.045f else 1f,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "showCardScale",
                            )
                            val borderColor by animateColorAsState(
                                targetValue = if (cardFocused) Color.White else CinemaGuidePalette.Hairline,
                                label = "showCardBorder",
                            )

                            // Widescreen 16:9 Cinema Show Card
                            Surface(
                                color = if (cardFocused) CinemaGuidePalette.CardFocused else CinemaGuidePalette.CardSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(if (cardFocused) 2.dp else 1.dp, borderColor),
                                shadowElevation = if (cardFocused) 16.dp else 6.dp,
                                modifier = Modifier
                                    .width(if (isWideScreen) 246.dp else 198.dp)
                                    .graphicsLayer {
                                        scaleX = cardScale
                                        scaleY = cardScale
                                    }
                                    .focusable(interactionSource = cardInteraction)
                                    .clickable(
                                        interactionSource = cardInteraction,
                                        indication = LocalIndication.current,
                                    ) {
                                        if (prog != null && !isLive) {
                                            modalPayload = ProgramModalPayload(ch, prog)
                                        } else {
                                            onSelectChannel(ch)
                                        }
                                    },
                            ) {
                                Column {
                                    // 16:9 Full-Bleed Show Artwork / Stylized Brand Tile
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(16f / 9f)
                                            .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(
                                                        Color(0xFF28231E),
                                                        Color(0xFF141210),
                                                    ),
                                                ),
                                            )
                                            .drawBehind {
                                                drawRect(
                                                    brush = Brush.radialGradient(
                                                        colors = listOf(
                                                            if (isLive) Color(0x2810B981) else Color(0x24EAB308),
                                                            Color.Transparent,
                                                        ),
                                                        center = Offset(size.width * 0.5f, size.height * 0.45f),
                                                        radius = size.maxDimension * 0.6f,
                                                    ),
                                                )
                                            },
                                    ) {
                                        if (!prog?.iconUrl.isNullOrBlank()) {
                                            ShowArtworkImage(
                                                artworkUrl = prog?.iconUrl,
                                                fallbackLogoUrl = ch.logoUrl,
                                                title = entry.subtitle,
                                                shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            ChannelLogoImage(
                                                logoUrl = ch.logoUrl,
                                                channelName = ch.name,
                                                shape = RoundedCornerShape(12.dp),
                                                backgroundColor = SnvColors.LogoPlateLight,
                                                padding = 9.dp,
                                                modifier = Modifier
                                                    .align(Alignment.Center)
                                                    .fillMaxWidth(0.56f)
                                                    .aspectRatio(16f / 10f),
                                            )
                                        }

                                        // Subtle bottom scrim + compact LIVE/time badge + channel network bug
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(42.dp)
                                                .align(Alignment.BottomCenter)
                                                .background(
                                                    Brush.verticalGradient(
                                                        colors = listOf(Color.Transparent, Color(0xCC0B0A09)),
                                                    ),
                                                ),
                                        )

                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(8.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isLive) SolidColor(CinemaGuidePalette.LiveEmerald) else SolidColor(Color(0xCC0E0D0C)),
                                                )
                                                .border(
                                                    1.dp,
                                                    if (isLive) Color.Transparent else CinemaGuidePalette.HairlineStrong,
                                                    CircleShape,
                                                )
                                                .padding(horizontal = 8.dp, vertical = 2.5.dp),
                                        ) {
                                            Text(
                                                text = if (isLive) "LIVE" else formatTimeIST(prog?.startTimeMs ?: 0L),
                                                color = if (isLive) Color(0xFF04130D) else CinemaGuidePalette.TextPrimary,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1,
                                            )
                                        }

                                        if (!prog?.iconUrl.isNullOrBlank() && !ch.logoUrl.isNullOrBlank()) {
                                            ChannelLogoImage(
                                                logoUrl = ch.logoUrl,
                                                channelName = ch.name,
                                                shape = RoundedCornerShape(6.dp),
                                                backgroundColor = SnvColors.LogoPlateLight,
                                                padding = 2.5.dp,
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(7.dp)
                                                    .size(26.dp),
                                            )
                                        }
                                    }

                                    // Crisp Footer: Show Name + Channel Name
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(
                                            text = entry.subtitle,
                                            color = CinemaGuidePalette.TextPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = if (prog != null && !isLive) {
                                                "${ch.name} · ${formatStartsInShort(prog.startTimeMs, nowMs)}"
                                            } else if (prog != null) {
                                                "${ch.name} · ${formatRemainingShort(prog.endTimeMs, nowMs)}"
                                            } else {
                                                ch.name
                                            },
                                            color = CinemaGuidePalette.TextSecondary,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (prog != null && isLive) {
                                            Spacer(Modifier.height(2.dp))
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(2.5.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.14f)),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxHeight()
                                                        .fillMaxWidth(pct)
                                                        .background(CinemaGuidePalette.LiveEmerald),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    modalPayload?.let { payload ->
        val reminded = reminders.any { it.id == "${payload.channel.id}_${payload.program.startTimeMs}" }
        SnvProgramDetailModal(
            channel = payload.channel,
            program = payload.program,
            nowMs = nowMs,
            isReminded = reminded,
            onWatch = {
                modalPayload = null
                onSelectChannel(payload.channel)
            },
            onToggleRemind = { onToggleReminder(payload.channel, payload.program) },
            onDismiss = { modalPayload = null },
        )
    }
}

/* ========================================================================= */
/* 3. NOW / NEXT SCHEDULE PANEL (Under Player on TV & Mobile Schedule Tab)   */
/* ========================================================================= */
@Composable
fun SnvNowNextSchedulePanel(
    channel: Channel?,
    programs: List<EpgProgram>,
    reminders: List<SnvReminder>,
    isWideScreen: Boolean,
    nowMs: Long,
    onOpenFullGuide: () -> Unit,
    onToggleReminder: (Channel, EpgProgram) -> Unit,
    onWatchChannel: (Channel) -> Unit,
) {
    if (channel == null) return

    var dayIndex by remember { mutableIntStateOf(0) }
    var onlyFilms by remember { mutableStateOf(false) }
    var showEarlier by remember { mutableStateOf(false) }
    var showAllLater by remember { mutableStateOf(false) }
    var selectedProg by remember { mutableStateOf<EpgProgram?>(null) }

    val istCal = remember(nowMs / 60_000L) {
        Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
    val todayStartMs = istCal.timeInMillis
    val tomorrowStartMs = todayStartMs + 86_400_000L
    val dayAfterStartMs = tomorrowStartMs + 86_400_000L

    val dayPrograms = remember(programs, dayIndex, onlyFilms, todayStartMs) {
        val lo = if (dayIndex == 0) todayStartMs else tomorrowStartMs
        val hi = if (dayIndex == 0) tomorrowStartMs else dayAfterStartMs
        programs
            .filter { it.endTimeMs > lo && it.startTimeMs < hi }
            .filter {
                !onlyFilms || it.categories.any { cat ->
                    cat.contains("movie", true) || cat.contains("film", true)
                }
            }
            .sortedBy { it.startTimeMs }
    }

    val liveProg = remember(programs, nowMs) { programs.firstOrNull { it.isLiveAt(nowMs) } }
    val nextProg = remember(programs, nowMs, liveProg) {
        programs.filter { it.startTimeMs >= (liveProg?.endTimeMs ?: nowMs) }.minByOrNull { it.startTimeMs }
    }
    val earlierList = remember(dayPrograms, nowMs, dayIndex) {
        if (dayIndex == 0) dayPrograms.filter { it.endTimeMs <= nowMs } else emptyList()
    }
    val laterList = remember(dayPrograms, nowMs, liveProg, nextProg, dayIndex) {
        if (dayIndex == 1) dayPrograms
        else dayPrograms.filter { it.startTimeMs > nowMs && it != liveProg && it != nextProg }
    }

    Surface(
        color = CinemaGuidePalette.SurfaceStudio,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, CinemaGuidePalette.Hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    ChannelLogoImage(
                        logoUrl = channel.logoUrl,
                        channelName = channel.name,
                        shape = RoundedCornerShape(10.dp),
                        backgroundColor = SnvColors.LogoPlateLight,
                        padding = 3.dp,
                        modifier = Modifier.size(40.dp),
                    )
                    Column {
                        Text(
                            text = "Schedule",
                            color = CinemaGuidePalette.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = channel.name,
                            color = CinemaGuidePalette.TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                val fullGuideInteraction = remember { MutableInteractionSource() }
                val fullGuideFocused by fullGuideInteraction.collectIsFocusedAsState()

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (fullGuideFocused) CinemaGuidePalette.CardFocused else Color.White.copy(alpha = 0.08f))
                        .border(
                            width = if (fullGuideFocused) 1.5.dp else 1.dp,
                            color = if (fullGuideFocused) Color.White else CinemaGuidePalette.Hairline,
                            shape = CircleShape,
                        )
                        .focusable(interactionSource = fullGuideInteraction)
                        .clickable(
                            interactionSource = fullGuideInteraction,
                            indication = null,
                            onClick = onOpenFullGuide,
                        )
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = "Full guide",
                        color = CinemaGuidePalette.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = CinemaGuidePalette.TextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            // Today | Tomorrow + Films toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.35f))
                        .border(1.dp, CinemaGuidePalette.Hairline, CircleShape)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    listOf("Today", "Tomorrow").forEachIndexed { idx, label ->
                        val active = dayIndex == idx
                        val dayInteraction = remember { MutableInteractionSource() }
                        val dayFocused by dayInteraction.collectIsFocusedAsState()

                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    when {
                                        active -> CinemaGuidePalette.PlatinumPill
                                        dayFocused -> CinemaGuidePalette.CardFocused
                                        else -> Color.Transparent
                                    },
                                )
                                .border(
                                    width = if (dayFocused && !active) 1.dp else 0.dp,
                                    color = if (dayFocused && !active) Color.White else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .focusable(interactionSource = dayInteraction)
                                .clickable(
                                    interactionSource = dayInteraction,
                                    indication = null,
                                ) { dayIndex = idx }
                                .padding(horizontal = 15.dp, vertical = 6.5.dp),
                        ) {
                            Text(
                                text = label,
                                color = if (active) CinemaGuidePalette.PlatinumInk else CinemaGuidePalette.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                val filmsInteraction = remember { MutableInteractionSource() }
                val filmsFocused by filmsInteraction.collectIsFocusedAsState()

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            when {
                                onlyFilms -> CinemaGuidePalette.PlatinumPill
                                filmsFocused -> CinemaGuidePalette.CardFocused
                                else -> Color.White.copy(alpha = 0.06f)
                            },
                        )
                        .border(
                            width = if (filmsFocused || onlyFilms) 1.5.dp else 1.dp,
                            color = when {
                                filmsFocused && !onlyFilms -> Color.White
                                onlyFilms -> CinemaGuidePalette.PlatinumPill
                                else -> CinemaGuidePalette.Hairline
                            },
                            shape = CircleShape,
                        )
                        .focusable(interactionSource = filmsInteraction)
                        .clickable(
                            interactionSource = filmsInteraction,
                            indication = null,
                        ) { onlyFilms = !onlyFilms }
                        .padding(horizontal = 13.dp, vertical = 6.5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Movie,
                        contentDescription = null,
                        tint = if (onlyFilms) CinemaGuidePalette.PlatinumInk else CinemaGuidePalette.TextSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Films",
                        color = if (onlyFilms) CinemaGuidePalette.PlatinumInk else CinemaGuidePalette.TextPrimary.copy(alpha = 0.88f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // Top 2 cards: On now + Next
            if (dayIndex == 0 && (liveProg != null || nextProg != null)) {
                val nowCard: @Composable (Modifier) -> Unit = { mod ->
                    if (liveProg != null) {
                        val pct = getProgressFraction(liveProg.startTimeMs, liveProg.endTimeMs, nowMs)
                        val nowCardInteraction = remember { MutableInteractionSource() }
                        val nowCardFocused by nowCardInteraction.collectIsFocusedAsState()

                        Surface(
                            color = if (nowCardFocused) CinemaGuidePalette.CardFocused else CinemaGuidePalette.CardSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                width = if (nowCardFocused) 1.5.dp else 1.dp,
                                color = if (nowCardFocused) Color.White else CinemaGuidePalette.HairlineStrong,
                            ),
                            modifier = mod
                                .focusable(interactionSource = nowCardInteraction)
                                .clickable(
                                    interactionSource = nowCardInteraction,
                                    indication = null,
                                ) { selectedProg = liveProg },
                        ) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    modifier = Modifier
                                        .width(3.5.dp)
                                        .height(88.dp)
                                        .background(CinemaGuidePalette.LiveEmerald),
                                )
                                Column(
                                    modifier = Modifier
                                        .padding(13.dp)
                                        .weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(CinemaGuidePalette.LiveEmerald.copy(alpha = 0.18f))
                                                .padding(horizontal = 8.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = "On now",
                                                color = CinemaGuidePalette.LiveEmerald,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                        Text(
                                            text = formatRemainingShort(liveProg.endTimeMs, nowMs),
                                            color = CinemaGuidePalette.TextSecondary,
                                            fontSize = 11.5.sp,
                                        )
                                    }
                                    Text(
                                        text = liveProg.title,
                                        color = CinemaGuidePalette.TextPrimary,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${formatTimeIST(liveProg.startTimeMs)} to ${formatTimeIST(liveProg.endTimeMs)}",
                                        color = CinemaGuidePalette.TextMuted,
                                        fontSize = 11.5.sp,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.14f)),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth(pct)
                                                .background(CinemaGuidePalette.LiveEmerald),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val nextCard: @Composable (Modifier) -> Unit = { mod ->
                    if (nextProg != null) {
                        val isRem = reminders.any { it.id == "${channel.id}_${nextProg.startTimeMs}" }
                        val nextCardInteraction = remember { MutableInteractionSource() }
                        val nextCardFocused by nextCardInteraction.collectIsFocusedAsState()

                        Surface(
                            color = if (nextCardFocused) CinemaGuidePalette.CardFocused else CinemaGuidePalette.CardSurface.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                width = if (nextCardFocused) 1.5.dp else 1.dp,
                                color = if (nextCardFocused) Color.White else CinemaGuidePalette.Hairline,
                            ),
                            modifier = mod
                                .focusable(interactionSource = nextCardInteraction)
                                .clickable(
                                    interactionSource = nextCardInteraction,
                                    indication = null,
                                ) { selectedProg = nextProg },
                        ) {
                            Column(
                                modifier = Modifier.padding(13.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.10f))
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = "Next",
                                            color = CinemaGuidePalette.TextPrimary.copy(alpha = 0.88f),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    Text(
                                        text = formatStartsInShort(nextProg.startTimeMs, nowMs),
                                        color = CinemaGuidePalette.TextSecondary,
                                        fontSize = 11.5.sp,
                                    )
                                }
                                Text(
                                    text = nextProg.title,
                                    color = CinemaGuidePalette.TextPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${formatTimeIST(nextProg.startTimeMs)} to ${formatTimeIST(nextProg.endTimeMs)}",
                                        color = CinemaGuidePalette.TextMuted,
                                        fontSize = 11.5.sp,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (isRem) CinemaGuidePalette.PlatinumPill else Color.White.copy(alpha = 0.08f))
                                            .clickable { onToggleReminder(channel, nextProg) }
                                            .padding(horizontal = 10.dp, vertical = 4.5.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isRem) Icons.Filled.NotificationsActive else Icons.Filled.Notifications,
                                            contentDescription = null,
                                            tint = if (isRem) CinemaGuidePalette.PlatinumInk else CinemaGuidePalette.TextPrimary,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = if (isRem) "Reminded" else "Remind",
                                            color = if (isRem) CinemaGuidePalette.PlatinumInk else CinemaGuidePalette.TextPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isWideScreen && liveProg != null && nextProg != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        nowCard(Modifier.weight(1f))
                        nextCard(Modifier.weight(1f))
                    }
                } else {
                    if (liveProg != null) nowCard(Modifier.fillMaxWidth())
                    if (nextProg != null) nextCard(Modifier.fillMaxWidth())
                }
            }

            if (earlierList.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.05f))
                        .tvFocusable(shape = CircleShape)
                        .clickable { showEarlier = !showEarlier }
                        .padding(horizontal = 13.dp, vertical = 6.5.dp),
                ) {
                    Icon(
                        imageVector = if (showEarlier) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        tint = CinemaGuidePalette.TextSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = if (showEarlier) "Hide earlier shows" else "Show ${earlierList.size} earlier shows",
                        color = CinemaGuidePalette.TextSecondary,
                        fontSize = 12.sp,
                    )
                }
                if (showEarlier) {
                    earlierList.forEach { prog ->
                        ScheduleProgramRow(
                            program = prog,
                            reminded = false,
                            showRemind = false,
                            onToggleRemind = {},
                            onClick = { selectedProg = prog },
                        )
                    }
                }
            }

            // Later today / Tomorrow list
            if (laterList.isEmpty() && liveProg == null && nextProg == null) {
                Text(
                    text = "Live telecast available. Regular continuous guide is active.",
                    color = CinemaGuidePalette.TextMuted,
                    fontSize = 12.5.sp,
                )
            } else if (laterList.isNotEmpty()) {
                Text(
                    text = if (dayIndex == 0) "Later today" else "Tomorrow",
                    color = CinemaGuidePalette.TextMuted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                val visibleLater = if (showAllLater) laterList else laterList.take(8)
                visibleLater.forEach { prog ->
                    val isRem = reminders.any { it.id == "${channel.id}_${prog.startTimeMs}" }
                    ScheduleProgramRow(
                        program = prog,
                        reminded = isRem,
                        showRemind = true,
                        onToggleRemind = { onToggleReminder(channel, prog) },
                        onClick = { selectedProg = prog },
                    )
                }
                if (laterList.size > 8 && !showAllLater) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(1.dp, CinemaGuidePalette.Hairline, CircleShape)
                            .tvFocusable(shape = CircleShape)
                            .clickable { showAllLater = true }
                            .padding(horizontal = 15.dp, vertical = 7.5.dp),
                    ) {
                        Text(
                            text = "Show ${laterList.size - 8} more",
                            color = CinemaGuidePalette.TextPrimary.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }

    selectedProg?.let { prog ->
        val reminded = reminders.any { it.id == "${channel.id}_${prog.startTimeMs}" }
        SnvProgramDetailModal(
            channel = channel,
            program = prog,
            nowMs = nowMs,
            isReminded = reminded,
            onWatch = {
                selectedProg = null
                onWatchChannel(channel)
            },
            onToggleRemind = { onToggleReminder(channel, prog) },
            onDismiss = { selectedProg = null },
        )
    }
}

@Composable
private fun SnvGuideSkeletonView(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "guideSkeleton")
    val pulse by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.68f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "guideSkeletonAlpha",
    )
    val blockColor = Color.White.copy(alpha = 0.10f * pulse + 0.03f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        repeat(6) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CinemaGuidePalette.SurfaceStudio)
                    .border(1.dp, CinemaGuidePalette.Hairline, RoundedCornerShape(14.dp))
                    .padding(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(blockColor),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(13.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(blockColor),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.82f)
                            .height(22.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(blockColor),
                    )
                }
            }
        }
    }
}

@Composable
private fun ScheduleProgramRow(
    program: EpgProgram,
    reminded: Boolean,
    showRemind: Boolean,
    onToggleRemind: () -> Unit,
    onClick: () -> Unit,
) {
    val rowInteraction = remember { MutableInteractionSource() }
    val rowFocused by rowInteraction.collectIsFocusedAsState()

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(if (rowFocused) CinemaGuidePalette.CardFocused else CinemaGuidePalette.CardSurface.copy(alpha = 0.72f))
            .border(
                width = if (rowFocused) 1.5.dp else 1.dp,
                color = if (rowFocused) Color.White else CinemaGuidePalette.Hairline,
                shape = RoundedCornerShape(13.dp),
            )
            .focusable(interactionSource = rowInteraction)
            .clickable(
                interactionSource = rowInteraction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = formatTimeIST(program.startTimeMs),
            color = CinemaGuidePalette.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(68.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = program.title,
                color = CinemaGuidePalette.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val kind = program.categories.firstOrNull()
            Text(
                text = buildString {
                    append(formatDurationShort(program.durationMs))
                    if (!kind.isNullOrBlank()) append(" · $kind")
                },
                color = CinemaGuidePalette.TextMuted,
                fontSize = 11.sp,
            )
        }
        if (showRemind) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (reminded) CinemaGuidePalette.PlatinumPill else Color.White.copy(alpha = 0.08f))
                    .clickable(onClick = onToggleRemind)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Icon(
                    imageVector = if (reminded) Icons.Filled.NotificationsActive else Icons.Filled.Notifications,
                    contentDescription = null,
                    tint = if (reminded) CinemaGuidePalette.PlatinumInk else CinemaGuidePalette.TextPrimary,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = if (reminded) "Reminded" else "Remind",
                    color = if (reminded) CinemaGuidePalette.PlatinumInk else CinemaGuidePalette.TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/* ========================================================================= */
/* 4. PROGRAMME DETAIL DIALOG                                                */
/* ========================================================================= */
@Composable
private fun SnvProgramDetailModal(
    channel: Channel,
    program: EpgProgram,
    nowMs: Long,
    isReminded: Boolean,
    onWatch: () -> Unit,
    onToggleRemind: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cfg = LocalConfiguration.current
    val maxModalHeight = (cfg.screenHeightDp * 0.88f).coerceAtLeast(300f).dp
    val isLive = program.isLiveAt(nowMs)
    val isUpcoming = program.startTimeMs > nowMs
    val hasArtwork = !program.iconUrl.isNullOrBlank()
    val watchButtonRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(50L)
        runCatching { watchButtonRequester.requestFocus() }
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
                .background(Color.Black.copy(alpha = 0.72f))
                .systemBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.Back)) {
                        onDismiss()
                        true
                    } else {
                        false
                    }
                }
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = CinemaGuidePalette.SurfaceStudio,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, CinemaGuidePalette.HairlineStrong),
                shadowElevation = 24.dp,
                modifier = Modifier
                    .fillMaxWidth(0.90f)
                    .width(460.dp)
                    .heightIn(max = maxModalHeight)
                    .clickable(enabled = false, onClick = {}),
            ) {
                Column {
                    // Top Hero Artwork Banner when show poster exists
                    if (hasArtwork) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(166.dp),
                        ) {
                            ShowArtworkImage(
                                artworkUrl = program.iconUrl,
                                fallbackLogoUrl = channel.logoUrl,
                                title = program.title,
                                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Black.copy(alpha = 0.25f),
                                                CinemaGuidePalette.SurfaceStudio,
                                            ),
                                        ),
                                    ),
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(12.dp)
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .tvFocusable(shape = CircleShape)
                                    .clickable(onClick = onDismiss),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(
                                start = 20.dp,
                                end = 20.dp,
                                top = if (hasArtwork) 10.dp else 20.dp,
                                bottom = 20.dp,
                            ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                ChannelLogoImage(
                                    logoUrl = channel.logoUrl,
                                    channelName = channel.name,
                                    shape = RoundedCornerShape(10.dp),
                                    backgroundColor = SnvColors.LogoPlateLight,
                                    padding = 3.dp,
                                    modifier = Modifier.size(38.dp),
                                )
                                Column {
                                    Text(
                                        text = channel.name,
                                        color = CinemaGuidePalette.TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "${channel.language} · ${channel.genre}",
                                        color = CinemaGuidePalette.TextSecondary,
                                        fontSize = 11.5.sp,
                                    )
                                }
                            }

                            if (!hasArtwork) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .tvFocusable(shape = CircleShape)
                                        .clickable(onClick = onDismiss),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Close",
                                        tint = CinemaGuidePalette.TextPrimary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }

                        // Status / Metadata Badges Row
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (isLive) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(CinemaGuidePalette.LiveEmerald.copy(alpha = 0.16f))
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(CinemaGuidePalette.LiveEmerald),
                                    )
                                    Text(
                                        text = "On now · ${formatRemainingShort(program.endTimeMs, nowMs)}",
                                        color = CinemaGuidePalette.LiveEmerald,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            } else if (isUpcoming) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(CinemaGuidePalette.WarmGold.copy(alpha = 0.16f))
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Schedule,
                                        contentDescription = null,
                                        tint = CinemaGuidePalette.WarmGold,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = formatStartsInShort(program.startTimeMs, nowMs),
                                        color = CinemaGuidePalette.WarmGold,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }

                            program.categories.firstOrNull()?.takeIf { it.isNotBlank() }?.let { cat ->
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = cat,
                                        color = CinemaGuidePalette.TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }

                            program.rating?.takeIf { it.isNotBlank() }?.let { rt ->
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = rt,
                                        color = CinemaGuidePalette.TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }

                        Text(
                            text = program.title,
                            color = CinemaGuidePalette.TextPrimary,
                            fontSize = 18.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.2).sp,
                        )

                        if (!program.subTitle.isNullOrBlank()) {
                            Text(
                                text = program.subTitle!!,
                                color = CinemaGuidePalette.TextPrimary.copy(alpha = 0.80f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }

                        Text(
                            text = "${formatTimeIST(program.startTimeMs)} – ${formatTimeIST(program.endTimeMs)} · ${formatDurationShort(program.durationMs)}",
                            color = CinemaGuidePalette.TextSecondary,
                            fontSize = 12.5.sp,
                        )

                        if (!program.description.isNullOrBlank()) {
                            Text(
                                text = program.description!!,
                                color = CinemaGuidePalette.TextSecondary.copy(alpha = 0.90f),
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(CinemaGuidePalette.PlatinumPill)
                                    .focusRequester(watchButtonRequester)
                                    .tvFocusable(shape = CircleShape)
                                    .clickable(onClick = onWatch)
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    tint = CinemaGuidePalette.PlatinumInk,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Watch ${channel.name}",
                                    color = CinemaGuidePalette.PlatinumInk,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            if (!isLive) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isReminded) CinemaGuidePalette.PlatinumPill else Color.White.copy(alpha = 0.08f))
                                        .border(1.dp, CinemaGuidePalette.HairlineStrong, CircleShape)
                                        .tvFocusable(shape = CircleShape)
                                        .clickable(onClick = onToggleRemind)
                                        .padding(horizontal = 16.dp, vertical = 11.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isReminded) Icons.Filled.NotificationsActive else Icons.Filled.Notifications,
                                        contentDescription = null,
                                        tint = if (isReminded) CinemaGuidePalette.PlatinumInk else CinemaGuidePalette.TextPrimary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (isReminded) "Reminded" else "Remind",
                                        color = if (isReminded) CinemaGuidePalette.PlatinumInk else CinemaGuidePalette.TextPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}