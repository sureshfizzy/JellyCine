package com.jellycine.ui.screens.dashboard.media

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.*
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jellycine.data.model.*
import com.jellycine.data.repository.*
import com.jellycine.preferences.Preferences
import com.jellycine.resources.*
import com.jellycine.ui.components.common.*
import com.jellycine.ui.screens.dashboard.home.*
import com.jellycine.ui.screens.dashboard.search.PillChip
import com.jellycine.ui.theme.AppColors
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.jetbrains.compose.resources.*

const val MinTitlesForTabs = 12
private const val MinTitlesPerGenre = 3
private const val MinRowsBeforeNote = 3
private val TabWidth = 72.dp
private val TabHeight = 40.dp
private val TabSpacing = 4.dp
private val SortSize = 52.dp
private val SpotlightBarHeight = 60.dp
private val ChipRowHeight = 52.dp
private const val SpotlightGridColumns = 3

enum class LibraryTab { FOR_YOU, GENRES, ALL }

val LibraryGenreShape = RoundedCornerShape(16.dp)

val LibraryGenreColors = listOf(
    AppColors.Blue, AppColors.Orange, AppColors.Amber, AppColors.Purple, AppColors.Red,
    AppColors.Teal, AppColors.Green, AppColors.Indigo, AppColors.Pink, AppColors.Cyan
)

data class LibraryUiState(
    val titles: List<BaseItemDto>? = null,
    val genres: List<Pair<String, List<BaseItemDto>>> = emptyList(),
    val rows: List<SmartRowUi>? = null,
    val featured: List<BaseItemDto>? = null,
    val imageHeaders: Map<String, String> = emptyMap()
) {
    val shownGenres: List<Pair<String, List<BaseItemDto>>> get() = genres.filter { it.second.size >= MinTitlesPerGenre }

    fun itemsIn(genre: String?): List<BaseItemDto>? = genres.firstOrNull { it.first == genre }?.second
}

class LibraryViewModel(
    mediaRepository: MediaRepository,
    libraryId: String,
    movies: Boolean,
    hideWatched: Boolean,
    spotlight: Boolean,
    carousel: Boolean
) : ViewModel() {
    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    init {
        if (spotlight && carousel) {
            viewModelScope.launch {
                val imageHeaders = mediaRepository.getImageAuthHeaders()
                val featured = mediaRepository.getFeaturedItems(if (movies) "Movie" else "Series", libraryId)
                    .getOrNull()?.items.orEmpty()
                _uiState.update { it.copy(featured = featured, imageHeaders = imageHeaders) }
            }
        }
        viewModelScope.launch {
            val page = if (movies) SmartRowPage.MOVIES else SmartRowPage.TV_SHOWS
            val rows = SmartRowLoader(mediaRepository, null, libraryId) {}.load(page, hideWatched) { partial ->
                _uiState.update { it.copy(rows = partial) }
            }
            val titles = mediaRepository.getSmartRowCandidates(if (movies) "Movie" else "Series", libraryId)
                .getOrNull().orEmpty()
            val genres = withContext(Dispatchers.Default) {
                titles.flatMap { item -> item.genres.orEmpty().map { it to item } }
                    .groupBy({ it.first }, { it.second })
                    .toList()
                    .sortedByDescending { it.second.size }
            }
            _uiState.update { it.copy(titles = titles, genres = genres, rows = rows) }
        }
    }
}

fun List<BaseItemDto>.visibleItems(hideWatched: Boolean): List<BaseItemDto> =
    filterNot { hideWatched && it.userData?.played == true }

