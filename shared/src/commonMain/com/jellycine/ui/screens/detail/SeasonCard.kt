package com.jellycine.ui.screens.detail

import com.jellycine.ui.components.common.*
import com.jellycine.data.model.*
import com.jellycine.playback.UserDataRefreshSignals
import com.jellycine.resources.*
import com.jellycine.ui.screens.dashboard.home.ContinueWatchingCard
import kotlinx.coroutines.*
import org.jetbrains.compose.resources.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.jellycine.util.image.*
import com.jellycine.data.repository.MediaRepository
import kotlinx.coroutines.flow.first
import com.jellycine.ui.theme.AppColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeasonCard(
    season: BaseItemDto,
    mediaRepository: MediaRepository,
    onClick: () -> Unit = {},
    onRequestClick: (() -> Unit)? = null,
    isLoading: Boolean = false,
    modifier: Modifier = Modifier
) {
    val disableImageEnhancers = LocalDisablePosterEnhancers.current
    var seasonImageCandidates by remember(season.id, season.seriesId, season.imageUrl) { mutableStateOf<List<String>>(emptyList()) }
    var seasonImageIndex by remember(season.id, season.seriesId, season.imageUrl) { mutableIntStateOf(0) }
    var hasImageLoadError by remember(season.id, season.seriesId, season.imageUrl) { mutableStateOf(false) }
    val seasonImageUrl = seasonImageCandidates.getOrNull(seasonImageIndex)
    val isAvailableLocally = !season.id.isNullOrBlank()
    val seasonRequestState = season.seerrRequestState ?: SeerrRequestState.NONE
    val canRequestSeason = !isAvailableLocally &&
        seasonRequestState == SeerrRequestState.NONE &&
        onRequestClick != null

    LaunchedEffect(season.id, season.seriesId, season.imageUrl, disableImageEnhancers) {
        hasImageLoadError = false
        seasonImageIndex = 0
        season.imageUrl?.takeIf { it.isNotBlank() }?.let { imageUrl ->
            seasonImageCandidates = listOf(imageUrl)
            return@LaunchedEffect
        }
        seasonImageCandidates = listOfNotNull(
            season.id?.let { seasonId ->
                mediaRepository.getImageUrl(
                    itemId = seasonId,
                    imageType = "Primary",
                    width = 200,
                    height = 300,
                    quality = 90,
                    enableImageEnhancers = !disableImageEnhancers,
                    imageTag = season.imageTagFor(
                        imageType = "Primary",
                        targetItemId = seasonId
                    )
                ).first()
            },
            season.seriesId?.let { seriesId ->
                mediaRepository.getImageUrl(
                    itemId = seriesId,
                    imageType = "Primary",
                    width = 200,
                    height = 300,
                    quality = 90,
                    enableImageEnhancers = !disableImageEnhancers,
                    imageTag = season.imageTagFor(
                        imageType = "Primary",
                        targetItemId = seriesId
                    )
                ).first()
            }
        ).distinct()
    }

    AnimatedCard(
        onClick = {
            if (!isLoading) {
                if (isAvailableLocally) {
                    onClick()
                } else if (canRequestSeason) {
                    onRequestClick?.invoke()
                }
            }
        },
        modifier = modifier.width(140.dp),
        enabled = isAvailableLocally || canRequestSeason,
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Box {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Season poster
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    if (seasonImageUrl != null && !hasImageLoadError) {
                        JellyfinPosterImage(
                            imageUrl = seasonImageUrl,
                            contentDescription = season.name,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            onErrorStateChange = { hasError ->
                                if (!hasError) {
                                    hasImageLoadError = false
                                } else if (seasonImageIndex < seasonImageCandidates.lastIndex) {
                                    seasonImageIndex += 1
                                } else {
                                    hasImageLoadError = true
                                }
                            }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(AppColors.SurfaceRaised),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = season.name?.take(1) ?: "S",
                                fontSize = 48.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.5f)
                            )
                        }
                    }

                    // Gradient overlay for better text readability
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.3f)
                                    ),
                                    startY = 0f,
                                    endY = Float.POSITIVE_INFINITY
                                )
                            )
                    )

                    // Episode count badge
                    season.childCount?.let { episodeCount ->
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = "$episodeCount episodes",
                                fontSize = 10.sp,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (!isAvailableLocally) {
                        SeerrTopBadges(
                            requestState = seasonRequestState,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                    }

                    if (isLoading) {
                        ShimmerEffect(
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 12f
                        )
                    }
                }

                // Season info
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = season.name ?: "Unknown Season",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 16.sp
                    )

                    season.productionYear?.let { year ->
                        Text(
                            text = year.toString(),
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SeasonsSection(
    series: BaseItemDto,
    seriesId: String,
    mediaRepository: MediaRepository,
    activeServerId: String?,
    refreshKey: Int,
    loadSeerrSeasons: (suspend (scopeId: String, tmdbId: String) -> List<SeerrSeasonRequestOption>)? = null,
    loadingSeasonNumber: Int? = null,
    onSeasonRequest: (Int) -> Unit,
    onSeasonClick: (String, String, String?) -> Unit = { _, _, _ -> }
) {
    var localSeasons by remember(seriesId) { mutableStateOf<List<BaseItemDto>>(emptyList()) }
    var seerrSeasons by remember(seriesId) { mutableStateOf<List<SeerrSeasonRequestOption>>(emptyList()) }
    var isLoadingLocal by remember(seriesId) { mutableStateOf(true) }
    var isLoadingSeerr by remember(seriesId) { mutableStateOf(false) }
    val seerrParams = remember(series.id, series.providerIds, series.type) {
        series.seerTitleParams()?.takeIf { (mediaType, _) -> mediaType == "tv" }
    }
    val localSeasonNumbers = remember(localSeasons) {
        localSeasons.mapNotNull { season -> season.indexNumber }.toSet()
    }
    val seasons = remember(localSeasons, seerrSeasons) {
        (
            localSeasons +
                seerrSeasons
                    .filter { season -> season.seasonNumber !in localSeasonNumbers }
                    .map { season ->
                        BaseItemDto(
                            name = "Season ${season.seasonNumber}",
                            type = "Season",
                            indexNumber = season.seasonNumber,
                            childCount = season.episodeCount,
                            seriesId = seriesId,
                            imageUrl = season.posterUrl,
                            seerrRequestState = season.requestState
                        )
                    }
            ).sortedBy { season -> season.indexNumber ?: 0 }
    }

    LaunchedEffect(seriesId) {
        isLoadingLocal = true
        localSeasons = mediaRepository.getSeasons(seriesId)
            .getOrDefault(emptyList())
            .sortedBy { season -> season.indexNumber ?: 0 }
        isLoadingLocal = false
    }

    LaunchedEffect(activeServerId, seerrParams, refreshKey) {
        val scopeId = activeServerId?.takeIf { it.isNotBlank() }
        val (_, tmdbId) = seerrParams ?: run {
            seerrSeasons = emptyList()
            isLoadingSeerr = false
            return@LaunchedEffect
        }
        if (scopeId == null) {
            seerrSeasons = emptyList()
            isLoadingSeerr = false
            return@LaunchedEffect
        }

        val loader = loadSeerrSeasons
        if (loader == null) {
            seerrSeasons = emptyList()
            isLoadingSeerr = false
            return@LaunchedEffect
        }
        isLoadingSeerr = true
        seerrSeasons = loader(scopeId, tmdbId)
        isLoadingSeerr = false
    }

    Column(
        modifier = Modifier.padding(top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Seasons",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        if (seasons.isEmpty() && (isLoadingLocal || isLoadingSeerr)) {
            SeasonSkeletonRow()
        } else if (seasons.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 0.dp)
            ) {
                items(seasons) { season ->
                    val seasonNumber = season.indexNumber ?: return@items
                    SeasonCard(
                        season = season,
                        mediaRepository = mediaRepository,
                        onClick = {
                            season.id?.let { seasonId ->
                                onSeasonClick(seriesId, seasonId, season.name)
                            }
                        },
                        onRequestClick = if (seerrParams != null) {
                            { onSeasonRequest(seasonNumber) }
                        } else {
                            null
                        },
                        isLoading = seasonNumber == loadingSeasonNumber
                    )
                }
            }
        }
    }
}

