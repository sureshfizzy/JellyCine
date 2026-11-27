package com.jellycine.app.ui.screens.dashboard.home

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.*
import com.jellycine.shared.R
import com.jellycine.app.ui.screens.dashboard.*
import com.jellycine.detail.CodecUtils
import androidx.compose.foundation.gestures.*
import kotlinx.coroutines.sync.*
import androidx.compose.ui.focus.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.*
import coil3.compose.*
import coil3.request.*
import com.jellycine.playback.UserDataRefreshSignals
import com.jellycine.ui.screens.auth.*
import com.jellycine.ui.screens.dashboard.*
import com.jellycine.ui.screens.dashboard.home.*

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Dashboard(
    onLogout: () -> Unit = {},
    onNavigateToDetail: (BaseItemDto) -> Unit = {},
    onNavigateToViewAll: (String, String?, String) -> Unit = { _, _, _ -> },
    onNavigateToPlayer: (String) -> Unit = {},
    onAddServer: () -> Unit = {},
    onAddUser: (serverUrl: String, serverName: String?) -> Unit = { _, _ -> },
    isTabActive: Boolean = true,
    dashboardScrollState: LazyListState? = null,
    sidebarFocusRequester: FocusRequester? = null,
    headerFocusRequester: FocusRequester? = null,
    headerEndFocusRequester: FocusRequester? = null,
    contentFocusRequester: FocusRequester? = null,
    onHomeReturnTargetChanged: ((FocusRequester) -> Unit)? = null
) {
    var selectedCategory by rememberSaveable { mutableStateOf(HomeCategory.HOME) }
    var showAccountOverview by rememberSaveable { mutableStateOf(false) }
    val contentEntryFocusRequester = contentFocusRequester ?: remember(selectedCategory) { FocusRequester() }
    val heroActionEntryFocusRequester = remember(selectedCategory) { FocusRequester() }
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val mediaRepository = remember { com.jellycine.data.repository.MediaRepositoryProvider.getInstance(context) }
    val preferences = remember { Preferences(context) }
    val authRepository = remember { com.jellycine.data.repository.AuthRepositoryProvider.getInstance(context) }
    val scope = rememberCoroutineScope()
    val serverSwitchViewModel: ServerSwitchViewModel = viewModel {
        ServerSwitchViewModel(context.applicationContext as android.app.Application)
    }
    val serverSwitchUiState by serverSwitchViewModel.uiState.collectAsStateWithLifecycle()
    val networkRequestTimeoutMs = NetworkPreferences(context).getTimeoutConfig().requestTimeoutMs.toLong()
    val networkStatusFlow = remember(appContext) {
        NetworkModule.observeNetworkAvailability(appContext)
    }
    val isNetworkAvailable by networkStatusFlow.map { it.isAvailable }.collectAsStateWithLifecycle(
        initialValue = NetworkModule.isInternetAvailable(appContext) ||
            NetworkModule.hasLocalNetworkTransport(appContext)
    )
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
    val serverSwitchDialogsState = rememberServerSwitchDialogsState()
    val userDataRefreshEvent by UserDataRefreshSignals.refreshEvent.collectAsState()

    LaunchedEffect(featureCarouselEnabled) {
        if (!featureCarouselEnabled && selectedCategory != HomeCategory.HOME) {
            selectedCategory = HomeCategory.HOME
        }
    }

    var persistedHomeSnapshot by remember {
        mutableStateOf<PersistedHomeSnapshot?>(mediaRepository.getPersistedHomeSnapshot())
    }
    val sessionSnapshot by authRepository.observeActiveSession().collectAsState(
        initial = authRepository.getActiveSessionSnapshot()
    )
    val activeSavedServer = remember(sessionSnapshot.savedServers, sessionSnapshot.activeServerId) {
        sessionSnapshot.savedServers.firstOrNull { savedServer ->
            savedServer.id == sessionSnapshot.activeServerId
        }
    }
    val currentUsername = sessionSnapshot.username ?: persistedHomeSnapshot?.username
    val currentServerName = sessionSnapshot.serverName ?: persistedHomeSnapshot?.serverName
    val currentServerUrl = sessionSnapshot.serverUrl ?: persistedHomeSnapshot?.serverUrl
    val currentServerType = sessionSnapshot.serverType
    val currentProfileImageUrl = activeSavedServer?.profileImageUrl ?: persistedHomeSnapshot?.profileImageUrl
    val isEmbyServer = currentServerType.equals("EMBY", ignoreCase = true)
    val disablePosterEnhancers = isEmbyServer && posterEnhancersEnabled
    val dashboardSessionKey = remember(currentServerUrl, currentUsername) {
        "${currentServerUrl?.let(::trimTrailingSlash).orEmpty()}|${currentUsername.orEmpty()}"
    }
    val HeaderUserName = currentUsername
        ?.takeIf { it.isNotBlank() }
        ?: "User"
    var noCarouselProfileImageUrl by remember(dashboardSessionKey) {
        mutableStateOf(persistedHomeSnapshot?.profileImageUrl)
    }
    val usersForCurrentServer = remember(
        sessionSnapshot.savedServers,
        currentServerUrl,
        sessionSnapshot.activeServerId
    ) {
        sessionSnapshot.savedServers
            .filter { savedServer ->
                currentServerUrl != null &&
                    sameServerUrl(savedServer.serverUrl, currentServerUrl)
            }
            .sortedWith(
                compareByDescending<com.jellycine.data.repository.SavedServer> {
                    it.id == sessionSnapshot.activeServerId
                }.thenBy { it.username.lowercase() }
            )
    }
    LaunchedEffect(featureCarouselEnabled, dashboardSessionKey, HeaderUserName) {
        if (featureCarouselEnabled) return@LaunchedEffect

        if (!noCarouselProfileImageUrl.isNullOrBlank()) return@LaunchedEffect

        val user = withContext(Dispatchers.IO) {
            try {
                mediaRepository.getCurrentUser().getOrNull()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
        }
        currentCoroutineContext().ensureActive()
        val profileUrl = withContext(Dispatchers.IO) {
            try {
                mediaRepository.getUserProfileImageUrl(user?.primaryImageTag)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
        }
        currentCoroutineContext().ensureActive()
        noCarouselProfileImageUrl = profileUrl
    }
    val queryManager = remember(dashboardSessionKey) {
        DashboardHomeQueryStore.get(dashboardSessionKey)
    }
    var previousSessionKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(dashboardSessionKey, isNetworkAvailable) {
        if (previousSessionKey != null && previousSessionKey != dashboardSessionKey) {
            Cache.clear()
        }
        previousSessionKey = dashboardSessionKey
        persistedHomeSnapshot = mediaRepository.loadPersistedHomeSnapshot()
    }

    LaunchedEffect(dashboardSessionKey, persistedHomeSnapshot) {
        val snapshot = persistedHomeSnapshot ?: return@LaunchedEffect
        val persistedProfileUrl = snapshot.profileImageUrl
        if (!persistedProfileUrl.isNullOrBlank() && noCarouselProfileImageUrl.isNullOrBlank()) {
            noCarouselProfileImageUrl = persistedProfileUrl
        }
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
            if (!profileUrl.isNullOrBlank()) {
                noCarouselProfileImageUrl = profileUrl
            }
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
    val dashboardBringIntoViewSpec = remember(density) {
        val leadingSpace = with(density) { 56.dp.toPx() }
        val trailingSpace = with(density) { 88.dp.toPx() }
        object : BringIntoViewSpec {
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
                    fields = "BasicSyncInfo,Genres,CommunityRating,CriticRating,ProductionYear,PremiereDate,OfficialRating,Overview"
                )
                HomeCategory.TV_SHOWS -> mediaRepository.getUserItems(
                    parentId = null,
                    includeItemTypes = "Series",
                    sortBy = "Random",
                    sortOrder = null,
                    limit = 10,
                    startIndex = 0,
                    recursive = true,
                    fields = "BasicSyncInfo,Genres,CommunityRating,CriticRating,ProductionYear,PremiereDate,OfficialRating,Overview"
                )
                else -> mediaRepository.getUserItems(
                    parentId = null,
                    includeItemTypes = "Movie,Series",
                    sortBy = "Random",
                    sortOrder = null,
                    limit = 10,
                    startIndex = 0,
                    recursive = true,
                    fields = "BasicSyncInfo,Genres,CommunityRating,CriticRating,ProductionYear,PremiereDate,OfficialRating,Overview"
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
            key = "home_library_burst",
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
                itemsPerLibrary = 14
            )
            result.fold(
                onSuccess = { sections ->
                    sections.mapNotNull { section ->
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
                queryManager.invalidateQuery("home_library_burst")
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

            queryManager.invalidateQuery("home_library_burst")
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

        LaunchedEffect(featuredQuery.data?.hashCode(), selectedCategory, isNetworkAvailable) {
            if (selectedCategory != HomeCategory.HOME || !isNetworkAvailable) return@LaunchedEffect
            val items = featuredQuery.data ?: return@LaunchedEffect
            mediaRepository.persistHomeSnapshot(featuredHomeItems = items)
        }

        LaunchedEffect(homeLibraryBurstQuery.data?.hashCode(), isNetworkAvailable) {
            if (!isNetworkAvailable) return@LaunchedEffect
            val sections = homeLibraryBurstQuery.data ?: return@LaunchedEffect
            if (sections.isEmpty()) return@LaunchedEffect
            mediaRepository.persistHomeSnapshot(
                homeLibrarySections = sections.map { it.toPersistedSection() }
            )

            val orderedItems = sections
                .flatMap { section -> section.items }
                .distinctBy { it.id }
            if (orderedItems.isEmpty()) return@LaunchedEffect

            ImagePreloader.preloadCriticalImages(
                items = orderedItems,
                mediaRepository = mediaRepository,
                context = context,
                maxItems = orderedItems.size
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
                            isLoading = featuredQuery.isLoading && FeaturedItems.isEmpty(),
                            error = featuredQuery.error,
                            selectedCategory = selectedCategory,
                            verticalParallaxOffsetPx = featureParallaxOffsetPx,
                            onItemClick = onNavigateToDetail,
                            onCategorySelected = { category ->
                                selectedCategory = category
                            },
                            onProfileClick = { showAccountOverview = true },
                            sidebarFocusRequester = sidebarFocusRequester,
                            initialChipFocusRequester = headerFocusRequester,
                            lastChipFocusRequester = headerEndFocusRequester,
                            heroActionFocusRequester = heroActionEntryFocusRequester,
                            contentFocusRequester = contentEntryFocusRequester,
                            onHeroZoneFocused = {
                                onHomeReturnTargetChanged?.invoke(heroActionEntryFocusRequester)
                                scope.launch { lazyColumnState.animateScrollToItem(0) }
                            }
                        )
                    }
                } else {
                    item(key = "no_carousel_top_header") {
                        TopHeader(
                            serverName = currentServerName,
                            serverTypeRaw = currentServerType,
                            userImageUrl = noCarouselProfileImageUrl,
                            onProfileClick = { showAccountOverview = true },
                            onServerClick = serverSwitchDialogsState::openServers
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
                                    library.id,
                                    library.name ?: "Library"
                                )
                            }
                        )
                    }
                }

                if (ShowContinueWatchingSection) {
                    item(key = "continue_watching_section") {
                        Column(
                            modifier = Modifier
                                .padding(top = 0.dp)
                                .offset(y = (-12).dp)
                        ) {
                            ContinueWatchingSection(
                                items = ContinueWatchingItems,
                                isLoading = continueWatchingQuery.isLoading && ContinueWatchingItems.isEmpty(),
                                error = if (continueWatchingQuery.isError) continueWatchingQuery.error else null,
                                initialFocusRequester = if (!ShowMyMediaSection) contentEntryFocusRequester else null,
                                returnFocusRequester = if (!ShowMyMediaSection) heroActionEntryFocusRequester else null,
                                onReturnTargetChanged = onHomeReturnTargetChanged,
                                onItemClick = onNavigateToDetail
                            )
                        }
                    }
                }

                if (ShowNextUpSection) {
                    item(key = "next_up_section") {
                        Column(
                            modifier = Modifier
                                .padding(top = 0.dp)
                                .offset(y = (-12).dp)
                        ) {
                            ContinueWatchingSection(
                                titleRes = R.string.dashboard_next_up,
                                errorMessageRes = R.string.dashboard_failed_next_up,
                                items = NextUpItems,
                                isLoading = nextUpQuery.isLoading && NextUpItems.isEmpty(),
                                error = if (nextUpQuery.isError) nextUpQuery.error else null,
                                initialFocusRequester = if (!ShowMyMediaSection && !ShowContinueWatchingSection) contentEntryFocusRequester else null,
                                returnFocusRequester = if (!ShowMyMediaSection && !ShowContinueWatchingSection) heroActionEntryFocusRequester else null,
                                onReturnTargetChanged = onHomeReturnTargetChanged,
                                onItemClick = onNavigateToDetail
                            )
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
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.dashboard_failed_load_libraries),
                                    color = Color.White.copy(alpha = 0.6f),
                                    fontSize = 13.sp
                                )
                            }
                        }
                    } else if (libraries.isNotEmpty()) {
                        itemsIndexed(
                            items = libraries,
                            key = { index, section -> section.libraryId.ifBlank { "library_$index" } },
                            contentType = { _, _ -> "library_section" }
                        ) { index, section ->
                            BurstLibrarySection(
                                section = section,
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
                } else if (selectedCategory == HomeCategory.MOVIES) {
                    val topPadding = if (ContinueWatchingItems.isEmpty() && !continueWatchingQuery.isLoading) 16.dp else 0.dp

                    item(key = "movies_genres") {
                        Column(
                            modifier = Modifier.padding(top = topPadding)
                        ) {
                            MovieGenreSections(
                                disablePosterEnhancers = disablePosterEnhancers,
                                initialFocusRequester = contentEntryFocusRequester,
                                returnFocusRequester = heroActionEntryFocusRequester,
                                onReturnTargetChanged = onHomeReturnTargetChanged,
                                onItemClick = onNavigateToDetail,
                                onNavigateToViewAll = onNavigateToViewAll
                            )
                        }
                    }
                } else if (selectedCategory == HomeCategory.TV_SHOWS) {
                    val topPadding = if (ContinueWatchingItems.isEmpty() && !continueWatchingQuery.isLoading) 16.dp else 0.dp

                    item(key = "tv_genres") {
                        Column(
                            modifier = Modifier.padding(top = topPadding)
                        ) {
                            TVShowGenreSections(
                                disablePosterEnhancers = disablePosterEnhancers,
                                initialFocusRequester = contentEntryFocusRequester,
                                returnFocusRequester = heroActionEntryFocusRequester,
                                onReturnTargetChanged = onHomeReturnTargetChanged,
                                onItemClick = onNavigateToDetail,
                                onNavigateToViewAll = onNavigateToViewAll
                            )
                        }
                    }
                }
            }
        }
    }

    }

    if (showAccountOverview) {
        AccountOverview(
            userName = currentUsername,
            serverName = currentServerName,
            profileImageUrl = currentProfileImageUrl ?: noCarouselProfileImageUrl,
            serverTypeRaw = currentServerType,
            canChangeUser = usersForCurrentServer.isNotEmpty(),
            onDismiss = { showAccountOverview = false },
            onChangeUser = {
                showAccountOverview = false
                serverSwitchDialogsState.openUsers(currentServerName, usersForCurrentServer)
            },
            onLogout = {
                showAccountOverview = false
                scope.launch {
                    authRepository.logout()
                    mediaRepository.clearPersistedHomeSnapshot()
                    onLogout()
                }
            }
        )
    }

    ServerSwitchDialogsHost(
        state = serverSwitchDialogsState,
        savedServers = sessionSnapshot.savedServers,
        activeServerId = sessionSnapshot.activeServerId,
        currentServerName = sessionSnapshot.serverName,
        currentServerUrl = sessionSnapshot.serverUrl,
        isSwitching = serverSwitchUiState.isBusy,
        onAddServer = onAddServer,
        onAddUser = onAddUser,
        onServerSelected = { server, dismissDialog ->
            serverSwitchViewModel.switchServer(
                serverId = server.id,
                activeServerId = sessionSnapshot.activeServerId,
                onSwitchComplete = dismissDialog
            )
        },
        onRequestRemoveServer = serverSwitchDialogsState::requestRemoval,
        onRequestRemoveUser = serverSwitchDialogsState::requestRemoval,
        onRemoveServer = { serverId, onRemoveComplete ->
            serverSwitchViewModel.removeServer(
                serverId = serverId,
                onRemoveComplete = onRemoveComplete
            )
        }
    )
}

