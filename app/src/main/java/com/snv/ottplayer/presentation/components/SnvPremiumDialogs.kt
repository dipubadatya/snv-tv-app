package com.snv.ottplayer.presentation.components

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay

private object PremiumDialogPalette {
    val SurfaceCard = Color(0xFF161618)
    val CardBorder = Color(0xFF2B2B32)
    val InputSurface = Color(0xFF111113)
    val InputBorder = Color(0xFF34343D)
    val SecondaryBtnBg = Color(0xFF242429)
    val SecondaryBtnHover = Color(0xFF2E2E35)
    val PrimaryWhite = Color(0xFFFFFFFF)
    val PrimaryDarkInk = Color(0xFF0B0B0E)
    val TextPrimary = Color(0xFFFAFAFA)
    val TextSecondary = Color(0xFFA1A1AA)
    val TextMuted = Color(0xFF71717A)
    val ErrorSurface = Color(0xFF221215)
    val ErrorBorder = Color(0xFFDC2626)
    val ErrorInk = Color(0xFFFCA5A5)
    val CinemaAccent = Color(0xFFE50914)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SnvPremiumCodeDialog(
    initialCode: String = "",
    onSubmitCode: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var codeInput by remember { mutableStateOf(initialCode) }
    var codeVisible by remember { mutableStateOf(false) }

    val inputRequester = remember { FocusRequester() }
    val cancelRequester = remember { FocusRequester() }
    val unlockRequester = remember { FocusRequester() }
    val closeRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { inputRequester.requestFocus() }
    }