@Composable
private fun SeasonSkeletonRow() {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(horizontal = 0.dp)
    ) {
        items(3) {
            SeasonCardSkeleton()
        }
    }
}

@Composable
fun SeasonCardSkeleton(
    modifier: Modifier = Modifier
) {
    AnimatedCard(
        modifier = modifier.width(140.dp),
        enabled = false,
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Poster skeleton using polished ShimmerEffect
            ShimmerEffect(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp),
                cornerRadius = 12f
            )

            // Title skeleton
            ShimmerEffect(
                modifier = Modifier
                    .fillMaxWidth(0.8f)
                    .height(14.dp),
                cornerRadius = 4f
            )

            // Year skeleton
            ShimmerEffect(
                modifier = Modifier
                    .fillMaxWidth(0.5f)
                    .height(12.dp),
                cornerRadius = 4f
            )
        }
    }
}

private const val UpNextCount = 12

enum class UpNextLabel(val title: StringResource) {
    Continue(Res.string.dashboard_continue_watching),
    NextUp(Res.string.dashboard_next_up),
    Start(Res.string.detail_start_watching),
    Again(Res.string.detail_watch_again)
}

val BaseItemDto.isPlayed: Boolean get() = userData?.played == true

class SeriesProgress(
    val seasons: List<BaseItemDto>,
    val episodes: List<BaseItemDto>,
    val upNext: List<BaseItemDto>,
    val label: UpNextLabel
) {
    val current: BaseItemDto? get() = upNext.firstOrNull()
}

