package com.jellycine.app.ui.screens.dashboard

import android.app.Application
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import com.jellycine.app.ui.screens.dashboard.favorites.Favorites
import com.jellycine.app.ui.screens.dashboard.home.Dashboard
import com.jellycine.app.ui.screens.dashboard.media.Discover
import com.jellycine.app.ui.screens.dashboard.memory.Memory
import com.jellycine.app.ui.screens.dashboard.search.SearchContainer
import com.jellycine.app.ui.screens.dashboard.settings.Settings
import com.jellycine.data.model.BaseItemDto
import com.jellycine.data.network.*
import com.jellycine.data.repository.*
import com.jellycine.ui.screens.dashboard.home.*
import com.jellycine.ui.screens.auth.*
import com.jellycine.ui.screens.screentime.ScreenTimePeriod
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private fun dashboardEnterTransition(): EnterTransition {
    return fadeIn(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
}

private fun dashboardExitTransition(): ExitTransition {
    return fadeOut(animationSpec = tween(durationMillis = 160, easing = LinearOutSlowInEasing))
}

@Composable
fun DashboardContainer(
    onLogout: () -> Unit = {},
    onNavigateToDetail: (BaseItemDto) -> Unit = {},
    onNavigateToMergedDetail: (BaseItemDto) -> Unit = onNavigateToDetail,
    onNavigateToViewAll: (String, String?, String) -> Unit = { _, _, _ -> },
    onNavigateToGenre: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onNavigateToScreenTime: (ScreenTimePeriod) -> Unit = {},
    onNavigateToPlayer: (String) -> Unit = {},
    onNavigateToPlayerSettings: () -> Unit = {},
    onNavigateToSubtitleSettings: () -> Unit = {},
    onNavigateToInterfaceSettings: () -> Unit = {},
    onNavigateToNetworkSettings: () -> Unit = {},
    onNavigateToCacheSettings: () -> Unit = {},
    onNavigateToAbout: () -> Unit = {},
    onAddServer: () -> Unit = {},
    onAddUser: (serverUrl: String, serverName: String?) -> Unit = { _, _ -> },
    requestedRoute: String? = null,
    onRequestedRouteHandled: () -> Unit = {}
) {
    val navController = rememberNavController()
    val dashboardFocus = rememberTvDashboardFocusState()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: DashboardDestination.Home.route
    val contentFocus = remember { FocusRequester() }
    var showAccountMenu by rememberSaveable { mutableStateOf(false) }
    val serverSwitchDialogsState = rememberServerSwitchDialogsState()
    val returnFocusKey = rememberSaveable { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val networkStatusFlow = remember(appContext) {
        NetworkModule.observeNetworkAvailability(appContext)
    }
    val networkStatus by networkStatusFlow.collectAsStateWithLifecycle(
        initialValue = when {
            NetworkModule.isInternetAvailable(appContext) -> NetworkStatus.Online
            NetworkModule.hasLocalNetworkTransport(appContext) -> NetworkStatus.LocalNetwork
            else -> NetworkStatus.Offline
        }
    )
    val isNetworkAvailable = networkStatus.isAvailable
    val seerrRepository = remember(appContext) { SeerrRepository(appContext) }
    SeerrConnectionRefresh(
        isNetworkAvailable = isNetworkAvailable,
        authRepository = AuthRepositoryProvider.getInstance(appContext),
        seerrRepository = seerrRepository
    )
    val destinations = remember(isNetworkAvailable) {
        if (isNetworkAvailable) onlineDestinations() else offlineDestinations()
    }

    val navigateToDestination: (DashboardDestination) -> Unit = { destination ->
        if (destination == DashboardDestination.Profile) {
            showAccountMenu = true
        } else if (destination.route != currentRoute) {
            navController.navigate(destination.route) {
                popUpTo(navController.graph.startDestinationId) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    LaunchedEffect(requestedRoute, navBackStackEntry) {
        if (requestedRoute != null && navBackStackEntry != null) {
            returnFocusKey.value = null
            destinations.firstOrNull { it.route == requestedRoute }?.let(navigateToDestination)
            onRequestedRouteHandled()
        }
    }

    LaunchedEffect(isNetworkAvailable, currentRoute) {
        val allowedRoutes = destinations.map(DashboardDestination::route).toSet()
        if (!allowedRoutes.contains(currentRoute)) {
            navigateToDestination(DashboardDestination.Home)
        }
    }

    val focusContent: () -> Boolean = {
        if (currentRoute == DashboardDestination.Home.route) {
            dashboardFocus.requestHomeReturnFocus() ||
                runCatching { dashboardFocus.homeHeader.requestFocus(FocusDirection.Enter) }.getOrDefault(false) ||
                runCatching { dashboardFocus.homeContent.requestFocus() }.getOrDefault(false) ||
                runCatching { contentFocus.requestFocus(FocusDirection.Enter) }.getOrDefault(false)
        } else {
            runCatching { contentFocus.requestFocus() }.getOrDefault(false)
        }
    }

    var previousRoute by remember { mutableStateOf(currentRoute) }
    LaunchedEffect(currentRoute) {
        if (currentRoute in setOf(
                DashboardDestination.Home.route,
                DashboardDestination.Settings.route,
                DashboardDestination.Library.route,
                DashboardDestination.Favorites.route,
                DashboardDestination.Memory.route
            ) && previousRoute != currentRoute
        ) {
            navController.visibleEntries.first { entries -> entries.size == 1 }
            var attempts = 0
            while (attempts < 20 && !focusContent()) {
                delay(100)
                attempts++
            }
        }
        previousRoute = currentRoute
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
        ) {
            CompositionLocalProvider(
                LocalTvReturnFocus provides returnFocusKey.takeIf { requestedRoute == null }
            ) {
                NavHost(
                    navController = navController,
                    startDestination = DashboardDestination.Home.route,
                    modifier = Modifier
                        .fillMaxSize()
                        .focusRequester(contentFocus)
                        .focusRestorer()
                        .focusGroup()
                ) {
                    composable(
                        route = DashboardDestination.Home.route,
                        enterTransition = { dashboardEnterTransition() },
                        exitTransition = { dashboardExitTransition() }
                    ) {
                        Dashboard(
                            onLogout = onLogout,
                            onNavigateToDetail = onNavigateToDetail,
                            onNavigateToViewAll = onNavigateToViewAll,
                            onNavigateToPlayer = onNavigateToPlayer,
                            onServerClick = serverSwitchDialogsState::openServers,
                            isTabActive = true,
                            sidebarFocusRequester = dashboardFocus.sidebar,
                            headerFocusRequester = dashboardFocus.homeHeader,
                            contentFocusRequester = dashboardFocus.homeContent,
                            onHomeReturnTargetChanged = dashboardFocus::updateHomeReturnFocus
                        )
                    }

                    composable(
                        route = DashboardDestination.Library.route,
                        enterTransition = { dashboardEnterTransition() },
                        exitTransition = { dashboardExitTransition() }
                    ) {
                        Box(modifier = Modifier.padding(start = TvNavInset)) {
                            Discover(
                                onItemClick = onNavigateToDetail,
                                onWatchedItemClick = onNavigateToMergedDetail,
                                onNavigateToViewAll = { contentType, parentId, title ->
                                    onNavigateToViewAll(contentType.name, parentId, title)
                                }
                            )
                        }
                    }

                    composable(
                        route = DashboardDestination.Search.route,
                        enterTransition = { dashboardEnterTransition() },
                        exitTransition = { dashboardExitTransition() }
                    ) {
                        SearchContainer(
                            onNavigateToDetail = onNavigateToMergedDetail,
                            onCancel = { navigateToDestination(DashboardDestination.Home) }
                        )
                    }

                    composable(
                        route = DashboardDestination.Favorites.route,
                        enterTransition = { dashboardEnterTransition() },
                        exitTransition = { dashboardExitTransition() }
                    ) {
                        Box(modifier = Modifier.padding(start = TvNavInset)) {
                            Favorites(onItemClick = onNavigateToDetail)
                        }
                    }

                    composable(
                        route = DashboardDestination.Memory.route,
                        enterTransition = { dashboardEnterTransition() },
                        exitTransition = { dashboardExitTransition() }
                    ) {
                        Box(modifier = Modifier.padding(start = TvNavInset)) {
                            Memory(
                                onItemClick = onNavigateToDetail,
                                onOpenScreenTime = onNavigateToScreenTime,
                                onOpenGenre = onNavigateToGenre
                            )
                        }
                    }

                    composable(
                        route = DashboardDestination.Settings.route,
                        enterTransition = { dashboardEnterTransition() },
                        exitTransition = { dashboardExitTransition() }
                    ) {
                        Box(modifier = Modifier.padding(start = TvNavInset)) {
                            Settings(
                                onLogout = onLogout,
                                onNavigateToPlayerSettings = onNavigateToPlayerSettings,
                                onNavigateToSubtitleSettings = onNavigateToSubtitleSettings,
                                onNavigateToInterfaceSettings = onNavigateToInterfaceSettings,
                                onNavigateToNetworkSettings = onNavigateToNetworkSettings,
                                onNavigateToCacheSettings = onNavigateToCacheSettings,
                                onNavigateToAbout = onNavigateToAbout,
                                onAddServer = onAddServer,
                                onAddUser = onAddUser
                            )
                        }
                    }
                }
            }

            TvSidebarRail(
                destinations = destinations,
                currentRoute = currentRoute,
                entryFocusRequester = dashboardFocus.sidebar,
                onMoveRight = { focusContent() },
                onDestinationSelected = navigateToDestination,
                modifier = Modifier.align(Alignment.CenterStart)
            )
        }
    }

    TvAccountMenu(
        visible = showAccountMenu,
        serverSwitchDialogsState = serverSwitchDialogsState,
        onDismiss = { showAccountMenu = false },
        onLogout = onLogout,
        onAddServer = onAddServer,
        onAddUser = onAddUser
    )
}

@Composable
private fun TvAccountMenu(
    visible: Boolean,
    serverSwitchDialogsState: ServerSwitchDialogsState,
    onDismiss: () -> Unit,
    onLogout: () -> Unit,
    onAddServer: () -> Unit,
    onAddUser: (serverUrl: String, serverName: String?) -> Unit
) {
    val context = LocalContext.current
    val authRepository = remember { AuthRepositoryProvider.getInstance(context) }
    val mediaRepository = remember { MediaRepositoryProvider.getInstance(context) }
    val scope = rememberCoroutineScope()
    val serverSwitchViewModel: ServerSwitchViewModel = viewModel {
        ServerSwitchViewModel(context.applicationContext as Application)
    }
    val serverSwitchUiState by serverSwitchViewModel.uiState.collectAsStateWithLifecycle()
    val sessionSnapshot by authRepository.observeActiveSession().collectAsState(
        initial = authRepository.getActiveSessionSnapshot()
    )

    if (visible) {
        val persistedSnapshot = remember { mediaRepository.getPersistedHomeSnapshot() }
        val username = sessionSnapshot.username ?: persistedSnapshot?.username
        val serverName = sessionSnapshot.serverName ?: persistedSnapshot?.serverName
        val serverUrl = sessionSnapshot.serverUrl ?: persistedSnapshot?.serverUrl
        val usersForCurrentServer = sessionSnapshot.savedServers
            .filter { savedServer ->
                serverUrl != null && sameServerUrl(savedServer.serverUrl, serverUrl)
            }
            .sortedWith(
                compareByDescending<SavedServer> {
                    it.id == sessionSnapshot.activeServerId
                }.thenBy { it.username.lowercase() }
            )

        AccountOverview(
            userName = username,
            serverName = serverName,
            profileImageUrl = sessionSnapshot.profileImageUrl(persistedSnapshot),
            serverTypeRaw = sessionSnapshot.serverType,
            canChangeUser = usersForCurrentServer.isNotEmpty(),
            onDismiss = onDismiss,
            onChangeUser = {
                onDismiss()
                serverSwitchDialogsState.openUsers(serverName, usersForCurrentServer)
            },
            onLogout = {
                onDismiss()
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
