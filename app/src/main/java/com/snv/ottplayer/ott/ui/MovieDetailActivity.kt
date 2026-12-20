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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.PlayArrow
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
import androidx.compose.ui.text.font.FontWeight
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

@OptIn(ExperimentalLayoutApi::class)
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
            .background(OttStudioPalette.Background),
    ) {
        val isWide = isTv || maxWidth >= 680.dp
        val backdropH = if (isWide) 390.dp else 320.dp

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

        LazyColumn(
            contentPadding = PaddingValues(bottom = 44.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            // 1. Edge-to-Edge Fullscreen Backdrop + Headline & Primary Play CTA
            item(key = "detail_backdrop_header") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(backdropH + 140.dp),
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(backdropH + 40.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color(0x66090A0D),
                                    0.42f to Color(0x33090A0D),
                                    0.72f to Color(0xEB090A0D),
                                    0.86f to OttStudioPalette.Background,
                                    1f to OttStudioPalette.Background,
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

                    // Headline, Metadata Row & Full-Width Play CTA
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = media.title,
                                color = OttStudioPalette.StarkWhite,
                                fontSize = if (isWide) 28.sp else 24.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.02).em,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            OttStatusChip(
                                text = when (media.type) {
                                    MediaType.MOVIE -> "HD"
                                    MediaType.SERIES -> "Series"
                                    MediaType.ANIME -> "Anime"
                                    MediaType.KIDS -> "Kids"
                                    MediaType.LIVE_TV -> "Live TV"
                                    MediaType.UNKNOWN -> ""
                                },
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            media.year?.let {
                                Text(
                                    text = it.toString(),
                                    color = OttStudioPalette.TextSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                            media.genres.firstOrNull()?.let { firstGenre ->
                                Text(
                                    text = "• $firstGenre",
                                    color = OttStudioPalette.TextSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                            if (media.runtimeMinutes > 0) {
                                Text(
                                    text = "• ${media.runtimeMinutes}m",
                                    color = OttStudioPalette.TextSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                            ImdbRatingBadge(media.rating)
                        }

                        val playLabel = when {
                            state.resumePositionMs > 10_000L && media.episodes.isEmpty() -> "Resume Playback"
                            media.episodes.isNotEmpty() -> {
                                val firstEp = state.episodesForSelectedSeason.firstOrNull()
                                "Play S${state.selectedSeason} E${firstEp?.episode ?: 1}"
                            }
                            else -> "Play Now"
                        }

                        OttPrimaryButton(
                            label = playLabel,
                            icon = Icons.Outlined.PlayArrow,
                            filledWhite = true,
                            height = 52.dp,
                            onClick = onPlayMain,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(playFocusRequester),
                        )
                    }
                }
            }

            // 2. Quick Action Strip: My List + Sources Preview
            item(key = "detail_action_strip") {
                val totalSources = (media.sources + state.episodesForSelectedSeason.flatMap { it.sources })
                    .distinctBy { it.providerName + it.playUrl }
                    .size
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                ) {
                    DetailActionPill(
                        icon = if (state.isSavedInList) Icons.Outlined.Check else Icons.Outlined.Add,
                        label = if (state.isSavedInList) "In My List" else "My List",
                        active = state.isSavedInList,
                        onClick = onToggleSaved,
                        modifier = Modifier.weight(1f),
                    )
                    DetailActionPill(
                        icon = Icons.Outlined.Dns,
                        label = "Sources ($totalSources)",
                        active = false,
                        onClick = { previewSourcesOpen = true },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // 3. Synopsis + Genres + Cast
            if (media.synopsis.isNotBlank()) {
                item(key = "detail_synopsis") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { expandSynopsis = !expandSynopsis },
                    ) {
                        Text(
                            text = media.synopsis,
                            color = OttStudioPalette.TextSecondary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            maxLines = if (expandSynopsis) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (media.synopsis.length > 140) {
                            Text(
                                text = if (expandSynopsis) "Show less" else "Read more",
                                color = OttStudioPalette.StarkWhite,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            if (media.cast.isNotEmpty()) {
                item(key = "detail_cast") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 20.dp),
                    ) {
                        OttSectionHeader(title = "Cast & Crew")
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            media.cast.take(10).forEach { actor ->
                                OttStatusChip(text = actor)
                            }
                        }
                    }
                }
            }

            // 4. Seasons & Episodes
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
                                        .background(if (selected) OttStudioPalette.StarkWhite else OttStudioPalette.CardSurface)
                                        .border(
                                            width = if (focused) 2.dp else 1.dp,
                                            color = if (focused) Color.White else OttStudioPalette.BorderHairline,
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
                                        color = if (selected) OttStudioPalette.DarkInk else OttStudioPalette.TextSecondary,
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

            // 5. Related Titles Row (matching Reference Screenshot 1)
            if (state.relatedMedia.isNotEmpty()) {
                item(key = "detail_related") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OttSectionHeader(
                            title = "Related",
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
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
            Dialog(onDismissRequest = { previewSourcesOpen = false }) {
                Surface(
                    color = OttStudioPalette.CardSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, OttStudioPalette.BorderStrong),
                    shadowElevation = 0.dp,
                ) {
                    val allSources = (media.sources + state.episodesForSelectedSeason.flatMap { it.sources })
                        .distinctBy { it.providerName + it.playUrl }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                    ) {
                        Text(
                            text = "Merged Sources (${allSources.size})",
                            color = OttStudioPalette.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (allSources.isEmpty()) {
                            Text(
                                text = "No source streams attached to this item.",
                                color = OttStudioPalette.TextMuted,
                                fontSize = 13.sp,
                            )
                        } else {
                            allSources.take(6).forEach { src ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(OttStudioPalette.Background)
                                        .padding(12.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = src.providerName,
                                            color = OttStudioPalette.TextPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = src.qualityHint.ifBlank { "Auto best-quality probe on Play" },
                                            color = OttStudioPalette.TextMuted,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    OttStatusChip(text = "P${src.priority + 1}")
                                }
                            }
                        }
                        OttPrimaryButton(
                            label = "Close",
                            filledWhite = false,
                            onClick = { previewSourcesOpen = false },
                            modifier = Modifier.fillMaxWidth(),
                        )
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
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color(0x9914151B))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else OttStudioPalette.BorderStrong,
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
