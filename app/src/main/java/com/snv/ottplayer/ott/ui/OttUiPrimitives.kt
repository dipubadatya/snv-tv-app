package com.snv.ottplayer.ott.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Size as CoilSize
import coil.transform.Transformation
import com.snv.ottplayer.ott.data.OttImageUrlHelper
import com.snv.ottplayer.ott.model.MediaType
import com.snv.ottplayer.ott.model.UnifiedMedia
import com.snv.ottplayer.ott.model.VodWatchProgressItem
import java.util.Locale

internal object OttStudioPalette {
    val Background = Color(0xFF07080C)
    val CardSurface = Color(0xFF121520)
    val CardElevated = Color(0xFF1B2030)
    val NavBarGlass = Color(0xEC111524)

    val GlassTop = Color(0xE01F2437)
    val GlassBottom = Color(0xEC0E111C)
    val GlassFillBrush = Brush.verticalGradient(listOf(GlassTop, GlassBottom))
    val SpecularRimBrush = Brush.verticalGradient(
        listOf(Color(0x528B95FF), Color(0x2838BDF8), Color.White.copy(alpha = 0.08f)),
    )
    val SpecularRimSubtleBrush = Brush.verticalGradient(
        listOf(Color(0x3D8B95FF), Color.White.copy(alpha = 0.06f)),
    )

    val StarkWhite = Color(0xFFFFFFFF)
    val DarkInk = Color(0xFF07080C)
    val GlassFill = Color(0x28FFFFFF)
    val BorderHairline = Color(0x16FFFFFF)
    val BorderStrong = Color(0x36FFFFFF)

    val BrandRed = Color(0xFFE50914)
    val Accent = StarkWhite
    val ImdbYellow = Color(0xFFF5C518)
    val Emerald = Color(0xFF22C55E)
    val Danger = Color(0xFFF87171)

    val TextPrimary = Color(0xFFF9FAFB)
    val TextSecondary = Color(0xFFD6DCE8)
    val TextMuted = Color(0xB3B8C1D4)
}

internal object OttSoftBackdropBlurTransformation : Transformation {
    override val cacheKey: String = "snv_soft_backdrop_blur_v1"

    override suspend fun transform(input: Bitmap, size: CoilSize): Bitmap {
        val targetW = 144
        val aspect = input.height.toFloat() / input.width.coerceAtLeast(1)
        val targetH = (targetW * aspect).toInt().coerceIn(64, 180)
        val scaled = Bitmap.createScaledBitmap(input, targetW, targetH, true)
        val working = if (scaled.config == Bitmap.Config.ARGB_8888 && scaled.isMutable) {
            scaled
        } else {
            scaled.copy(Bitmap.Config.ARGB_8888, true).also {
                if (scaled !== input) scaled.recycle()
            }
        }
        applySeparableBoxBlur(working, radius = 10, passes = 2)
        return working
    }

    private fun applySeparableBoxBlur(bitmap: Bitmap, radius: Int, passes: Int) {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 2 || h < 2 || radius < 1) return
        val pixels = IntArray(w * h)
        val temp = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val window = radius * 2 + 1

        repeat(passes) {
            for (y in 0 until h) {
                val rowOff = y * w
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (dx in -radius..radius) {
                    val c = pixels[rowOff + dx.coerceIn(0, w - 1)]
                    rSum += (c shr 16) and 0xFF
                    gSum += (c shr 8) and 0xFF
                    bSum += c and 0xFF
                }
                for (x in 0 until w) {
                    val a = (pixels[rowOff + x] ushr 24) and 0xFF
                    temp[rowOff + x] = (a shl 24) or ((rSum / window) shl 16) or ((gSum / window) shl 8) or (bSum / window)
                    val oldPx = pixels[rowOff + (x - radius).coerceIn(0, w - 1)]
                    val newPx = pixels[rowOff + (x + radius + 1).coerceIn(0, w - 1)]
                    rSum += ((newPx shr 16) and 0xFF) - ((oldPx shr 16) and 0xFF)
                    gSum += ((newPx shr 8) and 0xFF) - ((oldPx shr 8) and 0xFF)
                    bSum += (newPx and 0xFF) - (oldPx and 0xFF)
                }
            }
            for (x in 0 until w) {
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (dy in -radius..radius) {
                    val c = temp[dy.coerceIn(0, h - 1) * w + x]
                    rSum += (c shr 16) and 0xFF
                    gSum += (c shr 8) and 0xFF
                    bSum += c and 0xFF
                }
                for (y in 0 until h) {
                    val idx = y * w + x
                    val a = (temp[idx] ushr 24) and 0xFF
                    pixels[idx] = (a shl 24) or ((rSum / window) shl 16) or ((gSum / window) shl 8) or (bSum / window)
                    val oldPx = temp[(y - radius).coerceIn(0, h - 1) * w + x]
                    val newPx = temp[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                    rSum += ((newPx shr 16) and 0xFF) - ((oldPx shr 16) and 0xFF)
                    gSum += ((newPx shr 8) and 0xFF) - ((oldPx shr 8) and 0xFF)
                    bSum += (newPx and 0xFF) - (oldPx and 0xFF)
                }
            }
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }
}

internal object OttMotion {
    val DecelEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    const val FOCUS_DURATION_MS = 140
    const val TAB_ENTER_MS = 190
    const val TAB_EXIT_MS = 120
    const val FOCUS_SCALE = 1.06f
    const val PRESS_SCALE = 0.97f
}

internal fun Activity.applySmoothOpenTransition() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        overrideActivityTransition(
            Activity.OVERRIDE_TRANSITION_OPEN,
            android.R.anim.fade_in,
            android.R.anim.fade_out,
        )
    } else {
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }
}

