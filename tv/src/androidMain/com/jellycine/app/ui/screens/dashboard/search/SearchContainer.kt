package com.jellycine.app.ui.screens.dashboard.search

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.*
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jellycine.app.ui.screens.dashboard.TvNavInset
import com.jellycine.app.ui.screens.dashboard.home.*
import com.jellycine.app.ui.screens.dashboard.media.ChipText
import com.jellycine.app.ui.screens.dashboard.media.ToolbarChip
import com.jellycine.ui.theme.AppColors
import coil3.compose.AsyncImage
import com.jellycine.shared.R
import com.jellycine.util.image.disableEmbyPosterEnhancers
import com.jellycine.data.model.*
import com.jellycine.data.repository.*
import com.jellycine.ui.components.common.SeerrTopBadges
import com.jellycine.ui.screens.dashboard.search.*

@Composable
fun SearchContainer(
    onNavigateToDetail: (BaseItemDto) -> Unit = {},
    onCancel: () -> Unit = {}
) {
    val context = LocalContext.current
    val authRepository = remember(context) { AuthRepositoryProvider.getInstance(context) }
    val mediaRepository = remember { MediaRepositoryProvider.getInstance(context) }
    val viewModel: SearchViewModel = viewModel {
        SearchViewModel(
            mediaRepository = mediaRepository,
            authRepository = authRepository,
            seerr = SeerSearch(SeerrRepository(context.applicationContext))
        )
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedDiscoveryTab by viewModel.selectedDiscoveryTab.collectAsStateWithLifecycle()
    val selectedSearchTypes by viewModel.selectedSearchTypes.collectAsStateWithLifecycle()

    val disablePosterEnhancers = disableEmbyPosterEnhancers()
    val carouselFocusRequester = remember { FocusRequester() }
    val selectedTabFocusRequester = remember { FocusRequester() }
    val keyboardFocusRequester = remember { FocusRequester() }

    var isKeyboardOpen by remember { mutableStateOf(false) }
    val isSearchActive = searchQuery.isNotEmpty()

    SeerrConnectionEffect(viewModel = viewModel, authRepository = authRepository)

    SearchPrefetchEffect(
        uiState = uiState,
        isSearchActive = isSearchActive,
        mediaRepository = mediaRepository,
        disablePosterEnhancers = disablePosterEnhancers
    )

    LaunchedEffect(isKeyboardOpen) {
        if (isKeyboardOpen) keyboardFocusRequester.requestFocus()
    }

    BackHandler(enabled = isKeyboardOpen) {
        viewModel.updateSearchQuery("")
        isKeyboardOpen = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val showSeerrDiscovery = uiState.showsSeerrDiscovery(selectedDiscoveryTab)

        if (!isKeyboardOpen) {
            val suggestions = if (showSeerrDiscovery) uiState.seerrDiscoveryItems else uiState.suggestions
            val openSuggestion: (BaseItemDto) -> Unit = {
                onNavigateToDetail(it.withJellyfinNavigationId())
            }

            ImmersiveSection(
                mediaRepository = mediaRepository,
                movies = suggestions,
                isLoading = if (showSeerrDiscovery) uiState.seerrDiscoveryLoading else uiState.SuggestionsLoading,
                onItemClick = openSuggestion,
                modifier = Modifier.fillMaxSize(),
                placeholder = { SuggestionsSkeleton() },
                stories = {
                    TvSuggestionsStories(
                        suggestions = suggestions,
                        onItemClick = openSuggestion,
                        mediaRepository = mediaRepository,
                        carouselFocusRequester = carouselFocusRequester,
                        onUpPressed = { selectedTabFocusRequester.requestFocus() }
                    )
                }
            )

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(start = TvNavInset + 16.dp, top = 18.dp, end = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    uiState.discoveryTabs.forEach { tab ->
                        ToolbarChip(
                            onClick = { viewModel.selectDiscoveryTab(tab) },
                            modifier = if (tab == selectedDiscoveryTab) {
                                Modifier.focusRequester(selectedTabFocusRequester)
                            } else {
                                Modifier
                            },
                            isSelected = tab == selectedDiscoveryTab
                        ) { color ->
                            ChipText(tab.label(), color)
                        }
                    }
                }

                SearchIconButton(onClick = { isKeyboardOpen = true })
            }
        }

        AnimatedVisibility(
            visible = isKeyboardOpen,
            enter = fadeIn(tween(200)) + slideInHorizontally(tween(250)) { -it },
            exit = fadeOut(tween(150)) + slideOutHorizontally(tween(200)) { -it }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .padding(start = TvNavInset)
            ) {
                LetterKeyboard(
                    onLetterClick = { viewModel.updateSearchQuery(searchQuery + it) },
                    onDeleteClick = {
                        if (searchQuery.isNotEmpty()) viewModel.updateSearchQuery(searchQuery.dropLast(1))
                    },
                    onClearClick = { viewModel.updateSearchQuery("") },
                    onBackPressed = {
                        viewModel.updateSearchQuery("")
                        isKeyboardOpen = false
                    },
                    focusRequester = keyboardFocusRequester,
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(260.dp)
                        .padding(start = 24.dp, top = 24.dp, bottom = 24.dp, end = 16.dp)
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 16.dp, top = 24.dp, end = 32.dp, bottom = 24.dp)
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.5f),
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = searchQuery.ifEmpty { stringResource(R.string.search_hint) },
                                color = if (searchQuery.isEmpty()) Color.White.copy(alpha = 0.4f) else Color.White,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (isSearchActive) {
                        Row(
                            modifier = Modifier.padding(bottom = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SearchMediaType.entries.forEach { type ->
                                ToolbarChip(
                                    onClick = { viewModel.toggleSearchType(type) },
                                    isSelected = type in selectedSearchTypes
                                ) { color ->
                                    ChipText(
                                        stringResource(
                                            when (type) {
                                                SearchMediaType.MOVIE -> R.string.movies
                                                SearchMediaType.SERIES -> R.string.search_results_shows
                                                SearchMediaType.EPISODE -> R.string.search_results_episodes
                                            }
                                        ),
                                        color
                                    )
                                }
                            }
                        }

                        if (uiState.isSearching) {
                            SearchResultsViewSkeleton(modifier = Modifier.weight(1f))
                        } else if (uiState.hasSearchResults) {
                            TvSearchResults(
                                uiState = uiState,
                                mediaRepository = mediaRepository,
                                disablePosterEnhancers = disablePosterEnhancers,
                                onItemClick = onNavigateToDetail,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                EmptySearchState(
                                    message = uiState.error ?: stringResource(R.string.search_no_results)
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .offset(y = (-32).dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.2f),
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Start typing to search",
                                    color = Color.White.copy(alpha = 0.4f),
                                    fontSize = 15.sp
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
private fun SearchIconButton(onClick: () -> Unit) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .size(32.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.Enter, Key.NumPadEnter, Key.DirectionCenter -> { onClick(); true }
                        else -> false
                    }
                } else false
            }
            .clickable { onClick() }
            .focusable(),
        color = if (isFocused) Color.White else Color.Transparent,
        border = BorderStroke(2.dp, if (isFocused) Color.White else Color.White.copy(alpha = 0.15f)),
        shape = CircleShape
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = stringResource(R.string.search),
                tint = if (isFocused) Color.Black else Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun LetterKeyboard(
    onLetterClick: (String) -> Unit,
    onDeleteClick: () -> Unit,
    onClearClick: () -> Unit,
    onBackPressed: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier
) {
    val keys = remember {
        listOf(
            "a", "b", "c", "d", "e", "f",
            "g", "h", "i", "j", "k", "l",
            "m", "n", "o", "p", "q", "r",
            "s", "t", "u", "v", "w", "x",
            "y", "z", "1", "2", "3", "4",
            "5", "6", "7", "8", "9", "0"
        )
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(6),
        modifier = modifier
            .focusRequester(focusRequester)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                    onBackPressed(); true
                } else false
            },
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(keys) { letter ->
            KeyboardKey(label = letter, onClick = { onLetterClick(letter) })
        }
        item { KeyboardKey(label = "␣", onClick = { onLetterClick(" ") }) }
        item { KeyboardKey(label = "⌫", onClick = onDeleteClick) }
        item { KeyboardKey(label = "CLR", onClick = onClearClick) }
    }
}

@Composable
private fun KeyboardKey(label: String, onClick: () -> Unit) {
    var isFocused by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .background(
                color = if (isFocused) Color.White else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(8.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
            .focusable(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isFocused) Color.Black else Color.White,
            fontSize = if (label.length > 1) 14.sp else 18.sp,
            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TvSearchResults(
    uiState: SearchUiState,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
    onItemClick: (BaseItemDto) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val bringIntoViewSpec = remember(density) { edgeSpec(density) }

    CompositionLocalProvider(LocalBringIntoViewSpec provides bringIntoViewSpec) {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (uiState.movieResults.isNotEmpty() || uiState.seerrMovieResults.isNotEmpty()) {
                item {
                    SearchResultRow(
                        title = stringResource(R.string.movies),
                        items = uiState.movieResults,
                        seerrItems = uiState.seerrMovieResults,
                        mediaRepository = mediaRepository,
                        disablePosterEnhancers = disablePosterEnhancers,
                        onItemClick = onItemClick
                    )
                }
            }

            if (uiState.showResults.isNotEmpty() || uiState.seerrShowResults.isNotEmpty()) {
                item {
                    SearchResultRow(
                        title = stringResource(R.string.search_results_shows),
                        items = uiState.showResults,
                        seerrItems = uiState.seerrShowResults,
                        mediaRepository = mediaRepository,
                        disablePosterEnhancers = disablePosterEnhancers,
                        onItemClick = onItemClick
                    )
                }
            }

            if (uiState.episodeResults.isNotEmpty()) {
                item {
                    SearchResultRow(
                        title = stringResource(R.string.search_results_episodes),
                        items = uiState.episodeResults,
                        seerrItems = emptyList(),
                        mediaRepository = mediaRepository,
                        disablePosterEnhancers = true,
                        isEpisodes = true,
                        onItemClick = onItemClick
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    title: String,
    items: List<BaseItemDto>,
    seerrItems: List<SeerrRecommendationTitle>,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
    isEpisodes: Boolean = false,
    onItemClick: (BaseItemDto) -> Unit
) {
    val rowEntryFocusRequester = remember { FocusRequester() }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(start = 4.dp, end = 8.dp, bottom = 8.dp)
        )

        LazyRow(
            modifier = Modifier.fillMaxWidth().focusRestorer(rowEntryFocusRequester).focusGroup(),
            contentPadding = PaddingValues(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(
                items = items,
                key = { index, item -> "${item.id ?: item.name}_$index" }
            ) { index, item ->
                LibraryItemCard(
                    item = item,
                    cardModifier = if (index == 0) Modifier.focusRequester(rowEntryFocusRequester) else Modifier,
                    mediaRepository = mediaRepository,
                    disableImageEnhancers = disablePosterEnhancers,
                    useLandscapeLayout = isEpisodes,
                    expandOnFocus = false,
                    onClick = { onItemClick(item) }
                )
            }

            itemsIndexed(
                items = seerrItems,
                key = { index, item -> "seerr-${item.mediaType}-${item.tmdbId}_$index" }
            ) { index, item ->
                SeerrSearchCard(
                    item = item,
                    modifier = if (items.isEmpty() && index == 0) Modifier.focusRequester(rowEntryFocusRequester) else Modifier,
                    onClick = { onItemClick(item.toSeerDetailItem()) }
                )
            }
        }
    }
}

@Composable
private fun SeerrSearchCard(
    item: SeerrRecommendationTitle,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val posterUrl = remember(item.posterUrl) { item.posterUrl?.takeIf { it.isNotBlank() } }

    Column(modifier = Modifier.width(112.dp)) {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .height(166.dp)
                .onFocusChanged { isFocused = it.isFocused },
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = AppColors.SurfaceRaised),
            border = if (isFocused) BorderStroke(3.dp, Color.White) else null,
            onClick = onClick
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (posterUrl != null) {
                    AsyncImage(
                        model = posterUrl,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                SeerrTopBadges(
                    requestState = item.requestState,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }

        Text(
            text = item.title,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp)
        )
    }
}
