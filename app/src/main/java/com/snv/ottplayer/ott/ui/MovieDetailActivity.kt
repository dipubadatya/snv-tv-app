package com.snv.ottplayer.ott.ui

import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size as CoilSize
import coil.transform.Transformation
import com.snv.ottplayer.OttApplication
import com.snv.ottplayer.ott.data.OttImageUrlHelper
import com.snv.ottplayer.ott.model.CastMember
import com.snv.ottplayer.ott.model.EpisodeItem
import com.snv.ottplayer.ott.model.MediaType
import com.snv.ottplayer.ott.model.UnifiedMedia
import com.snv.ottplayer.presentation.theme.SnvOttTheme
import kotlinx.coroutines.delay

class MovieDetailActivity : ComponentActivity() {
    companion object {
        const val EXTRA_MEDIA_ID = "extra_media_id"
        const val EXTRA_MEDIA_TITLE = "extra_media_title"
    }

    private val viewModel: MovieDetailViewModel by viewModels {
        val app = application as OttApplication
        MovieDetailViewModel.Factory(app, app.container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        val mediaId = intent.getStringExtra(EXTRA_MEDIA_ID).orEmpty()
        viewModel.loadMedia(mediaId)

        setContent {
            SnvOttTheme {
                val state by viewModel.uiState.collectAsState()

                LaunchedEffect(state.readyToLaunchPayload) {
                    val payload = state.readyToLaunchPayload ?: return@LaunchedEffect
                    val intent = Intent(this@MovieDetailActivity, MoviePlayerActivity::class.java).apply {
                        putExtra(MoviePlayerActivity.EXTRA_MEDIA_ID, payload.mediaId)
                        putExtra(MoviePlayerActivity.EXTRA_EPISODE_ID, payload.episodeId)
                        putExtra(MoviePlayerActivity.EXTRA_TITLE, payload.title)
                        putExtra(MoviePlayerActivity.EXTRA_SUBTITLE, payload.subtitle)
                        putExtra(MoviePlayerActivity.EXTRA_RESUME_MS, payload.resumePositionMs)
                    }
                    startActivity(intent)
                    applySmoothOpenTransition()
                    viewModel.consumeLaunchPayload()
                }

                MovieDetailScreenContent(
                    state = state,
                    isTv = viewModel.isTvDevice,
                    onBack = { finish() },
                    onToggleInWatchlist = viewModel::toggleInWatchlist,
                    onCreateWatchlistAndAdd = viewModel::createWatchlistAndAdd,
                    onToggleCompleted = viewModel::toggleCompleted,
                    onToggleRelatedLibrary = viewModel::toggleSavedMedia,
                    onToggleRelatedWatched = viewModel::toggleCompletedMedia,
                    onSelectSeason = viewModel::selectSeason,
                    onSelectEpisodeRange = viewModel::selectEpisodeRange,
                    onPlayMain = {
                        val firstEp = state.episodesForSelectedSeason.firstOrNull()
                        viewModel.playBestSource(firstEp)
                    },
                    onPlayEpisode = { ep -> viewModel.playBestSource(ep) },
                    onOpenRelated = { related ->
                        val intent = Intent(this@MovieDetailActivity, MovieDetailActivity::class.java).apply {
                            putExtra(EXTRA_MEDIA_ID, related.id)
                            putExtra(EXTRA_MEDIA_TITLE, related.title)
                        }
                        startActivity(intent)
                        applySmoothOpenTransition()
                    },
                    onCancelResolution = viewModel::cancelResolution,
                    onDismissError = viewModel::dismissError,
                )
            }
        }
    }

    override fun finish() {
        super.finish()
        applySmoothCloseTransition()
    }
}

@Composable
private fun MovieDetailScreenContent(
    state: MovieDetailUiState,
    isTv: Boolean,
    onBack: () -> Unit,
    onToggleInWatchlist: (String) -> Unit,
    onCreateWatchlistAndAdd: (String) -> Unit,
    onToggleCompleted: () -> Unit,
    onToggleRelatedLibrary: (UnifiedMedia) -> Unit,
    onToggleRelatedWatched: (String) -> Unit,
    onSelectSeason: (Int) -> Unit,
    onSelectEpisodeRange: (Int) -> Unit,
    onPlayMain: () -> Unit,
    onPlayEpisode: (EpisodeItem) -> Unit,
    onOpenRelated: (UnifiedMedia) -> Unit,
    onCancelResolution: () -> Unit,
    onDismissError: () -> Unit,
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }
    val media = state.media
    val playFocusRequester = remember { FocusRequester() }
    var expandSynopsis by remember { mutableStateOf(false) }
    var previewSourcesOpen by remember { mutableStateOf(false) }
    var watchlistPickerOpen by remember { mutableStateOf(false) }
    var heldRelatedMedia by remember { mutableStateOf<UnifiedMedia?>(null) }
    var showSeasonPosters by remember { mutableStateOf(true) }

