package com.jellycine.app.ui.screens.dashboard.media

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.jellycine.app.ui.screens.dashboard.*
import com.jellycine.app.ui.screens.dashboard.home.LibraryItemCard
import com.jellycine.data.model.*
import com.jellycine.data.repository.*
import com.jellycine.playback.UserDataRefreshSignals
import com.jellycine.shared.R
import com.jellycine.ui.screens.dashboard.home.LIBRARY_VIEW_ALL_PREFIX
import com.jellycine.ui.components.common.*
import com.jellycine.ui.screens.dashboard.media.*
import com.jellycine.util.image.*
import com.jellycine.ui.theme.AppColors

private val PosterShape = RoundedCornerShape(12.dp)
private val GridTopPadding = 12.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ViewAllScreen(
    contentType: ContentType,
    parentId: String? = null,
    title: String = "",
    embedded: Boolean = false,
    initialGenre: String? = null,
    onNavigateToViewAll: (String, String?, String) -> Unit = { _, _, _ -> },
    onDestinationSelected: (DashboardDestination) -> Unit = {},
    onItemClick: (BaseItemDto) -> Unit
) {
    if (parentId?.startsWith(LIBRARY_VIEW_ALL_PREFIX) == true) {
        LibraryScreen(
            contentType = contentType,
            libraryId = parentId.removePrefix(LIBRARY_VIEW_ALL_PREFIX),
            title = title,
            initialGenre = initialGenre,
            onNavigateToViewAll = onNavigateToViewAll,
            onDestinationSelected = onDestinationSelected,
            onItemClick = onItemClick
        )
        return
    }

    val context = LocalContext.current
    val returnKey = LocalTvReturnFocus.current
    val viewModel: ViewAllViewModel = viewModel { ViewAllViewModel(context.applicationContext) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val userDataRefreshEvent by UserDataRefreshSignals.refreshEvent.collectAsState()

    val mediaRepository = remember { MediaRepositoryProvider.getInstance(context) }

    val gridState = rememberLazyGridState()
    val resolvedTitle = title.takeIf { it.isNotBlank() } ?: stringResource(R.string.view_all_title)
    val isWatchedViewAll = parentId == WATCHED_VIEW_ALL_PARENT_ID
    val isWatchedEpisodeViewAll = isWatchedViewAll && contentType == ContentType.EPISODES
    val isSmartRow = contentType == ContentType.SMART_ROW
    val showsBrowseControls = !isWatchedViewAll && !isSmartRow && !contentType.isSeerrCatalog()
    var openPanel by remember { mutableStateOf<ViewAllPanel?>(null) }

    val displayItems = remember(uiState.items) {
        uiState.items.distinctBy(::viewAllItemKey)
    }

    val restoreFocusRequester = remember { FocusRequester() }
    var focusedItemKey by rememberSaveable(contentType, parentId) {
        mutableStateOf<String?>(null)
    }
    var handledResetToken by rememberSaveable(contentType, parentId) {
        mutableIntStateOf(0)
    }
    var focusedItemIndex by rememberSaveable(contentType, parentId) {
        mutableIntStateOf(0)
    }
    var pendingFocus by remember { mutableStateOf(!embedded || returnKey?.value == "all") }
    var posterHadFocus by remember { mutableStateOf(false) }
    val keyIndex = remember(displayItems, focusedItemKey) {
        displayItems.indexOfFirst { viewAllItemKey(it) == focusedItemKey }
    }
    val focusedIndex = if (keyIndex >= 0) {
        keyIndex
    } else {
        focusedItemIndex.coerceIn(0, displayItems.lastIndex.coerceAtLeast(0))
    }
    val focusedItem = displayItems.getOrNull(focusedIndex)
    val leadingBlanks = uiState.leadingBlanks
    SideEffect {
        if (keyIndex >= 0) focusedItemIndex = keyIndex
    }
    val focusedPosterRemoved = remember(displayItems) {
        posterHadFocus && focusedItemKey != null &&
            displayItems.none { viewAllItemKey(it) == focusedItemKey }
    }
    LaunchedEffect(displayItems) {
        if (focusedPosterRemoved) pendingFocus = true
    }

    LaunchedEffect(contentType, parentId) {
        viewModel.ensureItemsLoaded(contentType, parentId)
    }

    LaunchedEffect(userDataRefreshEvent) {
        if (userDataRefreshEvent != null) viewModel.onUserDataChanged()
    }

    LaunchedEffect(uiState.resetToken) {
        if (uiState.resetToken == 0 || uiState.resetToken == handledResetToken) return@LaunchedEffect
        val jumpKey = uiState.jumpKey
        val index = displayItems.indexOfFirst { viewAllItemKey(it) == jumpKey }.coerceAtLeast(0)
        focusedItemKey = jumpKey
        gridState.scrollToItem(if (index == 0) 0 else index + leadingBlanks)
        if (jumpKey != null) pendingFocus = true
        handledResetToken = uiState.resetToken
    }

    val currentItemCount by rememberUpdatedState(displayItems.size)
    val currentResetToken by rememberUpdatedState(uiState.resetToken)
    val currentLeadingBlanks by rememberUpdatedState(leadingBlanks)
    LaunchedEffect(gridState) {
        snapshotFlow {
            val visible = gridState.layoutInfo.visibleItemsInfo
            listOf(
                visible.firstOrNull()?.index?.minus(currentLeadingBlanks),
                visible.lastOrNull()?.index?.minus(currentLeadingBlanks),
                currentItemCount,
                currentResetToken
            )
        }.collect { (firstVisible, lastVisible, itemCount) ->
            if (firstVisible == null || lastVisible == null || itemCount == null || itemCount == 0) return@collect
            if (lastVisible >= itemCount - VIEW_ALL_COLUMNS * 2) viewModel.loadMoreItems()
            if (firstVisible < VIEW_ALL_COLUMNS) viewModel.loadPreviousItems()
        }
    }

    val contentFocus = remember { FocusRequester() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(contentFocus)
                .focusRestorer()
                .focusGroup()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                val isGenreFiltered = uiState.selectedGenres.size > 1
                val isCountKnown = !isGenreFiltered ||
                    (uiState.windowStart == 0 && !uiState.hasMorePages)
                val position = if (focusedItem != null && isCountKnown) {
                    val offset = if (isGenreFiltered) 0 else uiState.windowStart
                    val total = if (isGenreFiltered) displayItems.size else uiState.totalItems
                    stringResource(
                        R.string.view_all_position,
                        resolvedTitle,
                        "%,d".format(offset + focusedIndex + 1),
                        "%,d".format(total)
                    )
                } else {
                    resolvedTitle
                }
                if (!embedded) {
                    SpotlightHero(
                        listItem = focusedItem,
                        position = position,
                        mediaRepository = mediaRepository,
                        loadLocalDetails = contentType.isSeerrCatalog()
                    )
                }

                if (showsBrowseControls) {
                    ViewAllToolbar(
                        uiState = uiState,
                        onOpenSort = { openPanel = ViewAllPanel.SORT },
                        onOpenGenres = { openPanel = ViewAllPanel.GENRES },
                        onWatchFilterSelected = viewModel::setWatchFilter,
                        onClearFilters = viewModel::clearFilters,
                        modifier = Modifier.onFocusChanged { state ->
                            if (state.hasFocus) posterHadFocus = false
                        }
                    )
                }

                val gridCells = if (isWatchedEpisodeViewAll) {
                    GridCells.Adaptive(200.dp)
                } else {
                    GridCells.Fixed(VIEW_ALL_COLUMNS)
                }
                val gridPadding = PaddingValues(
                    start = TvNavInset + 16.dp,
                    top = GridTopPadding,
                    end = if (showsBrowseControls) 48.dp else 32.dp,
                    bottom = 96.dp
                )

                when {
                    uiState.isLoading && displayItems.isEmpty() -> {
                        LazyVerticalGrid(
                            columns = gridCells,
                            contentPadding = gridPadding,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            userScrollEnabled = false,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(VIEW_ALL_COLUMNS * 2) {
                                SkeletonPosterCard()
                            }
                        }
                    }

                    uiState.error != null && displayItems.isEmpty() -> {
                        ViewAllMessage(
                            title = stringResource(R.string.view_all_error_title),
                            message = uiState.error ?: stringResource(R.string.view_all_error_message),
                            actionLabel = stringResource(R.string.try_again),
                            onAction = {
                                pendingFocus = true
                                viewModel.reload()
                            }
                        )
                    }

                    displayItems.isEmpty() -> {
                        val hasFilters = uiState.watchFilter != WatchFilter.ALL ||
                            uiState.selectedGenres.isNotEmpty()
                        ViewAllMessage(
                            title = stringResource(R.string.view_all_empty_title),
                            message = stringResource(R.string.view_all_empty_message),
                            actionLabel = if (hasFilters) {
                                stringResource(R.string.view_all_clear_filters)
                            } else {
                                null
                            },
                            onAction = {
                                pendingFocus = true
                                viewModel.clearFilters()
                            },
                            requestFocus = pendingFocus,
                            onFocusRequested = { pendingFocus = false }
                        )
                    }

                    else -> {
                        val density = LocalDensity.current
                        val rowSnapSpec = remember(density) {
                            val topSpace = with(density) { GridTopPadding.toPx() }
                            object : BringIntoViewSpec {
                                override fun calculateScrollDistance(
                                    offset: Float,
                                    size: Float,
                                    containerSize: Float
                                ): Float = offset - topSpace
                            }
                        }

                        CompositionLocalProvider(LocalBringIntoViewSpec provides rowSnapSpec) {
                            LazyVerticalGrid(
                                columns = gridCells,
                                state = gridState,
                                contentPadding = gridPadding,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .focusGroup()
                            ) {
                                items(
                                    count = leadingBlanks,
                                    key = { "blank_$it" }
                                ) {}

                                itemsIndexed(
                                    items = displayItems,
                                    key = { _, item -> viewAllItemKey(item) }
                                ) { index, item ->
                                    val itemKey = viewAllItemKey(item)
                                    val isRestoreTarget = pendingFocus && index == focusedIndex
                                    val focusModifier = Modifier
                                        .then(
                                            if (isRestoreTarget) {
                                                Modifier.focusRequester(restoreFocusRequester)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .onFocusChanged { state ->
                                            if (state.isFocused) {
                                                focusedItemKey = itemKey
                                                focusedItemIndex = index
                                                posterHadFocus = true
                                            }
                                        }

                                    if (isWatchedEpisodeViewAll) {
                                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                            LibraryItemCard(
                                                item = item,
                                                cardModifier = focusModifier.focusBorder(PosterShape),
                                                mediaRepository = mediaRepository,
                                                disableImageEnhancers = true,
                                                watchedFeedStyle = true,
                                                onClick = { onItemClick(item) }
                                            )
                                        }
                                    } else {
                                        PosterCard(
                                            item = item,
                                            mediaRepository = mediaRepository,
                                            modifier = focusModifier,
                                            watchedViewAll = isWatchedViewAll,
                                            onClick = {
                                                if (embedded) returnKey?.value = "all"
                                                onItemClick(item)
                                            }
                                        )
                                    }

                                    if (isRestoreTarget) {
                                        LaunchedEffect(Unit) {
                                            restoreFocusRequester.requestFocus()
                                            pendingFocus = false
                                            if (embedded) returnKey?.value = null
                                        }
                                    }
                                }

                                if (uiState.hasMorePages && uiState.isLoading) {
                                    item(span = { GridItemSpan(maxLineSpan) }) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(24.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(
                                                color = AppColors.Accent,
                                                modifier = Modifier.size(28.dp),
                                                strokeWidth = 3.dp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showsBrowseControls) {
                AlphabetRail(
                    onLetterSelected = viewModel::jumpToLetter,
                    onMoveLeft = {
                        val hasPosters = displayItems.isNotEmpty()
                        if (hasPosters) pendingFocus = true
                        hasPosters
                    },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .onFocusChanged { state ->
                            if (state.hasFocus) posterHadFocus = false
                        }
                )
            }
        }

        if (!embedded) {
            TvSidebarRail(
                destinations = remember { onlineDestinations() },
                currentRoute = if (isWatchedViewAll) {
                    DashboardDestination.Library.route
                } else {
                    DashboardDestination.Home.route
                },
                onMoveRight = { runCatching { contentFocus.requestFocus() } },
                onDestinationSelected = onDestinationSelected,
                onRailFocusChanged = {
                    if (it) posterHadFocus = false
                },
                modifier = Modifier.align(Alignment.CenterStart)
            )
        }
    }

    openPanel?.let { panel ->
        ViewAllDrawer(
            panel = panel,
            uiState = uiState,
            onSortSelected = { sortBy, sortOrder ->
                openPanel = null
                viewModel.setSort(sortBy, sortOrder)
            },
            onGenreToggle = viewModel::toggleGenreFilter,
            onClearFilters = viewModel::clearFilters,
            onDismiss = { openPanel = null }
        )
    }
}

@Composable
internal fun PosterCard(
    item: BaseItemDto,
    mediaRepository: MediaRepository,
    modifier: Modifier = Modifier,
    watchedViewAll: Boolean = false,
    onClick: () -> Unit = {}
) {
    val disablePosterEnhancers = DisableEmbyPosterEnhancers()
    var isFocused by remember(item.id) { mutableStateOf(false) }
    val focusScale by animateFloatAsState(
        targetValue = if (isFocused) 1.12f else 1f,
        label = "poster_focus_scale"
    )
    val dimAlpha by animateFloatAsState(
        targetValue = if (isFocused) 0f else 0.4f,
        label = "poster_dim"
    )

    val imageUrl = item.imageUrl?.takeIf { it.isNotBlank() } ?: rememberImageUrl(
        itemId = item.seriesId?.takeIf { item.type == "Episode" && it.isNotBlank() } ?: item.id,
        width = 300,
        height = 450,
        enableImageEnhancers = !disablePosterEnhancers && !watchedViewAll,
        mediaRepository = mediaRepository
    )

    val displayName = if (item.type == "Episode" && !item.seriesName.isNullOrBlank()) {
        item.seriesName!!
    } else {
        item.name ?: stringResource(R.string.search_result_unknown_title)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (isFocused) 1f else 0f)
            .onFocusChanged { state -> isFocused = state.isFocused }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        WarmImageUrl(imageUrl = imageUrl, allowRgb565 = true)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .graphicsLayer {
                    scaleX = focusScale
                    scaleY = focusScale
                }
                .shadow(if (isFocused) 16.dp else 0.dp, PosterShape)
                .clip(PosterShape)
                .border(
                    width = 1.dp,
                    color = if (isFocused) Color.White.copy(alpha = 0.35f) else Color.Transparent,
                    shape = PosterShape
                )
        ) {
            if (imageUrl == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    AppColors.SurfaceNavy,
                                    AppColors.SurfaceNavyRaised
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = displayName.take(2).uppercase(),
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = displayName,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }

            if (!watchedViewAll) {
                PosterStatusBadges(item)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimAlpha))
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = displayName,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            lineHeight = 16.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        )

        Text(
            text = item.productionYear?.toString().orEmpty(),
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 11.sp,
            lineHeight = 14.sp,
            textAlign = TextAlign.Center
        )
    }
}