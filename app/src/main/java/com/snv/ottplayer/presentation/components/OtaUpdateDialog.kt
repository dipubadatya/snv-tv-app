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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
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
import com.snv.ottplayer.presentation.theme.SnvColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

    // Back button / outside dismissal strictly disallowed when forceUpdate OR actively downloading
    val canDismiss = !updateInfo.forceUpdate && !isDownloading

    // Auto-focus primary CTA or focus trap whenever dialog opens or state transitions
    LaunchedEffect(updateInfo.latestVersionCode, isDownloading, isError, needsPermission, isInstalling) {
        delay(50L)
        if (isDownloading) {
            runCatching { downloadFocusTrapRequester.requestFocus() }
        } else {
            runCatching { primaryRequester.requestFocus() }
        }
    }

    // Resume APK installer automatically when user grants "Install unknown apps" and returns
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
                .background(Color.Black.copy(alpha = 0.76f))
                .systemBarsPadding()
                .displayCutoutPadding()
                .onPreviewKeyEvent { ev ->
                    val native = ev.nativeKeyEvent
                    if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                    when (native.keyCode) {
                        KeyEvent.KEYCODE_BACK,
                        KeyEvent.KEYCODE_ESCAPE,
                            -> {
                            if (canDismiss) {
                                onDismissForSession()
                            }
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
            val isCompactH = !isTv && maxHeight < 460.dp
            val isNarrowW = !isTv && maxWidth < 400.dp
            val cardMaxW = if (isTv) maxWidth.coerceAtMost(680.dp) else maxWidth.coerceAtMost(472.dp)
            val cardMinW = if (isTv && maxWidth >= 600.dp) 600.dp else 260.dp
            val cardMaxH = maxHeight.coerceAtLeast(220.dp)
            val padH = if (isTv) 30.dp else if (isNarrowW || isCompactH) 18.dp else 24.dp
            val padV = if (isTv) 28.dp else if (isCompactH) 16.dp else 22.dp

            val titleSize = if (isTv) 25.sp else if (isCompactH) 17.sp else 19.sp
            val bodySize = if (isTv) 18.sp else 14.sp
            val bodyLineHeight = if (isTv) 26.sp else 20.sp
            val labelSize = if (isTv) 13.sp else 11.sp

            Surface(
                color = Color(0xFF111521),
                shape = RoundedCornerShape(if (isTv) 20.dp else 18.dp),
                border = BorderStroke(
                    width = if (isTv) 1.5.dp else 1.dp,
                    color = if (isTv) SnvColors.BorderStrong.copy(alpha = 0.45f) else SnvColors.BorderStrong,
                ),
                shadowElevation = 24.dp,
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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = padH, vertical = padV),
                ) {
                    // PINNED HEADER: Update icon badge + Title + Version pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isTv) 16.dp else 12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val iconVector = when {
                            isError -> Icons.Outlined.ErrorOutline
                            needsPermission -> Icons.Outlined.Security
                            isDownloading -> Icons.Outlined.Download
                            else -> Icons.Outlined.SystemUpdate
                        }
                        val badgeSize = if (isTv) 52.dp else if (isCompactH) 38.dp else 44.dp
                        Box(
                            modifier = Modifier
                                .size(badgeSize)
                                .clip(RoundedCornerShape(if (isTv) 14.dp else 12.dp))
                                .background(
                                    if (isError) Color(0x1FF43F5E) else Color(0x1A38BDF8),
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isError) Color(0x52F43F5E) else Color(0x4D38BDF8),
                                    shape = RoundedCornerShape(if (isTv) 14.dp else 12.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = iconVector,
                                contentDescription = null,
                                tint = if (isError) SnvColors.LiveRed else SnvColors.AccentCyan,
                                modifier = Modifier.size(if (isTv) 26.dp else if (isCompactH) 19.dp else 22.dp),
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = updateInfo.title,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    color = SnvColors.TextPrimary,
                                    fontSize = titleSize,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.2).sp,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(if (isTv) 6.dp else 4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0x1A38BDF8))
                                        .border(1.dp, Color(0x3D38BDF8), RoundedCornerShape(6.dp))
                                        .padding(
                                            horizontal = if (isTv) 9.dp else 7.dp,
                                            vertical = if (isTv) 3.dp else 2.dp,
                                        ),
                                ) {
                                    Text(
                                        text = "v${BuildConfig.VERSION_CODE} -> v${updateInfo.latestVersionCode}",
                                        color = SnvColors.AccentCyan,
                                        fontSize = labelSize,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                                if (updateInfo.forceUpdate) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0x22F59E0B))
                                            .border(1.dp, Color(0x4DF59E0B), RoundedCornerShape(6.dp))
                                            .padding(
                                                horizontal = if (isTv) 9.dp else 7.dp,
                                                vertical = if (isTv) 3.dp else 2.dp,
                                            ),
                                    ) {
                                        Text(
                                            text = "Required",
                                            color = SnvColors.WarnAmber,
                                            fontSize = labelSize,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(if (isTv) 20.dp else if (isCompactH) 12.dp else 16.dp))
                    HorizontalDivider(color = SnvColors.Divider)
                    Spacer(Modifier.height(if (isTv) 18.dp else if (isCompactH) 10.dp else 14.dp))

                    // SCROLLABLE MIDDLE BODY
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
                                        .background(Color(0xFF0B0F17))
                                        .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(14.dp))
                                        .padding(horizontal = if (isTv) 20.dp else 16.dp, vertical = if (isTv) 20.dp else 16.dp),
                                ) {
                                    Text(
                                        text = "${downloadState.percentage}% • ${downloadState.statusText}",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = SnvColors.TextPrimary,
                                            fontSize = bodySize,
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
                                                .height(if (isTv) 10.dp else 7.dp)
                                                .clip(CircleShape),
                                            color = SnvColors.AccentCyan,
                                            trackColor = Color.White.copy(alpha = 0.12f),
                                            strokeCap = StrokeCap.Round,
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(if (isTv) 10.dp else 7.dp)
                                                .clip(CircleShape),
                                            color = SnvColors.AccentCyan,
                                            trackColor = Color.White.copy(alpha = 0.12f),
                                            strokeCap = StrokeCap.Round,
                                        )
                                    }

                                    Spacer(Modifier.height(if (isTv) 12.dp else 10.dp))

                                    Text(
                                        text = "Downloading in-app. Please keep SNV TV open until the installer appears.",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = SnvColors.TextMuted,
                                            fontSize = if (isTv) 15.sp else 12.sp,
                                            lineHeight = if (isTv) 21.sp else 17.sp,
                                        ),
                                    )
                                }
                            }

                            is OtaDownloadState.NeedsInstallPermission -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(bodyScrollState)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF0B0F17))
                                        .border(1.dp, Color(0x3338BDF8), RoundedCornerShape(12.dp))
                                        .padding(horizontal = if (isTv) 18.dp else 14.dp, vertical = if (isTv) 18.dp else 14.dp),
                                ) {
                                    Text(
                                        text = "Permission required to install updates",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            color = SnvColors.TextPrimary,
                                            fontSize = bodySize,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = "Allow SNV TV to install unknown apps in system settings, then return here to install automatically.",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = SnvColors.TextSecondary,
                                            fontSize = if (isTv) 16.sp else 13.5.sp,
                                            lineHeight = bodyLineHeight,
                                        ),
                                    )
                                }
                            }

                            is OtaDownloadState.Installing -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(bodyScrollState)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF0B0F17))
                                        .border(1.dp, Color(0x3834D399), RoundedCornerShape(12.dp))
                                        .padding(horizontal = if (isTv) 18.dp else 14.dp, vertical = if (isTv) 18.dp else 14.dp),
                                ) {
                                    Text(
                                        text = "Opening installer...",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            color = SnvColors.OkGreen,
                                            fontSize = bodySize,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = "Confirm the Android package prompt to install this update. Your playlists, favorites, and settings stay saved.",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = SnvColors.TextSecondary,
                                            fontSize = if (isTv) 16.sp else 13.5.sp,
                                            lineHeight = bodyLineHeight,
                                        ),
                                    )
                                }
                            }

                            is OtaDownloadState.Error -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(bodyScrollState)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0x16F43F5E))
                                        .border(1.dp, Color(0x4DF43F5E), RoundedCornerShape(12.dp))
                                        .padding(horizontal = if (isTv) 18.dp else 14.dp, vertical = if (isTv) 18.dp else 14.dp),
                                ) {
                                    Text(
                                        text = downloadState.message,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            color = Color(0xFFFCA5A5),
                                            fontSize = bodySize,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "Select Retry to download the APK inside the app.",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = SnvColors.TextSecondary,
                                            fontSize = if (isTv) 16.sp else 13.sp,
                                            lineHeight = bodyLineHeight,
                                        ),
                                    )
                                }
                            }

                            OtaDownloadState.Idle -> {
                                val canScrollNotes = notesScrollState.maxValue > 0
                                val notesMaxH = if (isTv) 240.dp else if (isCompactH) 120.dp else 190.dp
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "WHAT'S NEW",
                                        color = SnvColors.TextMuted,
                                        fontSize = labelSize,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.9.sp,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp, max = notesMaxH)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFF0B0F17))
                                            .border(
                                                width = if (notesFocused && isTv) 2.5.dp else 1.dp,
                                                color = when {
                                                    notesFocused && isTv -> SnvColors.AccentCyan
                                                    notesFocused -> Color.White.copy(alpha = 0.36f)
                                                    else -> Color(0x18FFFFFF)
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                            )
                                            .then(
                                                if (canScrollNotes) {
                                                    Modifier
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
                                            .verticalScroll(notesScrollState)
                                            .padding(horizontal = if (isTv) 18.dp else 14.dp, vertical = if (isTv) 16.dp else 12.dp),
                                    ) {
                                        Text(
                                            text = updateInfo.notes,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = SnvColors.TextSecondary,
                                                fontSize = bodySize,
                                                lineHeight = bodyLineHeight,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // PINNED ACTION FOOTER (Hidden/replaced cleanly during Downloading state)
                    if (!isDownloading) {
                        Spacer(Modifier.height(if (isTv) 24.dp else if (isCompactH) 14.dp else 20.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (isNarrowW) {
                                Arrangement.spacedBy(10.dp)
                            } else {
                                Arrangement.spacedBy(12.dp, Alignment.End)
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val upTarget = if (notesScrollState.maxValue > 0 && downloadState is OtaDownloadState.Idle) {
                                notesRequester
                            } else {
                                null
                            }

                            if (canDismiss) {
                                SecondaryDialogAction(
                                    label = "Later",
                                    isTv = isTv,
                                    requester = secondaryRequester,
                                    rightRequester = primaryRequester,
                                    upRequester = upTarget,
                                    modifier = if (isNarrowW) Modifier.weight(1f) else Modifier,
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
                            PrimaryDialogAction(
                                label = primaryLabel,
                                isTv = isTv,
                                requester = primaryRequester,
                                leftRequester = if (canDismiss) secondaryRequester else null,
                                upRequester = upTarget,
                                modifier = if (isNarrowW) Modifier.weight(1f) else Modifier,
                                onClick = primaryAction,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PrimaryDialogAction(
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
            isFocused -> if (isTv) 1.05f else 1.03f
            isHovered -> 1.02f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "primaryBtnScale",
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
                if (isHovered || isFocused) Color(0xFF56CCFC) else SnvColors.AccentCyan,
            )
            .then(
                if (isFocused) {
                    Modifier
                        .border(if (isTv) 3.5.dp else 2.dp, Color(0x99FFFFFF), shape)
                        .border(if (isTv) 2.dp else 1.5.dp, Color.White, shape)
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
                horizontal = if (isTv) 26.dp else 20.dp,
                vertical = if (isTv) 12.dp else 10.dp,
            ),
    ) {
        Text(
            text = label,
            color = Color(0xFF041019),
            fontSize = if (isTv) 16.5.sp else 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SecondaryDialogAction(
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
            isFocused -> if (isTv) 1.05f else 1.03f
            isHovered -> 1.02f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "secondaryBtnScale",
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
                when {
                    isFocused -> Color.White.copy(alpha = 0.14f)
                    isHovered -> Color.White.copy(alpha = 0.11f)
                    else -> Color.White.copy(alpha = 0.06f)
                },
            )
            .border(
                width = if (isFocused) (if (isTv) 2.5.dp else 1.8.dp) else 1.dp,
                color = when {
                    isFocused -> SnvColors.AccentCyan
                    isHovered -> Color.White.copy(alpha = 0.42f)
                    else -> SnvColors.BorderStrong
                },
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
                horizontal = if (isTv) 24.dp else 18.dp,
                vertical = if (isTv) 12.dp else 10.dp,
            ),
    ) {
        Text(
            text = label,
            color = if (isFocused || isHovered) SnvColors.TextPrimary else SnvColors.TextSecondary,
            fontSize = if (isTv) 16.5.sp else 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun isTelevision(context: Context): Boolean {
    val uiModeType = context.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
    return uiModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
}
