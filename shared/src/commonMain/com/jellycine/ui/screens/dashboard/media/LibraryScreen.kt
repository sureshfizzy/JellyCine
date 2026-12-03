package com.jellycine.ui.screens.dashboard.media

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.*
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jellycine.data.model.*
import com.jellycine.data.repository.*
import com.jellycine.resources.*
import com.jellycine.ui.components.common.*
import com.jellycine.ui.screens.dashboard.home.*
import com.jellycine.ui.theme.AppColors
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.jetbrains.compose.resources.*

private const val MinTitlesForTabs = 12
private val TabWidth = 72.dp
private val TabHeight = 40.dp
private val TabSpacing = 4.dp
private val SortSize = 52.dp

private enum class LibraryTab { FOR_YOU, GENRES, ALL }

private data class LibraryUiState(
    val titles: List<BaseItemDto>? = null,
    val genres: List<Pair<String, List<BaseItemDto>>> = emptyList(),
    val rows: List<SmartRowUi>? = null
)

private class LibraryViewModel(
    mediaRepository: MediaRepository,
    libraryId: String,
    movies: Boolean,
    hideWatched: Boolean
) : ViewModel() {
    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val titles = mediaRepository.getSmartRowCandidates(if (movies) "Movie" else "Series", libraryId)
                .getOrNull().orEmpty()
            val genres = withContext(Dispatchers.Default) {
                titles.flatMap { item -> item.genres.orEmpty().map { it to item } }
                    .groupBy({ it.first }, { it.second })
                    .toList()
                    .sortedByDescending { it.second.size }
            }
            _uiState.value = LibraryUiState(titles, genres)
            val rows = SmartRowLoader(mediaRepository, null, libraryId) {}.load(if (movies) SmartRowPage.MOVIES else SmartRowPage.TV_SHOWS, hideWatched)
            _uiState.value = _uiState.value.copy(rows = rows)
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun LibraryScreen(
    mediaRepository: MediaRepository,
    authRepository: AuthRepository,
    contentType: ContentType,
    libraryId: String,
    title: String,
    disablePosterEnhancers: Boolean,
    hideWatched: Boolean,
    onBackPressed: () -> Unit,
    onItemClick: (BaseItemDto) -> Unit,
    onNavigateToViewAll: (String, String?, String) -> Unit
) {
    val movies = contentType == ContentType.MOVIES
    val viewModel = viewModel(key = "library:$libraryId:$hideWatched") {
        LibraryViewModel(mediaRepository, libraryId, movies, hideWatched)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var tab by rememberSaveable(libraryId) { mutableStateOf(LibraryTab.FOR_YOU) }
    var genre by rememberSaveable(libraryId) { mutableStateOf<String?>(null) }
    val forYouState = rememberLazyListState()
    val genresState = rememberLazyGridState()
    val titles = state.titles
    val isSmallLibrary = titles != null && titles.size < MinTitlesForTabs
    val showAll = isSmallLibrary || tab == LibraryTab.ALL
    val openGenre = genre?.takeIf { tab == LibraryTab.GENRES }
    val back = { if (openGenre != null) genre = null else onBackPressed() }
    val sortSheetState = remember { SortSheetState() }
    val stateHolder = rememberSaveableStateHolder()

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Crossfade(
            targetState = if (showAll) LibraryTab.ALL to null else tab to openGenre,
            animationSpec = tween(220),
            label = "library_content"
        ) { (shownTab, shownGenre) ->
            Box(modifier = Modifier.fillMaxSize()) {
                if (shownTab == LibraryTab.ALL) {
                    stateHolder.SaveableStateProvider("all") {
                        ViewAllScreen(
                            mediaRepository = mediaRepository,
                            authRepository = authRepository,
                            contentType = contentType,
                            parentId = libraryId,
                            title = title,
                            disablePosterEnhancers = disablePosterEnhancers,
                            onBackPressed = onBackPressed,
                            onItemClick = onItemClick,
                            sortSheetState = sortSheetState.takeUnless { isSmallLibrary }
                        )
                    }
                } else {
                    BackHandler { back() }
                    val genreItems = state.genres.firstOrNull { it.first == shownGenre }?.second
                    val subtitle = (genreItems ?: titles)?.size?.let {
                        pluralStringResource(Res.plurals.my_media_items_count, it, it)
                    }
                    val header: @Composable () -> Unit = {
                        CompactPageHeader(
                            title = shownGenre ?: title,
                            subtitle = subtitle,
                            horizontalPadding = 60.dp,
                            verticalPadding = 18.dp,
                            titleFontWeight = FontWeight.Bold,
                            subtitleFontSize = 13.sp,
                            centered = true
                        )
                    }
                    when {
                        shownGenre != null -> {
                            val rows = remember(shownGenre, titles) {
                                SmartRowEngine.genreRows(libraryId, shownGenre, genreItems.orEmpty(), movies, hideWatched)
                                    .onEach { SmartRowRegistry.put(it.viewAllId, it.all) }
                            }
                            if (rows.isEmpty()) {
                                val items = genreItems.orEmpty().filterNot { hideWatched && it.userData?.played == true }
                                LibraryGrid(header, items, mediaRepository, disablePosterEnhancers, onItemClick)
                            } else {
                                LibraryRows(header, rows, rememberLazyListState(), mediaRepository, disablePosterEnhancers, onItemClick, onNavigateToViewAll)
                            }
                        }
                        shownTab == LibraryTab.GENRES -> LibraryGenres(header, state.genres, genresState, mediaRepository, disablePosterEnhancers) { genre = it }
                        else -> LibraryRows(header, state.rows, forYouState, mediaRepository, disablePosterEnhancers, onItemClick, onNavigateToViewAll)
                    }
                    BackButton(onClick = back, modifier = Modifier.align(Alignment.TopStart))
                }
            }
        }

        if (!isSmallLibrary && openGenre == null) {
            LibraryBottomBar(
                selected = tab,
                onSelected = { tab = it },
                sortSheetState = sortSheetState,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
private fun LibraryRows(
    header: @Composable () -> Unit,
    rows: List<SmartRowUi>?,
    state: LazyListState,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
    onItemClick: (BaseItemDto) -> Unit,
    onNavigateToViewAll: (String, String?, String) -> Unit
) {
    PreloadSmartRowImages(rows.orEmpty(), mediaRepository)
    LazyColumn(
        state = state,
        contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "header") { header() }
        smartRowItems(
            rows = rows,
            mediaRepository = mediaRepository,
            disablePosterEnhancers = disablePosterEnhancers,
            onItemClick = onItemClick,
            onNavigateToViewAll = onNavigateToViewAll
        )
    }
}

@Composable
private fun LibraryGrid(
    header: @Composable () -> Unit,
    items: List<BaseItemDto>,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
    onItemClick: (BaseItemDto) -> Unit
) {
    val isTablet = isTabletLayout(containerWidthDp())
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = if (isTablet) 140.dp else 100.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { header() }
        items(items, key = { it.id.orEmpty() }) { item ->
            PosterCard(
                item = item,
                isTablet = isTablet,
                mediaRepository = mediaRepository,
                disablePosterEnhancers = disablePosterEnhancers,
                onClick = { onItemClick(item) }
            )
        }
    }
}

@Composable
private fun LibraryGenres(
    header: @Composable () -> Unit,
    genres: List<Pair<String, List<BaseItemDto>>>,
    state: LazyGridState,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
    onGenreClick: (String) -> Unit
) {
    val colors = listOf(
        AppColors.Blue, AppColors.Orange, AppColors.Amber, AppColors.Purple, AppColors.Red,
        AppColors.Teal, AppColors.Green, AppColors.Indigo, AppColors.Pink, AppColors.Cyan
    )
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 160.dp),
        state = state,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { header() }
        itemsIndexed(
            items = genres,
            key = { _, entry -> entry.first },
            span = { index, _ -> GridItemSpan(if (index == 0) maxLineSpan else 1) }
        ) { index, (name, items) ->
            val big = index == 0
            val color = colors[index % colors.size]
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (big) 138.dp else 108.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(color.copy(alpha = 0.65f), color.copy(alpha = 0.18f))))
                    .clickable { onGenreClick(name) }
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy((-12).dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 6.dp, y = 14.dp)
                        .rotate(8f)
                ) {
                    items.asSequence()
                        .filterNot { SmartRowCatalog.junkTitle.containsMatchIn(it.name.orEmpty()) }
                        .take(3)
                        .forEach { item ->
                            ImageLoader(
                                itemId = item.id,
                                imageMetadata = item,
                                contentDescription = null,
                                mediaRepository = mediaRepository,
                                hasImageEnhancers = !disablePosterEnhancers,
                                cornerRadius = 7,
                                modifier = Modifier
                                    .size(width = if (big) 66.dp else 42.dp, height = if (big) 98.dp else 62.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(AppColors.Surface)
                            )
                        }
                }
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = name,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = pluralStringResource(Res.plurals.my_media_items_count, items.size, items.size),
                        color = AppColors.SecondaryText,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryBottomBar(
    selected: LibraryTab,
    onSelected: (LibraryTab) -> Unit,
    sortSheetState: SortSheetState,
    modifier: Modifier = Modifier
) {
    val border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
    val indicatorOffset by animateDpAsState(
        targetValue = (TabWidth + TabSpacing) * selected.ordinal,
        animationSpec = tween(220),
        label = "library_tab_indicator"
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .navigationBarsPadding()
            .padding(bottom = 14.dp)
    ) {
        Spacer(modifier = Modifier.size(SortSize))
        Surface(shape = CircleShape, color = Color.Black, border = border, shadowElevation = 10.dp) {
            Box(modifier = Modifier.padding(6.dp)) {
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .size(width = TabWidth, height = TabHeight)
                        .background(Color.White, CircleShape)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(TabSpacing)) {
                    LibraryTab.entries.forEach { tab ->
                        val color by animateColorAsState(
                            targetValue = if (tab == selected) Color.Black else AppColors.SecondaryText,
                            animationSpec = tween(220),
                            label = "library_tab_text"
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(width = TabWidth, height = TabHeight)
                                .clip(CircleShape)
                                .clickable { onSelected(tab) }
                        ) {
                            Text(
                                text = stringResource(
                                    when (tab) {
                                        LibraryTab.FOR_YOU -> Res.string.library_for_you
                                        LibraryTab.GENRES -> Res.string.view_all_genres
                                        LibraryTab.ALL -> Res.string.recently_added_all
                                    }
                                ),
                                color = color,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        Box(modifier = Modifier.size(SortSize)) {
            androidx.compose.animation.AnimatedVisibility(
                visible = selected == LibraryTab.ALL,
                enter = fadeIn(tween(220)) + scaleIn(tween(220)),
                exit = fadeOut(tween(220)) + scaleOut(tween(220))
            ) {
                Surface(
                    onClick = { sortSheetState.sheetOpen = true },
                    shape = CircleShape,
                    color = Color.Black,
                    border = border,
                    shadowElevation = 10.dp,
                    modifier = Modifier.size(SortSize)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = stringResource(Res.string.view_all_sort),
                            tint = if (sortSheetState.hasActiveFilters) AppColors.Accent else Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}