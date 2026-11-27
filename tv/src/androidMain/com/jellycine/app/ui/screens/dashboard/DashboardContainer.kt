package com.jellycine.app.ui.screens.dashboard

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import com.jellycine.app.ui.screens.dashboard.favorites.Favorites
import com.jellycine.app.ui.screens.dashboard.home.Dashboard
import com.jellycine.app.ui.screens.dashboard.media.Discover
import com.jellycine.app.ui.screens.dashboard.search.SearchContainer
import com.jellycine.app.ui.screens.dashboard.settings.Settings
import com.jellycine.data.model.BaseItemDto
import com.jellycine.data.network.*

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
    var railHasFocus by remember { mutableStateOf(false) }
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
    val destinations = remember(isNetworkAvailable) {
        if (isNetworkAvailable) onlineDestinations() else offlineDestinations()
    }

    val navigateToDestination: (DashboardDestination) -> Unit = { destination ->
        if (destination.route != currentRoute) {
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (currentRoute == DashboardDestination.Settings.route) {
                    Color.Black
                } else {
                    Color(0xFF0A0A0A)
                }
            )
    ) {
        val railSlotWidth by animateDpAsState(
            targetValue = if (railHasFocus) 130.dp else 48.dp,
            label = "dashboard_rail_slot_width"
        )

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
                        .padding(start = railSlotWidth)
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
                            onAddServer = onAddServer,
                            onAddUser = onAddUser,
                            isTabActive = true,
                            sidebarFocusRequester = dashboardFocus.sidebar,
                            headerFocusRequester = dashboardFocus.homeHeader,
                            headerEndFocusRequester = dashboardFocus.homeHeaderEnd,
                            contentFocusRequester = dashboardFocus.homeContent,
                            onHomeReturnTargetChanged = dashboardFocus::updateHomeReturnFocus
                        )
                    }

                    composable(
                        route = DashboardDestination.Library.route,
                        enterTransition = { dashboardEnterTransition() },
                        exitTransition = { dashboardExitTransition() }
                    ) {
                        Discover(
                            onItemClick = onNavigateToDetail,
                            onWatchedItemClick = onNavigateToMergedDetail,
                            onNavigateToViewAll = { contentType, parentId, title ->
                                onNavigateToViewAll(contentType.name, parentId, title)
                            }
                        )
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
                        Favorites(onItemClick = onNavigateToDetail)
                    }

                    composable(
                        route = DashboardDestination.Settings.route,
                        enterTransition = { dashboardEnterTransition() },
                        exitTransition = { dashboardExitTransition() }
                    ) {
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

            Box(
                modifier = Modifier
                    .width(railSlotWidth)
                    .fillMaxHeight()
            ) {
                TvSidebarRail(
                    destinations = destinations,
                    currentRoute = currentRoute,
                    entryFocusRequester = dashboardFocus.sidebar,
                    onMoveRight = {
                        if (currentRoute == DashboardDestination.Home.route) {
                            val restored = dashboardFocus.requestHomeReturnFocus()
                            if (!restored) {
                                val headerRestored = runCatching {
                                    dashboardFocus.homeHeader.requestFocus()
                                    true
                                }.getOrDefault(false)
                                if (!headerRestored) {
                                    runCatching { dashboardFocus.homeContent.requestFocus() }
                                }
                            }
                            true
                        } else {
                            false
                        }
                    },
                    onDestinationSelected = navigateToDestination,
                    onRailFocusChanged = { railHasFocus = it },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(start = 8.dp, top = 112.dp)
                )
            }
        }
    }
}