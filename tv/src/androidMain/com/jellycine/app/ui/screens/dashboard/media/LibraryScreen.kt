package com.jellycine.app.ui.screens.dashboard.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jellycine.app.ui.screens.dashboard.*
import com.jellycine.app.ui.screens.dashboard.home.smartRowSections
import com.jellycine.app.ui.screens.detail.focusLift
import com.jellycine.data.model.*
import com.jellycine.data.repository.*
import com.jellycine.preferences.Preferences
import com.jellycine.shared.R
import com.jellycine.ui.screens.dashboard.home.*
import com.jellycine.ui.screens.dashboard.media.*
import com.jellycine.ui.theme.AppColors
import com.jellycine.util.image.*

private const val GenreColumns = 4

@Composable
internal fun LibraryScreen(
    contentType: ContentType,
    libraryId: String,
    title: String,
    initialGenre: String? = null,
    onNavigateToViewAll: (String, String?, String) -> Unit,
    onDestinationSelected: (DashboardDestination) -> Unit,
    onItemClick: (BaseItemDto) -> Unit
) {
    val context = LocalContext.current
    val mediaRepository = remember { MediaRepositoryProvider.getInstance(context) }
    val hideWatched = remember { Preferences(context).isHideWatchedEnabled() }
    val disablePosterEnhancers = disableEmbyPosterEnhancers()
    val movies = contentType == ContentType.MOVIES
    val viewModel = viewModel(key = "library:$libraryId:$hideWatched") {
        LibraryViewModel(mediaRepository, libraryId, movies, hideWatched, spotlight = false, carousel = false)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var tab by rememberSaveable(libraryId, initialGenre) {
        mutableStateOf(if (initialGenre != null) LibraryTab.GENRES else LibraryTab.FOR_YOU)
    }
    var genre by rememberSaveable(libraryId, initialGenre) { mutableStateOf(initialGenre) }
    var initialGenreFocused by rememberSaveable(libraryId, initialGenre) { mutableStateOf(false) }
    val returnKey = rememberSaveable(libraryId) { mutableStateOf<String?>(null) }
    val forYouState = rememberLazyListState()
    val genresState = rememberLazyGridState()
    val stateHolder = rememberSaveableStateHolder()
    val contentFocus = remember { FocusRequester() }
    val tabFocus = remember { FocusRequester() }
    val titles = state.titles
    val openGenre = genre?.takeIf { tab == LibraryTab.GENRES }

    if (titles != null && titles.size < MinTitlesForTabs) {
        ViewAllScreen(
            contentType = contentType,
            parentId = libraryId,
            title = title,
            onDestinationSelected = onDestinationSelected,
            onItemClick = onItemClick
        )
        return
    }

    LaunchedEffect(Unit) {
        if (returnKey.value == null && initialGenre == null) tabFocus.requestFocus()
    }
    BackHandler(enabled = openGenre != null && openGenre != initialGenre) {
        returnKey.value = "genre:$openGenre"
        genre = null
    }

    CompositionLocalProvider(LocalTvReturnFocus provides returnKey) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(contentFocus)
                    .focusRestorer()
                    .focusGroup()
            ) {
                val genreItems = state.itemsIn(openGenre)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = TvNavInset + 16.dp, end = 48.dp, top = 20.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = openGenre ?: title,
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (openGenre != null) {
                        val count = genreItems.orEmpty().size
                        Text(
                            text = pluralStringResource(R.plurals.my_media_items_count, count, count),
                            color = AppColors.SecondaryText,
                            fontSize = 13.sp
                        )
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.focusRestorer(tabFocus).focusGroup()
                        ) {
                            LibraryTab.entries.forEach { entry ->
                                ToolbarChip(
                                    onClick = { tab = entry },
                                    modifier = if (entry == tab) Modifier.focusRequester(tabFocus) else Modifier,
                                    isSelected = entry == tab
                                ) { color ->
                                    ChipText(
                                        stringResource(
                                            when (entry) {
                                                LibraryTab.FOR_YOU -> R.string.library_for_you
                                                LibraryTab.GENRES -> R.string.view_all_genres
                                                LibraryTab.ALL -> R.string.recently_added_all
                                            }
                                        ),
                                        color
                                    )
                                }
                            }
                        }
                    }
                }

                when {
                    openGenre != null -> {
                        val rows = rememberGenreRows(
                            libraryId,
                            openGenre,
                            genreItems.orEmpty(),
                            movies,
                            hideWatched,
                            mediaRepository,
                            if (openGenre == initialGenre) SmartRowRegistry.watched(openGenre) else emptyList()
                        ).orEmpty()
                        val firstFocus = remember { FocusRequester() }
                        val hasItems = !genreItems.isNullOrEmpty()
                        LaunchedEffect(openGenre, hasItems) {
                            val openedDirectly = openGenre == initialGenre && !initialGenreFocused && hasItems
                            if (openedDirectly || returnKey.value == "genre:$openGenre") {
                                withFrameNanos {}
                                runCatching { firstFocus.requestFocus() }
                                if (openedDirectly) initialGenreFocused = true
                                returnKey.value = null
                            }
                        }
                        if (rows.isEmpty()) {
                            val items = genreItems.orEmpty().visibleItems(hideWatched)
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(VIEW_ALL_COLUMNS),
                                contentPadding = PaddingValues(start = TvNavInset + 16.dp, top = 12.dp, end = 32.dp, bottom = 96.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(items, key = { _, item -> item.id.orEmpty() }) { index, item ->
                                    val returnTarget = rememberTvReturnTarget("genre_item:${item.id}")
                                    PosterCard(
                                        item = item,
                                        mediaRepository = mediaRepository,
                                        modifier = returnTarget.modifier.then(
                                            if (index == 0) Modifier.focusRequester(firstFocus) else Modifier
                                        ),
                                        onClick = {
                                            returnTarget.markSelected()
                                            onItemClick(item)
                                        }
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(bottom = 96.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                smartRowSections(
                                    rows = rows,
                                    mediaRepository = mediaRepository,
                                    disablePosterEnhancers = disablePosterEnhancers,
                                    initialFocusRequester = firstFocus,
                                    onItemClick = onItemClick,
                                    onNavigateToViewAll = onNavigateToViewAll
                                )
                            }
                        }
                    }

                    tab == LibraryTab.FOR_YOU -> LazyColumn(
                        state = forYouState,
                        contentPadding = PaddingValues(bottom = 96.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        smartRowSections(
                            rows = state.rows,
                            mediaRepository = mediaRepository,
                            disablePosterEnhancers = disablePosterEnhancers,
                            onItemClick = onItemClick,
                            onNavigateToViewAll = onNavigateToViewAll
                        )
                    }

                    tab == LibraryTab.GENRES -> LazyVerticalGrid(
                        columns = GridCells.Fixed(GenreColumns),
                        state = genresState,
                        contentPadding = PaddingValues(start = TvNavInset + 16.dp, top = 8.dp, end = 48.dp, bottom = 96.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(state.shownGenres, key = { _, entry -> entry.first }) { index, (name, items) ->
                            val returnTarget = rememberTvReturnTarget("genre:$name")
                            var isFocused by remember { mutableStateOf(false) }
                            LibraryGenreCard(
                                name = name,
                                items = items,
                                color = LibraryGenreColors[index % LibraryGenreColors.size],
                                mediaRepository = mediaRepository,
                                disablePosterEnhancers = disablePosterEnhancers,
                                modifier = returnTarget.modifier
                                    .then(focusLift(isFocused, scale = 1.06f))
                                    .onFocusChanged { isFocused = it.hasFocus }
                                    .border(2.dp, if (isFocused) Color.White else Color.Transparent, LibraryGenreShape),
                                onClick = {
                                    returnTarget.markSelected()
                                    genre = name
                                }
                            )
                        }
                    }

                    else -> stateHolder.SaveableStateProvider("all") {
                        ViewAllScreen(
                            contentType = contentType,
                            parentId = libraryId,
                            title = title,
                            embedded = true,
                            onItemClick = onItemClick
                        )
                    }
                }
            }

            TvSidebarRail(
                destinations = remember { onlineDestinations() },
                currentRoute = DashboardDestination.Home.route,
                onMoveRight = { runCatching { contentFocus.requestFocus() } },
                onDestinationSelected = onDestinationSelected,
                onRailFocusChanged = {},
                modifier = Modifier.align(Alignment.CenterStart)
            )
        }
    }
}
