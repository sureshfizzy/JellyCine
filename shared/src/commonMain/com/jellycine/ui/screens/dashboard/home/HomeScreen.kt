package com.jellycine.ui.screens.dashboard.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import com.jellycine.ui.screens.detail.trailerLanguage
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jellycine.data.model.*
import com.jellycine.data.repository.*
import com.jellycine.playback.*
import com.jellycine.resources.*
import com.jellycine.preferences.Preferences
import com.jellycine.ui.components.common.*
import org.jetbrains.compose.resources.*
import kotlinx.coroutines.flow.flowOf

private const val MinSmartRowsBeforeNote = 3

@Composable
fun HomeScreen(
    mediaRepository: MediaRepository,
    authRepository: AuthRepository,
    modifier: Modifier = Modifier,
    preferences: Preferences? = null,
    listState: LazyListState = rememberLazyListState(),
    onItemClick: (BaseItemDto) -> Unit = {},
    onNavigateToViewAll: (ContentType, String?, String) -> Unit = { _, _, _ -> }
) {
    val openViewAll: (String, String?, String) -> Unit = { type, parentId, title ->
        val contentType = ContentType.entries.firstOrNull { it.name == type.uppercase() } ?: ContentType.ALL
        onNavigateToViewAll(contentType, parentId, title)
    }
    val disablePosterEnhancers = com.jellycine.util.image.rememberDisablePosterEnhancers(preferences, authRepository)
    val viewModel: HomeViewModel = viewModel {
        HomeViewModel(
            mediaRepository,
            authRepository,
            hideWatched = { preferences?.isHideWatchedEnabled() ?: false },
            smartRowStats = preferences?.getSmartRowStats(),
            saveSmartRowStats = { preferences?.setSmartRowStats(it) }
        )
    }
    val state by viewModel.uiState.collectAsState()
    var showAccountOverview by remember { mutableStateOf(false) }
    val recentlyAddedLayout by (preferences?.RecentlyAddedLayout() ?: flowOf(Preferences.RECENTLY_ADDED_TABS))
        .collectAsState(initial = preferences?.getRecentlyAddedLayout() ?: Preferences.RECENTLY_ADDED_TABS)
    val hideWatchedEnabled by (preferences?.HideWatchedEnabled() ?: flowOf(false))
        .collectAsState(initial = preferences?.isHideWatchedEnabled() ?: false)
    val userDataRefreshEvent by UserDataRefreshSignals.refreshEvent.collectAsState()
    LaunchedEffect(hideWatchedEnabled, state.selectedCategory, userDataRefreshEvent) {
        viewModel.loadSmartRows()
    }
    var appliedHideWatched by remember { mutableStateOf(hideWatchedEnabled) }
    LaunchedEffect(hideWatchedEnabled) {
        if (hideWatchedEnabled != appliedHideWatched) {
            appliedHideWatched = hideWatchedEnabled
            viewModel.reloadSections()
        }
    }
    val seerrStudiosEnabled by (preferences?.SeerrStudiosEnabled() ?: flowOf(false))
        .collectAsState(initial = preferences?.isSeerrStudiosEnabled() ?: false)
    val seerrNetworksEnabled by (preferences?.SeerrNetworksEnabled() ?: flowOf(false))
        .collectAsState(initial = preferences?.isSeerrNetworksEnabled() ?: false)
    val featureCarouselEnabled by (preferences?.FeatureCarouselEnabled() ?: flowOf(true))
        .collectAsState(initial = preferences?.isFeatureCarouselEnabled() ?: true)
    val featureCarouselHeight by (preferences?.FeatureCarouselHeight() ?: flowOf(Preferences.FEATURE_CAROUSEL_HEIGHT_LARGE))
        .collectAsState(initial = preferences?.getFeatureCarouselHeight() ?: Preferences.FEATURE_CAROUSEL_HEIGHT_LARGE)
    val trailerLanguage = preferences?.let { trailerLanguage(it) }.orEmpty()
    val autoplayTrailersEnabled by (preferences?.autoplayTrailersEnabled() ?: flowOf(false))
        .collectAsState(initial = preferences?.isAutoplayTrailersEnabled() ?: false)
    LaunchedEffect(featureCarouselEnabled) {
        if (!featureCarouselEnabled && state.selectedCategory != HomeCategory.HOME) {
            viewModel.selectCategory(HomeCategory.HOME)
        }
    }
    var localStudioNames by remember { mutableStateOf(mediaRepository.getPersistedHomeSnapshot()?.studioNames) }
    LaunchedEffect(seerrStudiosEnabled, seerrNetworksEnabled) {
        if (seerrStudiosEnabled || seerrNetworksEnabled) {
            mediaRepository.getAvailableStudioNames().takeIf { it.isNotEmpty() }?.let { localStudioNames = it }
        }
    }
    val seerrStudios = remember(seerrStudiosEnabled, localStudioNames) {
        if (seerrStudiosEnabled) availableInLibrary(SeerrCatalog.popularStudios(limit = 12), localStudioNames) else emptyList()
    }
    val seerrNetworks = remember(seerrNetworksEnabled, localStudioNames) {
        if (seerrNetworksEnabled) availableInLibrary(SeerrCatalog.popularNetworks(), localStudioNames) else emptyList()
    }
    val isHomeCategory = state.selectedCategory == HomeCategory.HOME
    val homeEmpty = isHomeCategory && !state.isLoading && state.libraries.isEmpty() &&
        state.sections.isEmpty() && state.continueWatching.isEmpty()
    val parallaxOffsetPx by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else 0f
        }
    }

    val profileAvatar: @Composable () -> Unit = {
        ProfileBadge(
            mediaRepository = mediaRepository,
            authRepository = authRepository,
            onClick = { showAccountOverview = true },
            fallbackImageUrl = state.profileImageUrl
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item(key = "header") {
                if (featureCarouselEnabled) {
                    FeatureTab(
                        mediaRepository = mediaRepository,
                        imageHeaders = state.imageHeaders,
                        featuredItems = state.featured,
                        isLoading = state.isLoading,
                        selectedCategory = state.selectedCategory,
                        carouselHeight = featureCarouselHeight,
                        autoplayTrailersEnabled = autoplayTrailersEnabled,
                        trailerLanguage = trailerLanguage,
                        verticalParallaxOffsetPx = parallaxOffsetPx,
                        onItemClick = onItemClick,
                        topBar = {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CategoryChipMenu(
                                    selectedCategory = state.selectedCategory,
                                    onCategorySelected = viewModel::selectCategory
                                )
                                profileAvatar()
                            }
                        }
                    )
                } else {
                    BrandHeader(
                        serverName = state.serverName,
                        modifier = Modifier.statusBarsPadding(),
                        actions = { profileAvatar() }
                    )
                }
            }

            if (homeEmpty) {
                item(key = "empty") {
                    EmptyMessage(
                        title = stringResource(Res.string.home_empty_title),
                        message = stringResource(Res.string.home_empty_message),
                        modifier = Modifier.fillMaxWidth().padding(top = 80.dp)
                    )
                }
            }

            if (isHomeCategory && state.libraries.isNotEmpty()) {
                item(key = "libraries") {
                    HomeLibrariesRow(
                        libraries = state.libraries,
                        mediaRepository = mediaRepository,
                        imageHeaders = state.imageHeaders,
                        disablePosterEnhancers = disablePosterEnhancers,
                        onLibraryClick = { library ->
                            openViewAll(
                                viewAllContentType(library.collectionType),
                                libraryViewAllParentId(library),
                                library.name ?: "Library"
                            )
                        }
                    )
                }
            }

            if (isHomeCategory && seerrStudios.isNotEmpty()) {
                item(key = "seerr_studios") {
                    SeerrCatalogSection(
                        title = "Studios",
                        items = seerrStudios,
                        onItemClick = { studio -> openViewAll("SEERR_STUDIO", studio.id, studio.name) }
                    )
                }
            }

            if (isHomeCategory && state.continueWatching.isNotEmpty()) {
                item(key = "continue_watching") {
                    ContinueWatchingSection(
                        items = state.continueWatching,
                        isLoading = false,
                        error = null,
                        mediaRepository = mediaRepository,
                        imageHeaders = state.imageHeaders,
                        onItemClick = onItemClick
                    )
                }
            }

            if (isHomeCategory && seerrNetworks.isNotEmpty()) {
                item(key = "seerr_networks") {
                    SeerrCatalogSection(
                        title = "Networks",
                        items = seerrNetworks,
                        onItemClick = { network -> openViewAll("SEERR_NETWORK", network.id, network.name) }
                    )
                }
            }

            if (isHomeCategory && state.nextUp.isNotEmpty()) {
                item(key = "next_up") {
                    ContinueWatchingSection(
                        titleRes = Res.string.dashboard_next_up,
                        errorMessageRes = Res.string.dashboard_failed_next_up,
                        items = state.nextUp,
                        isLoading = false,
                        error = null,
                        mediaRepository = mediaRepository,
                        imageHeaders = state.imageHeaders,
                        onItemClick = onItemClick
                    )
                }
            }

            if (isHomeCategory && state.sections.isNotEmpty() && recentlyAddedLayout != Preferences.RECENTLY_ADDED_LIBRARIES) {
                mergedRecentlyAddedItems(
                    sections = state.sections.map { it.toUiSection() },
                    layout = recentlyAddedLayout,
                    mediaRepository = mediaRepository,
                    disablePosterEnhancers = disablePosterEnhancers,
                    imageHeaders = state.imageHeaders,
                    onItemClick = onItemClick,
                    onNavigateToViewAll = openViewAll
                )
            }

            items(
                if (isHomeCategory && recentlyAddedLayout == Preferences.RECENTLY_ADDED_LIBRARIES) state.sections else emptyList(),
                key = { it.library.id.orEmpty() }
            ) { section ->
                BurstLibrarySection(
                    section = section.toUiSection(),
                    mediaRepository = mediaRepository,
                    disablePosterEnhancers = disablePosterEnhancers,
                    imageHeaders = state.imageHeaders,
                    onItemClick = onItemClick,
                    onNavigateToViewAll = openViewAll
                )
            }

            smartRowItems(
                rows = state.smartRows,
                mediaRepository = mediaRepository,
                disablePosterEnhancers = disablePosterEnhancers,
                imageHeaders = state.imageHeaders,
                onItemClick = onItemClick,
                onNavigateToViewAll = openViewAll,
                onRowTap = viewModel::recordSmartRowTap
            )

            val rowCount = state.smartRows?.size
            if (!homeEmpty && !state.isLoading && rowCount != null && rowCount < MinSmartRowsBeforeNote) {
                item(key = "rows_end") {
                    ContentNote(stringResource(Res.string.library_rows_end), Modifier.padding(horizontal = 16.dp))
                }
            }
        }

        if (showAccountOverview) {
            AccountOverview(
                userName = state.username,
                serverName = state.serverName,
                profileImageUrl = state.profileImageUrl,
                imageHeaders = state.imageHeaders,
                serverTypeRaw = state.serverType,
                canChangeUser = false,
                onDismiss = { showAccountOverview = false },
                onChangeUser = {},
                onLogout = {
                    showAccountOverview = false
                    viewModel.logout()
                }
            )
        }
    }
}
