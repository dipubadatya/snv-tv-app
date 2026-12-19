package com.snv.ottplayer.presentation.components

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.KeyEvent
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.snv.ottplayer.BuildConfig
import com.snv.ottplayer.data.remote.AppUpdateInfo
import com.snv.ottplayer.data.remote.OtaDownloadState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private object EditorialUpdatePalette {
    val CardSurface = Color(0xFF161618)
    val CardBorder = Color(0xFF28282C)
    val ArtBase = Color(0xFF0A0A0C)
    val ArtBorder = Color(0xFF242428)
    val InnerSurface = Color(0xFF111113)
    val IconCircleBg = Color(0xFF232327)
    val IconCircleBorder = Color(0xFF323238)

    val SnvBrandAccent = Color(0xFFE50914)      // Netflix-grade editorial cinema red
    val SnvMagentaWarm = Color(0xFFD6005C)      // SNV TV warm broadcast rose

    val TextPrimary = Color(0xFFFAFAFA)
    val TextSecondary = Color(0xFF9E9EA8)
    val TextMuted = Color(0xFF74747E)

    val PrimaryBtnBg = Color(0xFFFFFFFF)        // Clean stark white CTA
    val PrimaryBtnHover = Color(0xFFEBEBEE)
    val PrimaryBtnInk = Color(0xFF101012)

    val SecondaryBtnBg = Color(0xFF232327)      // Matte charcoal secondary CTA
    val SecondaryBtnHover = Color(0xFF2D2D32)
    val SecondaryBtnBorder = Color(0xFF34343B)

    val ErrorTintBg = Color(0xFF211417)
    val ErrorTintBorder = Color(0xFF542830)
    val ErrorText = Color(0xFFFCA5A5)

    val SuccessTintBg = Color(0xFF121D18)
    val SuccessTintBorder = Color(0xFF234D3A)
    val SuccessInk = Color(0xFF34D399)
}