internal fun Activity.applySmoothCloseTransition() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        overrideActivityTransition(
            Activity.OVERRIDE_TRANSITION_CLOSE,
            android.R.anim.fade_in,
            android.R.anim.fade_out,
        )
    } else {
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }
}

object OttCoilImageLoader {
    @Volatile
    private var instance: ImageLoader? = null

    @Volatile
    private var sharedOkHttpClient: okhttp3.OkHttpClient? = null

    fun configureHttpClient(client: okhttp3.OkHttpClient) {
        sharedOkHttpClient = client
    }

    fun get(context: Context): ImageLoader {
        instance?.let { return it }
        return synchronized(this) {
            instance ?: run {
                val profile = com.snv.ottplayer.player.config.DeviceCapabilityDetector.detect(context)
                val memPercent = if (profile.isLowRam || profile.totalRamMb <= 2048L) 0.14 else 0.22
                val diskBytes = if (profile.isLowRam || profile.totalRamMb <= 2048L) {
                    120L * 1024L * 1024L
                } else {
                    250L * 1024L * 1024L
                }
                ImageLoader.Builder(context.applicationContext)
                    .apply {
                        sharedOkHttpClient?.let { okHttpClient(it) }
                    }
                    .crossfade(200)
                    .bitmapConfig(Bitmap.Config.RGB_565)
                    .allowHardware(true)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCache {
                        MemoryCache.Builder(context.applicationContext)
                            .maxSizePercent(memPercent)
                            .build()
                    }
                    .diskCache {
                        DiskCache.Builder()
                            .directory(context.applicationContext.cacheDir.resolve("ott_image_cache"))
                            .maxSizeBytes(diskBytes)
                            .build()
                    }
                    .build()
                    .also { instance = it }
            }
        }
    }

    fun trimMemory(aggressive: Boolean = false) {
        val loader = instance ?: return
        runCatching {
            if (aggressive) {
                loader.memoryCache?.clear()
            } else {
                val mem = loader.memoryCache ?: return@runCatching
                if (mem.size > mem.maxSize / 2) {
                    mem.trimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
                }
            }
        }
    }

    /**
     * Preloads the first 10 poster artworks per row into Coil memory/disk cache using RGB_565 bitmaps.
     */
    fun preloadPosters(context: Context, items: List<UnifiedMedia>, count: Int = 10) {
        if (items.isEmpty()) return
        val appCtx = context.applicationContext
        val loader = get(appCtx)
        items.take(count).forEach { media ->
            val url = OttImageUrlHelper.optimizePoster(media.poster)
            if (url.isNotBlank()) {
                val request = ImageRequest.Builder(appCtx)
                    .data(url)
                    .bitmapConfig(Bitmap.Config.RGB_565)
                    .allowHardware(true)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
                loader.enqueue(request)
            }
        }
    }
}

@Composable
internal fun rememberOttShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "ottShimmer")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ottShimmerShift",
    )
    return Brush.linearGradient(
        colors = listOf(
            Color(0xFF14151B),
            Color(0xFF21242F),
            Color(0xFF14151B),
        ),
        start = Offset(shift - 340f, 0f),
        end = Offset(shift, 200f),
    )
}

