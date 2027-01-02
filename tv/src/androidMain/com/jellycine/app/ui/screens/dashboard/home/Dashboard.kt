package com.jellycine.app.ui.screens.dashboard.home

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.jellycine.ui.screens.detail.trailerLanguage
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.*
import com.jellycine.preferences.Preferences
import com.jellycine.util.image.*
import com.jellycine.ui.components.common.*
import com.jellycine.data.model.*
import com.jellycine.data.network.*
import com.jellycine.data.preferences.NetworkPreferences
import com.jellycine.data.repository.*
import kotlinx.coroutines.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.ui.res.*
import com.jellycine.shared.R
import com.jellycine.resources.*
import com.jellycine.app.ui.screens.dashboard.*
import com.jellycine.app.ui.screens.detail.TvCardFocusStyle
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.focus.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.*
import coil3.compose.*
import coil3.request.*
import com.jellycine.playback.UserDataRefreshSignals
import com.jellycine.ui.screens.dashboard.*
import com.jellycine.ui.screens.dashboard.home.*

private val PinnedPosterWidth = 140.dp
private val PinnedPosterHeight = 208.dp
private val PinnedCardWidth = 360.dp
private val BigCardSeed = (0..2).random()

private fun hasBigCard(position: Int) = (position + BigCardSeed) % 3 == 0

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Dashboard(
    onLogout: () -> Unit = {},
    onNavigateToDetail: (BaseItemDto) -> Unit = {},
    onNavigateToViewAll: (String, String?, String) -> Unit = { _, _, _ -> },
    onNavigateToPlayer: (String) -> Unit = {},
    onServerClick: () -> Unit = {},
    isTabActive: Boolean = true,
    dashboardScrollState: LazyListState? = null,
    sidebarFocusRequester: FocusRequester? = null,
    headerFocusRequester: FocusRequester? = null,
    contentFocusRequester: FocusRequester? = null,
    onHomeReturnTargetChanged: ((FocusRequester) -> Unit)? = null
) {
    var selectedCategory by rememberSaveable { mutableStateOf(HomeCategory.HOME) }
    val contentEntryFocusRequester = contentFocusRequester ?: remember(selectedCategory) { FocusRequester() }
    val heroActionEntryFocusRequester = remember(selectedCategory) { FocusRequester() }
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val mediaRepository = remember { com.jellycine.data.repository.MediaRepositoryProvider.getInstance(context) }
    val preferences = remember { Preferences(context) }
    val authRepository = remember { com.jellycine.data.repository.AuthRepositoryProvider.getInstance(context) }
    val scope = rememberCoroutineScope()
    val networkRequestTimeoutMs = NetworkPreferences(context).getTimeoutConfig().requestTimeoutMs.toLong()
    val networkStatusFlow = remember(appContext) {
        NetworkModule.observeNetworkAvailability(appContext)
    }
    val isNetworkAvailable by networkStatusFlow.map { it.isAvailable }.collectAsStateWithLifecycle(
        initialValue = NetworkModule.isInternetAvailable(appContext) ||
            NetworkModule.hasLocalNetworkTransport(appContext)
    )
    val trailerLanguage = trailerLanguage(preferences)
    val autoplayTrailersEnabled by preferences.autoplayTrailersEnabled()
        .collectAsStateWithLifecycle(initialValue = preferences.isAutoplayTrailersEnabled())
    val featureCarouselEnabled by preferences.FeatureCarouselEnabled()
        .collectAsStateWithLifecycle(
            initialValue = preferences.isFeatureCarouselEnabled()
        )
    val continueWatchingEnabled by preferences.ContinueWatchingEnabled()
        .collectAsStateWithLifecycle(
            initialValue = preferences.isContinueWatchingEnabled()
        )
    val nextUpEnabled by preferences.NextUpEnabled()
        .collectAsStateWithLifecycle(
            initialValue = preferences.isNextUpEnabled()
        )
    val posterEnhancersEnabled by preferences.PosterEnhancersEnabled()
        .collectAsStateWithLifecycle(
            initialValue = preferences.isPosterEnhancersEnabled()
        )
    val recentlyAddedLayout by preferences.RecentlyAddedLayout()
        .collectAsStateWithLifecycle(
            initialValue = preferences.getRecentlyAddedLayout()
        )
    val hideWatchedEnabled by preferences.HideWatchedEnabled()
        .collectAsStateWithLifecycle(
            initialValue = preferences.isHideWatchedEnabled()
        )
    val seerrStudiosEnabled by preferences.SeerrStudiosEnabled()
        .collectAsStateWithLifecycle(initialValue = preferences.isSeerrStudiosEnabled())
    val seerrNetworksEnabled by preferences.SeerrNetworksEnabled()
        .collectAsStateWithLifecycle(initialValue = preferences.isSeerrNetworksEnabled())
    val librarySectionsKey = if (hideWatchedEnabled) "home_library_unwatched" else "home_library_burst"
    val userDataRefreshEvent by UserDataRefreshSignals.refreshEvent.collectAsState()

    LaunchedEffect(heroActionEntryFocusRequester) {
        onHomeReturnTargetChanged?.invoke(heroActionEntryFocusRequester)
    }

    LaunchedEffect(featureCarouselEnabled) {
        if (!featureCarouselEnabled && selectedCategory != HomeCategory.HOME) {
            selectedCategory = HomeCategory.HOME
        }
    }

    var persistedHomeSnapshot by remember {
        mutableStateOf<PersistedHomeSnapshot?>(mediaRepository.getPersistedHomeSnapshot())
    }
    val smartRowLoader = remember(mediaRepository) {
        SmartRowLoader(mediaRepository, preferences.getSmartRowStats()) { preferences.setSmartRowStats(it) }
    }
    val smartRowsState by produceState(
        selectedCategory to savedSmartRows(smartRowPage(selectedCategory), persistedHomeSnapshot),
        selectedCategory,
        hideWatchedEnabled,
        isNetworkAvailable,
        userDataRefreshEvent
    ) {
        val category = selectedCategory
        val page = smartRowPage(category)
        val saved = savedSmartRows(page, persistedHomeSnapshot)
        value = category to saved
        val loaded = if (isNetworkAvailable) smartRowLoader.load(page, hideWatchedEnabled) else emptyList()
        value = category to loaded.ifEmpty { saved.orEmpty() }
    }
    val smartRows = smartRowsState.second.takeIf { smartRowsState.first == selectedCategory }
    val sessionSnapshot by authRepository.observeActiveSession().collectAsState(
        initial = authRepository.getActiveSessionSnapshot()
    )
    val currentUsername = sessionSnapshot.username ?: persistedHomeSnapshot?.username
    val currentServerName = sessionSnapshot.serverName ?: persistedHomeSnapshot?.serverName
    val currentServerUrl = sessionSnapshot.serverUrl ?: persistedHomeSnapshot?.serverUrl
    val isEmbyServer = sessionSnapshot.serverType.equals("EMBY", ignoreCase = true)
    val disablePosterEnhancers = isEmbyServer && posterEnhancersEnabled
    val dashboardSessionKey = remember(currentServerUrl, currentUsername) {
        "${currentServerUrl?.let(::trimTrailingSlash).orEmpty()}|${currentUsername.orEmpty()}"
    }
    val queryManager = remember(dashboardSessionKey) {
        DashboardHomeQueryStore.get(dashboardSessionKey)
    }
    LaunchedEffect(dashboardSessionKey, isNetworkAvailable) {
        persistedHomeSnapshot = mediaRepository.loadPersistedHomeSnapshot()
    }

    LaunchedEffect(dashboardSessionKey, isNetworkAvailable) {
        if (!isNetworkAvailable) return@LaunchedEffect

        val userResult = mediaRepository.getCurrentUser()
        currentCoroutineContext().ensureActive()
        val forceLogout = if (userResult.isSuccess) {
            val user = userResult.getOrNull()
            val isVideoTranscodingEnabled = user?.policy?.enableVideoPlaybackTranscoding ?: user?.let { true }
            val isAudioTranscodingEnabled = user?.policy?.enableAudioPlaybackTranscoding ?: user?.let { true }
            val profileUrl = try {
                mediaRepository.getUserProfileImageUrl(user?.primaryImageTag)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
            currentCoroutineContext().ensureActive()
            authRepository.updateActiveServerProfileImage(
                profileImageUrl = profileUrl ?: persistedHomeSnapshot?.profileImageUrl
            )
            val activeUsername = currentUsername ?: persistedHomeSnapshot?.username
            mediaRepository.persistHomeSnapshot(
                username = activeUsername,
                serverName = currentServerName,
                serverUrl = currentServerUrl,
                profileImageUrl = profileUrl,
                isAdministrator = user?.policy?.isAdministrator,
                isVideoTranscodingAllowed = isVideoTranscodingEnabled,
                isAudioTranscodingAllowed = isAudioTranscodingEnabled
            )
            user?.policy?.isDisabled == true
        } else {
            userResult.exceptionOrNull().isAuthenticationStatusFailure()
        }

        if (forceLogout) {
            authRepository.logout()
            mediaRepository.clearPersistedHomeSnapshot()
            onLogout()
        }
    }

    val lazyColumnState = dashboardScrollState ?: rememberLazyListState()
    val density = LocalDensity.current
    val dashboardBringIntoViewSpec = remember(density) { edgeSpec(density) }

    CompositionLocalProvider(LocalQueryManager provides queryManager) {
        CompositionLocalProvider(LocalBringIntoViewSpec provides dashboardBringIntoViewSpec) {

        val featuredQuery = useQuery(
            key = "featured_$selectedCategory",
            config = QueryConfig(
                staleTime = 300_000L,
                enabled = isTabActive && isNetworkAvailable && featureCarouselEnabled,
                requestTimeoutMs = networkRequestTimeoutMs
            )
        ) {
            val result = when (selectedCategory) {
                HomeCategory.MOVIES -> mediaRepository.getUserItems(
                    parentId = null,
                    includeItemTypes = "Movie",
                    sortBy = "Random",
                    sortOrder = null,
                    limit = 10,
                    startIndex = 0,
                    recursive = true,
                    fields = "BasicSyncInfo,Genres,CommunityRating,CriticRating,ProductionYear,PremiereDate,OfficialRating,Overview,RemoteTrailers"
                )
                HomeCategory.TV_SHOWS -> mediaRepository.getUserItems(
                    parentId = null,
                    includeItemTypes = "Series",
                    sortBy = "Random",
                    sortOrder = null,
                    limit = 10,
                    startIndex = 0,
                    recursive = true,
                    fields = "BasicSyncInfo,Genres,CommunityRating,CriticRating,ProductionYear,PremiereDate,OfficialRating,Overview,RemoteTrailers"
                )
                else -> mediaRepository.getUserItems(
                    parentId = null,
                    includeItemTypes = "Movie,Series",
                    sortBy = "Random",
                    sortOrder = null,
                    limit = 10,
                    startIndex = 0,
                    recursive = true,
                    fields = "BasicSyncInfo,Genres,CommunityRating,CriticRating,ProductionYear,PremiereDate,OfficialRating,Overview,RemoteTrailers"
                )
            }

            result.fold(
                onSuccess = { query ->
                    query.items
                        .orEmpty()
                        .filter { it.id != null && !it.name.isNullOrBlank() }
                },
                onFailure = { throw it }
            )
        }

        val continueWatchingQuery = useQuery(
            key = "continue_watching_resume_api_v2",
            config = QueryConfig(
                staleTime = 60_000L,
                enabled = isTabActive && selectedCategory == HomeCategory.HOME && isNetworkAvailable && continueWatchingEnabled,
                retryCount = 2,
                retryDelay = 250L,
                requestTimeoutMs = networkRequestTimeoutMs
            )
        ) {
            val result = mediaRepository.getResumeItems(limit = 24)
            result.fold(
                onSuccess = { items ->
                    val validItems = mediaRepository.dedupeContinueItems(items)
                    if (validItems.isNotEmpty()) {
                        ImagePreloader.continueWatchingImages(
                            items = validItems,
                            mediaRepository = mediaRepository,
                            context = context,
                            maxItems = minOf(validItems.size, 12),
                            priorityCount = minOf(validItems.size, 6)
                        )
                    }
                    validItems
                },
                onFailure = { throw it }
            )
        }

        val nextUpQuery = useQuery(
            key = "home_next_up_api_v1",
            config = QueryConfig(
                staleTime = 60_000L,
                enabled = isTabActive && selectedCategory == HomeCategory.HOME && isNetworkAvailable && nextUpEnabled,
                retryCount = 2,
                retryDelay = 250L,
                requestTimeoutMs = networkRequestTimeoutMs
            )
        ) {
            val result = mediaRepository.getNextUpItems(limit = 24)
            result.fold(
                onSuccess = { items ->
                    val validItems = mediaRepository.dedupeContinueItems(items)
                    if (validItems.isNotEmpty()) {
                        ImagePreloader.continueWatchingImages(
                            items = validItems,
                            mediaRepository = mediaRepository,
                            context = context,
                            maxItems = minOf(validItems.size, 12),
                            priorityCount = minOf(validItems.size, 6)
                        )
                    }
                    validItems
                },
                onFailure = { throw it }
            )
        }

        val homeLibraryBurstQuery = useQuery(
            key = librarySectionsKey,
            config = QueryConfig(
                staleTime = 300_000L,
                enabled = isTabActive && selectedCategory == HomeCategory.HOME && isNetworkAvailable,
                retryCount = 1,
                retryDelay = 200L,
                requestTimeoutMs = networkRequestTimeoutMs
            )
        ) {
            val result = mediaRepository.getHomeLibrarySections(
                maxLibraries = null,
                itemsPerLibrary = 14,
                hideWatched = hideWatchedEnabled
            )
            result.fold(
                onSuccess = { sections ->
                    sections.filter { it.items.isNotEmpty() }.mapNotNull { section ->
                        val libraryId = section.library.id ?: return@mapNotNull null
                        HomeLibrarySectionUi(
                            libraryId = libraryId,
                            libraryName = section.library.name ?: "Library",
                            collectionType = section.library.collectionType,
                            items = section.items
                        )
                    }
                },
                onFailure = { throw it }
            )
        }

        val homeMyMediaLibrariesQuery = useQuery(
            key = "home_my_media_libraries",
            config = QueryConfig(
                staleTime = 300_000L,
                enabled = isTabActive && selectedCategory == HomeCategory.HOME && isNetworkAvailable,
                retryCount = 1,
                retryDelay = 200L,
                requestTimeoutMs = networkRequestTimeoutMs
            )
        ) {
            val result = mediaRepository.getUserViews()
            result.fold(
                onSuccess = { queryResult ->
                    queryResult.items
                        .orEmpty()
                        .asSequence()
                        .filter { library ->
                            val libraryId = library.id
                            val libraryName = library.name
                            val type = library.type
                            val collectionType = library.collectionType
                            libraryId != null &&
                                !libraryName.isNullOrBlank() &&
                                collectionType != "playlists" &&
                                collectionType != "folders" &&
                                (type == "CollectionFolder" || type == "Folder")
                        }
                        .distinctBy { it.id }
                        .toList()
                },
                onFailure = { throw it }
            )
        }

        val localStudioNamesQuery = useQuery(
            key = "home_local_studio_names",
            config = QueryConfig(
                staleTime = 300_000L,
                enabled = isTabActive && selectedCategory == HomeCategory.HOME && isNetworkAvailable &&
                    (seerrStudiosEnabled || seerrNetworksEnabled),
                retryCount = 1,
                retryDelay = 200L,
                requestTimeoutMs = networkRequestTimeoutMs
            )
        ) {
            mediaRepository.getAvailableStudioNames()
        }
        val localStudioNames = localStudioNamesQuery.data?.takeIf { it.isNotEmpty() }
            ?: persistedHomeSnapshot?.studioNames?.takeIf { isNetworkAvailable }
        val seerrStudios = if (selectedCategory == HomeCategory.HOME && seerrStudiosEnabled) {
            availableInLibrary(SeerrCatalog.popularStudios(limit = 12), localStudioNames)
        } else {
            emptyList()
        }
        val seerrNetworks = if (selectedCategory == HomeCategory.HOME && seerrNetworksEnabled) {
            availableInLibrary(SeerrCatalog.popularNetworks(), localStudioNames)
        } else {
            emptyList()
        }

        val persistedFeaturedItems = if (selectedCategory == HomeCategory.HOME && isNetworkAvailable) {
            persistedHomeSnapshot?.featuredHomeItems.orEmpty()
        } else {
            emptyList()
        }
        val FeaturedItems = featuredQuery.data ?: persistedFeaturedItems

        val persistedContinueWatchingItems = if (selectedCategory == HomeCategory.HOME && isNetworkAvailable && continueWatchingEnabled) {
            persistedHomeSnapshot?.continueWatchingItems.orEmpty()
        } else {
            emptyList()
        }
        val ContinueWatchingItems = continueWatchingQuery.data ?: persistedContinueWatchingItems

        val persistedNextUpItems = if (selectedCategory == HomeCategory.HOME && isNetworkAvailable && nextUpEnabled) {
            persistedHomeSnapshot?.nextUpItems.orEmpty()
        } else {
            emptyList()
        }
        val NextUpItems = nextUpQuery.data ?: persistedNextUpItems

        val persistedLibrarySections = if (selectedCategory == HomeCategory.HOME && isNetworkAvailable) {
            persistedHomeSnapshot?.homeLibrarySections
                .orEmpty()
                .map { it.toUiSection() }
        } else {
            emptyList()
        }
        val LibrarySections = homeLibraryBurstQuery.data ?: persistedLibrarySections

        val persistedMyMediaLibraries = if (selectedCategory == HomeCategory.HOME && isNetworkAvailable) {
            persistedHomeSnapshot?.myMediaLibraries.orEmpty()
        } else {
            emptyList()
        }
        val MyMediaLibraries = if (selectedCategory == HomeCategory.HOME) {
            homeMyMediaLibrariesQuery.data ?: persistedMyMediaLibraries
        } else {
            emptyList()
        }

        LaunchedEffect(isTabActive, isNetworkAvailable) {
            if (isTabActive && isNetworkAvailable) {
                queryManager.refreshStaleQueries()
            }
        }
        LaunchedEffect(isTabActive, selectedCategory, isNetworkAvailable) {
            if (isTabActive && selectedCategory == HomeCategory.HOME && isNetworkAvailable) {
                queryManager.invalidateQuery(librarySectionsKey)
                if (continueWatchingEnabled) {
                    val cachedContinueWatching =
                        queryManager.getQuery<List<BaseItemDto>>("continue_watching_resume_api_v2")
                    if (cachedContinueWatching.data.isNullOrEmpty()) {
                        queryManager.invalidateQuery("continue_watching_resume_api_v2")
                    }
                }
                if (nextUpEnabled) {
                    val cachedNextUp = queryManager.getQuery<List<BaseItemDto>>("home_next_up_api_v1")
                    if (cachedNextUp.data.isNullOrEmpty()) {
                        queryManager.invalidateQuery("home_next_up_api_v1")
                    }
                }
            }
        }
        LaunchedEffect(
            userDataRefreshEvent,
            continueWatchingEnabled,
            nextUpEnabled
        ) {
            if (userDataRefreshEvent == null) return@LaunchedEffect

            queryManager.invalidateQuery(librarySectionsKey)
            if (continueWatchingEnabled) {
                queryManager.invalidateQuery("continue_watching_resume_api_v2")
            }
            if (nextUpEnabled) {
                queryManager.invalidateQuery("home_next_up_api_v1")
            }
        }
        LaunchedEffect(continueWatchingQuery.data?.hashCode(), isNetworkAvailable) {
            if (!isNetworkAvailable) return@LaunchedEffect
            val items = continueWatchingQuery.data ?: return@LaunchedEffect
            mediaRepository.persistHomeSnapshot(continueWatchingItems = items)
            if (items.isEmpty()) return@LaunchedEffect
            ImagePreloader.continueWatchingImages(
                items = items,
                mediaRepository = mediaRepository,
                context = context,
                maxItems = items.size.coerceAtMost(4),
                priorityCount = 4
            )
        }

        LaunchedEffect(nextUpQuery.data?.hashCode(), isNetworkAvailable) {
            if (!isNetworkAvailable) return@LaunchedEffect
            val items = nextUpQuery.data ?: return@LaunchedEffect
            mediaRepository.persistHomeSnapshot(nextUpItems = items)
            if (items.isEmpty()) return@LaunchedEffect
            ImagePreloader.continueWatchingImages(
                items = items,
                mediaRepository = mediaRepository,
                context = context,
                maxItems = items.size.coerceAtMost(4),
                priorityCount = 4
            )
        }

        LaunchedEffect(homeLibraryBurstQuery.data?.hashCode(), isNetworkAvailable) {
            if (!isNetworkAvailable) return@LaunchedEffect
            val sections = homeLibraryBurstQuery.data ?: return@LaunchedEffect
            if (sections.isEmpty()) return@LaunchedEffect
            mediaRepository.persistHomeSnapshot(
                homeLibrarySections = sections.map { it.toPersistedSection() }
            )
        }

        LaunchedEffect(homeMyMediaLibrariesQuery.data?.hashCode(), isNetworkAvailable) {
            if (!isNetworkAvailable) return@LaunchedEffect
            val libraries = homeMyMediaLibrariesQuery.data ?: return@LaunchedEffect
            mediaRepository.persistHomeSnapshot(myMediaLibraries = libraries)
        }

        LaunchedEffect(
            selectedCategory,
            MyMediaLibraries.hashCode(),
            isNetworkAvailable
        ) {
            if (selectedCategory != HomeCategory.HOME || !isNetworkAvailable) return@LaunchedEffect
            if (MyMediaLibraries.isEmpty()) return@LaunchedEffect
            ImagePreloader.MyMedia(
                libraries = MyMediaLibraries,
                mediaRepository = mediaRepository,
                context = context,
                maxItems = MyMediaLibraries.size
            )
        }

        val featureParallaxOffsetPx by remember {
            derivedStateOf {
                if (lazyColumnState.firstVisibleItemIndex == 0) {
                    lazyColumnState.firstVisibleItemScrollOffset.toFloat()
                } else {
                    0f
                }
            }
        }

        if (!isNetworkAvailable) {
            Box(
                modifier = Modifier.fillMaxSize()
            ) {
                OfflineState(serverName = currentServerName)
            }
        }

        if (isNetworkAvailable) {
            LazyColumn(
                state = lazyColumnState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                verticalArrangement = Arrangement.spacedBy(1.dp),
                contentPadding = PaddingValues(bottom = 100.dp)
            ) {
                if (featureCarouselEnabled) {
                    item(key = "feature_tab") {
                        FeatureTab(
                            featuredItems = FeaturedItems,
                            lastShownItems = persistedFeaturedItems,
                            isLoading = featuredQuery.isLoading && FeaturedItems.isEmpty(),
                            error = featuredQuery.error,
                            selectedCategory = selectedCategory,
                            autoplayTrailersEnabled = autoplayTrailersEnabled,
                            trailerLanguage = trailerLanguage,
                            verticalParallaxOffsetPx = featureParallaxOffsetPx,
                            onItemClick = onNavigateToDetail,
                            onPlay = onNavigateToPlayer,
                            onCategorySelected = { category ->
                                selectedCategory = category
                            },
                            sidebarFocusRequester = sidebarFocusRequester,
                            initialChipFocusRequester = headerFocusRequester,
                            heroActionFocusRequester = heroActionEntryFocusRequester,
                            contentFocusRequester = contentEntryFocusRequester.takeIf {
                                selectedCategory == HomeCategory.HOME || !smartRows.isNullOrEmpty()
                            },
                            onHeroZoneFocused = {
                                onHomeReturnTargetChanged?.invoke(heroActionEntryFocusRequester)
                                scope.launch { lazyColumnState.animateScrollToItem(0) }
                            },
                            onFeaturedShown = { items ->
                                if (selectedCategory == HomeCategory.HOME && isNetworkAvailable) {
                                    scope.launch { mediaRepository.persistHomeSnapshot(featuredHomeItems = items) }
                                }
                            }
                        )
                    }
                } else {
                    item(key = "no_carousel_top_header") {
                        BrandHeader(
                            serverName = currentServerName,
                            modifier = Modifier
                                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                                .padding(start = TvNavInset, top = 4.dp),
                            onServerClick = onServerClick
                        )
                    }
                }

                val ShowMyMediaSection =
                    selectedCategory == HomeCategory.HOME && (
                        MyMediaLibraries.isNotEmpty() ||
                            (homeMyMediaLibrariesQuery.isLoading && MyMediaLibraries.isEmpty())
                        )

                val ShowContinueWatchingSection =
                    continueWatchingEnabled && selectedCategory == HomeCategory.HOME && (
                        ContinueWatchingItems.isNotEmpty() ||
                            continueWatchingQuery.isError ||
                            (continueWatchingQuery.isLoading && persistedContinueWatchingItems.isNotEmpty())
                        )

                val ShowNextUpSection =
                    nextUpEnabled && selectedCategory == HomeCategory.HOME && (
                        NextUpItems.isNotEmpty() ||
                            nextUpQuery.isError ||
                            (nextUpQuery.isLoading && persistedNextUpItems.isNotEmpty())
                        )

                if (ShowMyMediaSection) {
                    item(key = "my_media_section") {
                        Box(modifier = Modifier.padding(start = TvNavInset)) {
                            HomeMyMediaSection(
                                libraries = MyMediaLibraries,
                                isLoading = homeMyMediaLibrariesQuery.isLoading && MyMediaLibraries.isEmpty(),
                                error = if (homeMyMediaLibrariesQuery.isError) homeMyMediaLibrariesQuery.error else null,
                                mediaRepository = mediaRepository,
                                disablePosterEnhancers = disablePosterEnhancers,
                                initialFocusRequester = if (ShowMyMediaSection) contentEntryFocusRequester else null,
                                returnFocusRequester = if (ShowMyMediaSection) heroActionEntryFocusRequester else null,
                                onReturnTargetChanged = onHomeReturnTargetChanged,
                                onLibraryClick = { library ->
                                    val contentType = when (library.collectionType) {
                                        "movies" -> "MOVIES"
                                        "tvshows" -> "SERIES"
                                        else -> "ALL"
                                    }
                                    onNavigateToViewAll(
                                        contentType,
                                        if (preferences.getLibraryLayout() == Preferences.LIBRARY_LAYOUT_TABS) {
                                            libraryViewAllParentId(library)
                                        } else {
                                            library.id
                                        },
                                        library.name ?: "Library"
                                    )
                                }
                            )
                        }
                    }
                }

                if (seerrStudios.isNotEmpty()) {
                    item(key = "seerr_studios_section") {
                        CatalogRow(
                            title = stringResource(R.string.interface_seerr_studios),
                            items = seerrStudios,
                            focusPrefix = "studio",
                            onItemClick = { studio -> onNavigateToViewAll("SEERR_STUDIO", studio.id, studio.name) }
                        )
                    }
                }

                if (ShowContinueWatchingSection) {
                    item(key = "continue_watching_section") {
                        Column(
                            modifier = Modifier
                                .padding(start = TvNavInset)
                                .offset(y = if (seerrStudios.isEmpty()) (-12).dp else 0.dp)
                        ) {
                            val returnFocusKey = LocalTvReturnFocus.current
                            CompositionLocalProvider(
                                LocalCardFocusStyle provides remember { TvCardFocusStyle() }
                            ) {
                                ContinueWatchingSection(
                                    mediaRepository = mediaRepository,
                                    items = ContinueWatchingItems,
                                    isLoading = continueWatchingQuery.isLoading && ContinueWatchingItems.isEmpty(),
                                    error = if (continueWatchingQuery.isError) continueWatchingQuery.error else null,
                                    initialFocusRequester = if (!ShowMyMediaSection) contentEntryFocusRequester else null,
                                    returnFocusRequester = if (!ShowMyMediaSection) heroActionEntryFocusRequester else null,
                                    onReturnTargetChanged = onHomeReturnTargetChanged,
                                    restoreScrollPosition = true,
                                    itemModifier = { rememberTvReturnTarget("continue_watching:${it.id}").modifier },
                                    onItemClick = {
                                        returnFocusKey?.value = "continue_watching:${it.id}"
                                        onNavigateToDetail(it)
                                    }
                                )
                            }
                        }
                    }
                }

                if (seerrNetworks.isNotEmpty()) {
                    item(key = "seerr_networks_section") {
                        CatalogRow(
                            title = stringResource(R.string.interface_seerr_networks),
                            items = seerrNetworks,
                            focusPrefix = "network",
                            onItemClick = { network -> onNavigateToViewAll("SEERR_NETWORK", network.id, network.name) }
                        )
                    }
                }

                if (ShowNextUpSection) {
                    item(key = "next_up_section") {
                        Column(
                            modifier = Modifier
                                .padding(start = TvNavInset)
                                .offset(y = (-12).dp)
                        ) {
                            val returnFocusKey = LocalTvReturnFocus.current
                            CompositionLocalProvider(
                                LocalCardFocusStyle provides remember { TvCardFocusStyle() }
                            ) {
                                ContinueWatchingSection(
                                    mediaRepository = mediaRepository,
                                    titleRes = Res.string.dashboard_next_up,
                                    errorMessageRes = Res.string.dashboard_failed_next_up,
                                    items = NextUpItems,
                                    isLoading = nextUpQuery.isLoading && NextUpItems.isEmpty(),
                                    error = if (nextUpQuery.isError) nextUpQuery.error else null,
                                    initialFocusRequester = if (!ShowMyMediaSection && !ShowContinueWatchingSection) contentEntryFocusRequester else null,
                                    returnFocusRequester = if (!ShowMyMediaSection && !ShowContinueWatchingSection) heroActionEntryFocusRequester else null,
                                    onReturnTargetChanged = onHomeReturnTargetChanged,
                                    restoreScrollPosition = true,
                                    itemModifier = { rememberTvReturnTarget("next_up:${it.id}").modifier },
                                    onItemClick = {
                                        returnFocusKey?.value = "next_up:${it.id}"
                                        onNavigateToDetail(it)
                                    }
                                )
                            }
                        }
                    }
                }

                if (selectedCategory == HomeCategory.HOME) {
                    val topPadding = if (!ShowMyMediaSection && !ShowContinueWatchingSection && !ShowNextUpSection) 16.dp else 0.dp

                    if (topPadding > 0.dp) {
                        item(key = "home_libraries_top_padding") {
                            Spacer(modifier = Modifier.height(topPadding))
                        }
                    }

                    val libraries = LibrarySections
                    if (homeLibraryBurstQuery.isError && libraries.isEmpty()) {
                        item(key = "home_libraries_error") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = TvNavInset)
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.dashboard_failed_load_libraries),
                                    color = Color.White.copy(alpha = 0.6f),
                                    fontSize = 13.sp
                                )
                            }
                        }
                    } else if (libraries.isNotEmpty() && recentlyAddedLayout != Preferences.RECENTLY_ADDED_LIBRARIES) {
                        val isFirstContent = !ShowMyMediaSection && !ShowContinueWatchingSection && !ShowNextUpSection
                        mergedRecentlyAddedRows(
                            sections = libraries,
                            layout = recentlyAddedLayout,
                            mediaRepository = mediaRepository,
                            disablePosterEnhancers = disablePosterEnhancers,
                            initialFocusRequester = contentEntryFocusRequester.takeIf { isFirstContent },
                            returnFocusRequester = heroActionEntryFocusRequester.takeIf { isFirstContent },
                            onReturnTargetChanged = onHomeReturnTargetChanged,
                            onItemClick = onNavigateToDetail,
                            onNavigateToViewAll = onNavigateToViewAll
                        )
                    } else if (libraries.isNotEmpty()) {
                        itemsIndexed(
                            items = libraries,
                            key = { index, section -> section.libraryId.ifBlank { "library_$index" } },
                            contentType = { _, _ -> "library_section" }
                        ) { index, section ->
                            Column(modifier = Modifier.padding(start = TvNavInset)) {
                                BurstLibrarySection(
                                    section = section,
                                    showBigCard = hasBigCard(index),
                                    mediaRepository = mediaRepository,
                                    disablePosterEnhancers = disablePosterEnhancers,
                                    initialFocusRequester = if (
                                        index == 0 &&
                                        !ShowMyMediaSection &&
                                        !ShowContinueWatchingSection &&
                                        !ShowNextUpSection
                                    ) {
                                        contentEntryFocusRequester
                                    } else {
                                        null
                                    },
                                    returnFocusRequester = if (
                                        index == 0 &&
                                            !ShowMyMediaSection &&
                                            !ShowContinueWatchingSection &&
                                            !ShowNextUpSection
                                    ) {
                                        heroActionEntryFocusRequester
                                    } else {
                                        null
                                    },
                                    onReturnTargetChanged = onHomeReturnTargetChanged,
                                    onItemClick = onNavigateToDetail,
                                    onNavigateToViewAll = onNavigateToViewAll
                                )

                                if (index < libraries.lastIndex) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                            }
                        }
                    }
                }

                val isSmartRowFirst = !ShowMyMediaSection &&
                    !ShowContinueWatchingSection &&
                    !ShowNextUpSection &&
                    (selectedCategory != HomeCategory.HOME || LibrarySections.isEmpty())
                smartRowSections(
                    rows = smartRows,
                    mediaRepository = mediaRepository,
                    disablePosterEnhancers = disablePosterEnhancers,
                    initialFocusRequester = contentEntryFocusRequester.takeIf { isSmartRowFirst },
                    returnFocusRequester = heroActionEntryFocusRequester.takeIf { isSmartRowFirst },
                    onReturnTargetChanged = onHomeReturnTargetChanged,
                    onItemClick = onNavigateToDetail,
                    onNavigateToViewAll = onNavigateToViewAll,
                    onRowTap = smartRowLoader::recordTap
                )
            }
        }
    }

    }
}