@Composable
fun rememberSeriesProgress(
    seriesId: String?,
    mediaRepository: MediaRepository
): SeriesProgress? {
    val refreshEvent by UserDataRefreshSignals.refreshEvent.collectAsState()
    var progress by remember(seriesId) { mutableStateOf<SeriesProgress?>(null) }
    LaunchedEffect(seriesId, refreshEvent) {
        if (seriesId != null) progress = mediaRepository.loadSeriesProgress(seriesId)
    }
    return progress
}

private suspend fun MediaRepository.loadSeriesProgress(seriesId: String) = coroutineScope {
    val seasons = async { getSeasons(seriesId).getOrDefault(emptyList()) }
    val episodes = getEpisodes(
        seriesId = seriesId,
        fields = "Overview,SeriesName,SeriesId,SeasonName,SeasonId,UserData"
    ).getOrDefault(emptyList()).sortedWith(EpisodeOrder)
    val regular = episodes.filter { it.parentIndexNumber != 0 }.ifEmpty { episodes }
    val resume = episodes.filter { it.remainingRuntimeText() != null }
        .maxByOrNull { it.userData?.lastPlayedDate.orEmpty() }
    val unplayed = regular.filterNot { it.isPlayed }
    val nextUp = regular.drop(regular.indexOfLast { it.isPlayed } + 1).firstOrNull { !it.isPlayed }
    val (current, label) = when {
        resume != null -> resume to UpNextLabel.Continue
        unplayed.isEmpty() -> regular.firstOrNull() to UpNextLabel.Again
        unplayed.size == regular.size -> regular.firstOrNull() to UpNextLabel.Start
        else -> (nextUp ?: unplayed.first()) to UpNextLabel.NextUp
    }

    SeriesProgress(
        seasons = seasons.await().sortedBy { it.indexNumber ?: 0 },
        episodes = episodes,
        upNext = episodes.dropWhile { it.id != current?.id }.take(UpNextCount),
        label = label
    )
}

@Composable
fun SeriesProgress.playText(): String? {
    val episode = current ?: return null
    val code = episode.seasonEpisodeCode()
    val remaining = episode.remainingRuntimeText()
    if (remaining != null) return "$code · $remaining"
    val action = if (label == UpNextLabel.Again) label.title else Res.string.play
    return "${stringResource(action)} $code"
}

@Composable
fun UpNextRow(
    progress: SeriesProgress,
    mediaRepository: MediaRepository,
    onEpisodeClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    currentCardModifier: Modifier = Modifier
) {
    EpisodeRowSection(
        episodes = progress.upNext,
        mediaRepository = mediaRepository,
        title = stringResource(progress.label.title),
        modifier = modifier,
        card = { episode ->
            val isCurrent = episode.id == progress.current?.id
            ContinueWatchingCard(
                item = episode,
                mediaRepository = mediaRepository,
                cardModifier = if (isCurrent) currentCardModifier else Modifier,
                withinSeries = true,
                showPlayRing = isCurrent && LocalCardFocusStyle.current.showsOverlayControls,
                onClick = { episode.id?.let(onEpisodeClick) }
            )
        }
    )
}

@Composable
fun UpNextRowSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ShimmerEffect(
            modifier = Modifier
                .width(180.dp)
                .height(24.dp),
            cornerRadius = 8f
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            userScrollEnabled = false
        ) {
            items(3) {
                Column(
                    modifier = Modifier
                        .width(200.dp)
                        .height(180.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ShimmerEffect(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        cornerRadius = 12f
                    )
                    ShimmerEffect(
                        modifier = Modifier
                            .fillMaxWidth(0.7f)
                            .height(14.dp),
                        cornerRadius = 4f
                    )
                    ShimmerEffect(
                        modifier = Modifier
                            .width(48.dp)
                            .height(12.dp),
                        cornerRadius = 4f
                    )
                }
            }
        }
    }
}