/**
 * Self-stopping shimmer placeholder. Compose only inside an active loading guard
 * so its InfiniteTransition stops and disposes the moment the content loads.
 */
@Composable
internal fun OttShimmerBox(modifier: Modifier = Modifier) {
    val brush = rememberOttShimmerBrush()
    Box(modifier = modifier.background(brush))
}

@Composable
internal fun OttPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filledWhite: Boolean = true,
    icon: ImageVector? = null,
    height: Dp = 48.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val isFocused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> OttMotion.PRESS_SCALE
            isFocused -> 1.04f
            else -> 1f
        },
        animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
        label = "ottBtnScale",
    )
    val bg = if (filledWhite) OttStudioPalette.StarkWhite else OttStudioPalette.GlassFill
    val contentColor = if (filledWhite) OttStudioPalette.DarkInk else OttStudioPalette.TextPrimary
    val border = if (isFocused) OttStudioPalette.StarkWhite else if (filledWhite) Color.Transparent else OttStudioPalette.BorderStrong

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        modifier = modifier
            .height(height)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(bg)
            .border(if (isFocused) 2.dp else 1.dp, border, CircleShape)
            .pointerHoverIcon(PointerIcon.Hand)
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 22.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = label,
            color = contentColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.01).em,
            maxLines = 1,
        )
    }
}

