package com.jellycine.app.ui.screens.dashboard.favorites

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jellycine.shared.R
import com.jellycine.util.image.ImageSkeleton
import com.jellycine.util.image.JellyfinPosterImage
import com.jellycine.util.image.rememberImageUrl
import com.jellycine.data.model.BaseItemDto
import com.jellycine.data.repository.MediaRepository
import com.jellycine.data.repository.MediaRepositoryProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import com.jellycine.ui.theme.AppColors

@Composable
fun Favorites(
    onItemClick: (BaseItemDto) -> Unit = {}
) {
    val context = LocalContext.current
    val mediaRepository = remember { MediaRepositoryProvider.getInstance(context) }

    var favorites by remember { mutableStateOf<List<BaseItemDto>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshKey) {
        isLoading = true
        error = null
        val result = withContext(Dispatchers.IO) { mediaRepository.getFavoriteItems() }
        result.fold(
            onSuccess = { queryResult ->
                favorites = queryResult.items.orEmpty()
                isLoading = false
            },
            onFailure = { throwable ->
                favorites = emptyList()
                error = throwable.message ?: context.getString(R.string.favorites_load_failed)
                isLoading = false
            }
        )
    }

    val movies = remember(favorites) { favorites.filter(::isMovieFavorite) }
    val shows = remember(favorites) { favorites.filter(::isShowFavorite) }
    val episodes = remember(favorites) { favorites.filter(::isEpisodeFavorite) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .background(Color.Black)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color.Black
            ) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)) {
                    Text(
                        text = stringResource(R.string.favorites),
                        color = Color.White,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            when {
                isLoading -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        items(3) { sectionIndex ->
                            TierSkeleton(sectionIndex = sectionIndex)
                        }
                    }
                }

                error != null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.favorites_load_failed),
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = error ?: stringResource(R.string.favorites_unknown_error),
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                            Button(
                                onClick = { refreshKey++ },
                                modifier = Modifier.padding(top = 20.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent)
                            ) {
                                Text(text = stringResource(R.string.try_again), color = Color.White)
                            }
                        }
                    }
                }

                favorites.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.VideoLibrary,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.4f),
                                modifier = Modifier.size(60.dp)
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.favorites_empty_title),
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = stringResource(R.string.favorites_empty_message),
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }

                movies.isEmpty() && shows.isEmpty() && episodes.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.favorites_no_supported_types_title),
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = stringResource(R.string.favorites_no_supported_types_message),
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp)
                    ) {
                        if (movies.isNotEmpty()) {
                            item {
                                FavoriteTierSection(
                                    title = stringResource(R.string.movies),
                                    items = movies,
                                    mediaRepository = mediaRepository,
                                    onItemClick = onItemClick
                                )
                            }
                        }

                        if (shows.isNotEmpty()) {
                            item {
                                FavoriteTierSection(
                                    title = stringResource(R.string.search_results_shows),
                                    items = shows,
                                    mediaRepository = mediaRepository,
                                    onItemClick = onItemClick
                                )
                            }
                        }

                        if (episodes.isNotEmpty()) {
                            item {
                                FavoriteTierSection(
                                    title = stringResource(R.string.search_results_episodes),
                                    items = episodes,
                                    mediaRepository = mediaRepository,
                                    onItemClick = onItemClick
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteTierSection(
    title: String,
    items: List<BaseItemDto>,
    mediaRepository: MediaRepository,
    onItemClick: (BaseItemDto) -> Unit
) {
    Column {
        RowTitle(title = title)

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(
                items = items,
                key = { index, item ->
                    "${item.id ?: "${item.name}_${item.type}_${item.indexNumber ?: index}"}_$index"
                }
            ) { _, item ->
                FavoriteItemCard(
                    item = item,
                    mediaRepository = mediaRepository,
                    modifier = Modifier.width(148.dp),
                    onClick = {
                        if (item.id != null) onItemClick(item)
                    }
                )
            }
        }
    }
}

@Composable
private fun RowTitle(
    title: String
) {
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun FavoriteItemCard(
    item: BaseItemDto,
    mediaRepository: MediaRepository,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val context = LocalContext.current

    val targetImageId = remember(item) {
        when (item.type) {
            "Episode" -> item.seriesId ?: item.parentPrimaryImageItemId ?: item.id
            else -> item.id
        }
    }
    var isPosterLoading by remember(targetImageId) { mutableStateOf(targetImageId != null) }
    var hasPosterError by remember(targetImageId) { mutableStateOf(false) }
    val imageUrl = rememberImageUrl(
        itemId = targetImageId,
        width = 320,
        height = 480,
        quality = 90,
        mediaRepository = mediaRepository
    )

    val title = when (item.type) {
        "Series" -> item.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.favorites_show_fallback)
        "Episode" -> {
            val episodeCode = episodeCode(item, stringResource(R.string.favorites_episode_code_fallback))
            val episodeName = item.name?.takeIf { it.isNotBlank() }
            episodeName ?: episodeCode
        }
        else -> item.name ?: stringResource(R.string.search_result_unknown_title)
    }

    val subtitle = when (item.type) {
        "Movie" -> buildString {
            item.productionYear?.let { append(it) }
            formatRuntime(item.runTimeTicks)?.let { runtime ->
                if (isNotEmpty()) append(" - ")
                append(runtime)
            }
        }.ifBlank { stringResource(R.string.suggestions_type_movie) }
        "Series" -> buildString {
            item.productionYear?.let { append(it) }
            val episodeCount = item.episodeCount ?: item.recursiveItemCount ?: item.childCount
            if (episodeCount != null && episodeCount > 0) {
                if (isNotEmpty()) append(" - ")
                append(pluralStringResource(R.plurals.favorites_episode_count_short, episodeCount, episodeCount))
            }
        }.ifBlank { stringResource(R.string.favorites_show_fallback) }
        "Episode" -> {
            val show = item.seriesName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.favorites_series_fallback)
            stringResource(
                R.string.favorites_episode_subtitle,
                show,
                episodeCode(item, stringResource(R.string.favorites_episode_code_fallback))
            )
        }
        else -> item.name ?: ""
    }

    Column(modifier = modifier) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
            onClick = onClick
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (imageUrl != null && !hasPosterError) {
                    JellyfinPosterImage(
                        imageUrl = imageUrl,
                        contentDescription = title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        context = context,
                        onLoadingStateChange = { isLoading ->
                            isPosterLoading = isLoading
                        },
                        onErrorStateChange = { hasError ->
                            hasPosterError = hasError
                            if (hasError) {
                                isPosterLoading = false
                            }
                        }
                    )
                }

                if (imageUrl == null && targetImageId != null) {
                    ImageSkeleton(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(16.dp)
                    )
                } else if (imageUrl != null && isPosterLoading && !hasPosterError) {
                    ImageSkeleton(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(16.dp)
                    )
                } else if (targetImageId == null || hasPosterError) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = listOf(AppColors.SurfaceNavyRaised, AppColors.SurfaceDim)
                                )
                            )
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f))
                            )
                        )
                        .height(52.dp)
                )

            }
        }

        Text(
            text = title,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 16.sp,
            modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp)
        )
        Text(
            text = subtitle,
            color = Color.White.copy(alpha = 0.68f),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 14.sp,
            modifier = Modifier.padding(top = 2.dp, start = 2.dp, end = 2.dp)
        )
    }
}

