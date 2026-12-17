package com.snv.ottplayer.presentation.components

import android.content.Context
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snv.ottplayer.domain.model.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class IntroChannelLogo(
    val name: String,
    val logo: String,
)

object SnvIntroSession {
    var hasCompletedThisSession: Boolean = false
}

private val DEFAULT_INTRO_LOGOS = listOf(
    IntroChannelLogo("Sony SAB", "https://jiotv.catchup.cdn.jio.com/dare_images/images/Sony_SAB.png"),
    IntroChannelLogo("Star Sports 2", "https://jiotv.catchup.cdn.jio.com/dare_images/images/StarSportsHD2Hin.png"),
    IntroChannelLogo("Hungama TV", "https://jiotv.catchup.cdn.jio.com/dare_images/images/Hungama.png"),
    IntroChannelLogo("Disney Channel", "https://jiotv.catchup.cdn.jio.com/dare_images/images/Disney_Channel.png"),
    IntroChannelLogo("Tarang TV", "https://jiotv.catchup.cdn.jio.com/dare_images/images/Tarang_TV.png"),
    IntroChannelLogo("Star Plus", "https://jiotv.catchup.cdn.jio.com/dare_images/images/StarPlusHD1.png"),
    IntroChannelLogo("Colors HD", "https://jiotv.catchup.cdn.jio.com/dare_images/images/Colors1.png"),
    IntroChannelLogo("Zee Sarthak", "https://jiotv.catchup.cdn.jio.com/dare_images/images/ZeeSarthak.png"),
    IntroChannelLogo("Sony MAX", "https://jiotv.catchup.cdn.jio.com/dare_images/images/SonyMAX.png"),
    IntroChannelLogo("Nickelodeon", "https://jiotv.catchup.cdn.jio.com/dare_images/images/Nick_HD_Plus.png"),
    IntroChannelLogo("Pogo", "https://jiotv.catchup.cdn.jio.com/dare_images/images/Pogo_Hindi.png"),
    IntroChannelLogo("Zee Cinema", "https://jiotv.catchup.cdn.jio.com/dare_images/images/ZeeCinemaHD.png"),
    IntroChannelLogo("Star Gold", "https://jiotv.catchup.cdn.jio.com/dare_images/images/StarGoldHD11.png"),
    IntroChannelLogo("Cartoon Network", "https://jiotv.catchup.cdn.jio.com/dare_images/images/CNHindi1.png"),
    IntroChannelLogo("Discovery", "https://jiotv.catchup.cdn.jio.com/dare_images/images/DiscoveryEng1.png"),
    IntroChannelLogo("Sony Ten 1", "https://jiotv.catchup.cdn.jio.com/dare_images/images/Ten_HD.png"),
)

private val EASE_EXPO_OUT = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private val EASE_CUBIC_OUT = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val ROW_SPEED_MS = intArrayOf(58_000, 48_000, 52_000, 44_000)

private const val HOLD_MS = 3_500L
private const val EXIT_MS = 560L
private const val FEATURED_COUNT = 5