@Composable
internal fun OttSectionHeader(
    title: String,
    trailingCount: String? = null,
    onSeeAllClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    val headerModifier = if (onSeeAllClick != null) {
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .then(
                if (isFocused) {
                    Modifier
                        .background(Color(0xFF16181F))
                        .border(1.5.dp, Color.White.copy(alpha = 0.75f), RoundedCornerShape(10.dp))
                } else {
                    Modifier
                },
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onSeeAllClick,
            )
            .padding(vertical = 2.dp)
    } else {
        modifier.fillMaxWidth()
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = headerModifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(18.dp)
                    .clip(CircleShape)
                    .background(OttStudioPalette.StarkWhite),
            )
            Text(
                text = title,
                color = OttStudioPalette.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.02).em,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!trailingCount.isNullOrBlank()) {
                Text(
                    text = trailingCount,
                    color = OttStudioPalette.TextMuted,
                    fontSize = 12.sp,
                )
            }
            if (onSeeAllClick != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(if (isFocused) OttStudioPalette.StarkWhite else Color(0xFF191C24))
                        .border(
                            width = 1.dp,
                            color = if (isFocused) Color.White else Color.White.copy(alpha = 0.14f),
                            shape = CircleShape,
                        ),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = "See all $title",
                        tint = if (isFocused) OttStudioPalette.DarkInk else OttStudioPalette.TextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun ImdbRatingBadge(rating: Double) {
    if (rating <= 0.0) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(OttStudioPalette.ImdbYellow)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(
                text = "IMDb",
                color = Color.Black,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        Text(
            text = String.format(Locale.US, "%.1f", rating),
            color = OttStudioPalette.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * Rounded 12dp poster card with:
 * - Shimmer placeholder while loading (never blank)
 * - Automatic 1x retry fallback to secondary/backdrop URL on error
 * - Smooth 1.08x TV remote focus scale + outer luminous glow border
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OttPosterCard(
    media: UnifiedMedia,
    cardWidth: Dp,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    val isPressed by interaction.collectIsPressedAsState()

    val primaryPoster = remember(media.id, media.poster) { OttImageUrlHelper.optimizePoster(media.poster) }
    val fallbackUrl = remember(media.id, media.fallbackPoster, media.backdrop) {
        listOf(media.fallbackPoster, media.backdrop)
            .map { OttImageUrlHelper.optimizePoster(it) }
            .firstOrNull { it.isNotBlank() && it != primaryPoster }
    }
    var triedFallback by remember(media.id) { mutableStateOf(false) }
    var isLoadingImg by remember(media.id) { mutableStateOf(primaryPoster.isNotBlank()) }
    var imgFailedCompletely by remember(media.id) { mutableStateOf(primaryPoster.isBlank() && fallbackUrl.isNullOrBlank()) }

    val activeUrl = if (triedFallback) fallbackUrl.orEmpty() else primaryPoster

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> OttMotion.PRESS_SCALE
            isFocused -> OttMotion.FOCUS_SCALE
            else -> 1f
        },
        animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
        label = "posterScale_${media.id}",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) OttStudioPalette.StarkWhite else OttStudioPalette.BorderHairline,
        animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
        label = "posterBorder_${media.id}",
    )

    Column(
        modifier = modifier
            .width(cardWidth)
            .zIndex(if (isFocused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .pointerHoverIcon(PointerIcon.Hand)
            .focusable(interactionSource = interaction)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick?.let { callback ->
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        callback()
                    }
                },
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .drawBehind {
                    if (isFocused) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.28f),
                            cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                            style = Stroke(width = 6.dp.toPx()),
                        )
                    }
                }
                .clip(RoundedCornerShape(12.dp))
                .background(OttStudioPalette.CardSurface)
                .border(
                    width = if (isFocused) 2.dp else 1.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(12.dp),
                ),
        ) {
            if (activeUrl.isNotBlank() && !imgFailedCompletely) {
                val request = remember(activeUrl) {
                    ImageRequest.Builder(context)
                        .data(activeUrl)
                        .crossfade(160)
                        .bitmapConfig(Bitmap.Config.RGB_565)
                        .allowHardware(true)
                        .build()
                }
                AsyncImage(
                    model = request,
                    imageLoader = imageLoader,
                    contentDescription = media.title,
                    contentScale = ContentScale.Crop,
                    onLoading = { isLoadingImg = true },
                    onSuccess = {
                        isLoadingImg = false
                        imgFailedCompletely = false
                    },
                    onError = {
                        if (!triedFallback && !fallbackUrl.isNullOrBlank()) {
                            triedFallback = true
                            isLoadingImg = true
                        } else {
                            isLoadingImg = false
                            imgFailedCompletely = true
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (isLoadingImg && !imgFailedCompletely) {
                OttShimmerBox(modifier = Modifier.fillMaxSize())
            } else if (imgFailedCompletely) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Movie,
                            contentDescription = null,
                            tint = OttStudioPalette.TextMuted,
                            modifier = Modifier.size(28.dp),
                        )
                        Text(
                            text = media.title,
                            color = OttStudioPalette.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = media.title,
                color = OttStudioPalette.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.01).em,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (media.rating > 0.0) {
                    Text(
                        text = "★ ${String.format(Locale.US, "%.1f", media.rating)}",
                        color = OttStudioPalette.ImdbYellow,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                val yearOrType = media.year?.toString() ?: when (media.type) {
                    MediaType.MOVIE -> "Movie"
                    MediaType.SERIES -> "Series"
                    MediaType.ANIME -> "Anime"
                    MediaType.KIDS -> "Kids"
                    MediaType.LIVE_TV -> "Live TV"
                    MediaType.UNKNOWN -> ""
                }
                if (yearOrType.isNotEmpty()) {
                    Text(
                        text = yearOrType,
                        color = OttStudioPalette.TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Live TV channel card for the dedicated Live TV tab inside Movies & Series (sources strictly from ott.repositories).
 */
@Composable
internal fun OttLiveChannelCard(
    channel: UnifiedMedia,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    val isPressed by interaction.collectIsPressedAsState()
    var isLoadingLogo by remember(channel.id) { mutableStateOf(channel.poster.isNotBlank()) }

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> OttMotion.PRESS_SCALE
            isFocused -> OttMotion.FOCUS_SCALE
            else -> 1f
        },
        animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
        label = "ottLiveCard_${channel.id}",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) OttStudioPalette.StarkWhite else OttStudioPalette.BorderHairline,
        animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
        label = "ottLiveBorder_${channel.id}",
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .zIndex(if (isFocused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(12.dp))
            .background(if (isFocused) OttStudioPalette.CardElevated else OttStudioPalette.CardSurface)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(12.dp),
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF1A1D26)),
            contentAlignment = Alignment.Center,
        ) {
            if (channel.poster.isNotBlank()) {
                val request = remember(channel.poster) {
                    ImageRequest.Builder(context)
                        .data(channel.poster)
                        .crossfade(160)
                        .bitmapConfig(Bitmap.Config.RGB_565)
                        .allowHardware(true)
                        .build()
                }
                AsyncImage(
                    model = request,
                    imageLoader = imageLoader,
                    contentDescription = channel.title,
                    contentScale = ContentScale.Fit,
                    onLoading = { isLoadingLogo = true },
                    onSuccess = { isLoadingLogo = false },
                    onError = { isLoadingLogo = false },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp),
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.LiveTv,
                    contentDescription = null,
                    tint = OttStudioPalette.TextMuted,
                    modifier = Modifier.size(28.dp),
                )
            }
            if (isLoadingLogo) {
                OttShimmerBox(modifier = Modifier.fillMaxSize())
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(Color(0xB8090A0D))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(OttStudioPalette.Emerald),
                )
                Text(
                    text = "LIVE",
                    color = OttStudioPalette.TextPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = channel.title,
                color = OttStudioPalette.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (channel.channelGroup.isNotBlank()) {
                Text(
                    text = channel.channelGroup,
                    color = OttStudioPalette.TextMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OttContinueWatchingCard(
    item: VodWatchProgressItem,
    cardWidth: Dp,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    val isPressed by interaction.collectIsPressedAsState()
    val art = remember(item.mediaId, item.backdrop, item.poster) {
        OttImageUrlHelper.optimizeBackdrop(item.backdrop.ifBlank { item.poster })
    }
    var isLoadingImg by remember(item.mediaId, art) { mutableStateOf(art.isNotBlank()) }

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> OttMotion.PRESS_SCALE
            isFocused -> OttMotion.FOCUS_SCALE
            else -> 1f
        },
        animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
        label = "cwScale_${item.mediaId}",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) OttStudioPalette.StarkWhite else OttStudioPalette.BorderHairline,
        animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
        label = "cwBorder_${item.mediaId}",
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .width(cardWidth)
            .zIndex(if (isFocused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .pointerHoverIcon(PointerIcon.Hand)
            .focusable(interactionSource = interaction)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick?.let { callback ->
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        callback()
                    }
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(OttStudioPalette.CardSurface)
                .border(
                    width = if (isFocused) 2.dp else 1.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(12.dp),
                ),
        ) {
            if (art.isNotBlank()) {
                val request = remember(art) {
                    ImageRequest.Builder(context)
                        .data(art)
                        .crossfade(160)
                        .bitmapConfig(Bitmap.Config.RGB_565)
                        .allowHardware(true)
                        .build()
                }
                AsyncImage(
                    model = request,
                    imageLoader = imageLoader,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    onLoading = { isLoadingImg = true },
                    onSuccess = { isLoadingImg = false },
                    onError = { isLoadingImg = false },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (isLoadingImg && art.isNotBlank()) {
                OttShimmerBox(modifier = Modifier.fillMaxSize())
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.48f to Color(0x4E000000),
                            1f to Color(0xEB07080C),
                        ),
                    ),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xCC0A0C12))
                    .border(1.dp, OttStudioPalette.SpecularRimSubtleBrush, RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text(
                    text = item.remainingLabel,
                    color = OttStudioPalette.TextPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0x99090A0D)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = "Resume",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(10.dp),
            ) {
                Text(
                    text = item.title,
                    color = OttStudioPalette.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(item.progressFraction)
                            .background(OttStudioPalette.StarkWhite),
                    )
                }
            }
        }
    }
}

@Composable
internal fun OttStatusChip(
    text: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
) {
    Surface(
        color = if (highlight) OttStudioPalette.StarkWhite else OttStudioPalette.CardElevated,
        shape = CircleShape,
        border = BorderStroke(
            width = 1.dp,
            color = if (highlight) OttStudioPalette.StarkWhite else OttStudioPalette.BorderHairline,
        ),
        shadowElevation = 0.dp,
        modifier = modifier,
    ) {
        Text(
            text = text,
            color = if (highlight) OttStudioPalette.DarkInk else OttStudioPalette.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
internal fun OttPosterContextMenuDialog(
    media: UnifiedMedia,
    isInLibrary: Boolean,
    isWatched: Boolean,
    onToggleLibrary: () -> Unit,
    onToggleWatched: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }
    val firstFocus = remember { FocusRequester() }
    val posterUrl = remember(media.id, media.poster, media.backdrop) {
        OttImageUrlHelper.optimizePoster(media.poster.ifBlank { media.backdrop })
    }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(media.id) {
        visible = true
        runCatching { firstFocus.requestFocus() }
    }
    val cardScale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.94f,
        animationSpec = tween(durationMillis = 160, easing = OttMotion.DecelEasing),
        label = "posterHoldScale",
    )
    val cardAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 150, easing = OttMotion.DecelEasing),
        label = "posterHoldAlpha",
    )

    val subtitleLabel = remember(media.year, media.type) {
        media.year?.toString() ?: when (media.type) {
            MediaType.SERIES -> "Series"
            MediaType.ANIME -> "Anime"
            MediaType.KIDS -> "Kids"
            MediaType.MOVIE -> "Movie"
            else -> ""
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xC205060A))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        ) {
            if (posterUrl.isNotBlank()) {
                val ambientReq = remember(posterUrl) {
                    ImageRequest.Builder(context)
                        .data(posterUrl)
                        .size(160)
                        .transformations(OttSoftBackdropBlurTransformation)
                        .bitmapConfig(Bitmap.Config.ARGB_8888)
                        .allowHardware(false)
                        .crossfade(180)
                        .build()
                }
                AsyncImage(
                    model = ambientReq,
                    imageLoader = imageLoader,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.15f
                            scaleY = 1.15f
                            alpha = cardAlpha
                        },
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color(0xA606070B),
                                0.5f to Color(0xB806070B),
                                1f to Color(0xDE06070B),
                            ),
                        ),
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 32.dp)
                    .widthIn(min = 244.dp, max = 310.dp)
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                        alpha = cardAlpha
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .width(184.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(OttStudioPalette.CardSurface)
                        .border(1.dp, OttStudioPalette.SpecularRimBrush, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (posterUrl.isNotBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(posterUrl)
                                .crossfade(160)
                                .bitmapConfig(Bitmap.Config.RGB_565)
                                .allowHardware(true)
                                .build(),
                            imageLoader = imageLoader,
                            contentDescription = media.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Movie,
                            contentDescription = null,
                            tint = OttStudioPalette.TextMuted,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = media.title,
                    color = OttStudioPalette.TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.01).em,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitleLabel.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = subtitleLabel,
                        color = OttStudioPalette.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(Modifier.height(18.dp))

                OttHoldMenuContainer {
                    OttHoldMenuRow(
                        label = if (isInLibrary) "Added to library" else "Add to library",
                        icon = if (isInLibrary) Icons.Outlined.Check else Icons.Outlined.Add,
                        accentTint = if (isInLibrary) OttStudioPalette.Emerald else OttStudioPalette.TextPrimary,
                        modifier = Modifier.focusRequester(firstFocus),
                        onClick = {
                            onToggleLibrary()
                            onDismiss()
                        },
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    OttHoldMenuRow(
                        label = if (isWatched) "Marked as watched" else "Mark as watched",
                        icon = Icons.Outlined.CheckCircle,
                        accentTint = if (isWatched) OttStudioPalette.Emerald else OttStudioPalette.TextPrimary,
                        onClick = {
                            onToggleWatched()
                            onDismiss()
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun OttContinueWatchingContextMenuDialog(
    item: VodWatchProgressItem,
    isWatched: Boolean,
    onGoToDetails: () -> Unit,
    onPlayManually: () -> Unit,
    onStartFromBeginning: () -> Unit,
    onToggleWatched: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }
    val firstFocus = remember { FocusRequester() }
    val art = remember(item.mediaId, item.backdrop, item.poster) {
        OttImageUrlHelper.optimizeBackdrop(item.backdrop.ifBlank { item.poster })
    }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(item.mediaId) {
        visible = true
        runCatching { firstFocus.requestFocus() }
    }
    val cardScale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.94f,
        animationSpec = tween(durationMillis = 160, easing = OttMotion.DecelEasing),
        label = "cwHoldScale",
    )
    val cardAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 150, easing = OttMotion.DecelEasing),
        label = "cwHoldAlpha",
    )

    val typeLabel = when {
        item.subtitle.isNotBlank() -> item.subtitle
        item.mediaType == MediaType.SERIES -> "Series"
        item.mediaType == MediaType.ANIME -> "Anime"
        item.mediaType == MediaType.KIDS -> "Kids"
        else -> "Movie"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xC205060A))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        ) {
            if (art.isNotBlank()) {
                val ambientReq = remember(art) {
                    ImageRequest.Builder(context)
                        .data(art)
                        .size(160)
                        .transformations(OttSoftBackdropBlurTransformation)
                        .bitmapConfig(Bitmap.Config.ARGB_8888)
                        .allowHardware(false)
                        .crossfade(180)
                        .build()
                }
                AsyncImage(
                    model = ambientReq,
                    imageLoader = imageLoader,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.15f
                            scaleY = 1.15f
                            alpha = cardAlpha
                        },
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color(0xA606070B),
                                0.5f to Color(0xB806070B),
                                1f to Color(0xDE06070B),
                            ),
                        ),
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 28.dp)
                    .widthIn(min = 264.dp, max = 336.dp)
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                        alpha = cardAlpha
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(OttStudioPalette.CardSurface)
                        .border(1.dp, OttStudioPalette.SpecularRimBrush, RoundedCornerShape(16.dp)),
                ) {
                    if (art.isNotBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(art)
                                .crossfade(160)
                                .bitmapConfig(Bitmap.Config.RGB_565)
                                .allowHardware(true)
                                .build(),
                            imageLoader = imageLoader,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.5f to Color(0x40000000),
                                    1f to Color(0xD2090A0D),
                                ),
                            ),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xC2090A0D))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = item.remainingLabel,
                            color = OttStudioPalette.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(
                        text = item.title,
                        color = OttStudioPalette.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Color.White.copy(alpha = 0.28f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(item.progressFraction)
                                .background(OttStudioPalette.StarkWhite),
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = item.title,
                    color = OttStudioPalette.TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.01).em,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = typeLabel,
                    color = OttStudioPalette.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(18.dp))

                OttHoldMenuContainer {
                    OttHoldMenuRow(
                        label = "Go to details",
                        icon = Icons.Outlined.Info,
                        modifier = Modifier.focusRequester(firstFocus),
                        onClick = {
                            onDismiss()
                            onGoToDetails()
                        },
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    OttHoldMenuRow(
                        label = "Play manually",
                        icon = Icons.Outlined.PlayArrow,
                        onClick = {
                            onDismiss()
                            onPlayManually()
                        },
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    OttHoldMenuRow(
                        label = "Start from beginning",
                        icon = Icons.Outlined.Replay,
                        onClick = {
                            onDismiss()
                            onStartFromBeginning()
                        },
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    OttHoldMenuRow(
                        label = if (isWatched) "Marked as watched" else "Mark as watched",
                        icon = Icons.Outlined.CheckCircle,
                        accentTint = if (isWatched) OttStudioPalette.Emerald else OttStudioPalette.TextPrimary,
                        onClick = {
                            onToggleWatched()
                            onDismiss()
                        },
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    OttHoldMenuRow(
                        label = "Remove",
                        icon = Icons.Outlined.DeleteOutline,
                        accentTint = Color(0xFFF87171),
                        onClick = {
                            onRemove()
                            onDismiss()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun OttHoldMenuContainer(
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(OttStudioPalette.GlassFillBrush)
            .border(1.dp, OttStudioPalette.SpecularRimBrush, RoundedCornerShape(18.dp)),
    ) {
        content()
    }
}

@Composable
private fun OttHoldMenuRow(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentTint: Color = OttStudioPalette.TextPrimary,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .background(
                when {
                    pressed -> Color.White.copy(alpha = 0.12f)
                    focused -> Color.White.copy(alpha = 0.08f)
                    else -> Color.Transparent
                },
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Text(
            text = label,
            color = accentTint,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = accentTint,
            modifier = Modifier.size(20.dp),
        )
    }
}

private data class DustMoteSpec(
    val nx: Float,
    val ny: Float,
    val radiusDp: Float,
    val driftXDp: Float,
    val driftYDp: Float,
    val tint: Color,
)

/**
 * Hardware-accelerated Thanos-style cosmic dust disintegration wrapper.
 * Zero allocations or frame callbacks run when [isVanishing] is false.
 */
@Composable
internal fun OttDustVanishContainer(
    isVanishing: Boolean,
    targetWidth: Dp,
    onVanishComplete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!isVanishing) {
        Box(modifier = modifier.width(targetWidth)) {
            content()
        }
        return
    }

    val latestComplete by rememberUpdatedState(onVanishComplete)
    val progress = remember { Animatable(0f) }

    val particles = remember {
        val palette = listOf(
            Color(0xFFE7CA94),
            Color(0xFFBDB3A7),
            Color(0xFF9399A6),
            Color(0xFFD2A86C),
            Color(0xFF7B818E),
        )
        var seed = 0x5EED19F3L
        fun nextRand(): Float {
            seed = (seed * 1664525L + 1013904223L) and 0xFFFFFFFFL
            return ((seed ushr 8).toInt() and 0xFFFF).toFloat() / 65535f
        }
        List(48) { idx ->
            val r1 = nextRand()
            val r2 = nextRand()
            val r3 = nextRand()
            val r4 = nextRand()
            DustMoteSpec(
                nx = 0.06f + r1 * 0.90f,
                ny = 0.05f + r2 * 0.88f,
                radiusDp = 1.6f + r3 * 2.8f,
                driftXDp = 20f + r4 * 52f,
                driftYDp = -(16f + r2 * 44f),
                tint = palette[idx % palette.size],
            )
        }
    }

    LaunchedEffect(isVanishing) {
        progress.snapTo(0f)
        try {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 640,
                    easing = CubicBezierEasing(0.22f, 0.08f, 0.2f, 1f),
                ),
            )
        } finally {
            latestComplete()
        }
    }

    val p = progress.value
    val collapseFraction = ((p - 0.72f) / 0.28f).coerceIn(0f, 1f)
    val animatedWidth = targetWidth * (1f - collapseFraction)
    val cardShiftFraction = p.coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .width(animatedWidth)
            .zIndex(4f),
    ) {
        Box(modifier = Modifier.width(targetWidth)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val s = 1f - 0.045f * cardShiftFraction
                        scaleX = s
                        scaleY = s
                        translationX = (10.dp.toPx()) * cardShiftFraction
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        // Right-to-left wipe dissolution with soft feathered ash edge
                        val wipeNorm = (p / 0.78f).coerceIn(0f, 1f)
                        val waveCenter = 1.18f - wipeNorm * 1.44f
                        val startX = size.width * (waveCenter - 0.22f)
                        val endX = startX + (size.width * 0.36f).coerceAtLeast(1f)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0f to Color.Transparent,
                                0.35f to Color(0x70000000),
                                0.72f to Color(0xD8000000),
                                1f to Color.Black,
                                startX = startX,
                                endX = endX,
                            ),
                            blendMode = BlendMode.DstOut,
                        )
                    },
            ) {
                content()
            }

            // Cosmic ash / ember motes drifting outward behind the dissolve wave
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) return@Canvas
                for (i in particles.indices) {
                    val pt = particles[i]
                    val trigger = ((1.04f - pt.nx) / 1.32f).coerceIn(0f, 0.70f)
                    if (p <= trigger) continue
                    val localLife = ((p - trigger) / 0.56f).coerceIn(0f, 1f)
                    if (localLife >= 1f) continue
                    val fadeInOut = if (localLife < 0.2f) {
                        localLife / 0.2f
                    } else {
                        1f - ((localLife - 0.2f) / 0.8f)
                    }.coerceIn(0f, 1f)
                    val cx = w * pt.nx + pt.driftXDp.dp.toPx() * localLife
                    val cy = h * pt.ny + pt.driftYDp.dp.toPx() * localLife
                    val r = pt.radiusDp.dp.toPx() * (1f - 0.45f * localLife)
                    drawCircle(
                        color = pt.tint.copy(alpha = fadeInOut * 0.92f),
                        radius = r.coerceAtLeast(0.5f),
                        center = Offset(cx, cy),
                    )
                }
            }
        }
    }
}

