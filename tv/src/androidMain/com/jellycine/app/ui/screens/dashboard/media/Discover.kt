package com.jellycine.app.ui.screens.dashboard.media

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.jellycine.app.ui.screens.dashboard.rememberTvReturnTarget
import com.jellycine.app.ui.screens.dashboard.home.*
import com.jellycine.data.model.*
import com.jellycine.data.repository.*
import com.jellycine.recommendations.loadWatchedFeed
import com.jellycine.shared.R
import com.jellycine.ui.components.common.ShimmerPosterRail
import com.jellycine.ui.screens.dashboard.media.WATCHED_VIEW_ALL_PARENT_ID
import com.jellycine.util.image.disableEmbyPosterEnhancers
import kotlinx.coroutines.*
import com.jellycine.ui.theme.AppColors

private data class RecommendationSectionUi(
    val title: String,
    val items: List<BaseItemDto>
)

private data class RecommendationFeedState(
    val sections: List<RecommendationSectionUi>,
    val error: String?
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun Discover(
    onItemClick: (BaseItemDto) -> Unit = {},
    onWatchedItemClick: (BaseItemDto) -> Unit = onItemClick,
    onNavigateToViewAll: (ContentType, String?, String) -> Unit = { _, _, _ -> }
) {
    val lastCard = remember { mutableStateOf<FocusRequester?>(null) }
    var sections by remember { mutableStateOf<List<RecommendationSectionUi>>(emptyList()) }
    var watchedSections by remember { mutableStateOf<List<RecommendationSectionUi>>(emptyList()) }
    var feed by rememberSaveable { mutableStateOf(DiscoverFeed.RECOMMENDATIONS) }
    var focusFeedPill by remember { mutableStateOf(false) }
    var awardsHeaderTitle by remember { mutableStateOf<String?>(null) }
    var awardsBack by remember { mutableStateOf<(() -> Unit)?>(null) }
    val showWatchedTab = feed == DiscoverFeed.WATCHED
    var loadingFeed by remember { mutableStateOf(true) }
    var loadingWatched by remember { mutableStateOf(true) }
    val isLoading = if (showWatchedTab) loadingWatched else loadingFeed
    var error by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val authRepository = remember { AuthRepositoryProvider.getInstance(context) }
    val mediaRepository = remember { MediaRepositoryProvider.getInstance(context) }
    val awardsRepository = remember(context) { AwardsRepositoryProvider.getInstance(context) }
    val disablePosterEnhancers = disableEmbyPosterEnhancers()
    val scope = rememberCoroutineScope()
    val sessionSnapshot by authRepository.observeActiveSession()
        .collectAsState(initial = authRepository.getActiveSessionSnapshot())
    val username = sessionSnapshot.username
    val fallbackHeaderTitle = stringResource(R.string.dashboard_discover)
    val greetingName = username?.trim()?.takeIf { it.isNotEmpty() }
    val headerTitle = if (greetingName != null) {
        stringResource(R.string.dashboard_discover_greeting, greetingName)
    } else {
        fallbackHeaderTitle
    }
    val watchedMoviesTitle = stringResource(R.string.movies)
    val watchedShowsTitle = stringResource(R.string.search_results_shows)
    val watchedEpisodesTitle = stringResource(R.string.search_results_episodes)

    fun refresh() {
        scope.launch {
            loadingFeed = true
            val result = loadRecommendationFeed(mediaRepository)
            sections = result.sections
            error = result.error
            loadingFeed = false
        }

        scope.launch {
            loadingWatched = true
            val watched = loadWatchedFeed(
                mediaRepository = mediaRepository,
                moviesTitle = watchedMoviesTitle,
                showsTitle = watchedShowsTitle,
                episodesTitle = watchedEpisodesTitle
            )
            watchedSections = watched.sections.map { section ->
                RecommendationSectionUi(section.title, section.items)
            }
            if (error == null) error = watched.error
            loadingWatched = false
        }
    }

    LaunchedEffect(Unit) {
        refresh()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val activeSections = if (showWatchedTab) watchedSections else sections
        val hasAnySections = sections.isNotEmpty() || watchedSections.isNotEmpty()

        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding(),
                color = Color.Black
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val awardsOnBack = awardsBack
                    if (feed == DiscoverFeed.AWARDS && awardsOnBack != null) {
                        IconButton(onClick = awardsOnBack, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                tint = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.size(8.dp))
                    }
                    Text(
                        text = if (feed == DiscoverFeed.AWARDS) {
                            awardsHeaderTitle ?: stringResource(R.string.dashboard_discover_awards)
                        } else {
                            headerTitle
                        },
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    feed == DiscoverFeed.AWARDS -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (awardsBack == null) {
                                DiscoverFeedPills(
                                    feed = feed,
                                    onFeedChange = { feed = it; focusFeedPill = true },
                                    requestFocus = focusFeedPill,
                                    onFocusHandled = { focusFeedPill = false }
                                )
                            }
                            AwardsContent(
                                awardsRepository = awardsRepository,
                                onItemClick = onItemClick,
                                onHeaderTitleChange = { awardsHeaderTitle = it },
                                onBackChange = { awardsBack = it },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    isLoading || hasAnySections -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().focusProperties { enter = { lastCard.value ?: FocusRequester.Default } },
                            contentPadding = PaddingValues(bottom = 110.dp)
                        ) {
                            item(key = "discover_feed_pills") {
                                DiscoverFeedPills(
                                    feed = feed,
                                    onFeedChange = { feed = it; focusFeedPill = true },
                                    requestFocus = focusFeedPill,
                                    onFocusHandled = { focusFeedPill = false }
                                )
                            }

                            if (isLoading) {
                                items(3) { ShimmerPosterRail() }
                            } else {
                                itemsIndexed(
                                    items = activeSections,
                                    key = { index, section -> "${section.title}_$index" }
                                ) { _, section ->
                                    val viewAllContentType = when (section.title) {
                                        watchedMoviesTitle -> ContentType.MOVIES
                                        watchedShowsTitle -> ContentType.SERIES
                                        else -> ContentType.EPISODES
                                    }
                                    RecommendationRail(
                                        section = section,
                                        mediaRepository = mediaRepository,
                                        disablePosterEnhancers = disablePosterEnhancers,
                                        isWatchedFeed = showWatchedTab,
                                        lastCard = lastCard,
                                        onViewAllClick = {
                                            onNavigateToViewAll(viewAllContentType, WATCHED_VIEW_ALL_PARENT_ID, section.title)
                                        },
                                        onItemClick = if (showWatchedTab) onWatchedItemClick else onItemClick
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            DiscoverFeedPills(
                                feed = feed,
                                onFeedChange = { feed = it; focusFeedPill = true },
                                requestFocus = focusFeedPill,
                                onFocusHandled = { focusFeedPill = false }
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                if (error != null) {
                                    ErrorCard(
                                        message = error.orEmpty(),
                                        onRetry = ::refresh
                                    )
                                } else {
                                    EmptyCard()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private suspend fun loadRecommendationFeed(mediaRepository: MediaRepository): RecommendationFeedState {
    return try {
        val viewsResult = mediaRepository.getUserViews()
        val movieLibraries = viewsResult.getOrNull()?.items
            .orEmpty()
            .filter { view ->
                view.id != null &&
                    view.collectionType.equals("movies", ignoreCase = true)
            }

        val requests = if (movieLibraries.isNotEmpty()) {
            movieLibraries
        } else {
            listOf(BaseItemDto(name = null, id = null, collectionType = "movies"))
        }

        val results = coroutineScope {
            requests.map { library ->
                async {
                    mediaRepository.getMovieRecommendations(
                        parentId = library.id,
                        categoryLimit = 8,
                        itemLimit = 18
                    )
                }
            }.awaitAll()
        }

        val rawSections = results.flatMap { result ->
            result.getOrNull()
                .orEmpty()
                .mapNotNull { recommendation ->
                    val title = recommendation.title()
                    val items = recommendation.items.orEmpty()
                    if (title == null || items.isEmpty()) {
                        null
                    } else {
                        RecommendationSectionUi(
                            title = title,
                            items = items
                        )
                    }
                }
        }

        val sections = rawSections
            .groupBy { it.title }
            .map { (title, groupedSections) ->
                RecommendationSectionUi(
                    title = title,
                    items = groupedSections
                        .flatMap { it.items }
                        .distinctBy { item -> item.id ?: item.name.orEmpty() }
                )
            }
            .filter { it.items.isNotEmpty() }

        if (sections.isNotEmpty()) {
            RecommendationFeedState(sections = sections, error = null)
        } else {
            val fallback = mediaRepository.getSuggestions(
                mediaType = "Movie",
                limit = 24
            )
            val fallbackItems = fallback.getOrNull().orEmpty()
            if (fallbackItems.isNotEmpty()) {
                RecommendationFeedState(
                    sections = listOf(
                        RecommendationSectionUi(
                            title = "Suggestions",
                            items = fallbackItems
                        )
                    ),
                    error = null
                )
            } else {
                val recommendationError = results
                    .asSequence()
                    .mapNotNull { it.exceptionOrNull()?.message }
                    .firstOrNull()
                RecommendationFeedState(
                    sections = emptyList(),
                    error = listOfNotNull(
                        recommendationError,
                        fallback.exceptionOrNull()?.message,
                        viewsResult.exceptionOrNull()?.message
                    ).firstOrNull()
                )
            }
        }
    } catch (e: Exception) {
        RecommendationFeedState(emptyList(), e.message ?: "Unknown error")
    }
}

@Composable
private fun DiscoverFeedPills(
    feed: DiscoverFeed,
    onFeedChange: (DiscoverFeed) -> Unit,
    requestFocus: Boolean,
    onFocusHandled: () -> Unit
) {
    val selectedFocus = remember { FocusRequester() }
    if (requestFocus) {
        LaunchedEffect(Unit) {
            runCatching { selectedFocus.requestFocus() }
            onFocusHandled()
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(
            DiscoverFeed.RECOMMENDATIONS to stringResource(R.string.dashboard_discover_recommendations),
            DiscoverFeed.WATCHED to stringResource(R.string.watched),
            DiscoverFeed.AWARDS to stringResource(R.string.dashboard_discover_awards)
        ).forEach { (tab, label) ->
            val selected = feed == tab
            ToolbarChip(
                onClick = { onFeedChange(tab) },
                modifier = if (selected) Modifier.focusRequester(selectedFocus) else Modifier,
                isSelected = selected
            ) { color ->
                ChipText(label, color)
            }
        }
    }
}

@Composable
private fun RecommendationRail(
    section: RecommendationSectionUi,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
    isWatchedFeed: Boolean,
    lastCard: MutableState<FocusRequester?>,
    onViewAllClick: () -> Unit,
    onItemClick: (BaseItemDto) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = section.title,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (isWatchedFeed) {
                val returnTarget = rememberTvReturnTarget("watched_view_all:${section.title}")
                IconButton(
                    onClick = {
                        returnTarget.markSelected()
                        onViewAllClick()
                    },
                    modifier = returnTarget.modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = stringResource(R.string.dashboard_view_all),
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        val rowEntryFocusRequester = remember { FocusRequester() }
        LazyRow(
            modifier = Modifier.focusRestorer(rowEntryFocusRequester).focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
        ) {
            itemsIndexed(
                items = section.items,
                key = { index, item ->
                    "${item.id ?: item.name ?: section.title}_$index"
                }
            ) { index, item ->
                val cardFocus = remember { FocusRequester() }
                DisposableEffect(cardFocus) {
                    onDispose { if (lastCard.value === cardFocus) lastCard.value = null }
                }
                val returnTarget = rememberTvReturnTarget("discover:${section.title}:${item.id}", cardFocus)
                LibraryItemCard(
                    item = item,
                    cardModifier = returnTarget.modifier
                        .onFocusChanged { if (it.isFocused) lastCard.value = cardFocus }
                        .then(if (index == 0) Modifier.focusRequester(rowEntryFocusRequester) else Modifier),
                    mediaRepository = mediaRepository,
                    disableImageEnhancers = disablePosterEnhancers || isWatchedFeed,
                    watchedFeedStyle = isWatchedFeed,
                    onClick = {
                        returnTarget.markSelected()
                        onItemClick(item)
                    }
                )
            }
        }
    }
}

@Composable
private fun ErrorCard(
    message: String,
    onRetry: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.Surface)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.dashboard_discover_load_error),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Orange)
            ) {
                Text(text = stringResource(R.string.try_again))
            }
        }
    }
}

@Composable
private fun EmptyCard() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.Surface)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.Movie,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.42f),
                modifier = Modifier.size(34.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.dashboard_discover_empty_title),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.dashboard_discover_empty_message),
                color = Color.White.copy(alpha = 0.64f),
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
        }
    }
}