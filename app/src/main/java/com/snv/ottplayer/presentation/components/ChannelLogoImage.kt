
package com.snv.ottplayer.presentation.components

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snv.ottplayer.OttApplication
import com.snv.ottplayer.presentation.theme.SnvColors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max

/**
 * Lightweight bounded in-memory logo cache designed for sharp, 60fps channel logos
 * across Smart TV, Desktop, and Mobile without third-party image-library bloat.
 */
object ChannelLogoCache {
    @Volatile
    private var lruCache: LruCache<String, ImageBitmap>? = null

    @Volatile
    private var sharedLogoClient: OkHttpClient? = null
    private const val FAILED_RETRY_COOLDOWN_MS = 45_000L
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<ImageBitmap?>>()
    private val failedUrlsUntil = ConcurrentHashMap<String, Long>()
    private val fetchLimiter = Semaphore(6)

    private fun getLogoClient(context: Context): OkHttpClient? {
        sharedLogoClient?.let { return it }
        val app = context.applicationContext as? OttApplication ?: return null
        synchronized(this) {
            sharedLogoClient?.let { return it }
            val created = app.container.networkClients.buildFastProbeClient(app.container.baseHttpClient)
            sharedLogoClient = created
            return created
        }
    }

    private fun getCache(context: Context): LruCache<String, ImageBitmap> {
        lruCache?.let { return it }
        synchronized(this) {
            lruCache?.let { return it }
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val isLowRam = am?.isLowRamDevice == true
            val maxKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
            val cacheKb = (maxKb / if (isLowRam) 22 else 12).coerceIn(6_144, 24_576)
            val created = object : LruCache<String, ImageBitmap>(cacheKb) {
                override fun sizeOf(key: String, value: ImageBitmap): Int {
                    return (value.width * value.height * 4) / 1024
                }
            }
            lruCache = created
            return created
        }
    }

    fun trim(aggressive: Boolean) {
        if (aggressive) {
            lruCache?.evictAll()
            failedUrlsUntil.clear()
        } else {
            val cache = lruCache ?: return
            cache.trimToSize(cache.maxSize() / 2)
            if (failedUrlsUntil.size > 300) {
                failedUrlsUntil.clear()
            }
        }
    }

    fun getCached(context: Context, url: String): ImageBitmap? {
        return getCache(context).get(url)
    }

    suspend fun load(context: Context, url: String, maxDim: Int = 240): ImageBitmap? {
        val cacheKey = if (maxDim != 240) "$url@$maxDim" else url
        val cache = getCache(context)
        cache.get(cacheKey)?.let { return it }
        val nowMs = System.currentTimeMillis()
        val retryAfterMs = failedUrlsUntil[url]
        if (retryAfterMs != null) {
            if (nowMs < retryAfterMs) return null
            failedUrlsUntil.remove(url)
        }

        val existing = inFlight[cacheKey]
        if (existing != null) {
            return existing.await()
        }

        val deferred = CompletableDeferred<ImageBitmap?>()
        val prev = inFlight.putIfAbsent(cacheKey, deferred)
        if (prev != null) {
            return prev.await()
        }

        return try {
            val bitmap = fetchLimiter.withPermit {
                withContext(Dispatchers.IO) {
                    fetchAndDecode(context, url, maxDim)
                }
            }
            if (bitmap != null) {
                cache.put(cacheKey, bitmap)
                failedUrlsUntil.remove(url)
            } else if (failedUrlsUntil.size < 600) {
                failedUrlsUntil[url] = System.currentTimeMillis() + FAILED_RETRY_COOLDOWN_MS
            }
            deferred.complete(bitmap)
            bitmap
        } catch (_: Throwable) {
            deferred.complete(null)
            null
        } finally {
            inFlight.remove(cacheKey)
        }
    }

    private fun fetchAndDecode(context: Context, url: String, maxDim: Int = 240): ImageBitmap? {
        val client = getLogoClient(context) ?: return null
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/124.0.0.0 Mobile Safari/537.36")
            .header("Accept", "image/webp,image/png,image/jpeg,image/*,*/*;q=0.8")
            .get()
            .build()

        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val bytes = resp.body?.bytes() ?: return@use null
            if (bytes.isEmpty() || bytes.size > 3 * 1024 * 1024) return@use null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@use null

            var sample = 1
            while ((bounds.outWidth / (sample * 2) >= maxDim || bounds.outHeight / (sample * 2) >= maxDim) &&
                minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 48
            ) {
                sample *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = max(1, sample)
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inScaled = false
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return@use null
            trimTransparentPadding(decoded).asImageBitmap()
        }
    }

