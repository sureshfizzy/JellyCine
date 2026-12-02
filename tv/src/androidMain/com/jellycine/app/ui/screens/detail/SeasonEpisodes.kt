package com.jellycine.app.ui.screens.detail

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.jellycine.data.model.BaseItemDto
import com.jellycine.data.repository.MediaRepository
import com.jellycine.detail.CodecUtils
import com.jellycine.ui.components.common.*
import com.jellycine.ui.screens.detail.*
import com.jellycine.util.image.*
import org.jetbrains.compose.resources.stringResource
import com.jellycine.ui.theme.AppColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SeasonEpisodes(
    progress: SeriesProgress,
    mediaRepository: MediaRepository,
    onEpisodeClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    nextRowRequester: FocusRequester = FocusRequester.Default
) {
    val seasons = progress.seasons
    val currentId = progress.current?.id
    var selectedSeasonIndex by rememberSaveable {
        mutableIntStateOf(
            seasons.indexOfFirst { it.id == progress.current?.seasonId }.coerceAtLeast(0)
        )
    }
    val selectedSeason = seasons.getOrNull(selectedSeasonIndex) ?: return
    val episodesBySeason = remember(progress) { progress.episodes.groupBy { it.seasonId } }
    val episodes = episodesBySeason[selectedSeason.id].orEmpty()
    val episodeListState = rememberLazyListState()
    val selectedSeasonRequester = remember { FocusRequester() }

    LaunchedEffect(selectedSeason.id, currentId) {
        episodeListState.scrollToItem(episodes.indexOfFirst { it.id == currentId }.coerceAtLeast(0))
    }

    CompositionLocalProvider(LocalBringIntoViewSpec provides ContainedBringIntoViewSpec) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .focusRestorer(selectedSeasonRequester)
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            LazyColumn(
                modifier = Modifier
                    .width(188.dp)
                    .focusRestorer(selectedSeasonRequester)
                    .focusGroup(),
                contentPadding = PaddingValues(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(seasons) { index, season ->
                    val isSelected = index == selectedSeasonIndex
                    SeasonItem(
                        season = season,
                        episodes = episodesBySeason[season.id].orEmpty(),
                        isSelected = isSelected,
                        onSelect = { selectedSeasonIndex = index },
                        modifier = Modifier
                            .then(
                                if (isSelected) {
                                    Modifier.focusRequester(selectedSeasonRequester)
                                } else {
                                    Modifier
                                }
                            )
                            .focusProperties {
                                if (index == seasons.lastIndex) down = nextRowRequester
                            }
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                SeasonHeader(selectedSeason)

                LazyColumn(
                    state = episodeListState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(episodes) { episode ->
                        EpisodeRow(
                            episode = episode,
                            mediaRepository = mediaRepository,
                            currentLabel = if (episode.id == currentId) {
                                stringResource(progress.label.title)
                            } else {
                                null
                            },
                            onClick = { episode.id?.let(onEpisodeClick) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeasonItem(
    season: BaseItemDto,
    episodes: List<BaseItemDto>,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val contentColor = when {
        focused -> Color.Black
        isSelected -> Color.White
        else -> Color.White.copy(alpha = 0.7f)
    }
    val watched = episodes.count { it.isPlayed }
    val isComplete = episodes.isNotEmpty() && watched == episodes.size
    val isStarted = watched > 0 || episodes.any { it.remainingRuntimeText() != null }

    Column(
        modifier = modifier
            .then(focusLift(focused, scale = 1.04f))
            .fillMaxWidth()
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onSelect()
            }
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    focused -> Color.White
                    isSelected -> Color.White.copy(alpha = 0.12f)
                    else -> Color.Transparent
                }
            )
            .clickable(onClick = onSelect)
            .height(54.dp)
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = season.name ?: "Season ${season.indexNumber ?: ""}",
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isComplete) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Watched",
                    tint = AppColors.Accent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Text(
            text = when {
                isComplete -> "Watched"
                isStarted -> "$watched of ${episodes.size} watched"
                else -> "${episodes.size} episodes"
            },
            fontSize = 11.sp,
            lineHeight = 14.sp,
            color = contentColor.copy(alpha = 0.6f),
            maxLines = 1
        )
        if (isStarted && !isComplete) {
            LinearProgressIndicator(
                progress = { watched.toFloat() / episodes.size },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = AppColors.Accent,
                trackColor = contentColor.copy(alpha = 0.2f),
                gapSize = 0.dp,
                drawStopIndicator = {}
            )
        }
    }
}

@Composable
private fun SeasonHeader(season: BaseItemDto) {
    Row(
        modifier = Modifier.height(34.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = season.name ?: "Season",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        season.officialRating?.takeIf { it.isNotBlank() }?.let { CertificationBadge(it) }
        season.genres?.takeIf { it.isNotEmpty() }?.let { genres ->
            Text(
                text = genres.joinToString(", "),
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: BaseItemDto,
    mediaRepository: MediaRepository,
    currentLabel: String?,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    var imageUrl by remember(episode.id) { mutableStateOf<String?>(null) }
    val shape = RoundedCornerShape(14.dp)

    LaunchedEffect(episode.id) {
        imageUrl = getBackdrop(
            episode = episode,
            mediaRepository = mediaRepository,
            width = 640,
            height = 360,
            quality = 90
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (focused) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            .border(2.dp, if (focused) Color.White else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .width(180.dp)
                .height(100.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(AppColors.Surface)
        ) {
            JellyfinPosterImage(
                imageUrl = imageUrl,
                contentDescription = episode.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Text(
                text = "S${episode.parentIndexNumber ?: 1}: E${episode.indexNumber ?: 1}",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(topEnd = 7.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            )
            PlaybackStateOverlay(item = episode, progressColor = AppColors.Accent)
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = listOfNotNull(
                        episode.indexNumber?.toString(),
                        episode.name ?: "Episode"
                    ).joinToString(". "),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                currentLabel?.let { label ->
                    Text(
                        text = label.uppercase(),
                        fontSize = 9.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier
                            .background(AppColors.Accent, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            episode.overview?.takeIf { it.isNotBlank() }?.let { overview ->
                Text(
                    text = overview,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            episode.runTimeTicks?.let { ticks ->
                Text(
                    text = episode.remainingRuntimeText() ?: CodecUtils.formatRuntime(ticks),
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.5f)
                )
            }
        }
    }
}
