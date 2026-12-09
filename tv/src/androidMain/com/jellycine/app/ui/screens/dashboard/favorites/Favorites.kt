package com.jellycine.app.ui.screens.dashboard.favorites

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.tooling.preview.*
import androidx.compose.ui.unit.*
import com.jellycine.app.ui.screens.dashboard.*
import com.jellycine.app.ui.screens.dashboard.home.*
import com.jellycine.data.model.*
import com.jellycine.data.repository.*
import com.jellycine.shared.R
import com.jellycine.ui.components.common.*
import com.jellycine.ui.theme.*
import com.jellycine.util.image.*
import kotlinx.coroutines.*

private var cachedFavorites: List<BaseItemDto> = emptyList()
private var savedListIndex = 0
private var savedListOffset = 0

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun Favorites(
    onItemClick: (BaseItemDto) -> Unit = {}
) {
    val context = LocalContext.current
    val mediaRepository = remember { MediaRepositoryProvider.getInstance(context) }
    val disablePosterEnhancers = disableEmbyPosterEnhancers()

    var favorites by remember { mutableStateOf(cachedFavorites) }
    var isLoading by remember { mutableStateOf(cachedFavorites.isEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    val returnKey = LocalTvReturnFocus.current?.value
    val returningFromDetail = remember { returnKey?.startsWith("favorite:") == true }
    val lastCard = remember { mutableStateOf<FocusRequester?>(null) }
    val listState = remember {
        if (returningFromDetail) LazyListState(savedListIndex, savedListOffset) else LazyListState()
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                savedListIndex = index
                savedListOffset = offset
            }
    }

    LaunchedEffect(refreshKey) {
        isLoading = favorites.isEmpty()
        error = null
        val result = withContext(Dispatchers.IO) { mediaRepository.getFavoriteItems() }
        result.fold(
            onSuccess = { queryResult ->
                favorites = queryResult.items.orEmpty()
                cachedFavorites = favorites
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
            CompactPageHeader(
                title = stringResource(R.string.favorites),
                includeStatusBarsPadding = false
            )

            when {
                isLoading -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 120.dp)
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
                        state = listState,
                        modifier = Modifier.fillMaxSize().focusProperties { enter = { lastCard.value ?: FocusRequester.Default } },
                        contentPadding = PaddingValues(bottom = 120.dp)
                    ) {
                        if (movies.isNotEmpty()) {
                            item {
                                FavoriteTierSection(
                                    title = stringResource(R.string.movies),
                                    items = movies,
                                    mediaRepository = mediaRepository,
                                    disablePosterEnhancers = disablePosterEnhancers,
                                    lastCard = lastCard,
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
                                    disablePosterEnhancers = disablePosterEnhancers,
                                    lastCard = lastCard,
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
                                    disablePosterEnhancers = disablePosterEnhancers,
                                    isEpisodes = true,
                                    lastCard = lastCard,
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteTierSection(
    title: String,
    items: List<BaseItemDto>,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
    isEpisodes: Boolean = false,
    lastCard: MutableState<FocusRequester?>,
    onItemClick: (BaseItemDto) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 8.dp)
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(start = 16.dp, end = 8.dp)
        )

        val rowEntryFocusRequester = remember { FocusRequester() }
        val density = LocalDensity.current
        val bringIntoViewSpec = remember(density) { edgeSpec(density) }
        CompositionLocalProvider(LocalBringIntoViewSpec provides bringIntoViewSpec) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().focusRestorer(rowEntryFocusRequester).focusGroup(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(
                    items = items,
                    key = { index, item ->
                        "${item.id ?: "${item.name}_${item.type}_${item.indexNumber ?: index}"}_$index"
                    }
                ) { index, item ->
                    val cardFocus = remember { FocusRequester() }
                    DisposableEffect(cardFocus) {
                        onDispose { if (lastCard.value === cardFocus) lastCard.value = null }
                    }
                    val returnTarget = rememberTvReturnTarget("favorite:$title:${item.id}", cardFocus)
                    LibraryItemCard(
                        item = item,
                        cardModifier = returnTarget.modifier.onFocusChanged { if (it.isFocused) lastCard.value = cardFocus }.then(
                            if (index == 0) Modifier.focusRequester(rowEntryFocusRequester) else Modifier
                        ),
                        mediaRepository = mediaRepository,
                        disableImageEnhancers = disablePosterEnhancers || isEpisodes,
                        watchedFeedStyle = isEpisodes,
                        onClick = {
                            if (item.id != null) {
                                returnTarget.markSelected()
                                onItemClick(item)
                            }
                        }
                    )
                }
            }
        }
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
                .padding(horizontal = 16.dp)
                .fillMaxWidth(0.55f)
                .height(22.dp)
                .background(
                    color = Color.White.copy(alpha = shimmer * 0.26f),
                    shape = RoundedCornerShape(7.dp)
                )
        )

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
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

private fun isMovieFavorite(item: BaseItemDto): Boolean {
    return item.type == "Movie"
}

private fun isEpisodeFavorite(item: BaseItemDto): Boolean {
    return item.type == "Episode"
}

private fun isShowFavorite(item: BaseItemDto): Boolean {
    return item.type == "Series"
}

@Preview(showBackground = true)
@Composable
fun FavoritesPreview() {
    Favorites()
}