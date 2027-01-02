package com.jellycine.app.ui.navigation

import com.jellycine.data.model.*
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.*
import androidx.compose.animation.core.*
import androidx.compose.animation.*
import androidx.navigation.*
import com.jellycine.app.ui.screens.dashboard.*
import com.jellycine.app.ui.screens.auth.AuthScreen
import com.jellycine.app.ui.screens.detail.*
import com.jellycine.app.ui.screens.dashboard.settings.*
import com.jellycine.app.ui.screens.admin.ServerInfoScreen
import com.jellycine.app.ui.screens.player.PlayerScreen
import com.jellycine.data.repository.*
import com.jellycine.ui.screens.screentime.*
import com.jellycine.app.player.mpv.MpvWarmPool
import com.jellycine.auth.AuthStateManager
import com.jellycine.ui.screens.auth.*
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.delay

// Pure Animation helpers - no sliding, only fade with content transforms
private fun textTransition(duration: Int = 400): EnterTransition {
    return fadeIn(animationSpec = tween(duration, easing = FastOutSlowInEasing))
}

private fun textExitTransition(duration: Int = 300): ExitTransition {
    return fadeOut(animationSpec = tween(duration, easing = LinearOutSlowInEasing))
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
                LaunchUserPicker(tvLayout = false) { route, closePicker ->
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
            ) {
                LaunchedEffect(Unit) {
                    delay(750L)
                    MpvWarmPool.warmIfPreferred(context.applicationContext)
                }

                DashboardContainer(
                    onLogout = {
                        navController.navigate("auth") {
                            popUpTo("dashboard") { inclusive = true }
                        }
                    },
                    onNavigateToPlayerSettings = {
                        navController.navigate("player_settings")
                    },
                    onNavigateToInterfaceSettings = {
                        navController.navigate("interface_settings")
                    },
                    onNavigateToClipsSettings = {
                        navController.navigate("clips_settings")
                    },
                    onNavigateToConnections = {
                        navController.navigate("connections_settings")
                    },
                    onNavigateToDownloads = {
                        navController.navigate("downloads")
                    },
                    onNavigateToCacheSettings = {
                        navController.navigate("cache_settings")
                    },
                    onNavigateToAbout = {
                        navController.navigate("about")
                    },
                    onNavigateToServerInfo = {
                        navController.navigate("server_info")
                    },
                    onNavigateToScreenTime = {
                        navController.navigate("screen_time")
                    },
                    onNavigateToGenre = { contentType, parentId, title, genre ->
                        val encodedTitle = java.net.URLEncoder.encode(title, "UTF-8")
                        val encodedGenre = java.net.URLEncoder.encode(genre, "UTF-8")
                        navController.navigate("viewall/$contentType?parentId=$parentId&title=$encodedTitle&genre=$encodedGenre")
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
                    onNavigateToViewAll = navController::navigateToViewAll,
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
                "viewall/{contentType}?parentId={parentId}&title={title}&genreId={genreId}&genre={genre}",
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
                    navArgument("genreId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("genre") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                ),
                enterTransition = { textTransition(500) },
                exitTransition = { textExitTransition(400) }
            ) { backStackEntry ->
                val contentTypeString = backStackEntry.arguments?.getString("contentType") ?: "ALL"
                val parentId = backStackEntry.arguments?.getString("parentId")
                val genreId = backStackEntry.arguments?.getString("genreId")
                val initialGenre = backStackEntry.arguments?.getString("genre")?.let {
                    java.net.URLDecoder.decode(it, "UTF-8")
                }
                val title = backStackEntry.arguments?.getString("title")?.let {
                    java.net.URLDecoder.decode(it, "UTF-8")
                } ?: "View All"

                val contentType = when (contentTypeString.uppercase()) {
                    "MOVIES" -> com.jellycine.data.model.ContentType.MOVIES
                    "SERIES" -> com.jellycine.data.model.ContentType.SERIES
                    "EPISODES" -> com.jellycine.data.model.ContentType.EPISODES
                    "MOVIES_GENRE" -> com.jellycine.data.model.ContentType.MOVIES_GENRE
                    "TVSHOWS_GENRE" -> com.jellycine.data.model.ContentType.TVSHOWS_GENRE
                    "SEERR_STUDIO" -> com.jellycine.data.model.ContentType.SEERR_STUDIO
                    "SEERR_NETWORK" -> com.jellycine.data.model.ContentType.SEERR_NETWORK
                    "AWARD" -> com.jellycine.data.model.ContentType.AWARD
                    "SMART_ROW" -> com.jellycine.data.model.ContentType.SMART_ROW
                    else -> com.jellycine.data.model.ContentType.ALL
                }

                com.jellycine.app.ui.screens.dashboard.media.ViewAllScreen(
                    contentType = contentType,
                    parentId = parentId,
                    genreId = genreId,
                    initialGenre = initialGenre,
                    title = title,
                    onBackPressed = { navController.popBackStack() },
                    onItemClick = { item ->
                        item.id?.let { itemId ->
                            val mergeVersions = parentId == com.jellycine.app.ui.screens.dashboard.media.WATCHED_VIEW_ALL_PARENT_ID ||
                                contentType.isSeerrCatalog()
                            navController.navigate("detail/$itemId${if (mergeVersions) "?mergeVersions=true" else ""}")
                        }
                    },
                    onNavigateToViewAll = navController::navigateToViewAll
                )
            }

            composable(
                "player_settings",
                enterTransition = { textTransition(500) },
                exitTransition = { textExitTransition(400) }
            ) {
                PlayerSettingsScreen(
                    onBackPressed = {
                        navController.popBackStack()
                    },
                    onNavigateToSubtitleSettings = {
                        navController.navigate("subtitle_settings")
                    }
                )
            }

            composable(
                "subtitle_settings",
                enterTransition = { textTransition(500) },
                exitTransition = { textExitTransition(400) }
            ) {
                SubtitleSettingsScreen(
                    onBackPressed = {
                        navController.popBackStack()
                    }
                )
            }

            composable(
                "downloads",
                enterTransition = { textTransition(500) },
                exitTransition = { textExitTransition(400) }
            ) {
                DownloadsScreen(
                    onBackPressed = {
                        navController.popBackStack()
                    }
                )
            }

            composable(
                "interface_settings",
                enterTransition = { textTransition(500) },
                exitTransition = { textExitTransition(400) }
            ) {
                InterfaceSettingsScreen(
                    onNavigateToHomeLayout = {
                        navController.navigate("home_layout_settings")
                    },
                    onNavigateToLibraryLayout = {
                        navController.navigate("library_layout_settings")
                    },
                    onBackPressed = {
                        navController.popBackStack()
                    }
                )
            }

            composable(
                "library_layout_settings",
                enterTransition = { textTransition(500) },
                exitTransition = { textExitTransition(400) }
            ) {
                LibraryLayoutSettingsScreen(
                    onBackPressed = {
                        navController.popBackStack()
                    }
                )
            }

            composable(
                "home_layout_settings",
                enterTransition = { textTransition(500) },
                exitTransition = { textExitTransition(400) }
            ) {
                HomeLayoutSettingsScreen(
                    onBackPressed = {
                        navController.popBackStack()
                    }
                )
            }

            composable(
                "clips_settings",
                enterTransition = { textTransition(500) },
                exitTransition = { textExitTransition(400) }
            ) {
                ClipsSettingsScreen(
                    onBackPressed = {
                        navController.popBackStack()
                    }
                )
            }

            composable(
                "connections_settings",
                enterTransition = { textTransition(500) },
                exitTransition = { textExitTransition(400) }
            ) {
                ConnectionsSettingsScreen(
                    onBackPressed = {
                        navController.popBackStack()
                    },
                    onNavigateToRequestedItem = { item ->
                        navController.navigate("detail/${item.id}")
                    }
                )
            }

            composable(
                "cache_settings",
                enterTransition = { textTransition(500) },
                exitTransition = { textExitTransition(400) }
            ) {
                CacheSettingsScreen(
                    onBackPressed = {
                        navController.popBackStack()
                    }
                )
            }

            composable(
                "about",
                enterTransition = { textTransition(500) },
                exitTransition = { textExitTransition(400) }
            ) {
                AboutScreen(
                    onBackPressed = {
                        navController.popBackStack()
                    }
                )
            }

            composable(
                "server_info",
                enterTransition = { textTransition(500) },
                exitTransition = { textExitTransition(400) }
            ) {
                ServerInfoScreen(
                    onBackPressed = {
                        navController.popBackStack()
                    }
                )
            }

            composable(
                "screen_time",
                enterTransition = { textTransition(500) },
                exitTransition = { textExitTransition(400) }
            ) {
                val context = LocalContext.current.applicationContext
                var showAccountSheet by remember { mutableStateOf(false) }
                val mediaRepository = remember(context) { MediaRepositoryProvider.getInstance(context) }
                val authRepository = remember(context) { AuthRepositoryProvider.getInstance(context) }
                ScreenTimeScreen(
                    viewModel = viewModel { ScreenTimeViewModel(mediaRepository) },
                    mediaRepository = mediaRepository,
                    authRepository = authRepository,
                    onBack = { navController.popBackStack() },
                    onProfileClick = { showAccountSheet = true },
                    onItemClick = { itemId -> navController.navigate("detail/$itemId?mergeVersions=true") }
                )
                AccountSheets(
                    show = showAccountSheet,
                    onDismiss = { showAccountSheet = false },
                    onLogout = {
                        navController.navigate("auth") {
                            popUpTo("dashboard") { inclusive = true }
                        }
                    },
                    onAddUser = { serverUrl, serverName ->
                        val encodedServerUrl = java.net.URLEncoder.encode(serverUrl, "UTF-8")
                        val encodedServerName = java.net.URLEncoder.encode(serverName.orEmpty(), "UTF-8")
                        navController.navigate("add_user?serverUrl=$encodedServerUrl&serverName=$encodedServerName") {
                            launchSingleTop = true
                        }
                    }
                )
            }
        }
}

private fun NavController.navigateToViewAll(contentType: String, parentId: String?, title: String) {
    val encodedTitle = java.net.URLEncoder.encode(title, "UTF-8")
    val route = when {
        contentType.contains("GENRE") && parentId != null -> {
            "viewall/$contentType?genreId=$parentId&title=$encodedTitle"
        }
        parentId != null -> {
            "viewall/$contentType?parentId=$parentId&title=$encodedTitle"
        }
        else -> {
            "viewall/$contentType?title=$encodedTitle"
        }
    }
    navigate(route)
}
