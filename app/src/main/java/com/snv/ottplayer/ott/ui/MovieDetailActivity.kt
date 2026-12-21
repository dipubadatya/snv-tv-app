package com.snv.ottplayer.ott.ui

import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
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
                    viewModel.consumeLaunchPayload()
                }

                MovieDetailScreenContent(
                    state = state,
                    isTv = viewModel.isTvDevice,
                    onBack = { finish() },
                    onToggleSaved = viewModel::toggleSavedInList,
                    onSelectSeason = viewModel::selectSeason,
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
                    },
                    onCancelResolution = viewModel::cancelResolution,
                    onDismissError = viewModel::dismissError,
                )
            }
        }
    }
}

@Composable
private fun MovieDetailScreenContent(
    state: MovieDetailUiState,
    isTv: Boolean,
    onBack: () -> Unit,
    onToggleSaved: () -> Unit,
    onSelectSeason: (Int) -> Unit,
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

    LaunchedEffect(media?.id, isTv) {
        if (media != null && isTv) {
            delay(80L)
            runCatching { playFocusRequester.requestFocus() }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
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

        val totalSources = (media.sources + state.episodesForSelectedSeason.flatMap { it.sources })
            .distinctBy { it.providerName + it.playUrl }
            .size

        LazyColumn(
            contentPadding = PaddingValues(bottom = 44.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            // 1. Edge-to-Edge Fullscreen Backdrop -> Centered TMDB Logo Marquee -> Pill CTA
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
                        val backdropUrl = OttImageUrlHelper.optimizeBackdrop(media.backdrop.ifBlank { media.poster })
                        if (backdropUrl.isNotBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(backdropUrl)
                                    .crossfade(200)
                                    .bitmapConfig(Bitmap.Config.RGB_565)
                                    .build(),
                                imageLoader = imageLoader,
                                contentDescription = media.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color(0x66000000),
                                        0.38f to Color(0x18000000),
                                        0.74f to Color(0xC8000000),
                                        1f to Color.Black,
                                    ),
                                ),
                        )

                        // Floating Top Controls
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                        ) {
                            DetailGlassCircleBtn(
                                icon = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Back",
                                onClick = onBack,
                            )
                            DetailGlassCircleBtn(
                                icon = if (state.isSavedInList) Icons.Outlined.Check else Icons.Outlined.Add,
                                contentDescription = if (state.isSavedInList) "Saved" else "My List",
                                onClick = onToggleSaved,
                            )
                        }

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
                            contentDescription = if (state.isSavedInList) "Saved" else "My List",
                            sizeDp = 48,
                            onClick = onToggleSaved,
                        )
                        DetailGlassCircleBtn(
                            icon = Icons.Outlined.Dns,
                            contentDescription = "Sources ($totalSources)",
                            sizeDp = 48,
                            onClick = { previewSourcesOpen = true },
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
                    val shimmer = rememberOttShimmerBrush()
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
                                        Box(
                                            modifier = Modifier
                                                .size(76.dp)
                                                .clip(CircleShape)
                                                .background(shimmer),
                                        )
                                        Box(
                                            modifier = Modifier
                                                .width(62.dp)
                                                .height(10.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(shimmer),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Seasons & Episodes (for Series / Anime)
            if (state.seasons.isNotEmpty()) {
                item(key = "detail_seasons") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OttSectionHeader(
                            title = "Episodes",
                            trailingCount = "${state.episodesForSelectedSeason.size} episodes",
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.seasons, key = { it }) { seasonNum ->
                                val selected = state.selectedSeason == seasonNum
                                val interaction = remember { MutableInteractionSource() }
                                val focused by interaction.collectIsFocusedAsState()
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
                                        ) { onSelectSeason(seasonNum) }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = "Season $seasonNum",
                                        color = if (selected) Color.Black else Color.White.copy(alpha = 0.78f),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }

                items(state.episodesForSelectedSeason, key = { it.id }) { ep ->
                    EpisodeRowCard(
                        episode = ep,
                        onClick = { onPlayEpisode(ep) },
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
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

        // Parallel Source Finder Modal ("Finding best source...")
        if (state.isResolvingBestSource) {
            Dialog(
                onDismissRequest = onCancelResolution,
                properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false),
            ) {
                val shimmer = rememberOttShimmerBrush()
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
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(shimmer),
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
private fun EpisodeRowCard(
    episode: EpisodeItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val context = LocalContext.current
    val imageLoader = remember(context) { OttCoilImageLoader.get(context) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (focused) OttStudioPalette.CardElevated else OttStudioPalette.CardSurface)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) OttStudioPalette.StarkWhite else OttStudioPalette.BorderHairline,
                shape = RoundedCornerShape(14.dp),
            )
            .focusable(interactionSource = interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(12.dp),
    ) {
        Box(
            modifier = Modifier
                .width(106.dp)
                .height(62.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF1F222C)),
            contentAlignment = Alignment.Center,
        ) {
            if (episode.stillUrl.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(episode.stillUrl).crossfade(180).build(),
                    imageLoader = imageLoader,
                    contentDescription = episode.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xAA090A0D)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = "Play Episode",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.weight(1f),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "${episode.episode}. ${episode.title}",
                    color = OttStudioPalette.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (episode.durationMinutes > 0) {
                    Text(
                        text = "${episode.durationMinutes}m",
                        color = OttStudioPalette.TextMuted,
                        fontSize = 11.sp,
                    )
                }
            }
            if (episode.synopsis.isNotBlank()) {
                Text(
                    text = episode.synopsis,
                    color = OttStudioPalette.TextMuted,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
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
                    color = if (focused) Color.White else Color.White.copy(alpha = 0.14f),
                    shape = CircleShape,
                ),
        ) {
            if (member.profileUrl.isNotBlank() && !photoFailed) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(member.profileUrl)
                        .crossfade(180)
                        .bitmapConfig(Bitmap.Config.RGB_565)
                        .build(),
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