private data class ReleaseHighlight(
    val icon: ImageVector,
    val title: String,
    val detail: String?,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun OtaUpdateDialog(
    updateInfo: AppUpdateInfo,
    downloadState: OtaDownloadState,
    isTv: Boolean = isTelevision(LocalContext.current),
    onUpdateNow: () -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onResumePermissionCheck: () -> Unit,
    onDismissForSession: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val notesScrollState = rememberScrollState()
    val bodyScrollState = rememberScrollState()

    val primaryRequester = remember { FocusRequester() }
    val secondaryRequester = remember { FocusRequester() }
    val notesRequester = remember { FocusRequester() }
    val downloadFocusTrapRequester = remember { FocusRequester() }
    var notesFocused by remember { mutableStateOf(false) }

    val isDownloading = downloadState is OtaDownloadState.Downloading
    val isError = downloadState is OtaDownloadState.Error
    val needsPermission = downloadState is OtaDownloadState.NeedsInstallPermission
    val isInstalling = downloadState is OtaDownloadState.Installing

    // Back / outside dismiss forbidden when forceUpdate is enabled or download is actively streaming
    val canDismiss = !updateInfo.forceUpdate && !isDownloading

    val highlights = remember(updateInfo.notes) {
        parseReleaseHighlights(updateInfo.notes)
    }

    LaunchedEffect(updateInfo.latestVersionCode, isDownloading, isError, needsPermission, isInstalling) {
        delay(50L)
        if (isDownloading) {
            runCatching { downloadFocusTrapRequester.requestFocus() }
        } else {
            runCatching { primaryRequester.requestFocus() }
        }
    }

    DisposableEffect(lifecycleOwner, needsPermission) {
        if (!needsPermission) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    onResumePermissionCheck()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
    }

    Dialog(
        onDismissRequest = {
            if (canDismiss) onDismissForSession()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = canDismiss,
            dismissOnClickOutside = canDismiss,
        ),
    ) {
        BackHandler(enabled = true) {
            if (canDismiss) {
                onDismissForSession()
            }
        }

        val windowProvider = LocalView.current.parent as? DialogWindowProvider
        SideEffect {
            val win = windowProvider?.window ?: return@SideEffect
            runCatching {
                win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                win.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                WindowCompat.setDecorFitsSystemWindows(win, false)
                WindowCompat.getInsetsController(win, win.decorView).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(WindowInsetsCompat.Type.navigationBars())
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    win.isNavigationBarContrastEnforced = false
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.78f))
                .systemBarsPadding()
                .displayCutoutPadding()
                .onPreviewKeyEvent { ev ->
                    val native = ev.nativeKeyEvent
                    if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                    when (native.keyCode) {
                        KeyEvent.KEYCODE_BACK,
                        KeyEvent.KEYCODE_ESCAPE,
                            -> {
                            if (canDismiss) onDismissForSession()
                            true
                        }
                        else -> false
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = canDismiss,
                    onClick = { if (canDismiss) onDismissForSession() },
                )
                .padding(horizontal = if (isTv) 32.dp else 16.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            val useSplitLayout = isTv || maxWidth >= 600.dp
            val isCompactH = !isTv && maxHeight < 460.dp
            val isNarrowW = !useSplitLayout && maxWidth < 400.dp

            val cardMaxW = when {
                isTv -> maxWidth.coerceAtMost(760.dp)
                useSplitLayout -> maxWidth.coerceAtMost(660.dp)
                else -> maxWidth.coerceAtMost(440.dp)
            }
            val cardMinW = if (isTv && maxWidth >= 600.dp) 600.dp else 268.dp
            val cardMaxH = maxHeight.coerceAtLeast(220.dp)

            val titleFont = if (isTv) 25.sp else if (isCompactH) 18.sp else 21.sp
            val subFont = if (isTv) 18.sp else 14.sp
            val bodyFont = if (isTv) 18.sp else 13.5.sp
            val bodyLine = if (isTv) 25.sp else 19.sp

            Surface(
                color = EditorialUpdatePalette.CardSurface,
                shape = RoundedCornerShape(if (isTv) 24.dp else 20.dp),
                border = BorderStroke(1.dp, EditorialUpdatePalette.CardBorder),
                shadowElevation = 28.dp,
                modifier = Modifier
                    .widthIn(min = cardMinW, max = cardMaxW)
                    .fillMaxWidth()
                    .heightIn(max = cardMaxH)
                    .focusGroup()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                val contentColumn: @Composable (Modifier) -> Unit = { colMod ->
                    Column(
                        modifier = colMod.padding(
                            start = if (isTv) 28.dp else if (useSplitLayout) 24.dp else 20.dp,
                            end = if (isTv) 28.dp else if (useSplitLayout) 24.dp else 20.dp,
                            top = if (isTv) 26.dp else if (useSplitLayout) 24.dp else 18.dp,
                            bottom = if (isTv) 24.dp else if (useSplitLayout) 22.dp else 18.dp,
                        ),
                    ) {
                        // Header row: Clean Title + subtle version chip
                        Text(
                            text = updateInfo.title,
                            style = MaterialTheme.typography.titleLarge.copy(
                                color = EditorialUpdatePalette.TextPrimary,
                                fontSize = titleFont,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Spacer(Modifier.height(if (isTv) 6.dp else 4.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = when {
                                    isDownloading -> "Installing in-app update"
                                    isError -> "Connection interrupted"
                                    isInstalling -> "Finishing setup"
                                    else -> "Here is what's new:"
                                },
                                color = EditorialUpdatePalette.TextSecondary,
                                fontSize = subFont,
                            )

                            if (!useSplitLayout || updateInfo.forceUpdate) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(
                                            if (updateInfo.forceUpdate) Color(0x28F59E0B)
                                            else EditorialUpdatePalette.IconCircleBg,
                                        )
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = if (updateInfo.forceUpdate) "Required" else "v${updateInfo.latestVersionCode}",
                                        color = if (updateInfo.forceUpdate) Color(0xFFFBBF24) else EditorialUpdatePalette.TextSecondary,
                                        fontSize = if (isTv) 12.sp else 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(if (isTv) 20.dp else if (isCompactH) 12.dp else 16.dp))

                        // Center body across all 4 states
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                        ) {
                            when (downloadState) {
                                is OtaDownloadState.Downloading -> {
                                    val indeterminate = downloadState.progress < 0f || downloadState.totalBytes <= 0L
                                    val animatedFraction by animateFloatAsState(
                                        targetValue = downloadState.progress.coerceIn(0f, 1f),
                                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                        label = "otaProgressBar",
                                    )

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(downloadFocusTrapRequester)
                                            .focusProperties {
                                                left = FocusRequester.Cancel
                                                right = FocusRequester.Cancel
                                                up = FocusRequester.Cancel
                                                down = FocusRequester.Cancel
                                            }
                                            .onPreviewKeyEvent { ev ->
                                                val code = ev.nativeKeyEvent.keyCode
                                                code == KeyEvent.KEYCODE_DPAD_LEFT ||
                                                    code == KeyEvent.KEYCODE_DPAD_RIGHT ||
                                                    code == KeyEvent.KEYCODE_DPAD_UP ||
                                                    code == KeyEvent.KEYCODE_DPAD_DOWN
                                            }
                                            .focusable()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(EditorialUpdatePalette.InnerSurface)
                                            .border(1.dp, EditorialUpdatePalette.CardBorder, RoundedCornerShape(14.dp))
                                            .padding(horizontal = if (isTv) 20.dp else 16.dp, vertical = if (isTv) 20.dp else 16.dp),
                                    ) {
                                        Text(
                                            text = "${downloadState.percentage}% • ${downloadState.statusText}",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = EditorialUpdatePalette.TextPrimary,
                                                fontSize = bodyFont,
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum",
                                            ),
                                        )

                                        Spacer(Modifier.height(if (isTv) 16.dp else 12.dp))

                                        if (!indeterminate) {
                                            LinearProgressIndicator(
                                                progress = { animatedFraction },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(if (isTv) 9.dp else 6.dp)
                                                    .clip(CircleShape),
                                                color = EditorialUpdatePalette.PrimaryBtnBg,
                                                trackColor = Color.White.copy(alpha = 0.14f),
                                                strokeCap = StrokeCap.Round,
                                            )
                                        } else {
                                            LinearProgressIndicator(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(if (isTv) 9.dp else 6.dp)
                                                    .clip(CircleShape),
                                                color = EditorialUpdatePalette.PrimaryBtnBg,
                                                trackColor = Color.White.copy(alpha = 0.14f),
                                                strokeCap = StrokeCap.Round,
                                            )
                                        }

                                        Spacer(Modifier.height(if (isTv) 12.dp else 10.dp))

                                        Text(
                                            text = "Keep SNV TV open. The installer will start automatically once ready.",
                                            color = EditorialUpdatePalette.TextMuted,
                                            fontSize = if (isTv) 15.sp else 12.sp,
                                            lineHeight = if (isTv) 21.sp else 17.sp,
                                        )
                                    }
                                }

                                is OtaDownloadState.NeedsInstallPermission -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .verticalScroll(bodyScrollState)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(EditorialUpdatePalette.InnerSurface)
                                            .border(1.dp, EditorialUpdatePalette.IconCircleBorder, RoundedCornerShape(14.dp))
                                            .padding(horizontal = if (isTv) 18.dp else 15.dp, vertical = if (isTv) 18.dp else 15.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Security,
                                                contentDescription = null,
                                                tint = EditorialUpdatePalette.TextPrimary,
                                                modifier = Modifier.size(if (isTv) 22.dp else 18.dp),
                                            )
                                            Text(
                                                text = "Allow app installs",
                                                color = EditorialUpdatePalette.TextPrimary,
                                                fontSize = bodyFont,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                        Text(
                                            text = "Enable unknown app installs for SNV TV in Settings, then return to complete the update automatically.",
                                            color = EditorialUpdatePalette.TextSecondary,
                                            fontSize = if (isTv) 16.sp else 13.sp,
                                            lineHeight = bodyLine,
                                        )
                                    }
                                }

                                is OtaDownloadState.Installing -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .verticalScroll(bodyScrollState)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(EditorialUpdatePalette.SuccessTintBg)
                                            .border(1.dp, EditorialUpdatePalette.SuccessTintBorder, RoundedCornerShape(14.dp))
                                            .padding(horizontal = if (isTv) 18.dp else 15.dp, vertical = if (isTv) 18.dp else 15.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Download,
                                                contentDescription = null,
                                                tint = EditorialUpdatePalette.SuccessInk,
                                                modifier = Modifier.size(if (isTv) 22.dp else 18.dp),
                                            )
                                            Text(
                                                text = "Opening installer...",
                                                color = EditorialUpdatePalette.SuccessInk,
                                                fontSize = bodyFont,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                        Text(
                                            text = "Confirm the Android prompt to finish updating. Your playlists, favorites, and settings stay saved.",
                                            color = EditorialUpdatePalette.TextSecondary,
                                            fontSize = if (isTv) 16.sp else 13.sp,
                                            lineHeight = bodyLine,
                                        )
                                    }
                                }

                                is OtaDownloadState.Error -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .verticalScroll(bodyScrollState)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(EditorialUpdatePalette.ErrorTintBg)
                                            .border(1.dp, EditorialUpdatePalette.ErrorTintBorder, RoundedCornerShape(14.dp))
                                            .padding(horizontal = if (isTv) 18.dp else 15.dp, vertical = if (isTv) 18.dp else 15.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.ErrorOutline,
                                                contentDescription = null,
                                                tint = EditorialUpdatePalette.ErrorText,
                                                modifier = Modifier.size(if (isTv) 22.dp else 18.dp),
                                            )
                                            Text(
                                                text = downloadState.message,
                                                color = EditorialUpdatePalette.ErrorText,
                                                fontSize = bodyFont,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                        Text(
                                            text = "Please verify your network connection and select Retry.",
                                            color = EditorialUpdatePalette.TextSecondary,
                                            fontSize = if (isTv) 16.sp else 13.sp,
                                            lineHeight = bodyLine,
                                        )
                                    }
                                }

                                OtaDownloadState.Idle -> {
                                    val canScrollNotes = notesScrollState.maxValue > 0
                                    val notesMaxH = if (isTv) 240.dp else if (isCompactH) 130.dp else 210.dp
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = notesMaxH)
                                            .then(
                                                if (canScrollNotes) {
                                                    Modifier
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .border(
                                                            width = if (notesFocused && isTv) 1.5.dp else 0.dp,
                                                            color = if (notesFocused && isTv) Color.White.copy(alpha = 0.45f) else Color.Transparent,
                                                            shape = RoundedCornerShape(12.dp),
                                                        )
                                                        .focusRequester(notesRequester)
                                                        .focusProperties {
                                                            left = FocusRequester.Cancel
                                                            right = FocusRequester.Cancel
                                                            up = FocusRequester.Cancel
                                                            down = primaryRequester
                                                        }
                                                        .onFocusChanged { notesFocused = it.isFocused }
                                                        .onPreviewKeyEvent { ev ->
                                                            val native = ev.nativeKeyEvent
                                                            if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                                                            when (native.keyCode) {
                                                                KeyEvent.KEYCODE_DPAD_UP -> {
                                                                    coroutineScope.launch {
                                                                        notesScrollState.animateScrollBy(-84f)
                                                                    }
                                                                    true
                                                                }
                                                                KeyEvent.KEYCODE_DPAD_DOWN -> {
                                                                    if (notesScrollState.value < notesScrollState.maxValue) {
                                                                        coroutineScope.launch {
                                                                            notesScrollState.animateScrollBy(84f)
                                                                        }
                                                                    } else {
                                                                        runCatching { primaryRequester.requestFocus() }
                                                                    }
                                                                    true
                                                                }
                                                                else -> false
                                                            }
                                                        }
                                                        .focusable()
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .verticalScroll(notesScrollState),
                                        verticalArrangement = Arrangement.spacedBy(if (isTv) 16.dp else 13.dp),
                                    ) {
                                        highlights.forEach { item ->
                                            ReleaseHighlightRow(
                                                highlight = item,
                                                isTv = isTv,
                                                titleFont = bodyFont,
                                                detailFont = if (isTv) 15.5.sp else 12.5.sp,
                                                detailLine = if (isTv) 21.sp else 18.sp,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Pinned action footer (replaced cleanly during Downloading state)
                        if (!isDownloading) {
                            Spacer(Modifier.height(if (isTv) 26.dp else if (isCompactH) 14.dp else 22.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(if (isTv) 12.dp else 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val upTarget = if (notesScrollState.maxValue > 0 && downloadState is OtaDownloadState.Idle) {
                                    notesRequester
                                } else {
                                    null
                                }

                                if (canDismiss) {
                                    EditorialSecondaryButton(
                                        label = "Later",
                                        isTv = isTv,
                                        requester = secondaryRequester,
                                        rightRequester = primaryRequester,
                                        upRequester = upTarget,
                                        modifier = Modifier.weight(1f),
                                        onClick = onDismissForSession,
                                    )
                                }

                                val primaryLabel = when {
                                    isError -> "Retry"
                                    needsPermission -> "Open Settings"
                                    isInstalling -> "Install Now"
                                    else -> "Update Now"
                                }
                                val primaryAction: () -> Unit = when {
                                    isError -> onRetry
                                    needsPermission -> onOpenSettings
                                    isInstalling -> onResumePermissionCheck
                                    else -> onUpdateNow
                                }
                                EditorialPrimaryButton(
                                    label = primaryLabel,
                                    isTv = isTv,
                                    requester = primaryRequester,
                                    leftRequester = if (canDismiss) secondaryRequester else null,
                                    upRequester = upTarget,
                                    modifier = Modifier.weight(if (canDismiss && !isNarrowW) 1.15f else 1f),
                                    onClick = primaryAction,
                                )
                            }
                        }
                    }
                }

                if (useSplitLayout) {
                    // Wide / TV / Tablet / Desktop: True Editorial 2-Column Split Layout
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(if (isTv) 14.dp else 12.dp),
                    ) {
                        EditorialBrandPanel(
                            installedVersion = BuildConfig.VERSION_CODE,
                            latestVersion = updateInfo.latestVersionCode,
                            isDownloading = isDownloading,
                            downloadPercent = if (downloadState is OtaDownloadState.Downloading) downloadState.percentage else -1,
                            isTv = isTv,
                            modifier = Modifier
                                .weight(0.38f)
                                .fillMaxHeight()
                                .heightIn(min = if (isTv) 320.dp else 270.dp),
                        )

                        contentColumn(
                            Modifier.weight(0.62f),
                        )
                    }
                } else {
                    // Mobile Portrait: Compact Editorial Studio Header + Release Highlights + Bottom CTAs
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                    ) {
                        EditorialBrandBanner(
                            installedVersion = BuildConfig.VERSION_CODE,
                            latestVersion = updateInfo.latestVersionCode,
                            isDownloading = isDownloading,
                            downloadPercent = if (downloadState is OtaDownloadState.Downloading) downloadState.percentage else -1,
                        )
                        contentColumn(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorialBrandPanel(
    installedVersion: Int,
    latestVersion: Int,
    isDownloading: Boolean,
    downloadPercent: Int,
    isTv: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(if (isTv) 16.dp else 14.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(EditorialUpdatePalette.ArtBase)
            .border(1.dp, EditorialUpdatePalette.ArtBorder, shape),
    ) {
        StudioWaveArtworkCanvas(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isTv) 22.dp else 18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    text = "SNV",
                    color = EditorialUpdatePalette.TextPrimary,
                    fontSize = if (isTv) 22.sp else 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(EditorialUpdatePalette.SnvBrandAccent)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "TV",
                        color = Color.White,
                        fontSize = if (isTv) 11.sp else 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (isDownloading && downloadPercent >= 0) "$downloadPercent%" else "v$latestVersion",
                    color = EditorialUpdatePalette.TextPrimary,
                    fontSize = if (isTv) 32.sp else 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.6).sp,
                )
                Text(
                    text = if (isDownloading) {
                        "Downloading package"
                    } else {
                        "Upgrading from v$installedVersion"
                    },
                    color = EditorialUpdatePalette.TextPrimary.copy(alpha = 0.72f),
                    fontSize = if (isTv) 14.sp else 12.sp,
                )
            }
        }
    }
}

@Composable
private fun EditorialBrandBanner(
    installedVersion: Int,
    latestVersion: Int,
    isDownloading: Boolean,
    downloadPercent: Int,
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(shape)
            .background(EditorialUpdatePalette.ArtBase)
            .border(1.dp, EditorialUpdatePalette.ArtBorder, shape),
    ) {
        StudioWaveArtworkCanvas(modifier = Modifier.fillMaxSize())

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    text = "SNV",
                    color = EditorialUpdatePalette.TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(EditorialUpdatePalette.SnvBrandAccent)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "TV",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp,
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (isDownloading && downloadPercent >= 0) "$downloadPercent%" else "Release v$latestVersion",
                    color = EditorialUpdatePalette.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Current v$installedVersion",
                    color = EditorialUpdatePalette.TextPrimary.copy(alpha = 0.68f),
                    fontSize = 11.5.sp,
                )
            }
        }
    }
}

/**
 * Custom editorial mesh + broadcast light rings on deep studio obsidian canvas.
 * Styled cleanly like a flagship media product release card (no generic neon gradients).
 */
@Composable
private fun StudioWaveArtworkCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Deep studio base
        drawRect(EditorialUpdatePalette.ArtBase)

        // Warm broadcast crimson key-light bloom (Netflix / JioTV editorial tone)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    EditorialUpdatePalette.SnvBrandAccent.copy(alpha = 0.56f),
                    EditorialUpdatePalette.SnvMagentaWarm.copy(alpha = 0.28f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.28f, h * 0.58f),
                radius = size.maxDimension * 0.72f,
            ),
        )

        // Soft upper studio amber-coral secondary highlight for multi-stop warmth
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x66FF6B4A),
                    EditorialUpdatePalette.SnvMagentaWarm.copy(alpha = 0.16f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.78f, h * 0.26f),
                radius = size.maxDimension * 0.58f,
            ),
        )

        // Subtle dark vignette at edges so foreground brand typography stays razor crisp
        drawRect(
            brush = Brush.verticalGradient(
                0.0f to Color(0x40000000),
                0.5f to Color.Transparent,
                1.0f to Color(0xC80A0A0C),
            ),
        )

        // Architectural broadcast signal rings in ultra-low contrast hairline stroke
        val center = Offset(w * 0.62f, h * 0.54f)
        val radii = listOf(0.24f, 0.42f, 0.62f)
        radii.forEachIndexed { index, factor ->
            drawCircle(
                color = Color.White.copy(alpha = 0.085f - index * 0.02f),
                radius = size.minDimension * factor,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }
}