@Composable
private fun TierSkeleton(sectionIndex: Int) {
    val transition = rememberInfiniteTransition(label = "favorite_tier_skeleton")
    val shimmer by transition.animateFloat(
        initialValue = 0.2f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, delayMillis = sectionIndex * 80),
            repeatMode = RepeatMode.Reverse
        ),
        label = "favorite_tier_skeleton_alpha"
    )

    Column {
        Box(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth(0.55f)
                .height(22.dp)
                .background(
                    color = Color.White.copy(alpha = shimmer * 0.26f),
                    shape = RoundedCornerShape(7.dp)
                )
        )

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(4) {
                Column(modifier = Modifier.width(148.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.68f)
                            .background(
                                color = Color.White.copy(alpha = shimmer * 0.22f),
                                shape = RoundedCornerShape(16.dp)
                            )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.9f)
                            .height(12.dp)
                            .background(
                                color = Color.White.copy(alpha = shimmer * 0.2f),
                                shape = RoundedCornerShape(6.dp)
                            )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.65f)
                            .height(10.dp)
                            .background(
                                color = Color.White.copy(alpha = shimmer * 0.14f),
                                shape = RoundedCornerShape(5.dp)
                            )
                    )
                }
            }
        }
    }
}

private fun episodeCode(item: BaseItemDto, fallbackLabel: String): String {
    val season = item.parentIndexNumber
    val episode = item.indexNumber
    return if (season != null && episode != null) {
        "S${season.toString().padStart(2, '0')}E${episode.toString().padStart(2, '0')}"
    } else {
        fallbackLabel
    }
}

private fun isMovieFavorite(item: BaseItemDto): Boolean {
    return item.type == "Movie"
}

private fun isEpisodeFavorite(item: BaseItemDto): Boolean {
    return item.type == "Episode"
}

private fun isShowFavorite(item: BaseItemDto): Boolean {
    return item.type == "Series"
}

private fun formatRuntime(ticks: Long?): String? {
    val totalMinutes = ticks?.let { (it / 600000000.0).roundToInt() } ?: return null
    if (totalMinutes <= 0) return null
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
}

@Preview(showBackground = true)
@Composable
fun FavoritesPreview() {
    Favorites()
}