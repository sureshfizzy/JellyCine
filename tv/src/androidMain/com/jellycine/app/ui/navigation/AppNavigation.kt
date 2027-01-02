package com.jellycine.app.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.*
import androidx.compose.animation.core.*
import androidx.compose.animation.*
import androidx.navigation.*
import com.jellycine.app.ui.screens.dashboard.DashboardContainer
import com.jellycine.app.ui.screens.auth.AuthScreen
import com.jellycine.app.ui.screens.detail.*
import com.jellycine.app.ui.screens.dashboard.settings.*
import com.jellycine.app.ui.screens.player.PlayerScreen
import com.jellycine.app.ui.screens.dashboard.screentime.ScreenTime
import com.jellycine.ui.screens.screentime.ScreenTimePeriod
import com.jellycine.auth.AuthStateManager
import com.jellycine.ui.screens.auth.*
import com.jellycine.data.model.ContentType
import androidx.media3.common.util.UnstableApi

// Pure Animation helpers - no sliding, only fade with content transforms
private fun textTransition(duration: Int = 400): EnterTransition {
    return fadeIn(animationSpec = tween(duration, easing = FastOutSlowInEasing))
}

private fun textExitTransition(duration: Int = 300): ExitTransition {
    return fadeOut(animationSpec = tween(duration, easing = LinearOutSlowInEasing))
}

private const val DASHBOARD_ROUTE_KEY = "dashboard_route"

private fun NavGraphBuilder.settingsScreen(
    route: String,
    content: @Composable () -> Unit
) {
    composable(
        route,
        enterTransition = { textTransition(450) },
        exitTransition = { textExitTransition(350) }
    ) {
        content()
    }
}

