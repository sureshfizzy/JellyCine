package com.jellycine.app.ui.screens.detail

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.jellycine.util.image.*

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SeasonEpisodes(
    seriesId: String,
    mediaRepository: MediaRepository,
    onEpisodeClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    nextRowRequester: FocusRequester = FocusRequester.Default
) {
    var seasons by remember(seriesId) { mutableStateOf<List<BaseItemDto>>(emptyList()) }
    var selectedSeasonIndex by rememberSaveable(seriesId) { mutableIntStateOf(0) }
    var episodes by remember(seriesId) { mutableStateOf<List<BaseItemDto>>(emptyList()) }
    var isLoadingEpisodes by remember(seriesId) { mutableStateOf(false) }
    val episodeListState = rememberLazyListState()
    val selectedSeasonRequester = remember { FocusRequester() }

    LaunchedEffect(seriesId) {
        seasons = mediaRepository.getSeasons(seriesId)
            .getOrDefault(emptyList())
            .sortedBy { it.indexNumber ?: 0 }
    }

    val selectedSeason = seasons.getOrNull(selectedSeasonIndex)

    LaunchedEffect(selectedSeason?.id) {
        val seasonId = selectedSeason?.id ?: return@LaunchedEffect
        isLoadingEpisodes = true
        episodes = emptyList()
        episodes = mediaRepository.getEpisodes(seriesId = seriesId, seasonId = seasonId)
            .getOrDefault(emptyList())
            .sortedBy { it.indexNumber ?: 0 }
        isLoadingEpisodes = false
        episodeListState.scrollToItem(0)
    }

    if (selectedSeason == null) return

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

                if (isLoadingEpisodes) {
                    repeat(3) {
                        ShimmerEffect(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp),
                            cornerRadius = 14f
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                } else {
                    LazyColumn(
                        state = episodeListState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(episodes) { episode ->
                            EpisodeRow(
                                episode = episode,
                                mediaRepository = mediaRepository,
                                onClick = { episode.id?.let(onEpisodeClick) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SeasonItem(
    season: BaseItemDto,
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

    Row(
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
            .height(40.dp)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = season.name ?: "Season ${season.indexNumber ?: ""}",
            fontSize = 14.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        season.childCount?.let { count ->
            Text(
                text = "$count eps",
                fontSize = 11.sp,
                color = contentColor.copy(alpha = 0.5f),
                maxLines = 1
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
                .background(Color(0xFF1E1E1E))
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
            PlaybackStateOverlay(item = episode, progressColor = Color(0xFF0080FF))
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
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
                overflow = TextOverflow.Ellipsis
            )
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
                    text = CodecUtils.formatRuntime(ticks),
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.5f)
                )
            }
        }
    }
}