/**
 * Unified compact spatial-glass error card used across Player, Detail, and Home screens.
 */
@Composable
internal fun OttCompactErrorCard(
    title: String,
    message: String,
    primaryLabel: String,
    onPrimaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    details: List<String> = emptyList(),
    secondaryLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
) {
    val cleanDetails = remember(details) {
        details.map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(2)
    }

    Box(
        modifier = modifier
            .widthIn(min = 272.dp, max = 380.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(OttStudioPalette.GlassFillBrush)
            .border(1.dp, OttStudioPalette.SpecularRimBrush, RoundedCornerShape(20.dp)),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0x26F87171))
                        .border(1.dp, Color(0x4DF87171), CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = Color(0xFFFCA5A5),
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = title,
                        color = OttStudioPalette.TextPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.01).em,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = message,
                        color = OttStudioPalette.TextSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (onDismiss != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, OttStudioPalette.SpecularRimSubtleBrush, CircleShape)
                            .clickable(onClick = onDismiss),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = OttStudioPalette.TextSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }

            if (cleanDetails.isNotEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x7507080C))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    cleanDetails.forEach { reason ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 5.dp)
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFCA5A5).copy(alpha = 0.85f)),
                            )
                            Text(
                                text = reason,
                                color = OttStudioPalette.TextMuted,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OttPrimaryButton(
                    label = primaryLabel,
                    filledWhite = true,
                    height = 40.dp,
                    onClick = onPrimaryClick,
                    modifier = Modifier.weight(1f),
                )
                if (!secondaryLabel.isNullOrBlank() && onSecondaryClick != null) {
                    OttPrimaryButton(
                        label = secondaryLabel,
                        filledWhite = false,
                        height = 40.dp,
                        onClick = onSecondaryClick,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