@UnstableApi
@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val context = LocalContext.current
    val authStateManager = remember { AuthStateManager.getInstance(context) }

    var startDestination by remember { mutableStateOf<String?>(null) }
    
    LaunchedEffect(Unit) {
        val isAuthenticated = authStateManager.checkAuthenticationState()
        startDestination = when {
            !isAuthenticated -> "auth"
            shouldAskWhoWatching(context) -> "who"
            else -> "dashboard"
        }
    }

    if (startDestination == null) return

    NavHost(
        navController = navController,
        startDestination = startDestination!!,
        modifier = Modifier.fillMaxSize()
    ) {
            composable(
                "who",
                exitTransition = { textExitTransition(300) }
            ) {
                LaunchUserPicker(tvLayout = true) { route, closePicker ->
                    navController.navigate(route) {
                        if (closePicker) popUpTo("who") { inclusive = true }
                    }
                }
            }

            composable(
                "splash",
                enterTransition = { textTransition(500) },
                exitTransition = {
                    if (targetState.destination.route == "server_connection") {
                        ExitTransition.None
                    } else {
                        textExitTransition(400)
                    }
                }
            ) {
                AuthScreen(
                    preferSavedServers = true,
                    onAddServer = {
                        navController.navigate("server_connection") {
                            popUpTo("splash") { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onAuthSuccess = {
                        navController.navigate("dashboard") {
                            popUpTo("splash") { inclusive = true }
                        }
                    }
                )
            }

            composable(
                "auth",
                enterTransition = {
                    if (initialState.destination.route == "dashboard") {
                        EnterTransition.None
                    } else {
                        textTransition(500)
                    }
                },
                exitTransition = {
                    if (targetState.destination.route == "server_connection") {
                        ExitTransition.None
                    } else {
                        textExitTransition(400)
                    }
                }
            ) {
                AuthScreen(
                    preferSavedServers = true,
                    onAddServer = {
                        navController.navigate("server_connection") {
                            popUpTo("auth") { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onAuthSuccess = {
                        navController.navigate("dashboard") {
                            popUpTo("auth") { inclusive = true }
                        }
                    }
                )
            }

            composable(
                "server_connection",
                enterTransition = {
                    if (
                        initialState.destination.route == "auth" ||
                        initialState.destination.route == "splash"
                    ) {
                        EnterTransition.None
                    } else {
                        textTransition(500)
                    }
                },
                exitTransition = { textExitTransition(400) }
            ) {
                AuthScreen(
                    onAuthSuccess = {
                        navController.navigate("dashboard") {
                            popUpTo("server_connection") { inclusive = true }
                        }
                    }
                )
            }

            composable(
                "add_user?serverUrl={serverUrl}&serverName={serverName}",
                arguments = listOf(
                    navArgument("serverUrl") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("serverName") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                ),
                enterTransition = { textTransition(500) },
                exitTransition = { textExitTransition(400) }
            ) { backStackEntry ->
                val encodedServerUrl = backStackEntry.arguments?.getString("serverUrl").orEmpty()
                val serverUrl = runCatching {
                    java.net.URLDecoder.decode(encodedServerUrl, "UTF-8")
                }.getOrDefault(encodedServerUrl)
                val encodedServerName = backStackEntry.arguments?.getString("serverName")
                val serverName = encodedServerName?.let { encodedName ->
                    runCatching { java.net.URLDecoder.decode(encodedName, "UTF-8") }
                        .getOrDefault(encodedName)
                }?.takeIf { it.isNotBlank() }

                AuthScreen(
                    serverUrl = serverUrl.takeIf { it.isNotBlank() },
                    serverName = serverName,
                    startAtLogin = serverUrl.isNotBlank(),
                    onAuthSuccess = {
                        val popped = navController.popBackStack()
                        if (!popped) {
                            navController.navigate("dashboard") {
                                launchSingleTop = true
                            }
                        }
                    }
                )
            }

            composable(
                "dashboard",
                enterTransition = { textTransition(400) },
                exitTransition = {
                    if (targetState.destination.route == "auth") {
                        ExitTransition.None
                    } else {
                        textExitTransition(300)
                    }
                }
            ) { dashboardEntry ->
                val requestedRoute by dashboardEntry.savedStateHandle
                    .getStateFlow<String?>(DASHBOARD_ROUTE_KEY, null)
                    .collectAsState()

                DashboardContainer(
                    requestedRoute = requestedRoute,
                    onRequestedRouteHandled = {
                        dashboardEntry.savedStateHandle[DASHBOARD_ROUTE_KEY] = null
                    },
                    onLogout = {
                        navController.navigate("auth") {
                            popUpTo("dashboard") { inclusive = true }
                        }
                    },
                    onNavigateToPlayerSettings = {
                        navController.navigate("player_settings")
                    },
                    onNavigateToSubtitleSettings = {
                        navController.navigate("subtitle_settings")
                    },
                    onNavigateToInterfaceSettings = {
                        navController.navigate("interface_settings")
                    },
                    onNavigateToNetworkSettings = {
                        navController.navigate("network_settings")
                    },
                    onNavigateToCacheSettings = {
                        navController.navigate("cache_settings")
                    },
                    onNavigateToAbout = {
                        navController.navigate("about")
                    },
                    onAddServer = {
                        navController.navigate("server_connection") {
                            launchSingleTop = true
                        }
                    },
                    onAddUser = { serverUrl, serverName ->
                        val encodedServerUrl = java.net.URLEncoder.encode(serverUrl, "UTF-8")
                        val encodedServerName = java.net.URLEncoder.encode(serverName.orEmpty(), "UTF-8")
                        navController.navigate(
                            "add_user?serverUrl=$encodedServerUrl&serverName=$encodedServerName"
                        ) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToDetail = { item ->
                        item.id?.let { itemId ->
                            navController.navigate("detail/$itemId?mergeVersions=true")
                        }
                    },
                    onNavigateToMergedDetail = { item ->
                        item.id?.let { itemId ->
                            navController.navigate("detail/$itemId?mergeVersions=true")
                        }
                    },
                    onNavigateToViewAll = { contentType, parentId, title ->
                        val encodedTitle = java.net.URLEncoder.encode(title, "UTF-8")
                        val route = when {
                            parentId != null -> {
                                "viewall/$contentType?parentId=$parentId&title=$encodedTitle"
                            }
                            else -> {
                                "viewall/$contentType?title=$encodedTitle"
                            }
                        }
                        navController.navigate(route)
                    },
                    onNavigateToGenre = { contentType, parentId, title, genre ->
                        val encodedTitle = java.net.URLEncoder.encode(title, "UTF-8")
                        val encodedGenre = android.net.Uri.encode(genre)
                        navController.navigate(
                            "viewall/$contentType?parentId=$parentId&title=$encodedTitle&genre=$encodedGenre"
                        )
                    },
                    onNavigateToScreenTime = { period ->
                        navController.navigate("screen_time/${period.name}")
                    },
                    onNavigateToPlayer = { itemId ->
                        navController.navigate("player/$itemId")
                    }
                )
            }

            composable(
                "player/{itemId}",
                arguments = listOf(navArgument("itemId") { type = NavType.StringType }),
                enterTransition = { textTransition(500) },
                exitTransition = { textExitTransition(400) }
            ) { backStackEntry ->
                val itemId = backStackEntry.arguments?.getString("itemId")

                if (!itemId.isNullOrBlank()) {
                    PlayerScreen(
                        mediaId = itemId,
                        onBackPressed = { navController.popBackStack() }
                    )
                } else {
                    LaunchedEffect(Unit) {
                        navController.popBackStack()
                    }
                }
            }

            composable(
                "detail/{itemId}?mergeVersions={mergeVersions}",
                arguments = listOf(
                    navArgument("itemId") { type = NavType.StringType },
                    navArgument("mergeVersions") {
                        type = NavType.BoolType
                        defaultValue = false
                    }
                ),
                enterTransition = { textTransition(500) },
                exitTransition = { textExitTransition(400) }
            ) { backStackEntry ->
                val itemId = backStackEntry.arguments?.getString("itemId")
                val forceMergeVersions = backStackEntry.arguments?.getBoolean("mergeVersions") ?: false

                if (itemId != null) {
                    DetailScreenContainer(
                        itemId = itemId,
                        forceMergeVersions = forceMergeVersions,
                        onNavigateToDetail = { selectedItemId ->
                            if (selectedItemId != itemId) {
                                navController.navigate("detail/$selectedItemId?mergeVersions=true")
                            }
                        },
                        onNavigateToPerson = { personId ->
                            if (personId != itemId) {
                                navController.navigate("person/$personId")
                            }
                        },
                        onBackPressed = {
                            navController.popBackStack()
                        }
                    )
                } else {
                    LaunchedEffect(Unit) {
                        navController.popBackStack()
                    }
                }
            }

            composable(
                "episode/{episodeId}",
                arguments = listOf(navArgument("episodeId") { type = NavType.StringType }),
                enterTransition = { textTransition(500) },
                exitTransition = { textExitTransition(400) }
            ) { backStackEntry ->
                val episodeId = backStackEntry.arguments?.getString("episodeId")

                if (episodeId != null) {
                    DetailScreenContainer(
                        itemId = episodeId,
                        onNavigateToDetail = { selectedItemId ->
                            if (selectedItemId != episodeId) {
                                navController.navigate("detail/$selectedItemId?mergeVersions=true")
                            }
                        },
                        onNavigateToPerson = { personId ->
                            if (personId != episodeId) {
                                navController.navigate("person/$personId")
                            }
                        },
                        onBackPressed = {
                            navController.popBackStack()
                        }
                    )
                } else {
                    LaunchedEffect(Unit) {
                        navController.popBackStack()
                    }
                }
            }

            composable(
                "person/{personId}",
                arguments = listOf(navArgument("personId") { type = NavType.StringType }),
                enterTransition = { textTransition(500) },
                exitTransition = { textExitTransition(400) }
            ) { backStackEntry ->
                val personId = backStackEntry.arguments?.getString("personId")

                if (personId != null) {
                    PersonScreenContainer(
                        personId = personId,
                        onBackPressed = {
                            navController.popBackStack()
                        },
                        onItemClick = { selectedItemId ->
                            navController.navigate("detail/$selectedItemId?mergeVersions=true")
                        }
                    )
                } else {
                    LaunchedEffect(Unit) {
                        navController.popBackStack()
                    }
                }
            }

            composable(
                "viewall/{contentType}?parentId={parentId}&title={title}&genre={genre}",
                arguments = listOf(
                    navArgument("contentType") { type = NavType.StringType },
                    navArgument("parentId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("title") {
                        type = NavType.StringType
                        defaultValue = "View All"
                    },
                    navArgument("genre") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                ),
                enterTransition = { textTransition(450) },
                exitTransition = { textExitTransition(350) }
            ) { backStackEntry ->
                val contentTypeString = backStackEntry.arguments?.getString("contentType") ?: "ALL"
                val parentId = backStackEntry.arguments?.getString("parentId")
                val title = backStackEntry.arguments?.getString("title")?.let {
                    java.net.URLDecoder.decode(it, "UTF-8")
                } ?: "View All"

                val contentType = ContentType.entries
                    .firstOrNull { it.name.equals(contentTypeString, ignoreCase = true) }
                    ?: ContentType.ALL

                com.jellycine.app.ui.screens.dashboard.media.ViewAllScreen(
                    contentType = contentType,
                    parentId = parentId,
                    title = title,
                    initialGenre = backStackEntry.arguments?.getString("genre"),
                    onNavigateToViewAll = { rowType, rowId, rowTitle ->
                        val encodedTitle = java.net.URLEncoder.encode(rowTitle, "UTF-8")
                        navController.navigate("viewall/$rowType?parentId=${rowId.orEmpty()}&title=$encodedTitle")
                    },
                    onDestinationSelected = { destination ->
                        navController.getBackStackEntry("dashboard")
                            .savedStateHandle[DASHBOARD_ROUTE_KEY] = destination.route
                        navController.popBackStack("dashboard", inclusive = false)
                    },
                    onItemClick = { item ->
                        item.id?.let { itemId ->
                            val mergeVersions = parentId == com.jellycine.ui.screens.dashboard.media.WATCHED_VIEW_ALL_PARENT_ID
                            navController.navigate("detail/$itemId${if (mergeVersions) "?mergeVersions=true" else ""}")
                        }
                    }
                )
            }

            composable(
                "screen_time/{period}",
                arguments = listOf(navArgument("period") { type = NavType.StringType }),
                enterTransition = { textTransition(450) },
                exitTransition = { textExitTransition(350) }
            ) { backStackEntry ->
                val period = ScreenTimePeriod.entries
                    .firstOrNull { it.name == backStackEntry.arguments?.getString("period") }
                    ?: ScreenTimePeriod.WEEK

                ScreenTime(
                    initialPeriod = period,
                    onItemClick = { itemId ->
                        navController.navigate("detail/$itemId?mergeVersions=true")
                    },
                    onDestinationSelected = { destination ->
                        navController.getBackStackEntry("dashboard")
                            .savedStateHandle[DASHBOARD_ROUTE_KEY] = destination.route
                        navController.popBackStack("dashboard", inclusive = false)
                    }
                )
            }

            settingsScreen("player_settings") {
                PlayerSettingsScreen()
            }

            settingsScreen("subtitle_settings") {
                SubtitleSettingsScreen()
            }

            settingsScreen("interface_settings") {
                InterfaceSettingsScreen()
            }

            settingsScreen("network_settings") {
                NetworkSettingsScreen()
            }

            settingsScreen("cache_settings") {
                CacheSettingsScreen()
            }

            settingsScreen("about") {
                AboutScreen()
            }
        }
}