private val WALL_TILE_BRUSH = Brush.radialGradient(
    colors = listOf(Color(0xFFD6DEE9), Color(0xFFB8C3D2)),
)
private val FEATURED_BRAND_BRUSH = Brush.verticalGradient(
    colors = listOf(Color(0xFFEEF3F9), Color(0xFFCFD9E6)),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SnvIntroOverlay(
    liveChannels: List<Channel>,
    onFinished: () -> Unit,
) {
    val context = LocalContext.current
    val reducedMotion = remember { isReducedMotionEnabled(context) }
    var leaving by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    // Snapshot pool once on mount so async channel updates never re-trigger 64-tile recomposition mid-animation
    val pool = remember {
        val fromLive = liveChannels.asSequence()
            .filter { !it.logoUrl.isNullOrBlank() }
            .take(16)
            .map { IntroChannelLogo(it.name, it.logoUrl!!) }
            .toList()
        (DEFAULT_INTRO_LOGOS + fromLive).distinctBy { it.logo.trim() }
    }

    val featured = remember(pool) { pool.take(FEATURED_COUNT) }
    val rows = remember(pool) {
        List(4) { rIdx ->
            List(8) { cIdx ->
                pool[(rIdx * 5 + cIdx) % pool.size]
            }
        }
    }

    // Master choreographed timelines matching React SnvIntro exactly
    val stageAlpha = remember { Animatable(if (reducedMotion) 0.55f else 0f) }
    val stageScale = remember { Animatable(if (reducedMotion) 1.01f else 1.09f) }
    val eyebrowProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val letterProgress = remember { List(3) { Animatable(if (reducedMotion) 1f else 0f) } }
    val tvPillProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val ruleScaleX = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val ruleShineProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val brandProgress = remember { List(FEATURED_COUNT) { Animatable(if (reducedMotion) 1f else 0f) } }
    val liveFooterProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val skipHintAlpha = remember { Animatable(if (reducedMotion) 1f else 0f) }

    val exitDuration = if (reducedMotion) 220 else EXIT_MS.toInt()
    val rootAlphaState = animateFloatAsState(
        targetValue = if (leaving) 0f else 1f,
        animationSpec = tween(durationMillis = exitDuration, easing = EASE_CUBIC_OUT),
        label = "introExitAlpha",
    )
    val lockupExitOffsetYState = animateFloatAsState(
        targetValue = if (leaving) -16f else 0f,
        animationSpec = tween(durationMillis = exitDuration, easing = EASE_CUBIC_OUT),
        label = "introLockupY",
    )

    // Parallel bounded logo prefetch so every wall tile + featured logo pops in immediately
    LaunchedEffect(pool) {
        pool.take(16).forEach { item ->
            launch { ChannelLogoCache.load(context, item.logo) }
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
        if (!reducedMotion) {
            launch { stageAlpha.animateTo(1f, tween(900, easing = EASE_EXPO_OUT)) }
            launch { stageScale.animateTo(1.01f, tween(2_000, easing = EASE_EXPO_OUT)) }
            launch {
                delay(420L)
                eyebrowProgress.animateTo(1f, tween(560, easing = EASE_CUBIC_OUT))
            }
            letterProgress.forEachIndexed { idx, anim ->
                launch {
                    delay(560L + idx * 75L)
                    anim.animateTo(1f, tween(740, easing = EASE_EXPO_OUT))
                }
            }
            launch {
                delay(900L)
                skipHintAlpha.animateTo(1f, tween(500, easing = LinearEasing))
            }
            launch {
                delay(980L)
                tvPillProgress.animateTo(1f, tween(580, easing = EASE_CUBIC_OUT))
            }
            launch {
                delay(1_140L)
                ruleScaleX.animateTo(1f, tween(640, easing = EASE_CUBIC_OUT))
            }
            launch {
                delay(1_520L)
                ruleShineProgress.animateTo(1f, tween(960, easing = CubicBezierEasing(0.3f, 0f, 0.2f, 1f)))
            }
            brandProgress.forEachIndexed { idx, anim ->
                launch {
                    delay(1_320L + idx * 95L)
                    anim.animateTo(1f, tween(560, easing = EASE_EXPO_OUT))
                }
            }
            launch {
                delay(1_960L)
                liveFooterProgress.animateTo(1f, tween(540, easing = EASE_CUBIC_OUT))
            }
        }

        delay(if (reducedMotion) 900L else HOLD_MS)
        leaving = true
    }

    LaunchedEffect(leaving) {
        if (leaving) {
            delay(if (reducedMotion) 220L else EXIT_MS)
            SnvIntroSession.hasCompletedThisSession = true
            onFinished()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = rootAlphaState.value }
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF151921),
                        Color(0xFF0A0C10),
                        Color(0xFF050608),
                    ),
                ),
            )
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN && !leaving) {
                    when (ev.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_ESCAPE,
                        KeyEvent.KEYCODE_SPACE,
                        KeyEvent.KEYCODE_BACK,
                        KeyEvent.KEYCODE_DPAD_UP,
                        KeyEvent.KEYCODE_DPAD_DOWN,
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT,
                        -> {
                            leaving = true
                            true
                        }

                        else -> false
                    }
                } else {
                    false
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (!leaving) leaving = true
            },
        contentAlignment = Alignment.Center,
    ) {
        val containerWidth = maxWidth
        val isCompactMobile = containerWidth < 600.dp
        val density = LocalDensity.current

        val tileWidth: Dp = if (isCompactMobile) {
            (containerWidth * 0.29f).coerceIn(94.dp, 130.dp)
        } else {
            (containerWidth * 0.135f).coerceIn(118.dp, 182.dp)
        }
        val tileGap: Dp = if (isCompactMobile) 9.dp else 12.dp
        val wallWidth: Dp = containerWidth * (if (isCompactMobile) 1.65f else 1.48f)

        // 1. Ambient Drifting 4-Row Channel Logo Wall (unbounded track so all 16 tiles render crisply)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .graphicsLayer {
                    val s = if (leaving) 1.13f else stageScale.value
                    scaleX = s
                    scaleY = s
                    alpha = if (leaving) 0f else stageAlpha.value
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .requiredWidth(wallWidth)
                    .graphicsLayer {
                        rotationZ = if (isCompactMobile) -3f else -2.5f
                    },
                verticalArrangement = Arrangement.spacedBy(tileGap),
            ) {
                rows.forEachIndexed { rIdx, row ->
                    val rowAlpha = when (rIdx) {
                        0 -> 0.45f
                        3 -> 0.62f
                        else -> 1f
                    }
                    MarqueeWallRow(
                        items = row,
                        tileWidth = tileWidth,
                        gap = tileGap,
                        durationMs = ROW_SPEED_MS[rIdx],
                        reverse = rIdx % 2 == 1,
                        rowAlpha = rowAlpha,
                        reducedMotion = reducedMotion,
                        isMobile = isCompactMobile,
                    )
                }
            }
        }

        // 2. Calibrated Vignette: keeps outer logo wall vividly visible while framing SNV TV center lockup
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.46f)
            val radius = size.maxDimension * 0.62f
            drawRect(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xBA080A0E),
                        0.50f to Color(0x9E07090C),
                        1.0f to Color(0xEB050608),
                    ),
                    center = center,
                    radius = radius,
                ),
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0x88050608),
                        0.26f to Color.Transparent,
                        0.74f to Color.Transparent,
                        1.0f to Color(0xCC050608),
                    ),
                ),
            )
        }

        // 3. Center SNV TV Brand Lockup
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .graphicsLayer {
                    translationY = lockupExitOffsetYState.value
                    if (leaving) {
                        scaleX = 0.985f
                        scaleY = 0.985f
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "LIVE TELEVISION",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 3.8.sp,
                modifier = Modifier.graphicsLayer {
                    alpha = eyebrowProgress.value
                    translationY = (1f - eyebrowProgress.value) * with(density) { 6.dp.toPx() }
                },
            )

            Spacer(Modifier.height(14.dp))

            val letterFontSize = if (isCompactMobile) {
                (containerWidth.value * 0.14f).coerceIn(46f, 62f).sp
            } else {
                (containerWidth.value * 0.08f).coerceIn(52f, 92f).sp
            }
            val tvFontSize = (letterFontSize.value * 0.42f).sp

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                val letters = listOf("S", "N", "V")
                letters.forEachIndexed { idx, ch ->
                    val prog = letterProgress[idx].value
                    Box(modifier = Modifier.clipToBounds()) {
                        Text(
                            text = ch,
                            style = TextStyle(
                                fontSize = letterFontSize,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-2.5).sp,
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.White, Color(0xFFDCE3EE)),
                                ),
                            ),
                            modifier = Modifier.graphicsLayer {
                                translationY = (1f - prog) * with(density) { 78.dp.toPx() }
                            },
                        )
                    }
                }

                Spacer(Modifier.width(if (isCompactMobile) 8.dp else 12.dp))

                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            alpha = tvPillProgress.value
                            translationX = (1f - tvPillProgress.value) * with(density) { -10.dp.toPx() }
                            val s = 0.94f + 0.06f * tvPillProgress.value
                            scaleX = s
                            scaleY = s
                        }
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.09f))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(8.dp))
                        .padding(
                            horizontal = if (isCompactMobile) 9.dp else 12.dp,
                            vertical = if (isCompactMobile) 4.dp else 6.dp,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "TV",
                        color = Color.White.copy(alpha = 0.94f),
                        fontSize = tvFontSize,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            val ruleWidth = if (isCompactMobile) {
                (containerWidth * 0.62f).coerceIn(190.dp, 250.dp)
            } else {
                (containerWidth * 0.32f).coerceIn(210.dp, 340.dp)
            }
            Box(
                modifier = Modifier
                    .width(ruleWidth)
                    .height(1.dp)
                    .clipToBounds()
                    .graphicsLayer {
                        scaleX = ruleScaleX.value
                        transformOrigin = TransformOrigin.Center
                    }
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.38f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            ) {
                val shineWidthPx = with(density) { (ruleWidth * 0.36f).toPx() }
                val totalPx = with(density) { ruleWidth.toPx() }
                val startX = -shineWidthPx * 1.3f
                val endX = totalPx * 1.3f
                Box(
                    modifier = Modifier
                        .width(ruleWidth * 0.36f)
                        .height(1.dp)
                        .offset {
                            val shineX = startX + (endX - startX) * ruleShineProgress.value
                            IntOffset(shineX.roundToInt(), 0)
                        }
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.95f),
                                    Color.Transparent,
                                ),
                            ),
                        ),
                )
            }

            Spacer(Modifier.height(24.dp))

            val brandW = if (isCompactMobile) {
                (containerWidth * 0.25f).coerceIn(82.dp, 98.dp)
            } else {
                (containerWidth * 0.115f).coerceIn(86.dp, 146.dp)
            }
            val brandH = if (isCompactMobile) {
                (containerWidth * 0.155f).coerceIn(50.dp, 62.dp)
            } else {
                (containerWidth * 0.068f).coerceIn(54.dp, 80.dp)
            }
            val brandGap = if (isCompactMobile) 8.dp else 14.dp

            FlowRow(
                modifier = if (isCompactMobile) Modifier.widthIn(max = 316.dp) else Modifier,
                horizontalArrangement = Arrangement.spacedBy(brandGap, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(brandGap),
                maxItemsInEachRow = if (isCompactMobile) 3 else FEATURED_COUNT,
            ) {
                featured.forEachIndexed { idx, item ->
                    val prog = brandProgress[idx].value
                    FeaturedBrandTile(
                        item = item,
                        width = brandW,
                        height = brandH,
                        isMobile = isCompactMobile,
                        modifier = Modifier.graphicsLayer {
                            alpha = prog
                            translationY = (1f - prog) * with(density) { 12.dp.toPx() }
                            val s = 0.96f + 0.04f * prog
                            scaleX = s
                            scaleY = s
                        },
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            val pulseTransition = rememberInfiniteTransition(label = "liveDotPulse")
            val pulseFracState = pulseTransition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1_500, easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "pulseFrac",
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier.graphicsLayer {
                    alpha = liveFooterProgress.value
                    translationY = (1f - liveFooterProgress.value) * with(density) { 6.dp.toPx() }
                },
            ) {
                Box(
                    modifier = Modifier.size(14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!reducedMotion) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .graphicsLayer {
                                    val frac = pulseFracState.value
                                    val s = 1f + frac * 2.2f
                                    scaleX = s
                                    scaleY = s
                                    alpha = (1f - frac) * 0.55f
                                }
                                .clip(CircleShape)
                                .background(Color(0xFFF2564B)),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF2564B)),
                    )
                }

                Text(
                    text = "ALWAYS ON",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.8.sp,
                )
            }
        }

        // Subtle skip hint at bottom
        Text(
            text = if (isCompactMobile) "Tap anywhere to continue" else "Press OK or click anywhere to continue",
            color = Color.White.copy(alpha = 0.36f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.5.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 22.dp)
                .graphicsLayer { alpha = skipHintAlpha.value },
        )
    }
}

