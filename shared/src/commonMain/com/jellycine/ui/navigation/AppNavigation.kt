package com.jellycine.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jellycine.data.model.*
import com.jellycine.data.network.DiscoveredServer
import com.jellycine.data.preferences.NetworkSettingsStore
import com.jellycine.data.repository.*
import com.jellycine.player.preferences.PlayerPreferences
import com.jellycine.preferences.Preferences
import com.jellycine.ui.screens.auth.AuthScreen
import com.jellycine.ui.screens.dashboard.*
import com.jellycine.ui.screens.dashboard.home.HomeScreen
import com.jellycine.ui.screens.dashboard.media.*
import com.jellycine.ui.screens.dashboard.memory.MemoryScreen
import com.jellycine.ui.screens.dashboard.search.*
import com.jellycine.ui.screens.dashboard.settings.*
import com.jellycine.ui.screens.detail.*
import com.jellycine.ui.screens.screentime.*
import com.jellycine.ui.theme.JellyCineTheme
import kotlinx.coroutines.flow.Flow

@Composable
fun AppNavigation(
    authRepository: AuthRepository,
    mediaRepository: MediaRepository,
    awardsRepository: AwardsRepository? = null,
    preferences: Preferences? = null,
    playerPreferences: PlayerPreferences? = null,
    networkSettings: NetworkSettingsStore? = null,
    seerrRepository: SeerrRepository? = null,
    serverDiscovery: (() -> Flow<DiscoveredServer>)? = null,
    appVersion: String = "",
    detailPlatform: DetailPlatform = remember { DefaultDetailPlatform() },
    onOpenLanguageSettings: () -> Unit = {}
) {
    val isAuthenticated by authRepository.isAuthenticated.collectAsState(initial = null)

    JellyCineTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            AppContent(
                isAuthenticated = isAuthenticated,
                authRepository = authRepository,
                mediaRepository = mediaRepository,
                awardsRepository = awardsRepository,
                preferences = preferences,
                playerPreferences = playerPreferences,
                networkSettings = networkSettings,
                seerrRepository = seerrRepository,
                serverDiscovery = serverDiscovery,
                appVersion = appVersion,
                detailPlatform = detailPlatform,
                onOpenLanguageSettings = onOpenLanguageSettings
            )
        }
    }
}

@Composable
private fun AppContent(
    isAuthenticated: Boolean?,
    authRepository: AuthRepository,
    mediaRepository: MediaRepository,
    awardsRepository: AwardsRepository?,
    preferences: Preferences?,
    playerPreferences: PlayerPreferences?,
    networkSettings: NetworkSettingsStore?,
    seerrRepository: SeerrRepository?,
    serverDiscovery: (() -> Flow<DiscoveredServer>)?,
    appVersion: String,
    detailPlatform: DetailPlatform,
    onOpenLanguageSettings: () -> Unit
) {
    when (isAuthenticated) {
        null -> Box(Modifier.fillMaxSize().background(Color.Black))
        false -> AuthScreen(
            authRepository = authRepository,
            serverDiscovery = serverDiscovery,
            onOpenLanguageSettings = onOpenLanguageSettings,
            onAuthSuccess = {}
        )
        true -> Dashboard(
            mediaRepository = mediaRepository,
            authRepository = authRepository,
            awardsRepository = awardsRepository,
            preferences = preferences,
            playerPreferences = playerPreferences,
            networkSettings = networkSettings,
            seerrRepository = seerrRepository,
            appVersion = appVersion,
            detailPlatform = detailPlatform,
            onOpenLanguageSettings = onOpenLanguageSettings
        )
    }
}

private sealed interface DetailRoute {
    data class Detail(val itemId: String) : DetailRoute
    data class Person(val personId: String) : DetailRoute
}

private data class ViewAllRoute(
    val contentType: ContentType,
    val parentId: String?,
    val title: String,
    val genre: String? = null
)

private enum class SettingsPage { ABOUT, INTERFACE, HOME_LAYOUT, LIBRARY_LAYOUT, CACHE, CONNECTIONS, PLAYER, SUBTITLES, SCREEN_TIME, CLIPS }