    val attemptSubmit = {
        if (codeInput.isNotBlank()) {
            onSubmitCode(codeInput.trim())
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
        ConfigureDarkDialogWindow()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .systemBarsPadding()
                .imePadding()
                .onPreviewKeyEvent { ev ->
                    val native = ev.nativeKeyEvent
                    if (native.action == KeyEvent.ACTION_DOWN &&
                        (native.keyCode == KeyEvent.KEYCODE_BACK || native.keyCode == KeyEvent.KEYCODE_ESCAPE)
                    ) {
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
                color = PremiumDialogPalette.SurfaceCard,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, PremiumDialogPalette.CardBorder),
                shadowElevation = 28.dp,
                modifier = Modifier
                    .widthIn(min = 280.dp, max = 440.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        // Top Row: Lock badge + Title + Close
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(PremiumDialogPalette.SecondaryBtnBg)
                                    .border(1.dp, PremiumDialogPalette.InputBorder, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = PremiumDialogPalette.TextPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Enter Premium Code",
                                    color = PremiumDialogPalette.TextPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.3).sp,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "Enter your access code to unlock all premium servers.",
                                    color = PremiumDialogPalette.TextSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(PremiumDialogPalette.SecondaryBtnBg)
                                    .border(1.dp, PremiumDialogPalette.InputBorder, CircleShape)
                                    .focusRequester(closeRequester)
                                    .tvFocusable(shape = CircleShape)
                                    .clickable(onClick = onDismiss),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close",
                                    tint = PremiumDialogPalette.TextPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }

                        // Masked Code Input
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { codeInput = it },
                            singleLine = true,
                            placeholder = {
                                Text(
                                    text = "Enter access code",
                                    color = PremiumDialogPalette.TextMuted,
                                    fontSize = 14.5.sp,
                                )
                            },
                            visualTransformation = if (codeVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = if (codeVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (codeVisible) "Hide code" else "Show code",
                                    tint = PremiumDialogPalette.TextSecondary,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .clickable { codeVisible = !codeVisible },
                                )
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = { attemptSubmit() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = PremiumDialogPalette.TextPrimary,
                                unfocusedTextColor = PremiumDialogPalette.TextPrimary,
                                focusedContainerColor = PremiumDialogPalette.InputSurface,
                                unfocusedContainerColor = PremiumDialogPalette.InputSurface,
                                focusedBorderColor = PremiumDialogPalette.PrimaryWhite,
                                unfocusedBorderColor = PremiumDialogPalette.InputBorder,
                                cursorColor = PremiumDialogPalette.PrimaryWhite,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(inputRequester)
                                .focusProperties {
                                    up = closeRequester
                                    down = unlockRequester
                                }
                                .onPreviewKeyEvent { ev ->
                                    val native = ev.nativeKeyEvent
                                    if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                                    when (native.keyCode) {
                                        KeyEvent.KEYCODE_DPAD_CENTER,
                                        KeyEvent.KEYCODE_ENTER,
                                        KeyEvent.KEYCODE_NUMPAD_ENTER,
                                            -> {
                                            attemptSubmit()
                                            true
                                        }
                                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                                            runCatching { unlockRequester.requestFocus() }
                                            true
                                        }
                                        else -> false
                                    }
                                },
                        )

                        // Actions: Cancel & Unlock
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            DialogPillButton(
                                label = "Cancel",
                                primary = false,
                                requester = cancelRequester,
                                leftRequester = FocusRequester.Cancel,
                                rightRequester = unlockRequester,
                                upRequester = inputRequester,
                                downRequester = FocusRequester.Cancel,
                                modifier = Modifier.weight(1f),
                                onClick = onDismiss,
                            )
                            DialogPillButton(
                                label = "Unlock",
                                primary = true,
                                enabled = codeInput.isNotBlank(),
                                requester = unlockRequester,
                                leftRequester = cancelRequester,
                                rightRequester = FocusRequester.Cancel,
                                upRequester = inputRequester,
                                downRequester = FocusRequester.Cancel,
                                modifier = Modifier.weight(1.25f),
                                onClick = attemptSubmit,
                            )
                        }
                    }

                    HorizontalDivider(color = PremiumDialogPalette.CardBorder)

                    // Subtle TV Remote hint strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF121215))
                            .padding(horizontal = 22.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HintKeyChip(keyText = "OK", label = "Unlock")
                        HintKeyChip(keyText = "Back", label = "Cancel")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SnvPremiumErrorDialog(
    message: String = "Invalid Premium Code. Please try again.",
    onTryAgain: () -> Unit,
    onDismiss: () -> Unit,
) {
    val retryRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(50L)
        runCatching { retryRequester.requestFocus() }
    }

    Dialog(
        onDismissRequest = onTryAgain,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BackHandler { onTryAgain() }
        ConfigureDarkDialogWindow()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .systemBarsPadding()
                .onPreviewKeyEvent { ev ->
                    val native = ev.nativeKeyEvent
                    if (native.action == KeyEvent.ACTION_DOWN &&
                        (native.keyCode == KeyEvent.KEYCODE_BACK || native.keyCode == KeyEvent.KEYCODE_ESCAPE)
                    ) {
                        onTryAgain()
                        true
                    } else {
                        false
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onTryAgain,
                )
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = PremiumDialogPalette.ErrorSurface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.2.dp, PremiumDialogPalette.ErrorBorder.copy(alpha = 0.75f)),
                shadowElevation = 28.dp,
                modifier = Modifier
                    .widthIn(min = 270.dp, max = 390.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(PremiumDialogPalette.ErrorBorder.copy(alpha = 0.18f))
                            .border(1.dp, PremiumDialogPalette.ErrorBorder.copy(alpha = 0.55f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = PremiumDialogPalette.ErrorInk,
                            modifier = Modifier.size(26.dp),
                        )
                    }

                    Text(
                        text = "Wrong Code",
                        color = PremiumDialogPalette.ErrorInk,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )

                    Text(
                        text = message,
                        color = PremiumDialogPalette.TextPrimary.copy(alpha = 0.88f),
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DialogPillButton(
                            label = "Close",
                            primary = false,
                            requester = remember { FocusRequester() },
                            leftRequester = FocusRequester.Cancel,
                            rightRequester = retryRequester,
                            upRequester = FocusRequester.Cancel,
                            downRequester = FocusRequester.Cancel,
                            modifier = Modifier.weight(1f),
                            onClick = onDismiss,
                        )
                        DialogPillButton(
                            label = "Try Again",
                            primary = true,
                            requester = retryRequester,
                            leftRequester = FocusRequester.Cancel,
                            rightRequester = FocusRequester.Cancel,
                            upRequester = FocusRequester.Cancel,
                            downRequester = FocusRequester.Cancel,
                            modifier = Modifier.weight(1.2f),
                            onClick = onTryAgain,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SnvPremiumUnlockedDialog(
    onDone: () -> Unit,
) {
    val startRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(50L)
        runCatching { startRequester.requestFocus() }
        delay(1_950L)
        onDone()
    }

    Dialog(
        onDismissRequest = onDone,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BackHandler { onDone() }
        ConfigureDarkDialogWindow()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .systemBarsPadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDone,
                )
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = PremiumDialogPalette.SurfaceCard,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, PremiumDialogPalette.CardBorder),
                shadowElevation = 28.dp,
                modifier = Modifier
                    .widthIn(min = 270.dp, max = 380.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(PremiumDialogPalette.PrimaryWhite),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Unlocked",
                            tint = PremiumDialogPalette.PrimaryDarkInk,
                            modifier = Modifier.size(28.dp),
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(PremiumDialogPalette.SecondaryBtnBg)
                            .border(1.dp, PremiumDialogPalette.InputBorder, CircleShape)
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "ACCESS ACTIVE",
                            color = PremiumDialogPalette.TextPrimary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp,
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    Text(
                        text = "Premium Unlocked!",
                        color = PremiumDialogPalette.TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                    )

                    Spacer(Modifier.height(6.dp))

                    Text(
                        text = "All servers are now available.",
                        color = PremiumDialogPalette.TextSecondary,
                        fontSize = 13.5.sp,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.height(20.dp))

                    DialogPillButton(
                        label = "Start Watching",
                        primary = true,
                        requester = startRequester,
                        leftRequester = FocusRequester.Cancel,
                        rightRequester = FocusRequester.Cancel,
                        upRequester = FocusRequester.Cancel,
                        downRequester = FocusRequester.Cancel,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onDone,
                    )
                }
            }
        }
    }
}

@Composable
private fun DialogPillButton(
    label: String,
    primary: Boolean,
    enabled: Boolean = true,
    requester: FocusRequester,
    leftRequester: FocusRequester,
    rightRequester: FocusRequester,
    upRequester: FocusRequester,
    downRequester: FocusRequester,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var isFocused by remember { mutableStateOf(false) }

    val bg = when {
        primary && !enabled -> Color.White.copy(alpha = 0.35f)
        primary && (isFocused || isHovered) -> Color(0xFFEBEBEE)
        primary -> PremiumDialogPalette.PrimaryWhite
        isFocused || isHovered -> PremiumDialogPalette.SecondaryBtnHover
        else -> PremiumDialogPalette.SecondaryBtnBg
    }
    val ink = if (primary) PremiumDialogPalette.PrimaryDarkInk else PremiumDialogPalette.TextPrimary
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(bg)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = when {
                    isFocused && primary -> PremiumDialogPalette.CinemaAccent
                    isFocused -> PremiumDialogPalette.PrimaryWhite
                    primary -> Color.Transparent
                    else -> PremiumDialogPalette.InputBorder
                },
                shape = shape,
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .hoverable(interactionSource)
            .focusRequester(requester)
            .focusProperties {
                left = leftRequester
                right = rightRequester
                up = upRequester
                down = downRequester
            }
            .onFocusChanged { isFocused = it.hasFocus }
            .onPreviewKeyEvent { ev ->
                val native = ev.nativeKeyEvent
                if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                when (native.keyCode) {
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                    KeyEvent.KEYCODE_BUTTON_SELECT,
                    KeyEvent.KEYCODE_BUTTON_A,
                        -> {
                        if (enabled) onClick()
                        true
                    }
                    else -> false
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun HintKeyChip(keyText: String, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(PremiumDialogPalette.SecondaryBtnBg)
                .border(1.dp, PremiumDialogPalette.InputBorder, RoundedCornerShape(5.dp))
                .padding(horizontal = 7.dp, vertical = 2.dp),
        ) {
            Text(
                text = keyText,
                color = PremiumDialogPalette.TextPrimary,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Text(
            text = label,
            color = PremiumDialogPalette.TextMuted,
            fontSize = 11.5.sp,
        )
    }
}

@Composable
private fun ConfigureDarkDialogWindow() {
    val windowProvider = LocalView.current.parent as? DialogWindowProvider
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
}