@Composable
private fun OfflineState(
    serverName: String?
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(start = TvNavInset, top = 12.dp, bottom = 70.dp)
    ) {
        BrandHeader(serverName = serverName)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.dashboard_offline_empty_title),
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.dashboard_offline_empty_message),
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun HomeMyMediaSection(
    libraries: List<BaseItemDto>,
    isLoading: Boolean,
    error: String?,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
    initialFocusRequester: FocusRequester? = null,
    returnFocusRequester: FocusRequester? = null,
    onReturnTargetChanged: ((FocusRequester) -> Unit)? = null,
    onLibraryClick: (BaseItemDto) -> Unit = {}
) {
    val lazyRowState = rememberLazyListState()
    val flingBehavior = ScrollOptimization.rememberUltraSmoothFlingBehavior()
    val firstLibraryId = libraries.firstOrNull()?.id

    var rowContent by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(firstLibraryId, libraries.size) {
        val content = "$firstLibraryId:${libraries.size}"
        if (rowContent != null && rowContent != content) {
            lazyRowState.scrollToItem(0)
        }
        rowContent = content
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black)
    ) {
        Text(
            text = stringResource(R.string.libraries),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )

        when {
            isLoading -> Unit
            error != null && libraries.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.dashboard_failed_load_my_media),
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 13.sp
                    )
                }
            }
            libraries.isNotEmpty() -> {
                val rowEntryFocusRequester = remember { FocusRequester() }
                LazyRow(
                    state = lazyRowState,
                    horizontalArrangement = Arrangement.spacedBy(ScrollOptimization.listItemSpacing),
                    contentPadding = ScrollOptimization.optimizedContentPadding,
                    flingBehavior = flingBehavior,
                    modifier = ScrollOptimization.getScrollContainerModifier().focusRestorer(rowEntryFocusRequester).focusGroup()
                ) {
                    itemsIndexed(
                        items = libraries,
                        key = { index, library ->
                            "${library.id ?: library.name ?: "library_item"}_$index"
                        },
                        contentType = { _, _ -> "my_media_card" }
                    ) { _, library ->
                        val cardFocusRequester = remember(library.id, library.name) { FocusRequester() }
                        val returnTarget = rememberTvReturnTarget("library:${library.id}")
                        LibraryItemCard(
                            item = library,
                            cardModifier = returnTarget.modifier.then(entryCardModifier(
                                cardFocusRequester = cardFocusRequester,
                                initialFocusRequester = if (libraries.firstOrNull()?.id == library.id) initialFocusRequester else null,
                                returnFocusRequester = if (libraries.firstOrNull()?.id == library.id) returnFocusRequester else null,
                                rowEntryFocusRequester = if (libraries.firstOrNull()?.id == library.id) rowEntryFocusRequester else null,
                                onReturnTargetChanged = onReturnTargetChanged
                            )),
                            mediaRepository = mediaRepository,
                            disableImageEnhancers = disablePosterEnhancers,
                            useLandscapeLayout = true,
                            onClick = {
                                returnTarget.markSelected()
                                onLibraryClick(library)
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun LazyListScope.mergedRecentlyAddedRows(
    sections: List<HomeLibrarySectionUi>,
    layout: String,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
    initialFocusRequester: FocusRequester?,
    returnFocusRequester: FocusRequester?,
    onReturnTargetChanged: ((FocusRequester) -> Unit)?,
    onItemClick: (BaseItemDto) -> Unit,
    onNavigateToViewAll: (String, String?, String) -> Unit
) {
    val merged = sections.mergedRecentlyAdded()

    if (layout == Preferences.RECENTLY_ADDED_DATE) {
        val buckets = merged.groupedByAddedAge()
        itemsIndexed(buckets, key = { _, bucket -> "recently_added_${bucket.first}" }) { index, bucket ->
            Column(modifier = Modifier.padding(start = TvNavInset)) {
                BurstLibrarySection(
                    section = dateLibrarySection(bucket.first, bucket.second),
                    showBigCard = hasBigCard(index),
                    mediaRepository = mediaRepository,
                    disablePosterEnhancers = disablePosterEnhancers,
                    title = stringResource(
                        when (bucket.first) {
                            0 -> R.string.recently_added_today
                            1 -> R.string.recently_added_this_week
                            2 -> R.string.recently_added_earlier
                            else -> R.string.recently_added
                        }
                    ),
                    initialFocusRequester = initialFocusRequester.takeIf { index == 0 },
                    returnFocusRequester = returnFocusRequester.takeIf { index == 0 },
                    onReturnTargetChanged = onReturnTargetChanged,
                    onItemClick = onItemClick,
                    onNavigateToViewAll = onNavigateToViewAll
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
        return
    }

    val tabs = layout == Preferences.RECENTLY_ADDED_TABS
    item(key = "recently_added_$layout") {
        var selectedIndex by rememberSaveable { mutableStateOf(0) }
        val index = if (tabs) selectedIndex.coerceIn(0, sections.size) else 0
        val allLabel = stringResource(R.string.recently_added_all)
        Column(modifier = Modifier.padding(start = TvNavInset)) {
            BurstLibrarySection(
                section = if (index == 0) mergedLibrarySection(merged) else sections[index - 1],
                showBigCard = hasBigCard(0),
                mediaRepository = mediaRepository,
                disablePosterEnhancers = disablePosterEnhancers,
                title = stringResource(R.string.recently_added),
                headerContent = if (tabs) {
                    {
                        FilterPills(
                            labels = listOf(allLabel) + sections.map { it.libraryName },
                            selectedIndex = index,
                            onSelected = { selectedIndex = it },
                            pillModifier = returnFocusRequester
                                ?.let { requester -> Modifier.focusProperties { up = requester } }
                                ?: Modifier
                        )
                    }
                } else null,
                initialFocusRequester = initialFocusRequester,
                returnFocusRequester = returnFocusRequester.takeIf { !tabs },
                onReturnTargetChanged = onReturnTargetChanged,
                onItemClick = onItemClick,
                onNavigateToViewAll = onNavigateToViewAll
            )
        }
    }
}

internal fun LazyListScope.smartRowSections(
    rows: List<SmartRowUi>?,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
    initialFocusRequester: FocusRequester? = null,
    returnFocusRequester: FocusRequester? = null,
    onReturnTargetChanged: ((FocusRequester) -> Unit)? = null,
    onItemClick: (BaseItemDto) -> Unit,
    onNavigateToViewAll: (String, String?, String) -> Unit,
    onRowTap: (String) -> Unit = {}
) {
    if (rows == null) {
        item(key = "smart_rows_loading") {
            Box(modifier = Modifier.padding(start = TvNavInset)) {
                GenreSectionSkeleton()
            }
        }
        return
    }
    itemsIndexed(rows, key = { _, row -> "smart_row_${row.key}" }) { index, row ->
        Column(modifier = Modifier.padding(start = TvNavInset)) {
            BurstLibrarySection(
                section = HomeLibrarySectionUi(
                    libraryId = row.viewAllId,
                    libraryName = "",
                    collectionType = "smart_row",
                    items = row.items
                ),
                showBigCard = hasBigCard(index + 1),
                mediaRepository = mediaRepository,
                disablePosterEnhancers = disablePosterEnhancers,
                title = smartRowTitle(row),
                initialFocusRequester = initialFocusRequester.takeIf { index == 0 },
                returnFocusRequester = returnFocusRequester.takeIf { index == 0 },
                onReturnTargetChanged = onReturnTargetChanged,
                onItemClick = { item ->
                    onRowTap(row.key)
                    onItemClick(item)
                },
                onNavigateToViewAll = onNavigateToViewAll
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun BurstLibrarySection(
    section: HomeLibrarySectionUi,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
    showBigCard: Boolean,
    title: String? = null,
    headerContent: (@Composable () -> Unit)? = null,
    initialFocusRequester: FocusRequester? = null,
    returnFocusRequester: FocusRequester? = null,
    onReturnTargetChanged: ((FocusRequester) -> Unit)? = null,
    onItemClick: (BaseItemDto) -> Unit = {},
    onNavigateToViewAll: (String, String?, String) -> Unit = { _, _, _ -> }
) {
    val libraryRowState = rememberLazyListState()
    val libraryFlingBehavior = ScrollOptimization.rememberUltraSmoothFlingBehavior()
    val firstSectionItemId = section.items.firstOrNull()?.id
    val sectionTitle = section.libraryName.ifBlank { stringResource(R.string.my_media_library_fallback) }

    var rowContent by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(firstSectionItemId, section.items.size) {
        val content = "$firstSectionItemId:${section.items.size}"
        if (rowContent != null && rowContent != content) {
            libraryRowState.scrollToItem(0)
        }
        rowContent = content
    }

    val rowEntryFocusRequester = remember { FocusRequester() }

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title ?: stringResource(R.string.dashboard_recently_added, sectionTitle),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )

        }

        headerContent?.invoke()

        if (section.items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(90.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.dashboard_no_items_found),
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 12.sp
                )
            }
            return
        }

        val rowContext = LocalContext.current
        val rowPreferences = remember { Preferences(rowContext) }
        val cardExpandEnabled by rowPreferences.TvCardExpandEnabled()
            .collectAsStateWithLifecycle(initialValue = rowPreferences.isTvCardExpandEnabled())

        val openViewAll = {
            onNavigateToViewAll(
                viewAllContentType(section.collectionType),
                section.libraryId.takeIf { it.isNotBlank() },
                title ?: sectionTitle
            )
        }

        if (cardExpandEnabled && showBigCard) {
            val returnTarget = rememberTvReturnTarget("library_row:${section.libraryId}:${title.orEmpty()}")
            val cardFocusRequester = remember { FocusRequester() }
            PinnedCardRow(
                items = section.items,
                mediaRepository = mediaRepository,
                disablePosterEnhancers = disablePosterEnhancers,
                cardModifier = returnTarget.modifier.then(entryCardModifier(
                    cardFocusRequester = cardFocusRequester,
                    initialFocusRequester = initialFocusRequester,
                    returnFocusRequester = returnFocusRequester,
                    rowEntryFocusRequester = null,
                    onReturnTargetChanged = onReturnTargetChanged
                )),
                onItemClick = { item ->
                    returnTarget.markSelected()
                    onItemClick(item)
                },
                onViewAllClick = {
                    returnTarget.markSelected()
                    openViewAll()
                }
            )
            return
        }

        LazyRow(
            state = libraryRowState,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            flingBehavior = libraryFlingBehavior,
            modifier = Modifier.fillMaxWidth()
                .focusRestorer(rowEntryFocusRequester)
                .focusGroup()
        ) {
            itemsIndexed(
                items = section.items,
                key = { index, item -> "${item.id ?: section.libraryId}_$index" },
                contentType = { _, _ -> "library_card" }
            ) { index, item ->
                val cardFocusRequester = remember(item.id, index) { FocusRequester() }
                val returnTarget = rememberTvReturnTarget("library_item:${section.libraryId}:${item.id}")

                LibraryItemCard(
                    item = item,
                    cardModifier = returnTarget.modifier.then(entryCardModifier(
                        cardFocusRequester = cardFocusRequester,
                        initialFocusRequester = if (index == 0) initialFocusRequester else null,
                        returnFocusRequester = if (index == 0) returnFocusRequester else null,
                        rowEntryFocusRequester = if (index == 0) rowEntryFocusRequester else null,
                        onReturnTargetChanged = onReturnTargetChanged
                    )),
                    mediaRepository = mediaRepository,
                    disableImageEnhancers = disablePosterEnhancers,
                    expandOnFocus = false,
                    posterWidth = if (cardExpandEnabled) PinnedPosterWidth else 112.dp,
                    posterHeight = if (cardExpandEnabled) PinnedPosterHeight else 166.dp,
                    onClick = {
                        returnTarget.markSelected()
                        onItemClick(item)
                    }
                )
            }
            item(key = "view_all", contentType = "view_all_card") {
                val returnTarget = rememberTvReturnTarget("library_view_all:${section.libraryId}:${title.orEmpty()}")
                ViewAllCard(
                    modifier = (if (cardExpandEnabled) {
                        Modifier.size(width = PinnedPosterWidth, height = PinnedPosterHeight)
                    } else {
                        Modifier
                    }).then(returnTarget.modifier),
                    onClick = {
                        returnTarget.markSelected()
                        openViewAll()
                    }
                )
            }
        }
    }
}

@Composable
private fun PinnedCardRow(
    items: List<BaseItemDto>,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
    cardModifier: Modifier,
    onItemClick: (BaseItemDto) -> Unit,
    onViewAllClick: () -> Unit
) {
    var selectedIndex by rememberSaveable(items.firstOrNull()?.id, items.size) { mutableStateOf(0) }
    val index = selectedIndex.coerceIn(0, items.size)
    val posterState = rememberLazyListState(initialFirstVisibleItemIndex = index + 1)
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(index) {
        posterState.animateScrollToItem(index + 1)
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            state = posterState,
            userScrollEnabled = false,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(
                start = PinnedCardWidth + 26.dp,
                end = LocalConfiguration.current.screenWidthDp.dp
            ),
            modifier = Modifier
                .fillMaxWidth()
                .drawWithContent {
                    clipRect(left = 16.dp.toPx()) { this@drawWithContent.drawContent() }
                }
        ) {
            itemsIndexed(
                items = items,
                key = { position, item -> "${item.id}_$position" },
                contentType = { _, _ -> "library_card" }
            ) { _, item ->
                LibraryItemCard(
                    item = item,
                    cardModifier = Modifier.focusProperties { canFocus = false },
                    mediaRepository = mediaRepository,
                    disableImageEnhancers = disablePosterEnhancers,
                    expandOnFocus = false,
                    posterWidth = PinnedPosterWidth,
                    posterHeight = PinnedPosterHeight
                )
            }
            item(key = "view_all", contentType = "view_all_card") {
                ViewAllCard(
                    modifier = Modifier
                        .size(width = PinnedPosterWidth, height = PinnedPosterHeight)
                        .focusProperties { canFocus = false },
                    onClick = onViewAllClick
                )
            }
            item(key = "row_end") {
                Spacer(modifier = Modifier.width(1.dp))
            }
        }

        Crossfade(
            targetState = index - 1,
            animationSpec = tween(220),
            modifier = Modifier
                .offset(x = 6.dp - PinnedPosterWidth)
                .size(width = PinnedPosterWidth, height = PinnedPosterHeight),
            label = "previous_poster"
        ) { previousIndex ->
            items.getOrNull(previousIndex)?.let { previous ->
                ImageLoader(
                    itemId = previous.id,
                    seriesId = previous.seriesId,
                    imageType = "Primary",
                    contentDescription = previous.name,
                    modifier = Modifier.fillMaxSize().alpha(0.4f),
                    cornerRadius = 12,
                    crossfadeMillis = 0,
                    mediaRepository = mediaRepository,
                    imageMetadata = previous,
                    itemType = previous.type,
                    hasImageEnhancers = !disablePosterEnhancers
                )
            }
        }

        if (isFocused) {
            listOf(index + 1, index + 2, index - 1).mapNotNull(items::getOrNull).forEach { neighbour ->
                key(neighbour.id) {
                    CardBackdrop(
                        item = neighbour,
                        mediaRepository = mediaRepository,
                        disablePosterEnhancers = disablePosterEnhancers,
                        modifier = Modifier
                            .padding(start = 16.dp)
                            .size(width = PinnedCardWidth, height = PinnedPosterHeight)
                    )
                    WarmImageUrl(imageUrl = rememberLogoUrl(neighbour, mediaRepository))
                }
            }
        }

        Box(
            modifier = Modifier
                .padding(start = 16.dp, top = PinnedPosterHeight)
                .width(PinnedCardWidth)
                .background(Color.Black)
        ) {
            items.getOrNull(index)?.let { item ->
                PosterTitle(
                    title = item.preferredDisplayTitle(
                        unknownTitle = stringResource(R.string.search_result_unknown_title),
                        unknownEpisode = stringResource(R.string.search_result_unknown_episode)
                    ),
                    metadata = buildMetadataText(item)
                )
            }
        }

        Card(
            onClick = { items.getOrNull(index)?.let(onItemClick) ?: onViewAllClick() },
            modifier = Modifier
                .padding(start = 16.dp)
                .size(width = PinnedCardWidth, height = PinnedPosterHeight)
                .then(cardModifier)
                .onFocusChanged { state -> isFocused = state.isFocused }
                .onPreviewKeyEvent { event ->
                    val step = when (event.key) {
                        Key.DirectionRight -> 1
                        Key.DirectionLeft -> -1
                        else -> 0
                    }
                    if (event.type != KeyEventType.KeyDown || step == 0 || index + step < 0) {
                        false
                    } else {
                        selectedIndex = (index + step).coerceAtMost(items.size)
                        true
                    }
                },
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Black, contentColor = Color.White),
            border = if (isFocused) BorderStroke(3.dp, Color.White) else null
        ) {
            AnimatedContent(
                targetState = index,
                transitionSpec = {
                    fadeIn(tween(220)) togetherWith fadeOut(tween(1, delayMillis = 220))
                },
                modifier = Modifier.fillMaxSize(),
                label = "pinned_card"
            ) { shownIndex ->
                val item = items.getOrNull(shownIndex)
                if (item != null) {
                    PinnedCardContent(
                        item = item,
                        mediaRepository = mediaRepository,
                        disablePosterEnhancers = disablePosterEnhancers
                    )
                } else {
                    ViewAllLabel()
                }
            }
        }
    }
}

@Composable
private fun PinnedCardContent(
    item: BaseItemDto,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean
) {
    val title = item.preferredDisplayTitle(
        unknownTitle = stringResource(R.string.search_result_unknown_title),
        unknownEpisode = stringResource(R.string.search_result_unknown_episode)
    )
    val logoUrl = rememberLogoUrl(item, mediaRepository)
    val details = listOfNotNull(
        item.genres?.firstOrNull(),
        item.getFormattedRating()?.takeIf { item.communityRating != 0f }?.let { "★ $it" }
    ).joinToString("  •  ")

    Box(modifier = Modifier.fillMaxSize()) {
        CardBackdrop(
            item = item,
            mediaRepository = mediaRepository,
            disablePosterEnhancers = disablePosterEnhancers,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.3f to Color.Transparent,
                        0.7f to Color.Black.copy(alpha = 0.65f),
                        1.0f to Color.Black.copy(alpha = 0.92f)
                    )
                )
            )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!logoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = logoUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.BottomStart,
                    modifier = Modifier
                        .fillMaxWidth(0.6f)
                        .height(52.dp)
                )
            } else {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (details.isNotEmpty()) {
                Text(
                    text = details,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CardBackdrop(
    item: BaseItemDto,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
    modifier: Modifier
) {
    ImageLoader(
        itemId = item.seriesId ?: item.id,
        seriesId = item.seriesId,
        imageType = "Backdrop",
        fallbackImageType = "Thumb",
        extraFallbackImageTypes = listOf("Primary"),
        preferSeriesIdForThumbBackdrop = true,
        preferSeriesIdForEpisodePrimary = false,
        contentDescription = item.name,
        modifier = modifier,
        contentScale = ContentScale.Crop,
        cornerRadius = 12,
        crossfadeMillis = 0,
        mediaRepository = mediaRepository,
        imageMetadata = item,
        itemType = item.type,
        hasImageEnhancers = !disablePosterEnhancers,
        imageTag = null
    )
}

@Composable
private fun rememberLogoUrl(item: BaseItemDto, mediaRepository: MediaRepository): String? {
    val logoUrl by produceState<String?>(initialValue = null, item.id) {
        value = logoImage(item, mediaRepository)
    }
    return logoUrl
}

@Composable
internal fun ViewAllCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    var isFocused by remember { mutableStateOf(false) }

    Card(
        onClick = onClick,
        modifier = modifier
            .width(112.dp)
            .height(166.dp)
            .onFocusChanged { state -> isFocused = state.isFocused },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isFocused) Color.White else Color.White.copy(alpha = 0.1f),
            contentColor = if (isFocused) Color.Black else Color.White
        )
    ) {
        ViewAllLabel()
    }
}

@Composable
private fun ViewAllLabel() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.dashboard_view_all),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryItemCard(
    item: BaseItemDto,
    modifier: Modifier = Modifier,
    cardModifier: Modifier = Modifier,
    mediaRepository: MediaRepository,
    disableImageEnhancers: Boolean = false,
    useLandscapeLayout: Boolean = false,
    watchedFeedStyle: Boolean = false,
    expandOnFocus: Boolean = true,
    posterWidth: Dp = 112.dp,
    posterHeight: Dp = 166.dp,
    onClick: () -> Unit = {}
) {
    val stableItem = remember(item.id, item.userData) { StableBaseItem.from(item) }
    val useWatchedEpisodeImage = watchedFeedStyle && item.type == "Episode"
    val useWatchedSeriesBadge = watchedFeedStyle && item.type == "Series"
    val unknownTitle = stringResource(R.string.search_result_unknown_title)
    val unknownEpisode = stringResource(R.string.search_result_unknown_episode)
    val landscapeLayout = useLandscapeLayout || useWatchedEpisodeImage

    val displayName = if (useWatchedEpisodeImage) {
        item.episodeSeriesTitle(unknownTitle, unknownEpisode)
    } else {
        item.preferredDisplayTitle(unknownTitle = unknownTitle, unknownEpisode = unknownEpisode)
    }

    var isFocused by remember(item.id) { mutableStateOf(false) }

    val cardContext = LocalContext.current
    val cardPreferences = remember { Preferences(cardContext) }
    val cardExpandEnabled by cardPreferences.TvCardExpandEnabled()
        .collectAsStateWithLifecycle(initialValue = cardPreferences.isTvCardExpandEnabled())
    val expandable = expandOnFocus && cardExpandEnabled && !landscapeLayout
    val expanded = isFocused && expandable

    // Dimensions
    val baseWidth = if (landscapeLayout) 200.dp else posterWidth
    val baseHeight = if (landscapeLayout) 120.dp else posterHeight
    val expandedWidth = 240.dp
    val expandedHeight = 166.dp

    val expandProgress by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "expand_progress"
    )
    val animatedSize = Modifier.layout { measurable, constraints ->
        val width = lerp(baseWidth, expandedWidth, expandProgress).roundToPx()
        val height = lerp(baseHeight, expandedHeight, expandProgress).roundToPx()
        val placeable = measurable.measure(Constraints.fixed(width, height))
        layout(width, height) { placeable.place(0, 0) }
    }

    // Preload logo for expanded state
    val preloadLogoUrl = if (expandable) {
        rememberImageUrl(
            itemId = stableItem.seriesId?.takeIf { it.isNotBlank() } ?: stableItem.id,
            imageType = "Logo",
            width = 400,
            quality = 90,
            enableImageEnhancers = false,
            mediaRepository = mediaRepository
        )
    } else null
    WarmImageUrl(imageUrl = preloadLogoUrl)

    Column(
        modifier = modifier.layout { measurable, constraints ->
            val width = lerp(baseWidth, expandedWidth, expandProgress).roundToPx()
            val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
            layout(width, placeable.height) { placeable.place(0, 0) }
        }
    ) {
        Card(
            modifier = cardModifier
                .then(animatedSize)
                .onFocusChanged { state -> isFocused = state.isFocused },
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            border = if (isFocused && !expandable) BorderStroke(3.dp, Color.White) else null,
            onClick = onClick
        ) {
            Box(modifier = Modifier.fillMaxSize()) {

                // Base layer: always visible primary/thumb image
                ImageLoader(
                    itemId = stableItem.id,
                    seriesId = stableItem.seriesId,
                    imageType = if (landscapeLayout && !useWatchedEpisodeImage) "Thumb" else "Primary",
                    fallbackImageType = if (landscapeLayout) "Backdrop" else null,
                    extraFallbackImageTypes = if (useWatchedEpisodeImage) listOf("Thumb")
                        else if (landscapeLayout) listOf("Primary") else emptyList(),
                    preferSeriesIdForThumbBackdrop = landscapeLayout && !useWatchedEpisodeImage,
                    preferSeriesIdForEpisodePrimary = !useWatchedEpisodeImage,
                    contentDescription = item.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    cornerRadius = 12,
                    crossfadeMillis = 0,
                    mediaRepository = mediaRepository,
                    imageMetadata = item,
                    itemType = stableItem.type,
                    hasImageEnhancers = !disableImageEnhancers,
                    imageTag = null
                )

                // Expanded overlay: backdrop + gradient + logo
                if (expandable) {
                    Box(modifier = Modifier.fillMaxSize().graphicsLayer {
                        alpha = (expandProgress * 2f).coerceAtMost(1f)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }) {
                        CardBackdrop(
                            item = item,
                            mediaRepository = mediaRepository,
                            disablePosterEnhancers = disableImageEnhancers,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier.fillMaxSize().background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.Transparent,
                                        0.4f to Color.Transparent,
                                        0.8f to Color.Black.copy(alpha = 0.6f),
                                        1.0f to Color.Black.copy(alpha = 0.88f)
                                    )
                                )
                            )
                        )
                        if (!preloadLogoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = preloadLogoUrl,
                                contentDescription = item.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .graphicsLayer { alpha = ((expandProgress - 0.5f) * 2f).coerceIn(0f, 1f) }
                                    .padding(horizontal = 10.dp, vertical = 10.dp)
                                    .fillMaxWidth(0.82f)
                                    .height(38.dp),
                                alignment = Alignment.BottomStart
                            )
                        }
                    }
                }

                // Badges
                if (!expanded) {
                    val episodeCount = when {
                        item.type == "Series" && item.userData?.unplayedItemCount != null -> item.userData?.unplayedItemCount
                        useWatchedSeriesBadge -> null
                        item.type == "Series" && item.episodeCount != null && item.episodeCount!! > 0 -> item.episodeCount!!
                        item.type == "Series" && item.recursiveItemCount != null && item.recursiveItemCount!! > 0 -> item.recursiveItemCount!!
                        else -> null
                    }
                    val isFullyWatched = item.type == "Series" && item.userData?.unplayedItemCount == 0

                    episodeCount?.takeIf { it > 0 }?.let { count ->
                        if (useWatchedSeriesBadge) {
                            PosterTextBadge(
                                text = stringResource(R.string.count_left, count),
                                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 8.dp)
                            )
                        } else {
                            PosterCountBadge(
                                count = count,
                                modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 4.dp)
                            )
                        }
                    }
                    if (!watchedFeedStyle && (isFullyWatched || (episodeCount == null && stableItem.isWatched))) {
                        WatchedIndicatorBadge(modifier = Modifier.align(Alignment.TopEnd).padding(4.dp))
                    }
                }
            }
        }

        PosterTitle(
            title = displayName,
            metadata = if (useWatchedEpisodeImage) item.episodeDisplaySubtitle() else buildMetadataText(item),
            height = if (landscapeLayout) 64.dp else 46.dp,
            topPadding = if (landscapeLayout) 10.dp else 4.dp,
            largeText = landscapeLayout,
            titleMaxLines = if (useWatchedEpisodeImage) 1 else if (landscapeLayout) 2 else 1
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
fun DashboardPreview() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Dashboard()
    }
}