@Composable
private fun Dashboard(
    mediaRepository: MediaRepository,
    authRepository: AuthRepository,
    awardsRepository: AwardsRepository?,
    preferences: Preferences?,
    playerPreferences: PlayerPreferences?,
    networkSettings: NetworkSettingsStore?,
    seerrRepository: SeerrRepository?,
    appVersion: String,
    detailPlatform: DetailPlatform,
    onOpenLanguageSettings: () -> Unit
) {
    val disablePosterEnhancers = com.jellycine.util.image.rememberDisablePosterEnhancers(preferences, authRepository)
    var detailStack by remember { mutableStateOf<List<DetailRoute>>(emptyList()) }
    val openDetail: (BaseItemDto) -> Unit = { item ->
        item.id?.takeIf { it.isNotBlank() }?.let { itemId ->
            detailStack = detailStack + DetailRoute.Detail(itemId)
        }
    }
    var viewAllStack by remember { mutableStateOf<List<ViewAllRoute>>(emptyList()) }
    val openViewAll: (ContentType, String?, String) -> Unit = { contentType, parentId, title ->
        viewAllStack = viewAllStack + ViewAllRoute(contentType, parentId, title)
    }
    val openGenre: (String, String, String, String) -> Unit = { type, parentId, title, genre ->
        viewAllStack = viewAllStack + ViewAllRoute(ContentType.valueOf(type), parentId, title, genre)
    }
    var settingsPage by remember { mutableStateOf<SettingsPage?>(null) }
    var screenTimePeriod by remember { mutableStateOf(ScreenTimePeriod.WEEK) }
    val settingsViewModel: SettingsViewModel? = if (preferences != null && networkSettings != null) {
        viewModel {
            SettingsViewModel(
                authRepository,
                mediaRepository,
                preferences,
                networkSettings,
                seerr = seerrRepository?.let(::RepositorySettingsSeerrSource)
            )
        }
    } else {
        null
    }
    val playerSettingsViewModel: PlayerSettingsViewModel? = playerPreferences?.let { prefs ->
        viewModel { PlayerSettingsViewModel(prefs, mediaRepository) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        DashboardShell(isNetworkAvailable = true) { route ->
            if (route == DashboardDestination.Home.route) {
                HomeScreen(
                    mediaRepository = mediaRepository,
                    authRepository = authRepository,
                    preferences = preferences,
                    listState = homeScrollState,
                    onItemClick = openDetail,
                    onNavigateToViewAll = openViewAll
                )
            } else if (route == DashboardDestination.MyMedia.route) {
                Discover(
                    mediaRepository = mediaRepository,
                    authRepository = authRepository,
                    disablePosterEnhancers = disablePosterEnhancers,
                    awardsRepository = awardsRepository,
                    onItemClick = openDetail,
                    onNavigateToViewAll = openViewAll
                )
            } else if (route == DashboardDestination.Favorites.route) {
                MemoryScreen(
                    mediaRepository = mediaRepository,
                    authRepository = authRepository,
                    onOpenScreenTime = { period ->
                        screenTimePeriod = period
                        settingsPage = SettingsPage.SCREEN_TIME
                    },
                    onOpenGenre = openGenre,
                    onItemClick = openDetail
                )
            } else if (route == DashboardDestination.Search.route) {
                SearchContainer(
                    mediaRepository = mediaRepository,
                    authRepository = authRepository,
                    disablePosterEnhancers = disablePosterEnhancers,
                    seerr = seerrRepository?.let(::SeerSearch),
                    onNavigateToDetail = openDetail,
                    onCancel = { navigateTo(DashboardDestination.Home) }
                )
            } else if (route == DashboardDestination.Settings.route && settingsViewModel != null) {
                Settings(
                    viewModel = settingsViewModel,
                    onOpenLanguageSettings = onOpenLanguageSettings,
                    onNavigateToAbout = { settingsPage = SettingsPage.ABOUT },
                    onNavigateToPlayerSettings = playerPreferences?.let { { settingsPage = SettingsPage.PLAYER } },
                    onNavigateToInterfaceSettings = { settingsPage = SettingsPage.INTERFACE },
                    onNavigateToCacheSettings = { settingsPage = SettingsPage.CACHE },
                    onNavigateToConnections = { settingsPage = SettingsPage.CONNECTIONS }
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                ) {
                    Text(
                        text = route,
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
        }

        val viewAllRoute = viewAllStack.lastOrNull()
        if (viewAllRoute != null) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color.Black
            ) {
                key(viewAllRoute) {
                    ViewAllScreen(
                        mediaRepository = mediaRepository,
                        authRepository = authRepository,
                        awardsRepository = awardsRepository,
                        disablePosterEnhancers = disablePosterEnhancers,
                        contentType = viewAllRoute.contentType,
                        parentId = viewAllRoute.parentId,
                        title = viewAllRoute.title,
                        initialGenre = viewAllRoute.genre,
                        onBackPressed = { viewAllStack = viewAllStack.dropLast(1) },
                        onItemClick = openDetail,
                        hideWatched = preferences?.isHideWatchedEnabled() == true,
                        libraryLayout = preferences?.getLibraryLayout() ?: Preferences.LIBRARY_LAYOUT_TABS,
                        carouselHeight = preferences?.getLibraryCarousel() ?: Preferences.FEATURE_CAROUSEL_HEIGHT_LARGE,
                        onNavigateToViewAll = { type, parentId, title ->
                            openViewAll(ContentType.valueOf(type), parentId, title)
                        }
                    )
                }
            }
        }

        val detailRoute = detailStack.lastOrNull()
        if (detailRoute != null && preferences != null) {
            val closeDetail = { detailStack = detailStack.dropLast(1) }
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color.Black
            ) {
                key(detailRoute) {
                    when (detailRoute) {
                        is DetailRoute.Detail -> DetailScreenContainer(
                            itemId = detailRoute.itemId,
                            mediaRepository = mediaRepository,
                            authRepository = authRepository,
                            preferences = preferences,
                            platform = detailPlatform,
                            forceMergeVersions = true,
                            onBackPressed = closeDetail,
                            onNavigateToDetail = { itemId ->
                                detailStack = detailStack + DetailRoute.Detail(itemId)
                            },
                            onNavigateToPerson = { personId ->
                                detailStack = detailStack + DetailRoute.Person(personId)
                            }
                        )

                        is DetailRoute.Person -> PersonScreenContainer(
                            personId = detailRoute.personId,
                            mediaRepository = mediaRepository,
                            authRepository = authRepository,
                            platform = detailPlatform,
                            onBackPressed = closeDetail,
                            onItemClick = { itemId ->
                                detailStack = detailStack + DetailRoute.Detail(itemId)
                            }
                        )
                    }
                }
            }
        }

        val page = settingsPage
        if (page != null && preferences != null && settingsViewModel != null) {
            val closePage = { settingsPage = null }
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color.Black
            ) {
                when (page) {
                    SettingsPage.ABOUT -> AboutScreen(
                        versionName = appVersion,
                        onBackPressed = closePage
                    )
                    SettingsPage.INTERFACE -> InterfaceSettingsScreen(
                        preferences = preferences,
                        authRepository = authRepository,
                        onNavigateToHomeLayout = { settingsPage = SettingsPage.HOME_LAYOUT },
                        onNavigateToLibraryLayout = { settingsPage = SettingsPage.LIBRARY_LAYOUT },
                        onBackPressed = closePage
                    )
                    SettingsPage.LIBRARY_LAYOUT -> LibraryLayoutSettingsScreen(
                        preferences = preferences,
                        onBackPressed = { settingsPage = SettingsPage.INTERFACE }
                    )
                    SettingsPage.HOME_LAYOUT -> HomeLayoutSettingsScreen(
                        preferences = preferences,
                        onBackPressed = { settingsPage = SettingsPage.INTERFACE }
                    )
                    SettingsPage.CACHE -> CacheSettingsScreen(
                        viewModel = settingsViewModel,
                        onBackPressed = closePage
                    )
                    SettingsPage.PLAYER -> if (playerSettingsViewModel != null) {
                        PlayerSettingsScreen(
                            viewModel = playerSettingsViewModel,
                            showPlaybackEngineSettings = false,
                            showAsyncMediaCodec = false,
                            hardwareDecodingOptions = IosHardwareDecodingOptions,
                            audioOutputOptions = IosAudioOutputOptions,
                            onBackPressed = closePage,
                            onNavigateToSubtitleSettings = { settingsPage = SettingsPage.SUBTITLES }
                        )
                    }
                    SettingsPage.SUBTITLES -> if (playerPreferences != null) {
                        SubtitleSettingsScreen(
                            playerPreferences = playerPreferences,
                            onBackPressed = { settingsPage = SettingsPage.PLAYER }
                        )
                    }
                    SettingsPage.SCREEN_TIME -> {
                        val screenTimeViewModel = viewModel { ScreenTimeViewModel(mediaRepository) }
                        LaunchedEffect(Unit) { screenTimeViewModel.loadScreenTime(screenTimePeriod) }
                        ScreenTimeScreen(
                            viewModel = screenTimeViewModel,
                            mediaRepository = mediaRepository,
                            authRepository = authRepository,
                            onBack = closePage,
                            onItemClick = { itemId ->
                                closePage()
                                openDetail(BaseItemDto(id = itemId))
                            }
                        )
                    }
                    SettingsPage.CLIPS -> ClipsSettingsScreen(
                        preferences = preferences,
                        onBackPressed = closePage
                    )
                    SettingsPage.CONNECTIONS -> ConnectionsSettingsScreen(
                        viewModel = settingsViewModel,
                        onBackPressed = closePage,
                        onNavigateToRequestedItem = { item ->
                            closePage()
                            openDetail(item)
                        }
                    )
                }
            }
        }
    }
}