@Composable
private fun TopHeader(
    serverName: String?,
    serverTypeRaw: String?,
    userImageUrl: String?,
    onProfileClick: (() -> Unit)? = null,
    onServerClick: (() -> Unit)? = null
) {
    BrandHeader(
        serverName = serverName,
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .padding(top = 4.dp),
        onServerClick = onServerClick
    ) {
        UserProfileAvatar(
            imageUrl = userImageUrl,
            serverTypeRaw = serverTypeRaw,
            onClick = { onProfileClick?.invoke() },
            modifier = Modifier.size(34.dp)
        )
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
            .padding(top = 12.dp, bottom = 70.dp)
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

@Composable
private fun ContinueWatchingSection(
    titleRes: Int = R.string.dashboard_continue_watching,
    errorMessageRes: Int = R.string.dashboard_failed_continue_watching,
    items: List<BaseItemDto>,
    isLoading: Boolean,
    error: String?,
    initialFocusRequester: FocusRequester? = null,
    returnFocusRequester: FocusRequester? = null,
    onReturnTargetChanged: ((FocusRequester) -> Unit)? = null,
    onItemClick: (BaseItemDto) -> Unit = {}
) {
    val context = LocalContext.current
    val mediaRepository = remember { MediaRepositoryProvider.getInstance(context) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black) // AMOLED black background
    ) {
        Text(
            text = stringResource(titleRes),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )

        when {
            isLoading -> Unit

            items.isNotEmpty() -> {
                val lazyRowState = rememberLazyListState()
                val flingBehavior = ScrollOptimization.rememberUltraSmoothFlingBehavior()
                val firstItemId = items.firstOrNull()?.id
                var renderedCount by remember(items) {
                    mutableIntStateOf(items.size.coerceAtMost(4))
                }

                LaunchedEffect(items) {
                    renderedCount = items.size.coerceAtMost(4)
                }

                LaunchedEffect(firstItemId, items.size) {
                    val hasScrolled = lazyRowState.firstVisibleItemIndex > 0 ||
                        lazyRowState.firstVisibleItemScrollOffset > 0
                    if (hasScrolled) {
                        lazyRowState.scrollToItem(0)
                    }
                }

                LaunchedEffect(lazyRowState, items) {
                    snapshotFlow {
                        lazyRowState.firstVisibleItemIndex + lazyRowState.layoutInfo.visibleItemsInfo.size
                    }.collect { visibleEnd ->
                        if (visibleEnd >= renderedCount - 2 && renderedCount < items.size) {
                            renderedCount = (renderedCount + 4).coerceAtMost(items.size)
                        }
                    }
                }

                val rowEntryFocusRequester = remember { FocusRequester() }
                LazyRow(
                    state = lazyRowState,
                    horizontalArrangement = Arrangement.spacedBy(ScrollOptimization.listItemSpacing),
                    contentPadding = ScrollOptimization.optimizedContentPadding,
                    flingBehavior = flingBehavior,
                    modifier = ScrollOptimization.getScrollContainerModifier().focusRestorer(rowEntryFocusRequester).focusGroup()
                ) {
                    items(
                        count = renderedCount.coerceAtMost(items.size),
                        key = { index -> "${items.getOrNull(index)?.id ?: "item"}_$index" },
                        contentType = { "continue_watching_card" }
                    ) { index ->
                        val item = items.getOrNull(index)
                        if (item != null) {
                            val cardFocusRequester = remember(item.id, index) { FocusRequester() }
                            val stableOnClick = remember(item.id) { { onItemClick(item) } }

                            Box {
                                ContinueWatchingCard(
                                    item = item,
                                    cardModifier = entryCardModifier(
                                        cardFocusRequester = cardFocusRequester,
                                        initialFocusRequester = if (index == 0) initialFocusRequester else null,
                                        returnFocusRequester = if (index == 0) returnFocusRequester else null,
                                        rowEntryFocusRequester = if (index == 0) rowEntryFocusRequester else null,
                                        onReturnTargetChanged = onReturnTargetChanged
                                    ),
                                    mediaRepository = mediaRepository,
                                    onClick = stableOnClick
                                )
                            }
                        }
                    }
                }
            }

            error != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "!",
                            fontSize = 24.sp,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(errorMessageRes),
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = error,
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 12.sp
                        )

                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContinueWatchingCard(
    item: BaseItemDto,
    cardModifier: Modifier = Modifier,
    mediaRepository: MediaRepository,
    onClick: () -> Unit = {}
) {
    val stableItem = remember(item.id, item.userData) { StableBaseItem.from(item) }
    val unknownTitle = stringResource(R.string.search_result_unknown_title)
    val unknownEpisode = stringResource(R.string.search_result_unknown_episode)

    val itemName = remember(
        item.type,
        item.seriesName,
        item.seasonName,
        item.episodeTitle,
        stableItem.name
    ) {
        item.preferredDisplayTitle(
            unknownTitle = unknownTitle,
            unknownEpisode = unknownEpisode
        )
    }
    val metadataText = remember(
        item.type,
        item.productionYear,
        item.parentIndexNumber,
        item.indexNumber,
        item.episodeTitle,
        item.name,
        item.seriesName,
        item.seasonName
    ) {
        when (item.type) {
            "Movie" -> {
                item.productionYear?.toString().orEmpty()
            }
            "Episode" -> {
                item.episodeDisplaySubtitle()
            }
            "Series" -> {
                val year = item.productionYear ?: item.premiereDate?.take(4)?.toIntOrNull()
                year?.toString().orEmpty()
            }
            else -> ""
        }
    }
    val remainingText = remember(item.runTimeTicks, item.userData?.playbackPositionTicks) {
        val runtimeTicks = item.runTimeTicks
        val playbackPositionTicks = item.userData?.playbackPositionTicks ?: 0L
        if (runtimeTicks != null && runtimeTicks > 0L && playbackPositionTicks > 0L && playbackPositionTicks < runtimeTicks) {
            val remainingTicks = (runtimeTicks - playbackPositionTicks).coerceAtLeast(0L)
            "${CodecUtils.formatRuntime(remainingTicks)} left"
        } else {
            ""
        }
    }

    Column(
        modifier = Modifier
            .width(200.dp)
            .height(180.dp)
    ) {
        Card(
            modifier = cardModifier
                .width(200.dp)
                .height(120.dp),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.Transparent
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            onClick = onClick
        ) {
            Box(
                modifier = Modifier.fillMaxSize()
            ) {
                ImageLoader(
                    itemId = stableItem.id,
                    seriesId = stableItem.seriesId,
                    imageType = "Thumb",
                    fallbackImageType = "Backdrop",
                    extraFallbackImageTypes = listOf("Primary"),
                    preferSeriesIdForThumbBackdrop = true,
                    allowRgb565 = false,
                    contentDescription = stableItem.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    cornerRadius = 12,
                    crossfadeMillis = 0,
                    mediaRepository = mediaRepository,
                    imageMetadata = item,
                    itemType = stableItem.type, // Pass item type for proper episode handling
                    imageTag = null
                )

                remainingText.takeIf { it.isNotBlank() }?.let { text ->
                    PosterTextBadge(
                        text = text,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 8.dp, end = 4.dp)
                    )
                }

                stableItem.userData?.playedPercentage?.let { percentage ->
                    val progress = remember(percentage) {
                        (percentage.toFloat() / 100f).coerceIn(0f, 1f)
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .align(Alignment.BottomCenter),
                        color = Color.Red,
                        trackColor = Color.White.copy(alpha = 0.3f)
                    )
                }

            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp) // Fixed height for title area
                .padding(top = 8.dp, start = 4.dp, end = 4.dp),
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = itemName,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(4.dp))

            if (metadataText.isNotBlank()) {
                Text(
                    text = metadataText,
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private fun entryCardModifier(
    cardFocusRequester: FocusRequester,
    initialFocusRequester: FocusRequester?,
    returnFocusRequester: FocusRequester?,
    rowEntryFocusRequester: FocusRequester?,
    onReturnTargetChanged: ((FocusRequester) -> Unit)? = null
): Modifier {
    val dpadFocusRequester = initialFocusRequester ?: cardFocusRequester
    return Modifier
        .focusRequester(dpadFocusRequester)
        .then(rowEntryFocusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
        .onFocusChanged { state ->
            if (state.isFocused) {
                onReturnTargetChanged?.invoke(dpadFocusRequester)
            }
        }
        .then(
            if (returnFocusRequester != null) {
                Modifier.focusProperties {
                    up = returnFocusRequester
                }
            } else {
                Modifier
            }
        )
}


@Composable
private fun BurstLibrarySection(
    section: HomeLibrarySectionUi,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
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
                text = stringResource(R.string.dashboard_recently_added, sectionTitle),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )

        }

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
                val stableOnClick = remember(item.id, item.name) { { onItemClick(item) } }

                LibraryItemCard(
                    item = item,
                    cardModifier = entryCardModifier(
                        cardFocusRequester = cardFocusRequester,
                        initialFocusRequester = if (index == 0) initialFocusRequester else null,
                        returnFocusRequester = if (index == 0) returnFocusRequester else null,
                        rowEntryFocusRequester = if (index == 0) rowEntryFocusRequester else null,
                        onReturnTargetChanged = onReturnTargetChanged
                    ),
                    mediaRepository = mediaRepository,
                    disableImageEnhancers = disablePosterEnhancers,
                    onClick = stableOnClick
                )
            }
            item(key = "view_all", contentType = "view_all_card") {
                val returnTarget = rememberTvReturnTarget("library_view_all:${section.libraryId}")
                ViewAllCard(
                    modifier = returnTarget.modifier,
                    onClick = {
                        returnTarget.markSelected()
                        val contentType = when (section.collectionType) {
                            "movies" -> "MOVIES"
                            "tvshows" -> "SERIES"
                            else -> "ALL"
                        }
                        onNavigateToViewAll(contentType, section.libraryId, sectionTitle)
                    }
                )
            }
        }
    }
}

@Composable
private fun ViewAllCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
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

    val expanded = isFocused && !landscapeLayout

    // Dimensions
    val baseWidth = if (landscapeLayout) 200.dp else 112.dp
    val baseHeight = if (landscapeLayout) 120.dp else 166.dp
    val expandedWidth = 240.dp
    val expandedHeight = 166.dp

    val cardWidth by animateDpAsState(
        targetValue = if (expanded) expandedWidth else baseWidth,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "card_width"
    )
    val cardHeight by animateDpAsState(
        targetValue = if (expanded) expandedHeight else baseHeight,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "card_height"
    )

    // Preload logo for expanded state
    val preloadLogoUrl = if (!landscapeLayout) {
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

    // Title area sizing
    val titleAreaHeight = if (landscapeLayout) 64.dp else 46.dp
    val titleTopPadding = if (landscapeLayout) 10.dp else 4.dp
    val titleFontSize = if (landscapeLayout) 16.sp else 13.sp
    val titleLineHeight = if (landscapeLayout) 18.sp else 15.sp
    val titleMaxLines = if (useWatchedEpisodeImage) 1 else if (landscapeLayout) 2 else 1
    val metadataFontSize = if (landscapeLayout) 14.sp else 12.sp
    val metadataLineHeight = if (landscapeLayout) 16.sp else 13.sp

    Column(modifier = modifier.width(cardWidth)) {
        Card(
            modifier = cardModifier
                .width(cardWidth)
                .height(cardHeight)
                .onFocusChanged { state -> isFocused = state.isFocused },
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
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
                val backdropAlpha by animateFloatAsState(
                    targetValue = if (expanded) 1f else 0f,
                    animationSpec = tween(if (expanded) 280 else 150, easing = LinearOutSlowInEasing),
                    label = "backdrop_alpha"
                )
                if (backdropAlpha > 0f) {
                    Box(modifier = Modifier.fillMaxSize().graphicsLayer { alpha = backdropAlpha }) {
                        ImageLoader(
                            itemId = stableItem.seriesId ?: stableItem.id,
                            seriesId = stableItem.seriesId,
                            imageType = "Backdrop",
                            fallbackImageType = "Thumb",
                            extraFallbackImageTypes = listOf("Primary"),
                            preferSeriesIdForThumbBackdrop = true,
                            preferSeriesIdForEpisodePrimary = false,
                            contentDescription = item.name,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            cornerRadius = 12,
                            crossfadeMillis = 300,
                            mediaRepository = mediaRepository,
                            imageMetadata = item,
                            itemType = stableItem.type,
                            hasImageEnhancers = !disableImageEnhancers,
                            imageTag = null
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

        // Title area
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(titleAreaHeight)
                .padding(top = titleTopPadding, start = 4.dp, end = 4.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = displayName,
                    color = Color.White,
                    fontSize = titleFontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = titleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = titleLineHeight,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                val metadataText = if (useWatchedEpisodeImage) item.episodeDisplaySubtitle() else buildMetadataText(item)
                if (metadataText.isNotEmpty()) {
                    Text(
                        text = metadataText,
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = metadataFontSize,
                        lineHeight = metadataLineHeight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

private fun buildMetadataText(item: BaseItemDto): String {
    val StartYear = item.productionYear ?: item.premiereDate
        ?.take(4)
        ?.toIntOrNull()
    return buildString {
        when (item.type) {
            "Series" -> {
                StartYear?.let { startYear ->
                    append(startYear.toString())
                    item.endDate?.let { endDate ->
                        val endYear = endDate.take(4).toIntOrNull()
                        if (endYear != null && endYear != startYear) {
                            append(" - $endYear")
                        }
                    } ?: run {
                    }
                }
            }
            "Movie" -> {
                StartYear?.let { year ->
                    append(year.toString())
                }
            }
            "Episode" -> {
                val seasonNumber = item.parentIndexNumber
                val episodeNumber = item.indexNumber
                if (seasonNumber != null && episodeNumber != null) {
                    append("S${seasonNumber}:E${episodeNumber}")
                    item.name?.let { episodeName ->
                        if (episodeName != item.seriesName) {
                            append(" - ${episodeName.take(20)}")
                            if (episodeName.length > 20) append("...")
                        }
                    }
                }
            }
            else -> {
                StartYear?.let { year ->
                    append(year.toString())
                }
            }
        }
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

private object Cache {
    private val cache = mutableMapOf<String, CacheEntry<Any>>()
    private const val MAX_CACHE_SIZE = 50
    private const val MEMORY_CLEANUP_INTERVAL = 300_000L // 5 minutes
    private var lastCleanup = 0L

    @Stable
    @Immutable
    private data class CacheEntry<T>(
        val data: T,
        val timestamp: Long,
        val accessCount: Int = 0,
        val lastAccessed: Long = System.currentTimeMillis()
    )

    @Suppress("UNCHECKED_CAST")
    fun <T> get(key: String): T? {
        cleanupIfNeeded()
        val entry = cache[key] as? CacheEntry<T>
        if (entry != null) {
            cache[key] = entry.copy(
                accessCount = entry.accessCount + 1,
                lastAccessed = System.currentTimeMillis()
            ) as CacheEntry<Any>
        }
        return entry?.data
    }

    fun <T> put(key: String, data: T) {
        cleanupIfNeeded()

        if (cache.size >= MAX_CACHE_SIZE) {
            val oldestKey = cache.entries
                .minByOrNull { it.value.lastAccessed }
                ?.key
            oldestKey?.let { cache.remove(it) }
        }

        cache[key] = CacheEntry(
            data = data as Any,
            timestamp = System.currentTimeMillis()
        )
    }

    fun isStale(key: String, staleTime: Long): Boolean {
        val entry = cache[key] ?: return true
        return System.currentTimeMillis() - entry.timestamp > staleTime
    }

    fun invalidate(key: String) {
        cache.remove(key)
    }

    fun invalidatePattern(pattern: String) {
        val keysToRemove = cache.keys.filter { it.contains(pattern) }
        keysToRemove.forEach { cache.remove(it) }
    }

    private fun cleanupIfNeeded() {
        val now = System.currentTimeMillis()
        if (now - lastCleanup > MEMORY_CLEANUP_INTERVAL) {
            val cutoff = now - 3_600_000L
            val keysToRemove = cache.entries
                .filter { it.value.lastAccessed < cutoff }
                .map { it.key }
            keysToRemove.forEach { cache.remove(it) }
            lastCleanup = now
        }
    }

    fun clear() {
        cache.clear()
    }

    fun getStats(): String {
        return "Cache size: ${cache.size}/$MAX_CACHE_SIZE"
    }
}

private object GenreCache {
    fun RefreshMovieGenres(): Boolean {
        return Cache.isStale("movie_genres", 600_000L)
    }

    fun RefreshTVGenres(): Boolean {
        return Cache.isStale("tv_genres", 600_000L)
    }

    fun RefreshGenreItems(genreId: String): Boolean {
        val cacheKey = "genre_items_$genreId"
        if (Cache.isStale(cacheKey, 300_000L)) {
            return true
        }
        val cachedItems = Cache.get<List<BaseItemDto>>(cacheKey) ?: return true
        if (cachedItems.isEmpty()) {
            return true
        }
        val hasYearMetadata = cachedItems.any { item ->
            item.productionYear != null ||
                !item.premiereDate.isNullOrBlank() ||
                !item.endDate.isNullOrBlank()
        }
        return !hasYearMetadata
    }

    fun updateMovieGenres(genres: List<BaseItemDto>) {
        Cache.put("movie_genres", genres)
    }

    fun updateTVGenres(genres: List<BaseItemDto>) {
        Cache.put("tv_genres", genres)
    }

    fun updateGenreItems(genreId: String, items: List<BaseItemDto>) {
        Cache.put("genre_items_$genreId", items)
    }

    fun getGenreItems(genreId: String): List<BaseItemDto> {
        return Cache.get("genre_items_$genreId") ?: emptyList()
    }

    val movieGenres: List<BaseItemDto>
        get() = Cache.get("movie_genres") ?: emptyList()

    val tvGenres: List<BaseItemDto>
        get() = Cache.get("tv_genres") ?: emptyList()
}

private object LibraryCache {
    fun RefreshLibraryViews(): Boolean {
        return Cache.isStale("library_views", 600_000L)
    }

    fun updateLibraryViews(views: List<BaseItemDto>) {
        Cache.put("library_views", views)
    }

    fun RefreshLibraryItems(libraryId: String): Boolean {
        return Cache.isStale("library_$libraryId", 300_000L)
    }

    fun updateLibraryItems(libraryId: String, items: List<BaseItemDto>) {
        Cache.put("library_$libraryId", items)
    }

    fun getLibraryItems(libraryId: String): List<BaseItemDto> {
        return Cache.get("library_$libraryId") ?: emptyList()
    }

    val libraryViews: List<BaseItemDto>
        get() = Cache.get("library_views") ?: emptyList()
}

@Composable
private fun MovieGenreSections(
    disablePosterEnhancers: Boolean,
    initialFocusRequester: FocusRequester? = null,
    returnFocusRequester: FocusRequester? = null,
    onReturnTargetChanged: ((FocusRequester) -> Unit)? = null,
    onItemClick: (BaseItemDto) -> Unit = {},
    onNavigateToViewAll: (String, String?, String) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val mediaRepository = remember { MediaRepositoryProvider.getInstance(context) }

    var movieGenres by remember { mutableStateOf(GenreCache.movieGenres) }
    var isLoading by remember { mutableStateOf(GenreCache.RefreshMovieGenres()) }

    LaunchedEffect(Unit) {
        if (GenreCache.RefreshMovieGenres()) {
            isLoading = true
            try {
                withContext(Dispatchers.IO) {
                    val result = mediaRepository.getFilteredGenres(includeItemTypes = "Movie")

                    withContext(Dispatchers.Main) {
                        result.fold(
                            onSuccess = { genres ->
                                GenreCache.updateMovieGenres(genres)
                                movieGenres = genres
                                isLoading = false
                            },
                            onFailure = { error ->
                                isLoading = false
                            }
                        )
                    }
                }
            } catch (e: Exception) {
                isLoading = false
            }
        } else {
            movieGenres = GenreCache.movieGenres
            isLoading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black)
    ) {
        if (isLoading) {
            GenreSectionSkeleton(sectionCount = 6)
        } else {
            movieGenres.forEachIndexed { index, genre ->
                ProgressiveMovieGenreSection(
                    genre = genre,
                    mediaRepository = mediaRepository,
                    disablePosterEnhancers = disablePosterEnhancers,
                    initialFocusRequester = if (index == 0) initialFocusRequester else null,
                    returnFocusRequester = if (index == 0) returnFocusRequester else null,
                    onReturnTargetChanged = onReturnTargetChanged,
                    onItemClick = onItemClick,
                    onNavigateToViewAll = onNavigateToViewAll
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun TVShowGenreSections(
    disablePosterEnhancers: Boolean,
    initialFocusRequester: FocusRequester? = null,
    returnFocusRequester: FocusRequester? = null,
    onReturnTargetChanged: ((FocusRequester) -> Unit)? = null,
    onItemClick: (BaseItemDto) -> Unit = {},
    onNavigateToViewAll: (String, String?, String) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val mediaRepository = remember { MediaRepositoryProvider.getInstance(context) }

    var tvGenres by remember { mutableStateOf(GenreCache.tvGenres) }
    var isLoading by remember { mutableStateOf(GenreCache.RefreshTVGenres()) }

    LaunchedEffect(Unit) {
        if (GenreCache.RefreshTVGenres()) {
            isLoading = true
            try {
                val result = mediaRepository.getFilteredGenres(includeItemTypes = "Series")
                result.fold(
                    onSuccess = { genres ->
                        GenreCache.updateTVGenres(genres)
                        tvGenres = genres
                        isLoading = false
                    },
                    onFailure = { error ->
                        isLoading = false
                    }
                )
            } catch (e: Exception) {
                isLoading = false
            }
        } else {
            tvGenres = GenreCache.tvGenres
            isLoading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black)
    ) {
        if (isLoading) {
            GenreSectionSkeleton(sectionCount = 6)
        } else {
            tvGenres.forEachIndexed { index, genre ->
                ProgressiveTVShowGenreSection(
                    genre = genre,
                    mediaRepository = mediaRepository,
                    disablePosterEnhancers = disablePosterEnhancers,
                    initialFocusRequester = if (index == 0) initialFocusRequester else null,
                    returnFocusRequester = if (index == 0) returnFocusRequester else null,
                    onReturnTargetChanged = onReturnTargetChanged,
                    onItemClick = onItemClick,
                    onNavigateToViewAll = onNavigateToViewAll
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ProgressiveMovieGenreSection(
    genre: BaseItemDto,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
    initialFocusRequester: FocusRequester? = null,
    returnFocusRequester: FocusRequester? = null,
    onReturnTargetChanged: ((FocusRequester) -> Unit)? = null,
    onItemClick: (BaseItemDto) -> Unit = {},
    onNavigateToViewAll: (String, String?, String) -> Unit = { _, _, _ -> }
) {
    val genreId = genre.id ?: return // Skip if no genre ID
    var genreMovies by remember(genreId) { mutableStateOf(GenreCache.getGenreItems(genreId)) }
    var isLoading by remember(genreId) { mutableStateOf(GenreCache.RefreshGenreItems(genreId)) }
    val genreTitle = genre.name ?: stringResource(R.string.movies)

    LaunchedEffect(genreId) {
        if (GenreCache.RefreshGenreItems(genreId)) {
            isLoading = true
            try {
                val result = withContext(Dispatchers.IO) {
                    mediaRepository.getItemsByGenre(
                        genreId = genreId,
                        includeItemTypes = "Movie",
                        limit = 20
                    )
                }

                result.fold(
                    onSuccess = { items ->
                        val validItems = items.filter {
                            it.id != null && !it.name.isNullOrBlank()
                        }
                        GenreCache.updateGenreItems(genreId, validItems)
                        genreMovies = validItems
                    },
                    onFailure = {
                        genreMovies = emptyList()
                    }
                )
                isLoading = false
            } catch (e: Exception) {
                isLoading = false
            }
        } else {
            genreMovies = GenreCache.getGenreItems(genreId)
            isLoading = false
        }
    }

    val rowEntryFocusRequester = remember { FocusRequester() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = genreTitle,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

        }

        when {
            isLoading -> {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                ) {
                    items(4) { index ->
                        PosterSkeleton()
                    }
                }
            }
            genreMovies.isNotEmpty() -> {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRestorer(rowEntryFocusRequester)
                        .focusGroup()
                ) {
                    items(
                        count = genreMovies.size,
                        key = { index -> "${genreMovies[index].id ?: "genre_movie"}_$index" },
                        contentType = { "genre_movie_card" }
                    ) { index ->
                        val cardFocusRequester = remember(genreMovies[index].id, index) { FocusRequester() }
                        LibraryItemCard(
                            item = genreMovies[index],
                            cardModifier = entryCardModifier(
                                cardFocusRequester = cardFocusRequester,
                                initialFocusRequester = if (index == 0) initialFocusRequester else null,
                                returnFocusRequester = if (index == 0) returnFocusRequester else null,
                                rowEntryFocusRequester = if (index == 0) rowEntryFocusRequester else null,
                                onReturnTargetChanged = onReturnTargetChanged
                            ),
                            mediaRepository = mediaRepository,
                            disableImageEnhancers = disablePosterEnhancers,
                            onClick = { onItemClick(genreMovies[index]) }
                        )
                    }
                    item(key = "view_all", contentType = "view_all_card") {
                        val returnTarget = rememberTvReturnTarget("genre_view_all:$genreId")
                        ViewAllCard(
                            modifier = returnTarget.modifier,
                            onClick = {
                                returnTarget.markSelected()
                                onNavigateToViewAll("MOVIES_GENRE", genre.id, genreTitle)
                            }
                        )
                    }
                }
            }
            else -> {
                if (!isLoading && genreMovies.isEmpty()) {
                    Text(
                        text = stringResource(R.string.dashboard_no_movies_found),
                        color = Color.Gray.copy(alpha = 0.5f),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ProgressiveTVShowGenreSection(
    genre: BaseItemDto,
    mediaRepository: MediaRepository,
    disablePosterEnhancers: Boolean,
    initialFocusRequester: FocusRequester? = null,
    returnFocusRequester: FocusRequester? = null,
    onReturnTargetChanged: ((FocusRequester) -> Unit)? = null,
    onItemClick: (BaseItemDto) -> Unit = {},
    onNavigateToViewAll: (String, String?, String) -> Unit = { _, _, _ -> }
) {
    val genreId = genre.id ?: return // Skip if no genre ID
    var genreShows by remember(genreId) { mutableStateOf(GenreCache.getGenreItems("tv_$genreId")) }
    var isLoading by remember(genreId) { mutableStateOf(GenreCache.RefreshGenreItems("tv_$genreId")) }
    val genreTitle = genre.name ?: stringResource(R.string.tv_shows)

    LaunchedEffect(genreId) {
        val cacheKey = "tv_$genreId"
        if (GenreCache.RefreshGenreItems(cacheKey)) {
            isLoading = true
            try {
                val result = withContext(Dispatchers.IO) {
                    mediaRepository.getItemsByGenre(
                        genreId = genreId,
                        includeItemTypes = "Series",
                        limit = 20
                    )
                }

                result.fold(
                    onSuccess = { items ->
                        val validItems = items.filter {
                            it.id != null && !it.name.isNullOrBlank()
                        }
                        GenreCache.updateGenreItems(cacheKey, validItems)
                        genreShows = validItems
                    },
                    onFailure = {
                        genreShows = emptyList()
                    }
                )
                isLoading = false
            } catch (e: Exception) {
                isLoading = false
            }
        } else {
            genreShows = GenreCache.getGenreItems("tv_$genreId")
            isLoading = false
        }
    }

    val rowEntryFocusRequester = remember { FocusRequester() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = genreTitle,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

        }

        when {
            isLoading -> {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(4) {
                        PosterSkeleton()
                    }
                }
            }
            genreShows.isNotEmpty() -> {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier.fillMaxWidth()
                        .focusRestorer(rowEntryFocusRequester)
                        .focusGroup()
                ) {
                    itemsIndexed(
                        items = genreShows,
                        key = { index, show -> "${show.id ?: "${show.name}_${show.type}"}_$index" },
                        contentType = { _, _ -> "genre_show_card" }
                    ) { _, show ->
                        val cardFocusRequester = remember(show.id, show.name) { FocusRequester() }
                        LibraryItemCard(
                            item = show,
                            cardModifier = entryCardModifier(
                                cardFocusRequester = cardFocusRequester,
                                initialFocusRequester = if (genreShows.firstOrNull()?.id == show.id) initialFocusRequester else null,
                                returnFocusRequester = if (genreShows.firstOrNull()?.id == show.id) returnFocusRequester else null,
                                rowEntryFocusRequester = if (genreShows.firstOrNull()?.id == show.id) rowEntryFocusRequester else null,
                                onReturnTargetChanged = onReturnTargetChanged
                            ),
                            mediaRepository = mediaRepository,
                            disableImageEnhancers = disablePosterEnhancers,
                            onClick = { onItemClick(show) }
                        )
                    }
                    item(key = "view_all", contentType = "view_all_card") {
                        val returnTarget = rememberTvReturnTarget("genre_view_all:$genreId")
                        ViewAllCard(
                            modifier = returnTarget.modifier,
                            onClick = {
                                returnTarget.markSelected()
                                onNavigateToViewAll("TVSHOWS_GENRE", genre.id, genreTitle)
                            }
                        )
                    }
                }
            }
            else -> {
                if (!isLoading && genreShows.isEmpty()) {
                    Text(
                        text = stringResource(R.string.dashboard_no_tv_shows_found),
                        color = Color.Gray.copy(alpha = 0.5f),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}