    /**
     * Trims excessive empty/transparent margins around broadcaster PNGs so wide and square
     * channel logos fill the logo plate cleanly without tiny unreadably shrunk artwork.
     */
    private fun trimTransparentPadding(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        if (w < 16 || h < 16 || !src.hasAlpha()) return src

        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1

        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                val alpha = (pixels[rowOffset + x] ushr 24) and 0xFF
                if (alpha > 18) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        if (maxX <= minX || maxY <= minY) return src

        val padX = ((maxX - minX) * 0.04f).toInt().coerceAtLeast(1)
        val padY = ((maxY - minY) * 0.04f).toInt().coerceAtLeast(1)
        val left = (minX - padX).coerceAtLeast(0)
        val top = (minY - padY).coerceAtLeast(0)
        val right = (maxX + padX).coerceAtMost(w - 1)
        val bottom = (maxY + padY).coerceAtMost(h - 1)

        val trimmedW = right - left + 1
        val trimmedH = bottom - top + 1
        if (trimmedW >= w * 0.94f && trimmedH >= h * 0.94f) return src
        if (trimmedW < 8 || trimmedH < 8) return src

        return try {
            val cropped = Bitmap.createBitmap(src, left, top, trimmedW, trimmedH)
            if (cropped != src) src.recycle()
            cropped
        } catch (_: Throwable) {
            src
        }
    }
}

@Composable
fun ShowArtworkImage(
    artworkUrl: String?,
    fallbackLogoUrl: String?,
    title: String,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
) {
    val context = LocalContext.current
    val resolvedUrl = artworkUrl?.takeIf { it.isNotBlank() }
    var artworkBitmap by remember(resolvedUrl) {
        mutableStateOf(resolvedUrl?.let { ChannelLogoCache.getCached(context, "$it@360") })
    }

    LaunchedEffect(resolvedUrl) {
        if (!resolvedUrl.isNullOrBlank() && artworkBitmap == null) {
            artworkBitmap = ChannelLogoCache.load(context, resolvedUrl, maxDim = 360)
        }
    }

    val loaded = artworkBitmap
    if (loaded != null) {
        Image(
            bitmap = loaded,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.High,
            modifier = modifier
                .clip(shape)
                .background(Color(0xFF0F172A)),
        )
    } else if (!fallbackLogoUrl.isNullOrBlank()) {
        ChannelLogoImage(
            logoUrl = fallbackLogoUrl,
            channelName = title,
            shape = shape,
            backgroundColor = Color(0xFFF8FAFC),
            padding = 5.dp,
            modifier = modifier,
        )
    } else {
        Box(
            modifier = modifier
                .clip(shape)
                .background(Color(0xFF1E293B)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = buildChannelMonogram(title),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun ChannelLogoImage(
    logoUrl: String?,
    channelName: String,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp),
    backgroundColor: Color = SnvColors.LogoPlateLight,
    padding: Dp = 4.dp,
) {
    val context = LocalContext.current
    var bitmap by remember(logoUrl) {
        mutableStateOf(logoUrl?.let { ChannelLogoCache.getCached(context, it) })
    }

    LaunchedEffect(logoUrl) {
        if (!logoUrl.isNullOrBlank() && bitmap == null) {
            bitmap = ChannelLogoCache.load(context, logoUrl, maxDim = 240)
        }
    }

    val plateBrush = remember(backgroundColor) {
        Brush.linearGradient(
            colors = listOf(
                Color.White,
                backgroundColor,
                Color(0xFFE2E8F0),
            ),
            start = Offset.Zero,
            end = Offset(160f, 160f),
        )
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(plateBrush)
            .drawBehind {
                // Subtle top specular highlight & inner depth so both white and dark broadcaster logos pop
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.65f),
                            Color.Transparent,
                            Color(0x140F172A),
                        ),
                    ),
                )
            }
            .border(1.dp, Color(0x280F172A), shape)
            .padding(padding),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = channelName,
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val monogram = remember(channelName) { buildChannelMonogram(channelName) }
            Text(
                text = monogram,
                color = Color(0xFF0F172A),
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.3.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Clip,
            )
        }
    }
}

private fun buildChannelMonogram(name: String): String {
    val words = name.trim()
        .split(Regex("""[\s\-_|]+"""))
        .filter { it.isNotBlank() && it.any(Char::isLetterOrDigit) }
    if (words.isEmpty()) return "TV"
    if (words.size == 1) return words[0].take(3).uppercase()
    return (words[0].take(1) + words[1].take(1)).uppercase()
}

/**
 * Reusable 10-foot TV D-Pad & PC keyboard highlighter modifier:
 * Pairs with `.clickable(...)` via `.onFocusChanged { it.hasFocus }` so there is NO double focus stop,
 * rendering a smooth 60fps `graphicsLayer` scale + high-contrast cyan/white broadcast focus halo.
 */
fun Modifier.tvFocusable(
    shape: Shape = RoundedCornerShape(10.dp),
    focusedBorderColor: Color = SnvColors.FocusRing,
    scaleOnFocus: Float = 1.04f,
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) scaleOnFocus else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "tvFocusScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(
            if (focused) {
                Modifier
                    .border(width = 3.5.dp, color = Color(0x45FFFFFF), shape = shape)
                    .border(width = 2.dp, color = focusedBorderColor, shape = shape)
            } else {
                Modifier
            },
        )
        .onFocusChanged { focused = it.hasFocus }
}