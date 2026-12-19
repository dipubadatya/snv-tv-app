
package com.snv.ottplayer.presentation.components

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.launch
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.core.view.WindowCompat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.snv.ottplayer.domain.model.Channel
import com.snv.ottplayer.domain.model.PlayerConfig
import com.snv.ottplayer.domain.model.PlayerEngineKind
import com.snv.ottplayer.domain.model.PlaylistProvider
import com.snv.ottplayer.domain.model.ProviderType
import com.snv.ottplayer.domain.model.VideoResizeMode
import com.snv.ottplayer.presentation.player.HomeUiState
import com.snv.ottplayer.presentation.theme.SnvColors
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

enum class SnvSettingsSection(
    val label: String,
    val icon: ImageVector,
    val hint: String,
    val helpTitle: String,
    val helpBody: String,
) {
    DISPLAY(
        label = "Display",
        icon = Icons.Filled.Tune,
        hint = "Adjust screen fit, theater view, and audio.",
        helpTitle = "SCREEN & AUDIO",
        helpBody = "Choose how live channels fill your TV, desktop, or phone display. Playback and hardware decoding automatically adapt to your device.",
    ),
    SOURCES(
        label = "Channel Source",
        icon = Icons.Filled.Dns,
        hint = "Pick where your channel list loads from.",
        helpTitle = "CHANNEL SERVER",
        helpBody = "Switch between high-speed Indian Live TV servers or combine working servers together. Custom M3U, Xtream, and Stalker portals are also supported.",
    ),
    STATUS(
        label = "System Health",
        icon = Icons.Filled.Speed,
        hint = "Live channel count, guide sync, and source status.",
        helpTitle = "LIVE STREAM & GUIDE",
        helpBody = "Monitor active channel count, TV guide program sync, and server uptime in real time. Sync anytime to refresh upcoming show schedules.",
    ),
    REMINDERS(
        label = "Reminders",
        icon = Icons.Filled.Notifications,
        hint = "Shows you asked to be reminded about.",
        helpTitle = "SHOW REMINDERS",
        helpBody = "Upcoming programs you scheduled from the TV Guide appear here so you never miss a live broadcast or match.",
    ),
    SHORTCUTS(
        label = "Controls",
        icon = Icons.Filled.Keyboard,
        hint = "Smart TV remote buttons and PC keyboard shortcuts.",
        helpTitle = "REMOTE & KEYBOARD",
        helpBody = "Use D-Pad arrows, number keys 0–9, Back/Esc, and single-key shortcuts for instant full screen control on TV, Fire Stick, and PC.",
    ),
    DISCLAIMER(
        label = "About",
        icon = Icons.Filled.Shield,
        hint = "Content source and DMCA policy notice.",
        helpTitle = "ABOUT SNV TV",
        helpBody = "Review stream sourcing notices and contact our team directly for channel removal or technical questions.",
    ),
}

// Translucent Frosted Studio Console Tokens (Reference TV/Desktop Glass Aesthetic)
private val PanelGlassBg = Color(0xBD090B10)       // Rich translucent obsidian allowing blurred video behind
private val RailGlassBg = Color(0x28000000)        // Deeper left navigation glass tint
private val SunkCardBg = Color(0x10FFFFFF)         // rgba(255, 255, 255, 0.06)
private val SunkStripBg = Color(0x0BFFFFFF)        // rgba(255, 255, 255, 0.045)
private val RowDividerColor = Color(0x16FFFFFF)    // white/8.5%
private val PanelBorderColor = Color(0x30FFFFFF)   // white/19% crisp top/edge glass bevel
private val CardBorderColor = Color(0x18FFFFFF)    // white/9.5%
private val ActiveSolidWhite = Color(0xFFF6F8FC)   // Crisp studio pure white active state
private val ActiveDarkInk = Color(0xFF0A0D14)      // High-contrast ink on solid white blocks
private val StatusOk = SnvColors.OkGreen
private val StatusBad = SnvColors.WarnAmber
private val SettingsCurve = CubicBezierEasing(0.16f, 1.0f, 0.3f, 1.0f)

private data class ShortcutEntry(val keys: List<String>, val label: String, val detail: String)

private data class ShortcutGroup(val title: String, val desc: String, val items: List<ShortcutEntry>)

private val CONTROL_SHOWCASE_GROUPS = listOf(
    ShortcutGroup(
        title = "Channels & Playback",
        desc = "Switch channels fast and adjust video or sound while watching.",
        items = listOf(
            ShortcutEntry(listOf("0–9"), "Tune channel number", "Type digits on your remote or keyboard to jump directly to a channel"),
            ShortcutEntry(listOf("CH+", "CH-"), "Next / Previous channel", "Also works with PgUp / PgDn on PC"),
            ShortcutEntry(listOf("OK", "Space"), "Play or pause stream", "Wakes controls when hidden in full screen"),
            ShortcutEntry(listOf("Rew", "J / [", "FF / ]"), "Seek -10s / +10s", "Jump backward or forward 10 seconds on catchup or seekable streams"),
            ShortcutEntry(listOf("M", "Mute"), "Mute or unmute sound", "Keeps your volume setting until toggled back"),
            ShortcutEntry(listOf("A", "Q"), "Audio & Quality menu", "Opens Audio Track (A) or Video Quality (Q) menu directly"),
            ShortcutEntry(listOf("R"), "Aspect ratio fit", "Cycles Fit, Smart Fill, Crop / 16:9, and 4:3 screen modes"),
            ShortcutEntry(listOf("I", "Info"), "Show program bar", "Displays current show title and schedule progress"),
        ),
    ),
    ShortcutGroup(
        title = "Full Screen Player",
        desc = "Effortless remote & keyboard gestures inside full screen video.",
        items = listOf(
            ShortcutEntry(listOf("F", "F11"), "Enter / Exit full screen", "Switches cleanly between Home view and full screen TV"),
            ShortcutEntry(listOf("▲", "▼"), "Quick zap channels", "With controls hidden, Up/Down zaps live channels"),
            ShortcutEntry(listOf("◀", "▶"), "Open player HUD", "Highlights Play, Pause, Audio, Quality, and Fit controls"),
            ShortcutEntry(listOf("L", "C"), "Quick channel list", "Slide out live channels without leaving full screen"),
            ShortcutEntry(listOf("T"), "Theater mode", "Expands the video player by hiding the side directory"),
        ),
    ),
    ShortcutGroup(
        title = "App Navigation & Back",
        desc = "Move around TV, PC, and Categories cleanly with zero confusion.",
        items = listOf(
            ShortcutEntry(listOf("◀▲▼▶", "Tab"), "Move highlight", "Navigates sidebar, channel cards, guide grid, and tiles"),
            ShortcutEntry(listOf("H", "Home"), "Go to Live TV", "Returns straight to the main Live TV stage"),
            ShortcutEntry(listOf("G", "Guide"), "Open TV Guide", "Browse full schedule timeline and set reminders"),
            ShortcutEntry(listOf("V"), "Open Shows", "Browse featured movies, sports, kids, and regional shows"),
            ShortcutEntry(listOf("C"), "Open Categories", "Opens the full-screen Browse hub for Genres & Languages"),
            ShortcutEntry(listOf("/", "Ctrl+F"), "Search anything", "Find channels, numbers, or live show names instantly"),
            ShortcutEntry(listOf("Menu", "S"), "Open Settings", "Opens Settings on Home or Player Settings in full screen"),
            ShortcutEntry(listOf("Back", "Esc"), "Go back / Exit", "Closes Browse, Settings, Search, or leaves full screen"),
        ),
    ),
)

private fun formatStartsIn(startMs: Long, nowMs: Long): String {
    val diff = startMs - nowMs
    if (diff <= 0L) return "On now"
    val mins = (diff / 60_000L).toInt()
    if (mins < 1) return "Starts in under a minute"
    if (mins < 60) return "Starts in $mins min"
    val hours = mins / 60
    val remMins = mins % 60
    if (hours < 24) {
        return if (remMins > 0) "Starts in $hours hr $remMins min" else "Starts in $hours hr"
    }
    val days = hours / 24
    return "Starts in ${days}d ${hours % 24}h"
}