@Composable
private fun ReleaseHighlightRow(
    highlight: ReleaseHighlight,
    isTv: Boolean,
    titleFont: androidx.compose.ui.unit.TextUnit,
    detailFont: androidx.compose.ui.unit.TextUnit,
    detailLine: androidx.compose.ui.unit.TextUnit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(if (isTv) 14.dp else 12.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(if (isTv) 34.dp else 28.dp)
                .clip(CircleShape)
                .background(EditorialUpdatePalette.IconCircleBg)
                .border(1.dp, EditorialUpdatePalette.IconCircleBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = highlight.icon,
                contentDescription = null,
                tint = EditorialUpdatePalette.TextPrimary.copy(alpha = 0.88f),
                modifier = Modifier.size(if (isTv) 18.dp else 15.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = highlight.title,
                color = EditorialUpdatePalette.TextPrimary,
                fontSize = titleFont,
                fontWeight = FontWeight.SemiBold,
                lineHeight = detailLine,
            )
            if (!highlight.detail.isNullOrBlank()) {
                Text(
                    text = highlight.detail,
                    color = EditorialUpdatePalette.TextSecondary,
                    fontSize = detailFont,
                    lineHeight = detailLine,
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun EditorialPrimaryButton(
    label: String,
    isTv: Boolean,
    requester: FocusRequester,
    leftRequester: FocusRequester?,
    upRequester: FocusRequester?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = when {
            isFocused -> if (isTv) 1.04f else 1.02f
            isHovered -> 1.015f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "editorialPrimaryScale",
    )

    val shape = RoundedCornerShape(if (isTv) 12.dp else 10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .heightIn(min = if (isTv) 50.dp else 44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                if (isHovered || isFocused) EditorialUpdatePalette.PrimaryBtnHover
                else EditorialUpdatePalette.PrimaryBtnBg,
            )
            .then(
                if (isFocused) {
                    Modifier.border(
                        width = if (isTv) 2.5.dp else 1.5.dp,
                        color = EditorialUpdatePalette.SnvBrandAccent,
                        shape = shape,
                    )
                } else {
                    Modifier
                },
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .hoverable(interactionSource)
            .focusRequester(requester)
            .focusProperties {
                left = leftRequester ?: FocusRequester.Cancel
                right = FocusRequester.Cancel
                up = upRequester ?: FocusRequester.Cancel
                down = FocusRequester.Cancel
            }
            .onFocusChanged { isFocused = it.hasFocus }
            .onPreviewKeyEvent { ev ->
                val native = ev.nativeKeyEvent
                if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                when (native.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        leftRequester?.let { runCatching { it.requestFocus() } }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> true
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        upRequester?.let { runCatching { it.requestFocus() } }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> true
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                    KeyEvent.KEYCODE_BUTTON_SELECT,
                    KeyEvent.KEYCODE_BUTTON_A,
                        -> {
                        onClick()
                        true
                    }
                    else -> false
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(
                horizontal = if (isTv) 22.dp else 16.dp,
                vertical = if (isTv) 12.dp else 10.dp,
            ),
    ) {
        Text(
            text = label,
            color = EditorialUpdatePalette.PrimaryBtnInk,
            fontSize = if (isTv) 16.5.sp else 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun EditorialSecondaryButton(
    label: String,
    isTv: Boolean,
    requester: FocusRequester,
    rightRequester: FocusRequester?,
    upRequester: FocusRequester?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = when {
            isFocused -> if (isTv) 1.04f else 1.02f
            isHovered -> 1.015f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "editorialSecondaryScale",
    )

    val shape = RoundedCornerShape(if (isTv) 12.dp else 10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .heightIn(min = if (isTv) 50.dp else 44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                if (isHovered || isFocused) EditorialUpdatePalette.SecondaryBtnHover
                else EditorialUpdatePalette.SecondaryBtnBg,
            )
            .border(
                width = if (isFocused) (if (isTv) 2.5.dp else 1.8.dp) else 1.dp,
                color = if (isFocused) EditorialUpdatePalette.TextPrimary else EditorialUpdatePalette.SecondaryBtnBorder,
                shape = shape,
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .hoverable(interactionSource)
            .focusRequester(requester)
            .focusProperties {
                left = FocusRequester.Cancel
                right = rightRequester ?: FocusRequester.Cancel
                up = upRequester ?: FocusRequester.Cancel
                down = FocusRequester.Cancel
            }
            .onFocusChanged { isFocused = it.hasFocus }
            .onPreviewKeyEvent { ev ->
                val native = ev.nativeKeyEvent
                if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                when (native.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> true
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        rightRequester?.let { runCatching { it.requestFocus() } }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        upRequester?.let { runCatching { it.requestFocus() } }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> true
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                    KeyEvent.KEYCODE_BUTTON_SELECT,
                    KeyEvent.KEYCODE_BUTTON_A,
                        -> {
                        onClick()
                        true
                    }
                    else -> false
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(
                horizontal = if (isTv) 20.dp else 14.dp,
                vertical = if (isTv) 12.dp else 10.dp,
            ),
    ) {
        Text(
            text = label,
            color = EditorialUpdatePalette.TextPrimary.copy(alpha = if (isFocused || isHovered) 1f else 0.88f),
            fontSize = if (isTv) 16.5.sp else 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun parseReleaseHighlights(rawNotes: String): List<ReleaseHighlight> {
    val lines = rawNotes
        .lines()
        .map { line ->
            line.trim()
                .removePrefix("•")
                .removePrefix("-")
                .removePrefix("*")
                .trim()
        }
        .filter { it.isNotEmpty() }

    val icons = listOf(
        Icons.Outlined.Bolt,
        Icons.Outlined.Tv,
        Icons.Outlined.VerifiedUser,
        Icons.Outlined.CheckCircle,
    )

    if (lines.isEmpty()) {
        return listOf(
            ReleaseHighlight(
                icon = Icons.Outlined.Bolt,
                title = "Performance & stability update",
                detail = "Faster channel zapping and smoother Media3 live playback.",
            ),
            ReleaseHighlight(
                icon = Icons.Outlined.VerifiedUser,
                title = "Seamless upgrade",
                detail = "Your playlists, favorites, and settings stay saved.",
            ),
        )
    }

    val parsed = lines.mapIndexed { idx, line ->
        val splitIndex = line.indexOf(':').takeIf { it in 3..42 }
        if (splitIndex != null) {
            val head = line.substring(0, splitIndex).trim()
            val tail = line.substring(splitIndex + 1).trim().ifEmpty { null }
            ReleaseHighlight(
                icon = icons[idx % icons.size],
                title = head,
                detail = tail,
            )
        } else {
            ReleaseHighlight(
                icon = icons[idx % icons.size],
                title = line,
                detail = null,
            )
        }
    }

    return if (parsed.size == 1 && parsed.first().detail == null) {
        listOf(
            ReleaseHighlight(
                icon = Icons.Outlined.Bolt,
                title = "What's improved",
                detail = parsed.first().title,
            ),
            ReleaseHighlight(
                icon = Icons.Outlined.VerifiedUser,
                title = "Zero setup required",
                detail = "Your saved channels, favorites, and custom servers remain intact.",
            ),
        )
    } else {
        parsed
    }
}

private fun isTelevision(context: Context): Boolean {
    val uiModeType = context.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
    return uiModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
}