@Composable
private fun CatalogRow(
    title: String,
    items: List<SeerrCatalogItem>,
    focusPrefix: String,
    onItemClick: (SeerrCatalogItem) -> Unit
) {
    val returnFocusKey = LocalTvReturnFocus.current
    Box(modifier = Modifier.padding(start = TvNavInset)) {
        CompositionLocalProvider(LocalCardFocusStyle provides remember { TvCardFocusStyle() }) {
            SeerrCatalogSection(
                title = title,
                items = items,
                itemModifier = { rememberTvReturnTarget("$focusPrefix:${it.id}").modifier },
                onItemClick = {
                    returnFocusKey?.value = "$focusPrefix:${it.id}"
                    onItemClick(it)
                }
            )
        }
    }
}

internal fun edgeSpec(density: Density): BringIntoViewSpec {
    val leadingSpace = with(density) { 56.dp.toPx() }
    val trailingSpace = with(density) { 88.dp.toPx() }
    return object : BringIntoViewSpec {
        override val scrollAnimationSpec: AnimationSpec<Float> =
            tween(240, easing = FastOutSlowInEasing)

        override fun calculateScrollDistance(
            offset: Float,
            size: Float,
            containerSize: Float
        ): Float {
            val leadingDistance = offset - leadingSpace
            val trailingDistance = offset + size - (containerSize - trailingSpace)
            return when {
                leadingDistance < 0f -> leadingDistance
                trailingDistance > 0f -> minOf(trailingDistance, leadingDistance)
                else -> 0f
            }
        }
    }
}
