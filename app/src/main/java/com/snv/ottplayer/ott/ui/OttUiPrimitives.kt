package com.snv.ottplayer.ott.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.snv.ottplayer.ott.data.OttImageUrlHelper
import com.snv.ottplayer.ott.model.MediaType
import com.snv.ottplayer.ott.model.UnifiedMedia
import com.snv.ottplayer.ott.model.VodWatchProgressItem
import java.util.Locale

internal object OttStudioPalette {
    val Background = Color(0xFF090A0D)
    val CardSurface = Color(0xFF14151B)
    val CardElevated = Color(0xFF1C1E26)
    val NavBarGlass = Color(0xEB15171F)

    val StarkWhite = Color(0xFFFFFFFF)
    val DarkInk = Color(0xFF090A0D)
    val GlassFill = Color(0x24FFFFFF)
    val BorderHairline = Color(0x12FFFFFF)
    val BorderStrong = Color(0x33FFFFFF)

    val BrandRed = Color(0xFFE50914)
    val Accent = StarkWhite
    val ImdbYellow = Color(0xFFF5C518)
    val Emerald = Color(0xFF22C55E)
    val Danger = Color(0xFFEF4444)

    val TextPrimary = Color(0xFFFAFAFA)
    val TextSecondary = Color(0xB8FFFFFF)
    val TextMuted = Color(0x75FFFFFF)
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
            instance ?: ImageLoader.Builder(context.applicationContext)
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
                        .maxSizePercent(0.25)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(context.applicationContext.cacheDir.resolve("ott_image_cache"))
                        .maxSizeBytes(250L * 1024L * 1024L)
                        .build()
                }
                .build()
                .also { instance = it }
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
            isPressed -> 0.97f
            isFocused -> 1.05f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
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
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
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
            )
        }
        if (!trailingCount.isNullOrBlank()) {
            Text(
                text = trailingCount,
                color = OttStudioPalette.TextMuted,
                fontSize = 12.sp,
            )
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
@Composable
internal fun OttPosterCard(
    media: UnifiedMedia,
    cardWidth: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }
    val shimmerBrush = rememberOttShimmerBrush()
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
            isPressed -> 0.97f
            isFocused -> 1.08f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "posterScale_${media.id}",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) OttStudioPalette.StarkWhite else OttStudioPalette.BorderHairline,
        animationSpec = tween(150),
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
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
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
                        .crossfade(200)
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
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(shimmerBrush),
                )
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

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = media.title,
                color = OttStudioPalette.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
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
    val shimmer = rememberOttShimmerBrush()
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    var isLoadingLogo by remember(channel.id) { mutableStateOf(channel.poster.isNotBlank()) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "ottLiveCard_${channel.id}",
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
                color = if (isFocused) OttStudioPalette.StarkWhite else OttStudioPalette.BorderHairline,
                shape = RoundedCornerShape(12.dp),
            )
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
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(channel.poster)
                        .crossfade(200)
                        .bitmapConfig(Bitmap.Config.RGB_565)
                        .build(),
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
                Box(modifier = Modifier.fillMaxSize().background(shimmer))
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

@Composable
internal fun OttContinueWatchingCard(
    item: VodWatchProgressItem,
    cardWidth: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }
    val shimmer = rememberOttShimmerBrush()
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    var isLoadingImg by remember(item.mediaId) { mutableStateOf(true) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "cwScale_${item.mediaId}",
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
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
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
                    color = if (isFocused) OttStudioPalette.StarkWhite else OttStudioPalette.BorderHairline,
                    shape = RoundedCornerShape(12.dp),
                ),
        ) {
            val art = OttImageUrlHelper.optimizeBackdrop(item.backdrop.ifBlank { item.poster })
            if (art.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(art)
                        .crossfade(200)
                        .bitmapConfig(Bitmap.Config.RGB_565)
                        .build(),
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
                Box(modifier = Modifier.fillMaxSize().background(shimmer))
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.55f to Color(0x44000000),
                            1f to Color(0xCC090A0D),
                        ),
                    ),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xB8090A0D))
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