@Composable
private fun MarqueeWallRow(
    items: List<IntroChannelLogo>,
    tileWidth: Dp,
    gap: Dp,
    durationMs: Int,
    reverse: Boolean,
    rowAlpha: Float,
    reducedMotion: Boolean,
    isMobile: Boolean,
) {
    val density = LocalDensity.current
    val singleTrackWidthDp = (tileWidth + gap) * items.size
    val totalTrackWidthDp = singleTrackWidthDp * 2
    val singleTrackWidthPx = with(density) { singleTrackWidthDp.toPx() }

    val transition = rememberInfiniteTransition(label = "wallMarquee")
    val progressState: State<Float> = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "marqueeProgress",
    )

    val tileShape = remember(isMobile) { RoundedCornerShape(if (isMobile) 10.dp else 12.dp) }
    val tilePadding = if (isMobile) 9.dp else 12.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(rowAlpha)
            .clipToBounds(),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier
                .wrapContentWidth(align = Alignment.Start, unbounded = true)
                .requiredWidth(totalTrackWidthDp)
                .graphicsLayer {
                    val p = progressState.value
                    this.translationX = when {
                        reducedMotion -> 0f
                        reverse -> -singleTrackWidthPx + singleTrackWidthPx * p
                        else -> -singleTrackWidthPx * p
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            val doubled = remember(items) { items + items }
            doubled.forEach { item ->
                Box(
                    modifier = Modifier
                        .width(tileWidth)
                        .aspectRatio(16f / 9f)
                        .clip(tileShape)
                        .background(WALL_TILE_BRUSH)
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.16f),
                            shape = tileShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    ChannelLogoImage(
                        logoUrl = item.logo,
                        channelName = item.name,
                        modifier = Modifier.fillMaxSize(),
                        shape = tileShape,
                        backgroundColor = Color.Transparent,
                        padding = tilePadding,
                    )
                }
            }
        }
    }
}

@Composable
private fun FeaturedBrandTile(
    item: IntroChannelLogo,
    width: Dp,
    height: Dp,
    isMobile: Boolean,
    modifier: Modifier = Modifier,
) {
    val tileShape = remember(isMobile) { RoundedCornerShape(if (isMobile) 11.dp else 13.dp) }
    Box(
        modifier = modifier
            .size(width = width, height = height)
            .clip(tileShape)
            .background(FEATURED_BRAND_BRUSH)
            .border(1.dp, Color.White.copy(alpha = 0.42f), tileShape),
        contentAlignment = Alignment.Center,
    ) {
        ChannelLogoImage(
            logoUrl = item.logo,
            channelName = item.name,
            modifier = Modifier.fillMaxSize(),
            shape = tileShape,
            backgroundColor = Color.Transparent,
            padding = if (isMobile) 7.dp else 10.dp,
        )
    }
}

private fun isReducedMotionEnabled(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }.getOrDefault(false)
}