    LaunchedEffect(media?.id, isTv) {
        if (media != null && isTv) {
            delay(80L)
            runCatching { playFocusRequester.requestFocus() }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(OttStudioPalette.Background),
    ) {
        val isWide = isTv || maxWidth >= 680.dp
        val backdropH = if (isWide) 390.dp else 340.dp

        if (media == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = state.resolutionError ?: "Unable to load title details.",
                        color = OttStudioPalette.TextSecondary,
                        fontSize = 14.sp,
                    )
                    OttPrimaryButton(label = "Back", onClick = onBack)
                }
            }
            return@BoxWithConstraints
        }

        val detailListState = rememberLazyListState()
        val backdropUrl = remember(media.id, media.backdrop, media.poster) {
            OttImageUrlHelper.optimizeBackdrop(media.backdrop.ifBlank { media.poster })
        }
        val showStickyHeader by remember {
            derivedStateOf {
                detailListState.firstVisibleItemIndex > 0 || detailListState.firstVisibleItemScrollOffset > 220
            }
        }
        val stickyProgress by animateFloatAsState(
            targetValue = if (showStickyHeader) 1f else 0f,
            animationSpec = tween(durationMillis = OttMotion.TAB_ENTER_MS, easing = OttMotion.DecelEasing),
            label = "detailStickyBarAlpha",
        )

        // Page-Wide Soft Blurred Movie-Themed Atmospheric Wash (pre-blurred 160px GPU texture: 60fps, zero heat)
        if (backdropUrl.isNotBlank()) {
            val ambientBlurReq = remember(backdropUrl) {
                ImageRequest.Builder(context)
                    .data(backdropUrl)
                    .size(160)
                    .transformations(SoftBackdropBlurTransformation)
                    .bitmapConfig(Bitmap.Config.ARGB_8888)
                    .allowHardware(false)
                    .crossfade(220)
                    .build()
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isWide) 0.88f else 0.82f),
            ) {
                AsyncImage(
                    model = ambientBlurReq,
                    imageLoader = imageLoader,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.12f
                            scaleY = 1.12f
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.White,
                                    0.42f to Color(0xD8FFFFFF),
                                    0.78f to Color(0x52FFFFFF),
                                    1f to Color.Transparent,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        },
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color(0x28090A0D),
                                0.35f to Color(0x46090A0D),
                                0.68f to Color(0x8E090A0D),
                                1f to OttStudioPalette.Background,
                            ),
                        ),
                )
            }
        }

        LazyColumn(
            state = detailListState,
            contentPadding = PaddingValues(bottom = 44.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            // 1. Edge-to-Edge Hero Backdrop (softly dissolves into the blurred movie wash below) -> Logo Marquee -> Pill CTA
            item(key = "detail_backdrop_header") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(backdropH),
                    ) {
                        if (backdropUrl.isNotBlank()) {
                            val heroReq = remember(backdropUrl) {
                                ImageRequest.Builder(context)
                                    .data(backdropUrl)
                                    .crossfade(180)
                                    .bitmapConfig(Bitmap.Config.RGB_565)
                                    .allowHardware(true)
                                    .build()
                            }
                            AsyncImage(
                                model = heroReq,
                                imageLoader = imageLoader,
                                contentDescription = media.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                    .drawWithContent {
                                        drawContent()
                                        drawRect(
                                            brush = Brush.verticalGradient(
                                                0f to Color.White,
                                                0.52f to Color.White,
                                                0.84f to Color(0x48FFFFFF),
                                                1f to Color.Transparent,
                                            ),
                                            blendMode = BlendMode.DstIn,
                                        )
                                    },
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color(0x52090A0D),
                                        0.28f to Color.Transparent,
                                        0.62f to Color.Transparent,
                                        1f to Color(0x3D090A0D),
                                    ),
                                ),
                        )

                        // Centered Marquee Logo PNG (or bold Title fallback) anchored cleanly at backdrop base
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 6.dp),
                        ) {
                            var logoFailed by remember(media.id, media.logoUrl) { mutableStateOf(false) }
                            if (media.logoUrl.isNotBlank() && !logoFailed) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(media.logoUrl)
                                        .crossfade(200)
                                        .build(),
                                    imageLoader = imageLoader,
                                    contentDescription = media.title,
                                    contentScale = ContentScale.Fit,
                                    alignment = Alignment.BottomCenter,
                                    onError = { logoFailed = true },
                                    modifier = Modifier
                                        .widthIn(min = 140.dp, max = if (isWide) 320.dp else 250.dp)
                                        .heightIn(min = 48.dp, max = if (isWide) 96.dp else 82.dp),
                                )
                            } else {
                                Text(
                                    text = media.title,
                                    color = OttStudioPalette.StarkWhite,
                                    fontSize = if (isWide) 30.sp else 26.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.02).em,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (media.genres.isNotEmpty()) {
                                Text(
                                    text = media.genres.take(3).joinToString(" • "),
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Action Strip matching Reference Image 2: White Pill CTA + Circular Action Buttons
                    val playLabel = when {
                        state.resumePositionMs > 10_000L && media.episodes.isEmpty() -> "Resume"
                        media.episodes.isNotEmpty() -> {
                            val firstEp = state.episodesForSelectedSeason.firstOrNull()
                            if (firstEp != null) "Play S${state.selectedSeason} E${firstEp.episode}" else "Play"
                        }
                        else -> "Play"
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        val playInteraction = remember { MutableInteractionSource() }
                        val playFocused by playInteraction.collectIsFocusedAsState()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(
                                    width = if (playFocused) 2.dp else 0.dp,
                                    color = if (playFocused) Color(0xFF38BDF8) else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .focusRequester(playFocusRequester)
                                .focusable(interactionSource = playInteraction)
                                .clickable(
                                    interactionSource = playInteraction,
                                    indication = null,
                                    onClick = onPlayMain,
                                ),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = playLabel,
                                color = Color.Black,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        DetailGlassCircleBtn(
                            icon = if (state.isSavedInList) Icons.Outlined.Check else Icons.Outlined.Add,
                            contentDescription = if (state.isSavedInList) "Watchlists" else "Add to Watchlist",
                            sizeDp = 48,
                            onClick = { watchlistPickerOpen = true },
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    // Single Clean Metadata Strip matching Reference Image 2: Year · Runtime · Cert · TMDB Rating
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        media.year?.let {
                            Text(
                                text = it.toString(),
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (media.runtimeMinutes > 0) {
                            val hrs = media.runtimeMinutes / 60
                            val mins = media.runtimeMinutes % 60
                            val runtimeFormatted = if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m"
                            Text(
                                text = runtimeFormatted,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        val certText = media.certification.ifBlank { "NR" }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = certText,
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        if (media.rating > 0.0) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "TMDB",
                                    color = Color(0xFF01B4E4),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.04.em,
                                )
                                Text(
                                    text = String.format(java.util.Locale.US, "%.1f", media.rating),
                                    color = Color(0xFF47C5E8),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        if (state.isCompleted) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF14241C))
                                    .border(1.dp, OttStudioPalette.Emerald.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = "Completed",
                                    tint = OttStudioPalette.Emerald,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = "Completed",
                                    color = OttStudioPalette.Emerald,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }

            // 2. Crew (Director / Writer) & Synopsis directly on #000000
            if (media.director.isNotBlank() || media.writers.isNotEmpty() || media.synopsis.isNotBlank()) {
                item(key = "detail_crew_synopsis") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        if (media.director.isNotBlank()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Director:",
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = media.director,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (media.writers.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Writer:",
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = media.writers.joinToString(", "),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (media.tagline.isNotBlank()) {
                            Text(
                                text = media.tagline,
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 12.sp,
                                fontStyle = FontStyle.Italic,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (media.synopsis.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { expandSynopsis = !expandSynopsis },
                            ) {
                                Text(
                                    text = media.synopsis,
                                    color = Color.White.copy(alpha = 0.86f),
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    maxLines = if (expandSynopsis) Int.MAX_VALUE else 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (media.synopsis.length > 130) {
                                    Text(
                                        text = if (expandSynopsis) "Show Less ▴" else "Show More ▾",
                                        color = Color.White.copy(alpha = 0.65f),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Production Studios (clean white logo pills matching Reference Image 2 & 5)
            if (media.productionLogos.isNotEmpty() || media.productionCompanies.isNotEmpty()) {
                item(key = "detail_production") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Production",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp),
                        ) {
                            if (media.productionLogos.isNotEmpty()) {
                                items(media.productionLogos, key = { it }) { logoUrl ->
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .width(98.dp)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFFF3F4F6))
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(logoUrl)
                                                .crossfade(160)
                                                .build(),
                                            imageLoader = imageLoader,
                                            contentDescription = "Studio Logo",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            } else {
                                items(media.productionCompanies, key = { it }) { studio ->
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF14161D))
                                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                    ) {
                                        Text(
                                            text = studio,
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Cast — Borderless Circular Portraits with Name & Character below (Reference Images 2 & 5)
            val resolvedCastMembers = if (media.castMembers.isNotEmpty()) {
                media.castMembers.take(14)
            } else {
                media.cast.take(14).map { CastMember(name = it) }
            }
            if (resolvedCastMembers.isNotEmpty() || state.isLoadingDetails) {
                item(key = "detail_cast") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Cast",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp),
                        ) {
                            if (resolvedCastMembers.isNotEmpty()) {
                                items(resolvedCastMembers, key = { "${it.name}_${it.character}" }) { member ->
                                    CastMemberCard(member = member)
                                }
                            } else {
                                items(5, key = { "cast_skel_$it" }) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.width(88.dp),
                                    ) {
                                        OttShimmerBox(
                                            modifier = Modifier
                                                .size(76.dp)
                                                .clip(CircleShape),
                                        )
                                        OttShimmerBox(
                                            modifier = Modifier
                                                .width(62.dp)
                                                .height(10.dp)
                                                .clip(RoundedCornerShape(4.dp)),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Seasons & Horizontal Episodes Carousel (supports 1000+ episode seasons smoothly)
            if (state.seasonItems.isNotEmpty() || state.episodesForSelectedSeason.isNotEmpty()) {
                item(key = "detail_seasons") {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                        ) {
                            Text(
                                text = "Seasons",
                                color = Color.White,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(8.dp))
                                    .clickable { showSeasonPosters = !showSeasonPosters }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = if (showSeasonPosters) "Posters" else "List",
                                    color = Color.White.copy(alpha = 0.88f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }

                        if (state.seasonItems.isNotEmpty()) {
                            if (showSeasonPosters) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(state.seasonItems, key = { "season_poster_${it.seasonNumber}" }) { season ->
                                        SeasonPosterCard(
                                            season = season,
                                            fallbackPoster = media.poster,
                                            selected = state.selectedSeason == season.seasonNumber,
                                            onClick = { onSelectSeason(season.seasonNumber) },
                                        )
                                    }
                                }
                            } else {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(state.seasonItems, key = { "season_tab_${it.seasonNumber}" }) { season ->
                                        val selected = state.selectedSeason == season.seasonNumber
                                        val interaction = remember { MutableInteractionSource() }
                                        val focused by interaction.collectIsFocusedAsState()
                                        val label = season.name.ifBlank {
                                            if (season.seasonNumber == 0) "Specials" else "Season ${season.seasonNumber}"
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(if (selected) Color.White else Color(0xFF14151B))
                                                .border(
                                                    width = if (focused) 2.dp else 1.dp,
                                                    color = if (focused) Color.White else Color.White.copy(alpha = 0.14f),
                                                    shape = CircleShape,
                                                )
                                                .focusable(interactionSource = interaction)
                                                .clickable(
                                                    interactionSource = interaction,
                                                    indication = null,
                                                ) { onSelectSeason(season.seasonNumber) }
                                                .padding(horizontal = 16.dp, vertical = 8.dp),
                                        ) {
                                            Text(
                                                text = if (season.episodeCount > 0) "$label (${season.episodeCount})" else label,
                                                color = if (selected) Color.Black else Color.White.copy(alpha = 0.78f),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (state.episodeRanges.size > 1) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(state.episodeRanges.size, key = { "ep_range_$it" }) { idx ->
                                    val r = state.episodeRanges[idx]
                                    val startEp = state.episodesForSelectedSeason.getOrNull(r.first)?.episode ?: (r.first + 1)
                                    val endEp = state.episodesForSelectedSeason.getOrNull(r.last)?.episode ?: (r.last + 1)
                                    val activeRange = idx == state.selectedEpisodeRangeIndex
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (activeRange) Color.White else Color(0xFF14151B))
                                            .border(
                                                1.dp,
                                                if (activeRange) Color.White else Color.White.copy(alpha = 0.14f),
                                                CircleShape,
                                            )
                                            .clickable { onSelectEpisodeRange(idx) }
                                            .padding(horizontal = 13.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = "$startEp–$endEp",
                                            color = if (activeRange) Color.Black else Color.White.copy(alpha = 0.80f),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }

                        val epRowState = rememberLazyListState(state.selectedSeason, state.selectedEpisodeRangeIndex)
                        if (state.isLoadingEpisodes) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(3, key = { "ep_skel_$it" }) {
                                    OttShimmerBox(
                                        modifier = Modifier
                                            .width(276.dp)
                                            .height(172.dp)
                                            .clip(RoundedCornerShape(14.dp)),
                                    )
                                }
                            }
                        } else if (state.visibleEpisodes.isNotEmpty()) {
                            LazyRow(
                                state = epRowState,
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    items = state.visibleEpisodes,
                                    key = { "ep_${it.season}_${it.episode}_${it.id}" },
                                    contentType = { "ep_card" },
                                ) { ep ->
                                    EpisodeBackdropCard(
                                        episode = ep,
                                        fallbackBackdrop = media.backdrop.ifBlank { media.poster },
                                        onClick = { onPlayEpisode(ep) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 6. Clean Movie / Series Details Table matching Reference Image 4 & 5
            val detailRows = buildList {
                add(
                    "Category" to when (media.type) {
                        MediaType.MOVIE -> "Movie"
                        MediaType.SERIES -> "TV Series"
                        MediaType.ANIME -> "Anime"
                        MediaType.KIDS -> "Kids & Family"
                        MediaType.LIVE_TV -> "Live TV"
                        MediaType.UNKNOWN -> "Video"
                    },
                )
                if (media.releaseStatus.isNotBlank()) add("Status" to media.releaseStatus)
                media.year?.let { add("Release Info" to it.toString()) }
                if (media.runtimeMinutes > 0) {
                    val hrs = media.runtimeMinutes / 60
                    val mins = media.runtimeMinutes % 60
                    add("Runtime" to if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m")
                }
                add("Certification" to media.certification.ifBlank { "NR" })
                if (media.genres.isNotEmpty()) add("Genres" to media.genres.take(3).joinToString(", "))
                if (media.originCountry.isNotBlank()) add("Origin Country" to media.originCountry)
                if (media.originalLanguage.isNotBlank()) add("Original Language" to media.originalLanguage)
                if (media.rating > 0.0) {
                    add("Rating" to String.format(java.util.Locale.US, "%.1f / 10", media.rating))
                }
            }
            if (detailRows.isNotEmpty()) {
                item(key = "detail_specs_table") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        Text(
                            text = if (media.type == MediaType.SERIES || media.type == MediaType.ANIME) {
                                "Series Details"
                            } else {
                                "Movie Details"
                            },
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                        detailRows.forEachIndexed { rIdx, (k, v) ->
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                            ) {
                                Text(
                                    text = k,
                                    color = Color.White.copy(alpha = 0.62f),
                                    fontSize = 13.sp,
                                )
                                Text(
                                    text = v,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            if (rIdx < detailRows.lastIndex) {
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                            }
                        }
                    }
                }
            }

            // 7. More Like This (Reference Image 4) + Powered by TMDB
            if (state.relatedMedia.isNotEmpty()) {
                item(key = "detail_related") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 20.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(16.dp)
                                    .background(Color.White),
                            )
                            Text(
                                text = "More Like This",
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(state.relatedMedia, key = { "rel_${it.id}" }) { rel ->
                                OttPosterCard(
                                    media = rel,
                                    cardWidth = if (isWide) 140.dp else 112.dp,
                                    onClick = { onOpenRelated(rel) },
                                    onLongClick = { heldRelatedMedia = rel },
                                )
                            }
                        }
                        Box(
                            contentAlignment = Alignment.CenterEnd,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                        ) {
                            Text(
                                text = "Powered by TMDB",
                                color = Color.White.copy(alpha = 0.48f),
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
            }
        }

        // Pinned Top Navigation & Scrolled Mini Logo Bar (fades in smoothly when scrolled past hero)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0xD80B0D12).copy(alpha = 0.85f * stickyProgress),
                        0.72f to Color(0x9E0B0D12).copy(alpha = 0.62f * stickyProgress),
                        1f to Color.Transparent,
                    ),
                )
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                DetailGlassCircleBtn(
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 14.dp)
                        .graphicsLayer { alpha = stickyProgress },
                ) {
                    var stickyLogoFailed by remember(media.id, media.logoUrl) { mutableStateOf(false) }
                    if (media.logoUrl.isNotBlank() && !stickyLogoFailed) {
                        val stickyLogoReq = remember(media.logoUrl) {
                            ImageRequest.Builder(context)
                                .data(media.logoUrl)
                                .crossfade(160)
                                .build()
                        }
                        AsyncImage(
                            model = stickyLogoReq,
                            imageLoader = imageLoader,
                            contentDescription = media.title,
                            contentScale = ContentScale.Fit,
                            onError = { stickyLogoFailed = true },
                            modifier = Modifier
                                .widthIn(max = 170.dp)
                                .heightIn(max = 32.dp),
                        )
                    } else {
                        Text(
                            text = media.title,
                            color = OttStudioPalette.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                DetailGlassCircleBtn(
                    icon = if (state.isSavedInList) Icons.Outlined.Check else Icons.Outlined.Add,
                    contentDescription = if (state.isSavedInList) "Watchlists" else "Add to Watchlist",
                    onClick = { watchlistPickerOpen = true },
                )
            }
        }

        heldRelatedMedia?.let { rel ->
            OttPosterContextMenuDialog(
                media = rel,
                isInLibrary = rel.id in state.savedIds,
                isWatched = rel.id in state.completedIds,
                onToggleLibrary = { onToggleRelatedLibrary(rel) },
                onToggleWatched = { onToggleRelatedWatched(rel.id) },
                onDismiss = { heldRelatedMedia = null },
            )
        }

        // Clean Save to Watchlist & Completed Picker Dialog
        if (watchlistPickerOpen) {
            var newListName by remember { mutableStateOf("") }
            Dialog(
                onDismissRequest = { watchlistPickerOpen = false },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xB8000000))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { watchlistPickerOpen = false },
                        )
                        .padding(24.dp),
                ) {
                    Surface(
                        color = Color(0xFF0E1015),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .widthIn(min = 280.dp, max = 420.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {},
                            ),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(18.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Save to Watchlist",
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                DetailGlassCircleBtn(
                                    icon = Icons.Outlined.Close,
                                    contentDescription = "Close",
                                    sizeDp = 30,
                                    onClick = { watchlistPickerOpen = false },
                                )
                            }

                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.heightIn(max = 220.dp),
                            ) {
                                items(state.watchlists, key = { it.id }) { wl ->
                                    val inList = media.id in wl.mediaIds
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (inList) Color.White else Color(0xFF151820))
                                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                                            .clickable { onToggleInWatchlist(wl.id) }
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                    ) {
                                        Text(
                                            text = "${wl.name} (${wl.mediaIds.size})",
                                            color = if (inList) Color.Black else Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        if (inList) {
                                            Icon(
                                                imageVector = Icons.Outlined.Check,
                                                contentDescription = "In list",
                                                tint = Color.Black,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            // Inline Create New Watchlist
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Box(
                                    contentAlignment = Alignment.CenterStart,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF14161D))
                                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    if (newListName.isEmpty()) {
                                        Text(
                                            text = "New watchlist name...",
                                            color = Color.White.copy(alpha = 0.42f),
                                            fontSize = 13.sp,
                                        )
                                    }
                                    BasicTextField(
                                        value = newListName,
                                        onValueChange = { newListName = it },
                                        singleLine = true,
                                        textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                                        cursorBrush = SolidColor(Color.White),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (newListName.isNotBlank()) Color.White else Color(0xFF1B1E28))
                                        .clickable(enabled = newListName.isNotBlank()) {
                                            onCreateWatchlistAndAdd(newListName)
                                            newListName = ""
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = "Add",
                                        color = if (newListName.isNotBlank()) Color.Black else Color.White.copy(alpha = 0.45f),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }

                            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

                            // Watch Status Toggle (Completed vs To Watch)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (state.isCompleted) Color(0xFF13251D) else Color(0xFF14161D))
                                    .border(
                                        1.dp,
                                        if (state.isCompleted) OttStudioPalette.Emerald.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.12f),
                                        RoundedCornerShape(10.dp),
                                    )
                                    .clickable { onToggleCompleted() }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                            ) {
                                Text(
                                    text = if (state.isCompleted) "Watched · Completed" else "Mark as Completed",
                                    color = if (state.isCompleted) OttStudioPalette.Emerald else Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = if (state.isCompleted) OttStudioPalette.Emerald else Color.White.copy(alpha = 0.45f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Parallel Source Finder Modal ("Finding best source...")
        if (state.isResolvingBestSource) {
            Dialog(
                onDismissRequest = onCancelResolution,
                properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false),
            ) {
                Surface(
                    color = OttStudioPalette.CardSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, OttStudioPalette.BorderStrong),
                    shadowElevation = 0.dp,
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(20.dp),
                    ) {
                        Text(
                            text = "Finding best source...",
                            color = OttStudioPalette.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = state.resolutionStatusText,
                            color = OttStudioPalette.TextSecondary,
                            fontSize = 13.sp,
                        )
                        OttShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape),
                        )
                    }
                }
            }
        }

        // Transparent Source Failure Diagnostics Dialog (shows exact HTTP/network/addon reasons)
        if (state.resolutionError != null) {
            Dialog(onDismissRequest = onDismissError) {
                Surface(
                    color = OttStudioPalette.CardSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, OttStudioPalette.BorderStrong),
                    shadowElevation = 0.dp,
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(20.dp),
                    ) {
                        Text(
                            text = state.resolutionError,
                            color = OttStudioPalette.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (state.resolutionFailureDetails.isNotEmpty()) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(OttStudioPalette.Background)
                                    .padding(12.dp),
                            ) {
                                state.resolutionFailureDetails.take(4).forEach { detail ->
                                    Text(
                                        text = "• $detail",
                                        color = OttStudioPalette.TextSecondary,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                        OttPrimaryButton(
                            label = "OK",
                            filledWhite = true,
                            onClick = onDismissError,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // Attached Sources Preview Modal
        if (previewSourcesOpen) {
            Dialog(
                onDismissRequest = { previewSourcesOpen = false },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                val closeInteraction = remember { MutableInteractionSource() }
                val closeFocused by closeInteraction.collectIsFocusedAsState()
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { previewSourcesOpen = false },
                        )
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                ) {
                    Surface(
                        color = Color(0xF50B0C10),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .widthIn(min = 290.dp, max = 420.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {},
                            ),
                    ) {
                        val allSources = (media.sources + state.episodesForSelectedSeason.flatMap { it.sources })
                            .distinctBy { it.providerName + it.playUrl }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF171923))
                                            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(10.dp)),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Dns,
                                            contentDescription = null,
                                            tint = Color(0xFFE50914),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "Stream Sources",
                                            color = OttStudioPalette.TextPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "${allSources.size} configured servers",
                                            color = OttStudioPalette.TextMuted,
                                            fontSize = 11.sp,
                                        )
                                    }
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .border(
                                            width = if (closeFocused) 2.dp else 1.dp,
                                            color = if (closeFocused) Color.White else Color.White.copy(alpha = 0.12f),
                                            shape = CircleShape,
                                        )
                                        .focusable(interactionSource = closeInteraction)
                                        .clickable(
                                            interactionSource = closeInteraction,
                                            indication = null,
                                            onClick = { previewSourcesOpen = false },
                                        ),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Close",
                                        tint = OttStudioPalette.TextPrimary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            if (allSources.isEmpty()) {
                                Text(
                                    text = "No source streams attached to this title yet.",
                                    color = OttStudioPalette.TextMuted,
                                    fontSize = 13.sp,
                                )
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.heightIn(max = 270.dp),
                                ) {
                                    items(allSources.take(12), key = { it.providerName + it.playUrl }) { src ->
                                        val hostLabel = runCatching {
                                            java.net.URI(src.playUrl).host.orEmpty()
                                        }.getOrDefault("")
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color(0xFF13151C))
                                                .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(12.dp))
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFFE50914)),
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = src.providerName,
                                                    color = OttStudioPalette.TextPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = src.qualityHint.ifBlank {
                                                        hostLabel.ifBlank { "Auto best-quality probe on Play" }
                                                    },
                                                    color = OttStudioPalette.TextMuted,
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Text(
                                                text = "P${src.priority + 1}",
                                                color = OttStudioPalette.TextSecondary,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color.White.copy(alpha = 0.07f))
                                                    .padding(horizontal = 7.dp, vertical = 3.dp),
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

@Composable
private fun DetailGlassCircleBtn(
    icon: ImageVector,
    contentDescription: String,
    sizeDp: Int = 42,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(Color(0xA614151B))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.22f),
                shape = CircleShape,
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = OttStudioPalette.StarkWhite,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun DetailActionPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(OttStudioPalette.CardSurface)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused -> Color.White
                    active -> OttStudioPalette.BorderStrong
                    else -> OttStudioPalette.BorderHairline
                },
                shape = RoundedCornerShape(12.dp),
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) OttStudioPalette.Emerald else OttStudioPalette.TextPrimary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            color = OttStudioPalette.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun SeasonPosterCard(
    season: com.snv.ottplayer.ott.model.SeasonMeta,
    fallbackPoster: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val posterUrl = OttImageUrlHelper.optimizePoster(season.posterUrl.ifBlank { fallbackPoster })
    val seasonTitle = season.name.ifBlank {
        if (season.seasonNumber == 0) "Specials" else "Season ${season.seasonNumber}"
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .width(104.dp)
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Box(
            modifier = Modifier
                .width(104.dp)
                .height(152.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF14161D))
                .border(
                    width = if (selected || focused) 2.dp else 1.dp,
                    color = if (selected || focused) Color.White else Color.White.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                ),
        ) {
            if (posterUrl.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(posterUrl)
                        .crossfade(180)
                        .bitmapConfig(Bitmap.Config.RGB_565)
                        .build(),
                    imageLoader = imageLoader,
                    contentDescription = seasonTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Text(
            text = seasonTitle,
            color = if (selected || focused) Color.White else Color.White.copy(alpha = 0.62f),
            fontSize = 13.sp,
            fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun EpisodeBackdropCard(
    episode: EpisodeItem,
    fallbackBackdrop: String,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val artUrl = remember(episode.id, episode.stillUrl, fallbackBackdrop) {
        OttImageUrlHelper.optimizeBackdrop(episode.stillUrl.ifBlank { fallbackBackdrop })
    }
    var isLoadingStill by remember(episode.id, artUrl) { mutableStateOf(artUrl.isNotBlank()) }

    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> OttMotion.PRESS_SCALE
            focused -> OttMotion.FOCUS_SCALE
            else -> 1f
        },
        animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
        label = "epScale_${episode.id}",
    )
    val borderColor by animateColorAsState(
        targetValue = if (focused) Color.White else Color.White.copy(alpha = 0.14f),
        animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
        label = "epBorder_${episode.id}",
    )

    Box(
        modifier = Modifier
            .width(276.dp)
            .height(172.dp)
            .zIndex(if (focused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF14161D))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(14.dp),
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
    ) {
        if (artUrl.isNotBlank()) {
            val request = remember(artUrl) {
                ImageRequest.Builder(context)
                    .data(artUrl)
                    .crossfade(160)
                    .bitmapConfig(Bitmap.Config.RGB_565)
                    .allowHardware(true)
                    .build()
            }
            AsyncImage(
                model = request,
                imageLoader = imageLoader,
                contentDescription = episode.title,
                contentScale = ContentScale.Crop,
                onLoading = { isLoadingStill = true },
                onSuccess = { isLoadingStill = false },
                onError = { isLoadingStill = false },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (isLoadingStill && artUrl.isNotBlank()) {
            OttShimmerBox(modifier = Modifier.fillMaxSize())
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0x14000000),
                        0.45f to Color(0x78000000),
                        1f to Color(0xEB000000),
                    ),
                ),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0x9E000000))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "S${episode.season} E${episode.episode}",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = episode.title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (episode.synopsis.isNotBlank()) {
                Text(
                    text = episode.synopsis,
                    color = Color.White.copy(alpha = 0.80f),
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (episode.durationMinutes > 0 || episode.airDate.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (episode.durationMinutes > 0) "${episode.durationMinutes}m" else "",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    if (episode.airDate.isNotBlank()) {
                        Text(
                            text = episode.airDate,
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CastMemberCard(
    member: CastMember,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    var photoFailed by remember(member.profileUrl) { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.06f else 1f,
        animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
        label = "castScale_${member.name}",
    )
    val borderColor by animateColorAsState(
        targetValue = if (focused) Color.White else Color.White.copy(alpha = 0.14f),
        animationSpec = tween(durationMillis = OttMotion.FOCUS_DURATION_MS, easing = OttMotion.DecelEasing),
        label = "castBorder_${member.name}",
    )
    val initials = remember(member.name) {
        member.name
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.take(1).uppercase() }
            .ifBlank { "?" }
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .width(88.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .focusable(interactionSource = interaction)
            .padding(vertical = 4.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF2B2E3B), Color(0xFF15171F)),
                    ),
                )
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = borderColor,
                    shape = CircleShape,
                ),
        ) {
            if (member.profileUrl.isNotBlank() && !photoFailed) {
                val request = remember(member.profileUrl) {
                    ImageRequest.Builder(context)
                        .data(member.profileUrl)
                        .crossfade(160)
                        .bitmapConfig(Bitmap.Config.RGB_565)
                        .allowHardware(true)
                        .build()
                }
                AsyncImage(
                    model = request,
                    imageLoader = imageLoader,
                    contentDescription = member.name,
                    contentScale = ContentScale.Crop,
                    onError = { photoFailed = true },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = initials,
                    color = OttStudioPalette.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Text(
            text = member.name,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (member.character.isNotBlank()) {
            Text(
                text = member.character,
                color = Color.White.copy(alpha = 0.56f),
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private object SoftBackdropBlurTransformation : Transformation {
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
            // Horizontal pass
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
            // Vertical pass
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