/**
 * Translucent Frosted 3-Pane Settings Console for Smart TV, Desktop, and Mobile.
 * Keeps all channel, server, EPG, display, reminder, and remote shortcut state synced seamlessly.
 */
@Composable
fun SnvSettingsModal(
    state: HomeUiState,
    config: PlayerConfig,
    isWideScreen: Boolean,
    initialSection: SnvSettingsSection = SnvSettingsSection.DISPLAY,
    accessUnlocked: Boolean = true,
    onUnlockWithCode: ((String) -> Boolean)? = null,
    onLockAccess: (() -> Unit)? = null,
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
    onRefreshChannelsAndGuide: () -> Unit,
    onRefreshEpgGuide: () -> Unit,
    onAddM3u: (name: String, url: String, epgUrl: String?) -> Unit,
    onAddXtream: (name: String, serverUrl: String, user: String, pass: String) -> Unit,
    onAddStalker: (name: String, portalUrl: String, mac: String?) -> Unit,
    onSetResizeMode: (VideoResizeMode) -> Unit,
    onSetEngine: (PlayerEngineKind) -> Unit,
    onToggleTheater: (() -> Unit)? = null,
    onToggleMute: (() -> Unit)? = null,
    onWatchReminder: (Channel) -> Unit,
    onRemoveReminder: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var section by remember(initialSection) { mutableStateOf(initialSection) }
    var addSourceDialogOpen by remember { mutableStateOf(false) }
    var editingProvider by remember { mutableStateOf<PlaylistProvider?>(null) }
    var deletingProvider by remember { mutableStateOf<PlaylistProvider?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var helpTitle by remember(initialSection) { mutableStateOf(initialSection.helpTitle) }
    var helpBody by remember(initialSection) { mutableStateOf(initialSection.helpBody) }

    val updateHelp: (String, String) -> Unit = { title, body ->
        helpTitle = title
        helpBody = body
    }

    LaunchedEffect(section) {
        helpTitle = section.helpTitle
        helpBody = section.helpBody
    }

    val visibleState = remember { MutableTransitionState(false).apply { targetState = true } }
    val animScope = rememberCoroutineScope()

    val dismissWithAnimation: () -> Unit = {
        animScope.launch {
            visibleState.targetState = false
            delay(210L)
            onDismiss()
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    Dialog(
        onDismissRequest = dismissWithAnimation,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val windowProvider = androidx.compose.ui.platform.LocalView.current.parent as? DialogWindowProvider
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
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    win.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    win.attributes = win.attributes.apply { blurBehindRadius = 48 }
                }
            }
        }

        BackHandler { dismissWithAnimation() }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x9004060A))
                .systemBarsPadding()
                .displayCutoutPadding()
                .imePadding()
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                        dismissWithAnimation()
                        true
                    } else {
                        false
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = dismissWithAnimation,
                ),
            contentAlignment = if (isWideScreen) Alignment.Center else Alignment.BottomCenter,
        ) {
            val showThreePane = maxWidth >= 860.dp && maxHeight >= 500.dp
            val showLeftRail = maxWidth >= 620.dp

            val modalShape = if (showLeftRail) {
                RoundedCornerShape(20.dp)
            } else {
                RoundedCornerShape(20.dp)
            }
            val modalMod = when {
                showThreePane -> Modifier
                    .padding(horizontal = 24.dp, vertical = 18.dp)
                    .widthIn(min = 820.dp, max = 1140.dp)
                    .fillMaxWidth(0.94f)
                    .fillMaxHeight(0.90f)
                showLeftRail -> Modifier
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .fillMaxWidth(0.97f)
                    .fillMaxHeight(0.94f)
                else -> Modifier
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 14.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(0.95f)
            }

            AnimatedVisibility(
                visibleState = visibleState,
                enter = fadeIn(tween(240, easing = SettingsCurve)) + scaleIn(
                    initialScale = if (showLeftRail) 0.96f else 1.0f,
                    animationSpec = tween(320, easing = SettingsCurve),
                ) + if (!showLeftRail) {
                    slideInVertically(
                        animationSpec = tween(320, easing = SettingsCurve),
                        initialOffsetY = { it / 3 },
                    )
                } else {
                    fadeIn(tween(180))
                },
                exit = fadeOut(tween(180, easing = SettingsCurve)) + scaleOut(
                    targetScale = if (showLeftRail) 0.97f else 1.0f,
                    animationSpec = tween(200),
                ) + if (!showLeftRail) {
                    slideOutVertically(
                        animationSpec = tween(200, easing = SettingsCurve),
                        targetOffsetY = { it / 3 },
                    )
                } else {
                    fadeOut(tween(160))
                },
                modifier = modalMod,
            ) {
                Surface(
                    color = PanelGlassBg,
                    shape = modalShape,
                    border = BorderStroke(
                        1.dp,
                        Brush.verticalGradient(listOf(PanelBorderColor, CardBorderColor)),
                    ),
                    shadowElevation = 36.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        Color(0x1838BDF8),
                                        Color.Transparent,
                                        Color(0x35020408),
                                    ),
                                ),
                            ),
                    ) {
                        // Crisp specular top glass edge
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Color.White.copy(alpha = 0.28f))
                                .align(Alignment.TopCenter),
                        )

                        Column(
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            // Top Console Header: "<  SETTINGS" + Brand Mark
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = if (showLeftRail) 22.dp else 16.dp,
                                        vertical = if (showThreePane) 14.dp else 12.dp,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .tvFocusable(shape = RoundedCornerShape(10.dp))
                                        .clickable(
                                            role = Role.Button,
                                            onClickLabel = "Back from settings",
                                            onClick = dismissWithAnimation,
                                        )
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ChevronLeft,
                                        contentDescription = "Back",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Text(
                                        text = "SETTINGS",
                                        color = Color.White,
                                        fontSize = if (showThreePane) 17.sp else 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.6.sp,
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    // Crisp Studio Wordmark Badge
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = "SNV",
                                            color = Color.White.copy(alpha = 0.94f),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = (-0.3).sp,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(Color.White.copy(alpha = 0.14f))
                                                .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(5.dp))
                                                .padding(horizontal = 5.dp, vertical = 1.5.dp),
                                        ) {
                                            Text(
                                                text = "TV",
                                                color = Color.White,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.8.sp,
                                            )
                                        }
                                    }

                                    if (!showLeftRail) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.09f))
                                                .border(1.dp, PanelBorderColor, CircleShape)
                                                .tvFocusable(shape = CircleShape)
                                                .clickable(
                                                    role = Role.Button,
                                                    onClickLabel = "Close settings",
                                                    onClick = dismissWithAnimation,
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Close settings",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = RowDividerColor)

                            if (showLeftRail) {
                                val railEntryRequester = remember { FocusRequester() }
                                LaunchedEffect(Unit) {
                                    delay(80L)
                                    runCatching { railEntryRequester.requestFocus() }
                                }
                                Row(modifier = Modifier.weight(1f)) {
                                    // Left Console Navigation Rail
                                    Column(
                                        modifier = Modifier
                                            .width(if (showThreePane) 216.dp else 188.dp)
                                            .fillMaxHeight()
                                            .background(RailGlassBg)
                                            .verticalScroll(rememberScrollState())
                                            .padding(horizontal = 14.dp, vertical = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        SnvSettingsSection.entries.forEach { item ->
                                            val active = item == section
                                            SettingsNavItem(
                                                item = item,
                                                active = active,
                                                badge = if (item == SnvSettingsSection.REMINDERS && state.reminders.isNotEmpty()) {
                                                    state.reminders.size.toString()
                                                } else {
                                                    null
                                                },
                                                modifier = if (active) Modifier.focusRequester(railEntryRequester) else Modifier,
                                                onClick = { section = item },
                                            )
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .fillMaxHeight()
                                            .background(RowDividerColor),
                                    )

                                    // Center Interactive Controls Column
                                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                        if (!showThreePane) {
                                            InlineContextualHintStrip(
                                                title = helpTitle,
                                                body = helpBody,
                                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                            )
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            AnimatedSettingsPane(
                                                section = section,
                                                state = state,
                                                config = config,
                                                nowMs = nowMs,
                                                isWideScreen = true,
                                                accessUnlocked = accessUnlocked,
                                                onUnlockWithCode = onUnlockWithCode,
                                                onLockAccess = onLockAccess,
                                                onSelectProvider = onSelectProvider,
                                                onRequestEditProvider = { editingProvider = it },
                                                onRequestDeleteProvider = { deletingProvider = it },
                                                onOpenAddSource = { addSourceDialogOpen = true },
                                                onRefreshEpgGuide = onRefreshEpgGuide,
                                                onSetResizeMode = onSetResizeMode,
                                                onSetEngine = onSetEngine,
                                                onToggleTheater = onToggleTheater,
                                                onToggleMute = onToggleMute,
                                                onHoverHelp = updateHelp,
                                                onWatchReminder = { ch ->
                                                    onWatchReminder(ch)
                                                    dismissWithAnimation()
                                                },
                                                onRemoveReminder = onRemoveReminder,
                                            )
                                        }
                                    }

                                    // Right Live Visual Preview & Stream Health Inspector (3rd Pane on Wide TV/PC)
                                    if (showThreePane) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .fillMaxHeight()
                                                .background(RowDividerColor),
                                        )
                                        SettingsInspectorPanel(
                                            section = section,
                                            state = state,
                                            config = config,
                                            helpTitle = helpTitle,
                                            helpBody = helpBody,
                                            modifier = Modifier
                                                .width(292.dp)
                                                .fillMaxHeight(),
                                        )
                                    }
                                }

                                SettingsBottomActionBar(
                                    hint = section.hint,
                                    isWideScreen = true,
                                    refreshing = state.isSyncing || state.isEpgSyncing,
                                    onRefresh = onRefreshChannelsAndGuide,
                                )
                            } else {
                                // Mobile Portrait Mode: Frosted Tab Strip + Live Help Pill + Spacious Cards + Sticky Footer
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(SnvSettingsSection.entries) { item ->
                                        val active = item == section
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            modifier = Modifier
                                                .height(40.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (active) ActiveSolidWhite else Color.White.copy(alpha = 0.06f))
                                                .border(
                                                    1.dp,
                                                    if (active) Color.White else Color.White.copy(alpha = 0.10f),
                                                    RoundedCornerShape(10.dp),
                                                )
                                                .tvFocusable(shape = RoundedCornerShape(10.dp))
                                                .clickable { section = item }
                                                .padding(horizontal = 14.dp),
                                        ) {
                                            Icon(
                                                imageVector = item.icon,
                                                contentDescription = null,
                                                tint = if (active) ActiveDarkInk else Color.White.copy(alpha = 0.65f),
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Text(
                                                text = item.label.uppercase(),
                                                color = if (active) ActiveDarkInk else Color.White.copy(alpha = 0.80f),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.6.sp,
                                            )
                                            if (item == SnvSettingsSection.REMINDERS && state.reminders.isNotEmpty()) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (active) ActiveDarkInk.copy(alpha = 0.14f)
                                                            else Color.White.copy(alpha = 0.14f),
                                                        )
                                                        .padding(horizontal = 6.dp, vertical = 1.dp),
                                                ) {
                                                    Text(
                                                        text = state.reminders.size.toString(),
                                                        color = if (active) ActiveDarkInk else Color.White,
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(color = RowDividerColor)

                                InlineContextualHintStrip(
                                    title = helpTitle,
                                    body = helpBody,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                )

                                Box(modifier = Modifier.weight(1f)) {
                                    AnimatedSettingsPane(
                                        section = section,
                                        state = state,
                                        config = config,
                                        nowMs = nowMs,
                                        isWideScreen = false,
                                        accessUnlocked = accessUnlocked,
                                        onUnlockWithCode = onUnlockWithCode,
                                        onLockAccess = onLockAccess,
                                        onSelectProvider = onSelectProvider,
                                        onRequestEditProvider = { editingProvider = it },
                                        onRequestDeleteProvider = { deletingProvider = it },
                                        onOpenAddSource = { addSourceDialogOpen = true },
                                        onRefreshEpgGuide = onRefreshEpgGuide,
                                        onSetResizeMode = onSetResizeMode,
                                        onSetEngine = onSetEngine,
                                        onToggleTheater = onToggleTheater,
                                        onToggleMute = onToggleMute,
                                        onHoverHelp = updateHelp,
                                        onWatchReminder = { ch ->
                                            onWatchReminder(ch)
                                            dismissWithAnimation()
                                        },
                                        onRemoveReminder = onRemoveReminder,
                                    )
                                }

                                SettingsBottomActionBar(
                                    hint = section.hint,
                                    isWideScreen = false,
                                    refreshing = state.isSyncing || state.isEpgSyncing,
                                    onRefresh = onRefreshChannelsAndGuide,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (addSourceDialogOpen) {
        SnvAddSourceModal(
            onAddM3u = { n, u, e ->
                onAddM3u(n, u, e)
                addSourceDialogOpen = false
            },
            onAddXtream = { n, s, u, p ->
                onAddXtream(n, s, u, p)
                addSourceDialogOpen = false
            },
            onAddStalker = { n, u, m ->
                onAddStalker(n, u, m)
                addSourceDialogOpen = false
            },
            onDismiss = { addSourceDialogOpen = false },
        )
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
}

/* --- Console Settings UI Primitives --- */

@Composable
private fun SettingsNavItem(
    item: SnvSettingsSection,
    active: Boolean,
    badge: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val bgColor = when {
        active -> ActiveSolidWhite
        focused -> Color.White.copy(alpha = 0.14f)
        else -> Color.Transparent
    }
    val contentTint = if (active) ActiveDarkInk else Color.White.copy(alpha = if (focused) 0.96f else 0.64f)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .onFocusChanged { focused = it.isFocused }
            .tvFocusable(shape = RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            tint = contentTint,
            modifier = Modifier.size(17.dp),
        )
        Text(
            text = item.label.uppercase(),
            color = contentTint,
            fontSize = 12.5.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
            letterSpacing = 0.7.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (badge != null) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (active) ActiveDarkInk.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.14f))
                    .padding(horizontal = 7.dp, vertical = 1.5.dp),
            ) {
                Text(
                    text = badge,
                    color = if (active) ActiveDarkInk else Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun InlineContextualHintStrip(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(SnvColors.AccentCyan),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = body,
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ConsoleGroupHeader(
    title: String,
    subtitle: String? = null,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Text(
            text = title.uppercase(),
            color = Color.White.copy(alpha = 0.86f),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.3.sp,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.48f),
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
                    ),
                ),
        )
    }
}

@Composable
private fun <T> ConsoleSegmentedStrip(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onFocused: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SunkStripBg)
            .border(1.dp, CardBorderColor, RoundedCornerShape(10.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (item, label) ->
            val isSelected = item == selected
            var isFocused by remember { mutableStateOf(false) }
            val pillBg = when {
                isSelected -> ActiveSolidWhite
                isFocused -> Color.White.copy(alpha = 0.14f)
                else -> Color.Transparent
            }
            val textColor = when {
                isSelected -> ActiveDarkInk
                isFocused -> Color.White
                else -> Color.White.copy(alpha = 0.64f)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(pillBg)
                    .onFocusChanged {
                        isFocused = it.isFocused
                        if (it.isFocused) onFocused?.invoke()
                    }
                    .tvFocusable(shape = RoundedCornerShape(7.dp))
                    .clickable {
                        onFocused?.invoke()
                        onSelect(item)
                    }
                    .padding(horizontal = 6.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label.uppercase(),
                    color = textColor,
                    fontSize = 11.5.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ConsoleStepperRow(
    label: String,
    valueText: String,
    highlighted: Boolean = false,
    onStep: (Int) -> Unit,
    onFocused: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val active = focused || highlighted
    val bgColor = if (active) ActiveSolidWhite else SunkStripBg
    val labelInk = if (active) ActiveDarkInk else Color.White.copy(alpha = 0.72f)
    val valueInk = if (active) ActiveDarkInk else Color.White.copy(alpha = 0.92f)
    val borderColor = if (active) Color.White else CardBorderColor

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused?.invoke()
            }
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown) {
                    when (ev.key) {
                        Key.DirectionLeft -> {
                            onFocused?.invoke()
                            onStep(-1)
                            true
                        }
                        Key.DirectionRight -> {
                            onFocused?.invoke()
                            onStep(1)
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
            .tvFocusable(shape = RoundedCornerShape(10.dp))
            .clickable {
                onFocused?.invoke()
                onStep(1)
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = label.uppercase(),
            color = labelInk,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
            letterSpacing = 0.7.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable {
                        onFocused?.invoke()
                        onStep(-1)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.ChevronLeft,
                    contentDescription = "Previous",
                    tint = valueInk.copy(alpha = 0.72f),
                    modifier = Modifier.size(16.dp),
                )
            }

            Text(
                text = valueText.uppercase(),
                color = valueInk,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                maxLines = 1,
            )

            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable {
                        onFocused?.invoke()
                        onStep(1)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = "Next",
                    tint = valueInk.copy(alpha = 0.72f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsInspectorPanel(
    section: SnvSettingsSection,
    state: HomeUiState,
    config: PlayerConfig,
    helpTitle: String,
    helpBody: String,
    modifier: Modifier = Modifier,
) {
    val numberFormat = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val epgProgramCount = remember(state.epgByChannelId) {
        state.epgByChannelId.values.sumOf { it.size }
    }
    val totalProviders = state.providers.size.coerceAtLeast(1)
    val onlineProvidersCount = state.providers.count { p ->
        val st = state.providerStatuses[p.id]
        st?.online == true || (p.id == state.selectedProviderId && state.allChannels.isNotEmpty())
    }
    val healthRatio by animateFloatAsState(
        targetValue = (onlineProvidersCount.toFloat() / totalProviders.toFloat()).coerceIn(0.08f, 1f),
        animationSpec = tween(420, easing = SettingsCurve),
        label = "healthMeter",
    )
    val activeProviderName = remember(state.selectedProviderId, state.providers) {
        if (state.selectedProviderId == "all") "All Working Servers"
        else state.providers.firstOrNull { it.id == state.selectedProviderId }?.name
            ?: "Remote Playlists"
    }
    val previewChannel = remember(state.history, state.allChannels) {
        val recentId = state.history.firstOrNull()?.channelId
        state.allChannels.firstOrNull { it.id == recentId } ?: state.allChannels.firstOrNull()
    }

    Column(
        modifier = modifier
            .background(Color(0x18000000))
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Visual Preview Frame (16:9 frosted showcase card)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF131926), Color(0xFF0A0D14)),
                        ),
                    )
                    .border(1.dp, PanelBorderColor, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                when (section) {
                    SnvSettingsSection.DISPLAY, SnvSettingsSection.STATUS -> {
                        val previewFraction = when (config.resizeMode) {
                            VideoResizeMode.FIT -> 0.84f
                            VideoResizeMode.FILL -> 1.0f
                            VideoResizeMode.RATIO_16_9 -> 0.94f
                            VideoResizeMode.RATIO_4_3 -> 0.68f
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(previewFraction)
                                .fillMaxHeight(if (config.resizeMode == VideoResizeMode.FIT) 0.80f else 1f)
                                .background(Color.White.copy(alpha = 0.06f))
                                .border(
                                    1.dp,
                                    SnvColors.AccentCyan.copy(alpha = 0.45f),
                                    RoundedCornerShape(if (config.resizeMode == VideoResizeMode.FILL) 12.dp else 6.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (previewChannel != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                ) {
                                    ChannelLogoImage(
                                        logoUrl = previewChannel.logoUrl,
                                        channelName = previewChannel.name,
                                        shape = RoundedCornerShape(8.dp),
                                        backgroundColor = SnvColors.LogoPlateLight,
                                        padding = 4.dp,
                                        modifier = Modifier.size(38.dp),
                                    )
                                    Column {
                                        Text(
                                            text = previewChannel.name,
                                            color = Color.White,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = if (state.isMuted) "Muted · ${config.resizeMode.label}" else "Live · ${config.resizeMode.label}",
                                            color = SnvColors.AccentCyan,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Filled.AspectRatio,
                                        contentDescription = null,
                                        tint = SnvColors.AccentCyan,
                                        modifier = Modifier.size(28.dp),
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "${config.resizeMode.label.uppercase()} FRAME",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp,
                                    )
                                }
                            }
                        }
                    }

                    SnvSettingsSection.SOURCES -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(14.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Dns,
                                contentDescription = null,
                                tint = SnvColors.AccentCyan,
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                text = activeProviderName,
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${numberFormat.format(state.allChannels.size)} Indian HD Channels",
                                color = SnvColors.OkGreen,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    SnvSettingsSection.SHORTCUTS -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tv,
                                contentDescription = null,
                                tint = SnvColors.AccentCyan,
                                modifier = Modifier.size(30.dp),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                KbdBadge("OK")
                                KbdBadge("▲▼◀▶")
                                KbdBadge("BACK")
                            }
                            Text(
                                text = "TV Remote & Keyboard Ready",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    SnvSettingsSection.REMINDERS, SnvSettingsSection.DISCLAIMER -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = section.icon,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(30.dp),
                            )
                            Text(
                                text = "SNV TV · LIVE STUDIO",
                                color = Color.White.copy(alpha = 0.80f),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Dynamic Explanation Section
            Text(
                text = helpTitle.uppercase(),
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = helpBody,
                color = Color.White.copy(alpha = 0.64f),
                fontSize = 12.5.sp,
                lineHeight = 18.5.sp,
            )
        }

        // Bottom Stream & Guide Health Usage Meter (matching reference bottom-right bar)
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = RowDividerColor)
            Spacer(Modifier.height(14.dp))
            Text(
                text = "STREAM & GUIDE HEALTH",
                color = Color.White.copy(alpha = 0.84f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "$activeProviderName · $onlineProvidersCount/$totalProviders sources",
                color = Color.White.copy(alpha = 0.56f),
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(healthRatio)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                if (onlineProvidersCount > 0 || state.allChannels.isNotEmpty()) {
                                    listOf(SnvColors.WarnAmber, SnvColors.OkGreen)
                                } else {
                                    listOf(SnvColors.WarnAmber, SnvColors.WarnAmber)
                                },
                            ),
                        ),
                )
            }
            Spacer(Modifier.height(7.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${numberFormat.format(state.allChannels.size)} channels",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = if (state.isEpgSyncing) "Syncing guide…" else "${numberFormat.format(epgProgramCount)} guide shows",
                    color = Color.White.copy(alpha = 0.52f),
                    fontSize = 11.sp,
                )
            }
        }
    }
}

@Composable
private fun SettingsGroupTitle(
    title: String,
    desc: String,
    isWideScreen: Boolean,
) {
    Column(modifier = Modifier.padding(bottom = 12.dp)) {
        Text(
            text = title,
            color = Color.White,
            fontSize = if (isWideScreen) 18.sp else 16.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.2).sp,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = desc,
            color = Color.White.copy(alpha = 0.54f),
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
        )
    }
}

@Composable
private fun SettingsListContainer(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        color = SunkCardBg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, CardBorderColor),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content,
        )
    }
}

@Composable
private fun SettingsRow(
    label: String,
    sub: String? = null,
    value: (@Composable () -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 11.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (sub != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = sub,
                    color = Color.White.copy(alpha = 0.50f),
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (value != null) {
            value()
        }
    }
}

@Composable
private fun StatusDot(ok: Boolean) {
    Box(
        modifier = Modifier
            .size(7.dp)
            .clip(CircleShape)
            .background(if (ok) StatusOk else StatusBad),
    )
}

@Composable
private fun KbdBadge(label: String) {
    Box(
        modifier = Modifier
            .height(26.dp)
            .widthIn(min = 30.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0x1EFFFFFF))
            .border(1.dp, Color(0x38FFFFFF), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
        )
    }
}

@Composable
private fun SettingsBottomActionBar(
    hint: String,
    isWideScreen: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = RowDividerColor)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.22f))
                .padding(horizontal = if (isWideScreen) 22.dp else 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (isWideScreen) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        KbdBadge("OK / Click")
                        Text(
                            text = "SELECT",
                            color = Color.White.copy(alpha = 0.64f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        KbdBadge("Back / Esc")
                        Text(
                            text = "BACK",
                            color = Color.White.copy(alpha = 0.64f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                        )
                    }
                    Text(
                        text = hint,
                        color = Color.White.copy(alpha = 0.40f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .then(if (isWideScreen) Modifier else Modifier.fillMaxWidth())
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (refreshing) Color.White.copy(alpha = 0.55f) else ActiveSolidWhite)
                    .tvFocusable(shape = RoundedCornerShape(10.dp))
                    .clickable(enabled = !refreshing, onClick = onRefresh)
                    .padding(horizontal = 18.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    tint = ActiveDarkInk,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = if (refreshing) "Refreshing…" else "Refresh channels & guide",
                    color = ActiveDarkInk,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/* --- Section Panes --- */

@Composable
private fun AnimatedSettingsPane(
    section: SnvSettingsSection,
    state: HomeUiState,
    config: PlayerConfig,
    nowMs: Long,
    isWideScreen: Boolean,
    accessUnlocked: Boolean,
    onUnlockWithCode: ((String) -> Boolean)?,
    onLockAccess: (() -> Unit)?,
    onSelectProvider: (String) -> Unit,
    onRequestEditProvider: (PlaylistProvider) -> Unit,
    onRequestDeleteProvider: (PlaylistProvider) -> Unit,
    onOpenAddSource: () -> Unit,
    onRefreshEpgGuide: () -> Unit,
    onSetResizeMode: (VideoResizeMode) -> Unit,
    onSetEngine: (PlayerEngineKind) -> Unit,
    onToggleTheater: (() -> Unit)? = null,
    onToggleMute: (() -> Unit)? = null,
    onHoverHelp: (String, String) -> Unit = { _, _ -> },
    onWatchReminder: (Channel) -> Unit,
    onRemoveReminder: (String) -> Unit,
) {
    val context = LocalContext.current
    val numberFormat = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    val resizeModes = remember {
        listOf(
            VideoResizeMode.FIT to "Fit",
            VideoResizeMode.FILL to "Fill",
            VideoResizeMode.RATIO_16_9 to "16:9",
            VideoResizeMode.RATIO_4_3 to "4:3",
        )
    }

    AnimatedContent(
        targetState = section,
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
        label = "settingsTabTransition",
    ) { activeSection ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = if (isWideScreen) 24.dp else 16.dp,
                    vertical = if (isWideScreen) 20.dp else 14.dp,
                ),
        ) {
            when (activeSection) {
                SnvSettingsSection.DISPLAY -> {
                    ConsoleGroupHeader(
                        title = "Picture & Screen Fit",
                        subtitle = "Match any phone, monitor, or TV aspect ratio cleanly.",
                    )

                    ConsoleSegmentedStrip(
                        options = resizeModes,
                        selected = config.resizeMode,
                        onSelect = { mode ->
                            onSetResizeMode(mode)
                            onHoverHelp(
                                "SCREEN FIT · ${mode.label.uppercase()}",
                                when (mode) {
                                    VideoResizeMode.FIT -> "Keeps the full TV broadcast visible with natural proportions and zero edge cropping."
                                    VideoResizeMode.FILL -> "Expands live video edge-to-edge to fill widescreen phones and notch displays."
                                    VideoResizeMode.RATIO_16_9 -> "Locks standard widescreen broadcast framing for Live TV and HD movies."
                                    VideoResizeMode.RATIO_4_3 -> "Classic broadcast framing ideal for archival or classic channels."
                                },
                            )
                        },
                        onFocused = {
                            onHoverHelp(
                                "SCREEN FIT",
                                "Switch cleanly between Fit, Fill, 16:9, and 4:3 framing on any phone, monitor, or Smart TV.",
                            )
                        },
                    )

                    Spacer(Modifier.height(10.dp))

                    val currentModeIndex = resizeModes.indexOfFirst { it.first == config.resizeMode }.coerceAtLeast(0)
                    ConsoleStepperRow(
                        label = "Aspect Ratio",
                        valueText = config.resizeMode.label,
                        highlighted = true,
                        onStep = { delta ->
                            val nextIdx = (currentModeIndex + delta + resizeModes.size) % resizeModes.size
                            val nextMode = resizeModes[nextIdx].first
                            onSetResizeMode(nextMode)
                            onHoverHelp(
                                "ASPECT RATIO · ${nextMode.label.uppercase()}",
                                "Use Left/Right arrows or tap to cycle screen framing without leaving your current show.",
                            )
                        },
                        onFocused = {
                            onHoverHelp(
                                "ASPECT RATIO",
                                "Use Left/Right arrows or click to cycle Fit, Fill, 16:9, and 4:3 screen framing.",
                            )
                        },
                    )

                    Spacer(Modifier.height(22.dp))

                    ConsoleGroupHeader(
                        title = "Viewing & Sound",
                        subtitle = "Comfort controls optimized for TV, Desktop, and Mobile.",
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (onToggleTheater != null) {
                            ConsoleStepperRow(
                                label = "Screen Layout",
                                valueText = if (state.theaterMode) "Theater" else "Standard",
                                onStep = {
                                    onToggleTheater()
                                    onHoverHelp(
                                        "SCREEN LAYOUT",
                                        "Theater mode hides side channel lists so your live broadcast commands full screen focus.",
                                    )
                                },
                                onFocused = {
                                    onHoverHelp(
                                        "SCREEN LAYOUT",
                                        "Toggle between Standard view (video + side channels) and Theater mode (expanded video stage).",
                                    )
                                },
                            )
                        }

                        if (onToggleMute != null) {
                            ConsoleStepperRow(
                                label = "Live Audio",
                                valueText = if (state.isMuted) "Muted" else "On (${state.soundBoostPercent}%)",
                                onStep = {
                                    onToggleMute()
                                    onHoverHelp(
                                        "LIVE AUDIO",
                                        "Quickly mute or restore stream audio across channel switches without changing system volume.",
                                    )
                                },
                                onFocused = {
                                    onHoverHelp(
                                        "LIVE AUDIO",
                                        "Silence or restore stream audio instantly with Left/Right, OK, or keyboard M.",
                                    )
                                },
                            )
                        }

                        ConsoleStepperRow(
                            label = "Performance Tuning",
                            valueText = "Auto (Zero Lag)",
                            onStep = {
                                onSetEngine(PlayerEngineKind.AUTO)
                                onHoverHelp(
                                    "AUTO PERFORMANCE",
                                    "SNV TV detects your device hardware automatically and picks optimal buffering, frame sync, and decoder fallback.",
                                )
                            },
                            onFocused = {
                                onHoverHelp(
                                    "AUTO PERFORMANCE",
                                    "Hardware decoding, adaptive bitrate, and silent stream recovery run automatically for smooth 60fps viewing.",
                                )
                            },
                        )

                        ConsoleStepperRow(
                            label = "TV Guide Schedule",
                            valueText = if (state.isEpgSyncing) "Syncing…" else "Sync Now",
                            onStep = {
                                if (!state.isEpgSyncing) onRefreshEpgGuide()
                                onHoverHelp(
                                    "TV GUIDE SYNC",
                                    "Downloads fresh now/next show schedules and artwork across Indian HD channels.",
                                )
                            },
                            onFocused = {
                                onHoverHelp(
                                    "TV GUIDE SYNC",
                                    "Keep show timings and upcoming guide cards up to date with one click.",
                                )
                            },
                        )
                    }
                }

                SnvSettingsSection.STATUS -> {
                    val epgProgramCount = remember(state.epgByChannelId) {
                        state.epgByChannelId.values.sumOf { it.size }
                    }
                    val totalProviders = state.providers.size.coerceAtLeast(1)
                    val onlineProvidersCount = state.providers.count { p ->
                        val st = state.providerStatuses[p.id]
                        st?.online == true || (p.id == state.selectedProviderId && state.allChannels.isNotEmpty())
                    }
                    val allOk = onlineProvidersCount > 0 || state.allChannels.isNotEmpty()

                    ConsoleGroupHeader(
                        title = "Live Stream & Guide Health",
                        subtitle = "Real-time overview of loaded channels and TV schedule data.",
                    )

                    SettingsListContainer {
                        SettingsRow(
                            label = "Channels loaded",
                            sub = "From the source you are using",
                            value = {
                                Text(
                                    text = numberFormat.format(state.allChannels.size),
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            },
                        )
                        HorizontalDivider(color = RowDividerColor)
                        SettingsRow(
                            label = "TV guide",
                            sub = "${numberFormat.format(state.epgByChannelId.size)} channels have programme info",
                            value = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = if (state.isEpgSyncing) {
                                            "Syncing…"
                                        } else {
                                            "${numberFormat.format(epgProgramCount)} shows"
                                        },
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.12f))
                                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                            .tvFocusable(shape = CircleShape)
                                            .clickable(enabled = !state.isEpgSyncing, onClick = onRefreshEpgGuide)
                                            .padding(horizontal = 12.dp, vertical = 5.dp),
                                    ) {
                                        Text(
                                            text = if (state.isEpgSyncing) "Syncing…" else "Sync",
                                            color = Color.White,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            },
                        )
                        HorizontalDivider(color = RowDividerColor)
                        SettingsRow(
                            label = "Playlist & EPG session",
                            sub = "Renews by itself, nothing to do",
                            value = {
                                Text(
                                    text = if (state.isSyncing) "Refreshing" else "Active",
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            },
                        )
                        HorizontalDivider(color = RowDividerColor)
                        SettingsRow(
                            label = "Sources working",
                            sub = if (allOk) {
                                "All sources are reachable"
                            } else {
                                "Loading or source unreachable"
                            },
                            value = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    StatusDot(ok = allOk)
                                    Text(
                                        text = "$onlineProvidersCount of $totalProviders",
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            },
                        )
                    }
                }

                SnvSettingsSection.SOURCES -> {
                    SettingsGroupTitle(
                        title = "Channel source",
                        desc = "Choose which server your channel list loads from.",
                        isWideScreen = isWideScreen,
                    )

                    SettingsListContainer {
                        if (state.providers.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = if (state.isSyncing) {
                                        "Loading playlists..."
                                    } else {
                                        "Unable to load playlists. Please check your connection."
                                    },
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            state.providers.forEachIndexed { idx, p ->
                                if (idx > 0) HorizontalDivider(color = RowDividerColor)
                                val selected = p.id == state.selectedProviderId
                                val isManaged = p.isRemoteManaged()
                                val st = state.providerStatuses[p.id]
                                val cachedCount = st?.channelCount ?: 0
                                val effectiveCount = if (selected && state.allChannels.isNotEmpty()) state.allChannels.size else cachedCount
                                val isOnline = st?.online == true || effectiveCount > 0
                                val badge = when (p.type) {
                                    ProviderType.XTREAM_CODES -> "XC"
                                    ProviderType.STALKER_PORTAL -> "MAG"
                                    else -> if (isManaged) "S${idx + 1}" else "M3U"
                                }
                                val subLine = when {
                                    st?.isSyncing == true -> "Checking…"
                                    isOnline && effectiveCount > 0 -> "Online · ${numberFormat.format(effectiveCount)} channels"
                                    st?.online == false -> "Offline"
                                    isManaged -> "Remote playlist"
                                    else -> p.url
                                }
                                SourceRadioRow(
                                    selected = selected,
                                    name = p.name,
                                    badgeTag = badge,
                                    sub = subLine,
                                    ok = isOnline || st?.online == null,
                                    locked = false,
                                    onEdit = if (!isManaged) {
                                        { onRequestEditProvider(p) }
                                    } else {
                                        null
                                    },
                                    onDelete = if (!isManaged) {
                                        { onRequestDeleteProvider(p) }
                                    } else {
                                        null
                                    },
                                    onSelect = { onSelectProvider(p.id) },
                                )
                            }

                            if (state.providers.size > 1) {
                                HorizontalDivider(color = RowDividerColor)
                                SourceRadioRow(
                                    selected = state.selectedProviderId == "all",
                                    name = "All servers",
                                    badgeTag = "ALL",
                                    sub = "Every working server in one channel list",
                                    ok = true,
                                    locked = false,
                                    onDelete = null,
                                    onSelect = { onSelectProvider("all") },
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Switching a source reloads your channels. Your reminders stay saved.",
                        color = Color.White.copy(alpha = 0.44f),
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )

                    Spacer(Modifier.height(14.dp))

                    // Add Custom M3U / Xtream / Stalker Button
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                            .tvFocusable(shape = RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenAddSource),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.90f),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Add M3U / Xtream / Stalker",
                            color = Color.White.copy(alpha = 0.90f),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    if (onUnlockWithCode != null || onLockAccess != null) {
                        Spacer(Modifier.height(22.dp))
                        AccessCodeSection(
                            accessUnlocked = accessUnlocked,
                            isWideScreen = isWideScreen,
                            onUnlockWithCode = onUnlockWithCode,
                            onLockAccess = onLockAccess,
                        )
                    }
                }

                SnvSettingsSection.REMINDERS -> {
                    SettingsGroupTitle(
                        title = "Reminders",
                        desc = if (state.reminders.isNotEmpty()) {
                            "Shows you will be alerted about before they start."
                        } else {
                            "You have not set any reminders yet."
                        },
                        isWideScreen = isWideScreen,
                    )

                    if (state.reminders.isEmpty()) {
                        Surface(
                            color = SunkCardBg,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, CardBorderColor),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 38.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Notifications,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.30f),
                                    modifier = Modifier.size(24.dp),
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = "Nothing scheduled",
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Open the TV guide, pick a show that has not started, and tap Remind me.",
                                    color = Color.White.copy(alpha = 0.48f),
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.widthIn(max = 300.dp),
                                )
                            }
                        }
                    } else {
                        SettingsListContainer {
                            state.reminders.forEachIndexed { idx, r ->
                                if (idx > 0) HorizontalDivider(color = RowDividerColor)
                                val ch = state.allChannels.firstOrNull { it.id == r.channelId }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 64.dp)
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                ) {
                                    ChannelLogoImage(
                                        logoUrl = r.channelLogo,
                                        channelName = r.channelName,
                                        shape = RoundedCornerShape(9.dp),
                                        backgroundColor = SnvColors.LogoPlateLight,
                                        padding = 3.dp,
                                        modifier = Modifier.size(38.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = r.title,
                                            color = Color.White.copy(alpha = 0.90f),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "${r.channelName} · ${formatTimeIST(r.startMs)} · ${formatStartsIn(r.startMs, nowMs)}",
                                            color = Color.White.copy(alpha = 0.48f),
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (ch != null) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                                .tvFocusable(shape = CircleShape)
                                                .clickable { onWatchReminder(ch) },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.PlayArrow,
                                                contentDescription = "Watch ${r.channelName} now",
                                                tint = Color.White.copy(alpha = 0.88f),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .tvFocusable(shape = CircleShape)
                                            .clickable { onRemoveReminder(r.id) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Remove reminder for ${r.title}",
                                            tint = Color.White.copy(alpha = 0.45f),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                SnvSettingsSection.SHORTCUTS -> {
                    SettingsGroupTitle(
                        title = "Remote & Keyboard Controls",
                        desc = "Complete guide for Smart TV, Fire TV Stick, Android TV remote, and PC keyboard.",
                        isWideScreen = isWideScreen,
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        CONTROL_SHOWCASE_GROUPS.forEach { group ->
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = group.title.uppercase(),
                                        color = SnvColors.AccentCyan,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp,
                                    )
                                    Text(
                                        text = group.desc,
                                        color = Color.White.copy(alpha = 0.50f),
                                        fontSize = 12.5.sp,
                                    )
                                }
                                SettingsListContainer {
                                    group.items.forEachIndexed { idx, entry ->
                                        if (idx > 0) HorizontalDivider(color = RowDividerColor)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 58.dp)
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = entry.label,
                                                    color = Color.White.copy(alpha = 0.94f),
                                                    fontSize = 14.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = entry.detail,
                                                    color = Color.White.copy(alpha = 0.52f),
                                                    fontSize = 12.sp,
                                                    lineHeight = 16.sp,
                                                )
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                entry.keys.forEach { keyLabel ->
                                                    KbdBadge(label = keyLabel)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                SnvSettingsSection.DISCLAIMER -> {
                    SettingsGroupTitle(
                        title = "Disclaimer & DMCA Policy",
                        desc = "Information about stream sources and copyright inquiries.",
                        isWideScreen = isWideScreen,
                    )

                    Surface(
                        color = SunkCardBg,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, CardBorderColor),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(if (isWideScreen) 20.dp else 16.dp),
                        ) {
                            val disclaimerText = buildAnnotatedString {
                                append("SNV-TV is an open-source media player. We do not host or stream any media files. All streams are fetched from publicly available internet sources (like ")
                                withStyle(
                                    SpanStyle(
                                        color = Color.White,
                                        fontWeight = FontWeight.Medium,
                                        textDecoration = TextDecoration.Underline,
                                    ),
                                ) {
                                    append("iptv-org on GitHub")
                                }
                                append("). If you are a copyright owner and want a channel removed, contact us.")
                            }

                            Text(
                                text = disclaimerText,
                                color = Color.White.copy(alpha = 0.82f),
                                fontSize = 14.5.sp,
                                lineHeight = 22.sp,
                                modifier = Modifier.clickable {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/iptv-org/iptv")),
                                        )
                                    }
                                },
                            )

                            Spacer(Modifier.height(16.dp))
                            HorizontalDivider(color = Color.White.copy(alpha = 0.07f))
                            Spacer(Modifier.height(16.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.06f))
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                                    .tvFocusable(shape = RoundedCornerShape(12.dp))
                                    .clickable {
                                        runCatching {
                                            context.startActivity(
                                                Intent(
                                                    Intent.ACTION_SENDTO,
                                                    Uri.parse("mailto:diaryteam.official@gmail.com?subject=SNV-TV%20DMCA%20%2F%20Channel%20Removal%20Request"),
                                                ),
                                            )
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MailOutline,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.90f),
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "diaryteam.official@gmail.com",
                                    color = Color.White.copy(alpha = 0.90f),
                                    fontSize = 13.5.sp,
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

@Composable
private fun SourceRadioRow(
    selected: Boolean,
    name: String,
    sub: String,
    ok: Boolean,
    locked: Boolean,
    badgeTag: String? = null,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onSelect: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        selected -> ActiveSolidWhite.copy(alpha = 0.94f)
        focused -> Color.White.copy(alpha = 0.10f)
        else -> Color.Transparent
    }
    val titleColor = if (selected) ActiveDarkInk else Color.White.copy(alpha = 0.92f)
    val subColor = if (selected) ActiveDarkInk.copy(alpha = 0.68f) else Color.White.copy(alpha = 0.50f)
    val badgeBg = if (selected) ActiveDarkInk.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.10f)
    val badgeInk = if (selected) ActiveDarkInk else Color.White.copy(alpha = 0.72f)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .background(bg)
            .alpha(if (locked) 0.65f else 1f)
            .onFocusChanged { focused = it.isFocused }
            .tvFocusable()
            .clickable(role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 16.dp, vertical = 11.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = name,
                    color = titleColor,
                    fontSize = 14.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!badgeTag.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(badgeBg)
                            .padding(horizontal = 6.dp, vertical = 1.5.dp),
                    ) {
                        Text(
                            text = badgeTag,
                            color = badgeInk,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (locked) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = subColor,
                        modifier = Modifier.size(12.dp),
                    )
                } else {
                    StatusDot(ok = ok)
                }
                Text(
                    text = sub,
                    color = subColor,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (onEdit != null) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (selected) ActiveDarkInk.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.06f))
                    .tvFocusable(shape = CircleShape)
                    .clickable(onClick = onEdit),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "Edit $name",
                    tint = subColor,
                    modifier = Modifier.size(15.dp),
                )
            }
        }

        if (onDelete != null) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (selected) ActiveDarkInk.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.06f))
                    .tvFocusable(shape = CircleShape)
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete source",
                    tint = subColor,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Box(
            modifier = Modifier.size(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (locked) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Locked",
                    tint = subColor,
                    modifier = Modifier.size(16.dp),
                )
            } else if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Selected",
                    tint = ActiveDarkInk,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun AccessCodeSection(
    accessUnlocked: Boolean,
    isWideScreen: Boolean,
    onUnlockWithCode: ((String) -> Boolean)?,
    onLockAccess: (() -> Unit)?,
) {
    var codeInput by remember { mutableStateOf("") }
    var codeError by remember { mutableStateOf(false) }

    SettingsGroupTitle(
        title = "Access Code",
        desc = if (accessUnlocked) {
            "Premium sources are unlocked on this device."
        } else {
            "Enter access code to unlock premium sources."
        },
        isWideScreen = isWideScreen,
    )

    if (accessUnlocked) {
        Surface(
            color = SunkCardBg,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, CardBorderColor),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatusDot(ok = true)
                    Text(
                        text = "All servers active",
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                if (onLockAccess != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                            .tvFocusable(shape = RoundedCornerShape(12.dp))
                            .clickable(onClick = onLockAccess)
                            .padding(horizontal = 14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Lock",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    } else if (onUnlockWithCode != null) {
        val submitCode = {
            if (codeInput.isNotBlank()) {
                val ok = onUnlockWithCode(codeInput)
                if (ok) {
                    codeInput = ""
                    codeError = false
                } else {
                    codeError = true
                }
            }
        }

        Surface(
            color = SunkCardBg,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, CardBorderColor),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.04f))
                            .border(
                                1.dp,
                                if (codeError) StatusBad.copy(alpha = 0.80f) else Color.White.copy(alpha = 0.12f),
                                RoundedCornerShape(12.dp),
                            )
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        BasicTextField(
                            value = codeInput,
                            onValueChange = {
                                codeInput = it
                                if (codeError) codeError = false
                            },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = { submitCode() }),
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                            cursorBrush = SolidColor(Color.White),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (codeInput.isEmpty()) {
                                    Text(
                                        text = "Enter access code",
                                        color = Color.White.copy(alpha = 0.35f),
                                        fontSize = 14.sp,
                                    )
                                }
                                inner()
                            },
                        )
                    }

                    Box(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (codeInput.isNotBlank()) Color.White else Color.White.copy(alpha = 0.45f),
                            )
                            .tvFocusable(shape = RoundedCornerShape(12.dp))
                            .clickable(enabled = codeInput.isNotBlank(), onClick = submitCode)
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Unlock",
                            color = SnvColors.ActivePillText,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                if (codeError) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Incorrect code",
                        color = StatusBad,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
fun SnvAddSourceModal(
    onAddM3u: (name: String, url: String, epgUrl: String?) -> Unit,
    onAddXtream: (name: String, serverUrl: String, user: String, pass: String) -> Unit,
    onAddStalker: (name: String, portalUrl: String, mac: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by remember { mutableIntStateOf(0) } // 0=M3U, 1=Xtream, 2=Stalker
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var epg by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var mac by remember { mutableStateOf("") }

    val firstTabRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(50L)
        runCatching { firstTabRequester.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BackHandler { onDismiss() }
        val windowProvider = androidx.compose.ui.platform.LocalView.current.parent as? DialogWindowProvider
        SideEffect {
            val win = windowProvider?.window ?: return@SideEffect
            runCatching {
                WindowCompat.setDecorFitsSystemWindows(win, false)
                WindowCompat.getInsetsController(win, win.decorView).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .systemBarsPadding()
                .imePadding()
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.Back)) {
                        onDismiss()
                        true
                    } else {
                        false
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
        Surface(
            color = PanelGlassBg,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, PanelBorderColor),
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Add playlist source",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, PanelBorderColor, CircleShape)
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

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("M3U URL", "Xtream", "Stalker").forEachIndexed { idx, label ->
                        val active = mode == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) Color.White else Color.White.copy(alpha = 0.06f))
                                .then(if (idx == 0) Modifier.focusRequester(firstTabRequester) else Modifier)
                                .tvFocusable(shape = RoundedCornerShape(10.dp))
                                .clickable { mode = idx },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                color = if (active) SnvColors.ActivePillText else Color.White.copy(alpha = 0.85f),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color.White.copy(alpha = 0.65f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                    focusedLabelColor = Color.White.copy(alpha = 0.80f),
                    unfocusedLabelColor = Color.White.copy(alpha = 0.48f),
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Source name") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(if (mode == 2) "Portal URL" else "Server / M3U URL") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                when (mode) {
                    0 -> {
                        OutlinedTextField(
                            value = epg,
                            onValueChange = { epg = it },
                            label = { Text("Optional XMLTV EPG URL") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    1 -> {
                        OutlinedTextField(
                            value = user,
                            onValueChange = { user = it },
                            label = { Text("Username") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = pass,
                            onValueChange = { pass = it },
                            label = { Text("Password") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    else -> {
                        OutlinedTextField(
                            value = mac,
                            onValueChange = { mac = it },
                            label = { Text("MAC address (optional)") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Box(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (url.isNotBlank()) Color.White else Color.White.copy(alpha = 0.45f))
                            .tvFocusable(shape = RoundedCornerShape(12.dp))
                            .clickable(enabled = url.isNotBlank()) {
                                val safeName = name.ifBlank { "Custom Source" }
                                when (mode) {
                                    0 -> onAddM3u(safeName, url.trim(), epg.trim().ifEmpty { null })
                                    1 -> onAddXtream(safeName, url.trim(), user.trim(), pass.trim())
                                    else -> onAddStalker(safeName, url.trim(), mac.trim().ifEmpty { null })
                                }
                            }
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Save & Load",
                            color = SnvColors.ActivePillText,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
fun SnvEditSourceModal(
    provider: PlaylistProvider,
    onSave: (
        name: String,
        url: String?,
        epgUrl: String?,
        username: String?,
        password: String?,
        macAddress: String?,
    ) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    if (provider.isRemoteManaged()) {
        LaunchedEffect(provider.id) { onDismiss() }
        return
    }

    var name by remember(provider.id) { mutableStateOf(provider.name) }
    var url by remember(provider.id) { mutableStateOf(provider.url) }
    var epg by remember(provider.id) { mutableStateOf(provider.epgUrl.orEmpty()) }
    var user by remember(provider.id) { mutableStateOf(provider.username.orEmpty()) }
    var pass by remember(provider.id) { mutableStateOf(provider.password.orEmpty()) }
    var mac by remember(provider.id) { mutableStateOf(provider.macAddress.orEmpty()) }
    var confirmDelete by remember(provider.id) { mutableStateOf(false) }

    val nameRequester = remember { FocusRequester() }
    LaunchedEffect(provider.id) {
        delay(50L)
        runCatching { nameRequester.requestFocus() }
    }

    val typeBadge = when (provider.type) {
        ProviderType.XTREAM_CODES -> "XTREAM"
        ProviderType.STALKER_PORTAL -> "STALKER"
        ProviderType.M3U_TEXT -> "LOCAL"
        ProviderType.M3U_URL -> "M3U"
    }
    val canSave = name.isNotBlank() &&
        (provider.type == ProviderType.M3U_TEXT || url.isNotBlank()) &&
        (provider.type != ProviderType.XTREAM_CODES || user.isNotBlank())

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BackHandler { onDismiss() }
        val windowProvider = androidx.compose.ui.platform.LocalView.current.parent as? DialogWindowProvider
        SideEffect {
            val win = windowProvider?.window ?: return@SideEffect
            runCatching {
                WindowCompat.setDecorFitsSystemWindows(win, false)
                WindowCompat.getInsetsController(win, win.decorView).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .systemBarsPadding()
                .imePadding()
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.Back)) {
                        onDismiss()
                        true
                    } else {
                        false
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = PanelGlassBg,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, PanelBorderColor),
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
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
                                text = "Edit custom playlist",
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = typeBadge,
                                    color = SnvColors.AccentCyan,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, PanelBorderColor, CircleShape)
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

                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color.White.copy(alpha = 0.65f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                        focusedLabelColor = Color.White.copy(alpha = 0.80f),
                        unfocusedLabelColor = Color.White.copy(alpha = 0.48f),
                    )

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Server name") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(nameRequester),
                    )

                    when (provider.type) {
                        ProviderType.M3U_URL -> {
                            OutlinedTextField(
                                value = url,
                                onValueChange = { url = it },
                                label = { Text("Server / M3U URL") },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = epg,
                                onValueChange = { epg = it },
                                label = { Text("Optional XMLTV EPG URL") },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        ProviderType.XTREAM_CODES -> {
                            OutlinedTextField(
                                value = url,
                                onValueChange = { url = it },
                                label = { Text("Server URL") },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = user,
                                onValueChange = { user = it },
                                label = { Text("Username") },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = pass,
                                onValueChange = { pass = it },
                                label = { Text("Password") },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        ProviderType.STALKER_PORTAL -> {
                            OutlinedTextField(
                                value = url,
                                onValueChange = { url = it },
                                label = { Text("Portal URL") },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = mac,
                                onValueChange = { mac = it },
                                label = { Text("MAC address (optional)") },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        ProviderType.M3U_TEXT -> {
                            Text(
                                text = "Local imported playlist. Rename the server above or remove it below.",
                                color = Color.White.copy(alpha = 0.56f),
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onDelete != null) {
                            Box(
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (confirmDelete) Color(0xFFDC2626) else Color(0x24F43F5E),
                                    )
                                    .border(
                                        1.dp,
                                        if (confirmDelete) Color(0xFFEF4444) else Color(0x52F43F5E),
                                        RoundedCornerShape(12.dp),
                                    )
                                    .tvFocusable(shape = RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (confirmDelete) {
                                            onDelete()
                                        } else {
                                            confirmDelete = true
                                        }
                                    }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (confirmDelete) "Confirm Delete" else "Delete",
                                    color = if (confirmDelete) Color.White else Color(0xFFFCA5A5),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .tvFocusable(shape = RoundedCornerShape(12.dp))
                                    .clickable(onClick = onDismiss)
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Cancel",
                                    color = Color.White.copy(alpha = 0.84f),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (canSave) Color.White else Color.White.copy(alpha = 0.42f))
                                    .tvFocusable(shape = RoundedCornerShape(12.dp))
                                    .clickable(enabled = canSave) {
                                        onSave(
                                            name.trim(),
                                            if (provider.type == ProviderType.M3U_TEXT) null else url.trim(),
                                            if (provider.type == ProviderType.M3U_URL) epg.trim() else null,
                                            if (provider.type == ProviderType.XTREAM_CODES) user.trim() else null,
                                            if (provider.type == ProviderType.XTREAM_CODES) pass.trim() else null,
                                            if (provider.type == ProviderType.STALKER_PORTAL) mac.trim() else null,
                                        )
                                    }
                                    .padding(horizontal = 18.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Save",
                                    color = SnvColors.ActivePillText,
                                    fontSize = 13.5.sp,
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

@Composable
fun SnvDeleteSourceConfirmDialog(
    providerName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cancelRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(40L)
        runCatching { cancelRequester.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BackHandler { onDismiss() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.58f))
                .systemBarsPadding()
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.Back)) {
                        onDismiss()
                        true
                    } else {
                        false
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = PanelGlassBg,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, PanelBorderColor),
                modifier = Modifier
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Delete custom playlist?",
                        color = Color.White,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "\"$providerName\" and its channels will be removed. Default servers are not affected.",
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    ) {
                        Box(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .focusRequester(cancelRequester)
                                .tvFocusable(shape = RoundedCornerShape(10.dp))
                                .clickable(onClick = onDismiss)
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Cancel",
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFDC2626))
                                .tvFocusable(shape = RoundedCornerShape(10.dp))
                                .clickable(onClick = onConfirm)
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Delete",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}