@Composable
fun rememberGenreRows(
    libraryId: String,
    genre: String?,
    items: List<BaseItemDto>,
    movies: Boolean,
    hideWatched: Boolean,
    mediaRepository: MediaRepository,
    watched: List<BaseItemDto> = emptyList()
): List<SmartRowUi>? {
    val themes by produceState(emptyMap<String?, BaseItemDto>(), genre) {
        value = emptyMap()
        val name = genre ?: return@produceState
        value = mediaRepository.getSmartRowCandidates(if (movies) "Movie" else "Series", libraryId, name)
            .getOrNull().orEmpty().associateBy { it.id }
    }
    return remember(genre, items, themes, watched) {
        genre?.let { name ->
            val titles = items.map { item ->
                themes[item.id]?.let { item.copy(overview = it.overview, tags = it.tags) } ?: item
            }
            SmartRowEngine.genreRows(libraryId, name, titles, movies, hideWatched, watched)
                .onEach { SmartRowRegistry.put(it.viewAllId, it.all) }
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
    initialGenre: String? = null,
    disablePosterEnhancers: Boolean,
    hideWatched: Boolean,
    spotlight: Boolean,
    carouselHeight: String,
    onBackPressed: () -> Unit,
    onItemClick: (BaseItemDto) -> Unit,
    onNavigateToViewAll: (String, String?, String) -> Unit
) {
    val movies = contentType == ContentType.MOVIES
    val carousel = carouselHeight != Preferences.LIBRARY_CAROUSEL_OFF
    val viewModel = viewModel(key = "library:$libraryId:$hideWatched:$spotlight:$carousel") {
        LibraryViewModel(mediaRepository, libraryId, movies, hideWatched, spotlight, carousel)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var tab by rememberSaveable(libraryId, initialGenre) {
        mutableStateOf(if (initialGenre != null) LibraryTab.GENRES else LibraryTab.FOR_YOU)
    }
    var genre by rememberSaveable(libraryId, initialGenre) { mutableStateOf(initialGenre) }
    val forYouState = rememberLazyListState()
    val genresState = rememberLazyGridState()
    val titles = state.titles
    val isSmallLibrary = titles != null && titles.size < MinTitlesForTabs
    val showAll = isSmallLibrary || tab == LibraryTab.ALL
    val openGenre = genre?.takeIf { tab == LibraryTab.GENRES }
    val back = { if (openGenre != null && openGenre != initialGenre) genre = null else onBackPressed() }
    val watchedPicks = { name: String? -> if (name == initialGenre) SmartRowRegistry.watched(name) else emptyList() }
    val sortSheetState = remember { SortSheetState() }
    val stateHolder = rememberSaveableStateHolder()
    val fewTitlesNote = titles?.takeIf { it.size < MinTitlesForTabs }
        ?.let { stringResource(Res.string.library_few_titles, MinTitlesForTabs - it.size) }

    val allTitles: @Composable (() -> Unit, SortSheetState?) -> Unit = { onBack, sheetState ->
        ViewAllScreen(
            mediaRepository = mediaRepository,
            authRepository = authRepository,
            contentType = contentType,
            parentId = libraryId,
            title = title,
            disablePosterEnhancers = disablePosterEnhancers,
            onBackPressed = onBack,
            onItemClick = onItemClick,
            sortSheetState = sheetState,
            note = fewTitlesNote
        )
    }

    if (titles != null && titles.isEmpty()) {
        BackHandler { onBackPressed() }
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            Column(modifier = Modifier.fillMaxSize()) {
                CompactPageHeader(
                    title = title,
                    subtitle = null,
                    horizontalPadding = 60.dp,
                    verticalPadding = 18.dp,
                    bottomPadding = 4.dp,
                    titleFontWeight = FontWeight.Bold,
                    subtitleFontSize = 13.sp,
                    centered = true
                )
                EmptyMessage(
                    title = stringResource(Res.string.library_empty_title),
                    message = stringResource(Res.string.library_empty_message),
                    modifier = Modifier.weight(1f)
                )
            }
            BackButton(onClick = onBackPressed, modifier = Modifier.align(Alignment.TopStart))
        }
        return
    }

    if (spotlight) {
        var showGrid by rememberSaveable(libraryId) { mutableStateOf(false) }
        val listState = rememberLazyListState()
        if (showGrid) {
            BackHandler { showGrid = false }
            allTitles({ showGrid = false }, null)
        } else {
            val spotlightBack = { if (genre != null && genre != initialGenre) genre = null else onBackPressed() }
            BackHandler { spotlightBack() }
            val genreItems = state.itemsIn(genre)
            val genreRows = rememberGenreRows(libraryId, genre, genreItems.orEmpty(), movies, hideWatched, mediaRepository, watchedPicks(genre))
            LibrarySpotlight(
                title = title,
                libraryId = libraryId,
                state = state,
                listState = listState,
                selectedGenre = genre,
                rows = if (genre == null) state.rows else genreRows,
                gridItems = when {
                    genreRows?.isEmpty() == true -> genreItems.orEmpty().visibleItems(hideWatched)
                    genre == null && isSmallLibrary -> titles.orEmpty().visibleItems(hideWatched)
                    else -> emptyList()
                },
                note = fewTitlesNote.takeIf { genre == null },
                carouselHeight = carouselHeight,
                mediaRepository = mediaRepository,
                disablePosterEnhancers = disablePosterEnhancers,
                onGenreSelected = { genre = it },
                onViewAllClick = { showGrid = true },
                onBackPressed = spotlightBack,
                onItemClick = onItemClick,
                onNavigateToViewAll = onNavigateToViewAll
            )
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Crossfade(
            targetState = if (showAll) LibraryTab.ALL to null else tab to openGenre,
            animationSpec = tween(220),
            label = "library_content"
        ) { (shownTab, shownGenre) ->
            Box(modifier = Modifier.fillMaxSize()) {
                if (shownTab == LibraryTab.ALL) {
                    stateHolder.SaveableStateProvider("all") {
                        allTitles(onBackPressed, sortSheetState.takeUnless { isSmallLibrary })
                    }
                } else {
                    BackHandler { back() }
                    val genreItems = state.itemsIn(shownGenre)
                    val subtitle = (genreItems ?: titles)?.size?.takeUnless { shownTab == LibraryTab.FOR_YOU }?.let {
                        pluralStringResource(Res.plurals.my_media_items_count, it, it)
                    }
                    val header: @Composable () -> Unit = {
                        CompactPageHeader(
                            title = shownGenre ?: title,
                            subtitle = subtitle,
                            horizontalPadding = 60.dp,
                            verticalPadding = 18.dp,
                            bottomPadding = 4.dp,
                            titleFontWeight = FontWeight.Bold,
                            subtitleFontSize = 13.sp,
                            centered = true
                        )
                    }
                    val genreListState = rememberLazyListState()
                    val genreGridState = rememberLazyGridState()
                    var listState: LazyListState? = null
                    var gridState: LazyGridState? = null
                    when {
                        shownGenre != null -> {
                            val rows = rememberGenreRows(libraryId, shownGenre, genreItems.orEmpty(), movies, hideWatched, mediaRepository, watchedPicks(shownGenre)).orEmpty()
                            if (rows.isEmpty()) {
                                gridState = genreGridState
                                LibraryGrid(header, genreItems.orEmpty().visibleItems(hideWatched), genreGridState, mediaRepository, disablePosterEnhancers, onItemClick)
                            } else {
                                listState = genreListState
                                LibraryRows(header, rows, genreListState, mediaRepository, disablePosterEnhancers, onItemClick, onNavigateToViewAll)
                            }
                        }
                        shownTab == LibraryTab.GENRES -> {
                            gridState = genresState
                            LibraryGenres(header, state.shownGenres, genresState, mediaRepository, disablePosterEnhancers) { genre = it }
                        }
                        else -> {
                            listState = forYouState
                            LibraryRows(
                                header, state.rows, forYouState, mediaRepository, disablePosterEnhancers, onItemClick, onNavigateToViewAll,
                                endNote = state.rows?.let { it.size < MinRowsBeforeNote } == true
                            )
                        }
                    }
                    BackButton(onClick = back, modifier = Modifier.align(Alignment.TopStart))
                    val isTablet = isTabletLayout(containerWidthDp())
                    val compactDistance = if (isTablet) 132.dp else 92.dp
                    val compactProgress = listState?.let { rememberCompactProgress(it, compactDistance) }
                        ?: gridState?.let { rememberCompactProgress(it, compactDistance) }
                        ?: 0f
                    val scope = rememberCoroutineScope()
                    CompactTitleChips(
                        title = shownGenre ?: title,
                        count = subtitle,
                        progress = compactProgress,
                        isTablet = isTablet,
                        onTitleClick = {
                            scope.launch {
                                listState?.animateScrollToItem(0)
                                gridState?.animateScrollToItem(0)
                            }
                        }
                    )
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
private fun LibrarySpotlight(
    title: String,
    libraryId: String,
    state: LibraryUiState,
    listState: LazyListState,
    selectedGenre: String?,
    rows: List<SmartRowUi>?,
    gridItems: List<BaseItemDto>,
    note: String?,
    carouselHeight: String,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
    onGenreSelected: (String?) -> Unit,
    onViewAllClick: () -> Unit,
    onBackPressed: () -> Unit,
    onItemClick: (BaseItemDto) -> Unit,
    onNavigateToViewAll: (String, String?, String) -> Unit
) {
    val barBottom = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + SpotlightBarHeight
    val barBottomPx = with(LocalDensity.current) { barBottom.roundToPx() }
    val chipsTop by remember(listState, barBottomPx) {
        derivedStateOf {
            val chips = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "chips" }
            when {
                chips != null -> maxOf(chips.offset, barBottomPx)
                listState.firstVisibleItemIndex > 1 -> barBottomPx
                else -> null
            }
        }
    }
    val carousel = carouselHeight != Preferences.LIBRARY_CAROUSEL_OFF
    val parallaxOffset by remember(listState) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else 0f
        }
    }
    val barColor by animateColorAsState(
        targetValue = if (!carousel || chipsTop == barBottomPx) Color.Black else Color.Transparent,
        animationSpec = tween(220),
        label = "library_spotlight_bar"
    )
    val chipsScroll = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    val isTablet = isTabletLayout(containerWidthDp())

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "feature") {
                if (carousel) {
                    FeatureTab(
                        mediaRepository = mediaRepository,
                        imageHeaders = state.imageHeaders,
                        featuredItems = state.featured.orEmpty(),
                        isLoading = state.featured == null,
                        selectedCategory = libraryId,
                        carouselHeight = carouselHeight,
                        verticalParallaxOffsetPx = parallaxOffset,
                        onItemClick = onItemClick
                    )
                } else {
                    Spacer(modifier = Modifier.height(barBottom - 12.dp))
                }
            }
            if (note == null) item(key = "chips") { Spacer(modifier = Modifier.height(ChipRowHeight)) }
            if (gridItems.isEmpty()) {
                smartRowItems(
                    rows = rows,
                    mediaRepository = mediaRepository,
                    disablePosterEnhancers = disablePosterEnhancers,
                    onItemClick = onItemClick,
                    onNavigateToViewAll = onNavigateToViewAll
                )
                if (selectedGenre == null && rows != null && rows.size < MinRowsBeforeNote) {
                    item { ContentNote(stringResource(Res.string.library_rows_end), Modifier.padding(horizontal = 16.dp)) }
                }
            } else {
                note?.let { item { ContentNote(it, Modifier.padding(horizontal = 16.dp)) } }
                items(gridItems.chunked(SpotlightGridColumns)) { line ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        line.forEach { item ->
                            Box(modifier = Modifier.weight(1f)) {
                                PosterCard(
                                    item = item,
                                    isTablet = isTablet,
                                    mediaRepository = mediaRepository,
                                    disablePosterEnhancers = disablePosterEnhancers,
                                    onClick = { onItemClick(item) }
                                )
                            }
                        }
                        repeat(SpotlightGridColumns - line.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
            }
        }

        chipsTop?.takeIf { note == null }?.let { top ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .offset { IntOffset(0, top) }
                    .fillMaxWidth()
                    .height(ChipRowHeight)
                    .background(Color.Black)
                    .scrollable(listState, Orientation.Vertical, reverseDirection = true)
                    .horizontalScroll(chipsScroll)
                    .padding(horizontal = 16.dp)
            ) {
                (listOf<String?>(null) + state.shownGenres.map { it.first }).forEach { name ->
                    PillChip(
                        label = name ?: stringResource(Res.string.library_for_you),
                        selected = name == selectedGenre,
                        onClick = {
                            onGenreSelected(name)
                            if (top == barBottomPx) {
                                coroutineScope.launch { listState.scrollToItem(1, -barBottomPx) }
                            }
                        }
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(barBottom)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
                .background(barColor)
        ) {
            BackButton(onClick = onBackPressed, modifier = Modifier.align(Alignment.TopStart))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 64.dp, top = 10.dp, end = 64.dp)
                    .height(40.dp)
            ) {
                Text(
                    text = title,
                    color = Color.White.copy(alpha = barColor.alpha),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OverlayButton(
                icon = Icons.Rounded.GridView,
                contentDescription = stringResource(Res.string.dashboard_view_all),
                onClick = onViewAllClick,
                modifier = Modifier.align(Alignment.TopEnd),
                padding = PaddingValues(top = 10.dp, end = 14.dp)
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
    onNavigateToViewAll: (String, String?, String) -> Unit,
    endNote: Boolean = false
) {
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
        if (endNote) item { ContentNote(stringResource(Res.string.library_rows_end), Modifier.padding(horizontal = 16.dp)) }
    }
}

@Composable
private fun LibraryGrid(
    header: @Composable () -> Unit,
    items: List<BaseItemDto>,
    state: LazyGridState,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
    onItemClick: (BaseItemDto) -> Unit
) {
    val isTablet = isTabletLayout(containerWidthDp())
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = if (isTablet) 140.dp else 100.dp),
        state = state,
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
            LibraryGenreCard(
                name = name,
                items = items,
                color = LibraryGenreColors[index % LibraryGenreColors.size],
                mediaRepository = mediaRepository,
                disablePosterEnhancers = disablePosterEnhancers,
                big = index == 0,
                onClick = { onGenreClick(name) }
            )
        }
    }
}

@Composable
fun LibraryGenreCard(
    name: String,
    items: List<BaseItemDto>,
    color: Color,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    big: Boolean = false
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (big) 138.dp else 108.dp)
            .clip(LibraryGenreShape)
            .background(Brush.linearGradient(listOf(color.copy(alpha = 0.65f), color.copy(alpha = 0.18f))))
            .clickable(onClick = onClick)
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
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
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