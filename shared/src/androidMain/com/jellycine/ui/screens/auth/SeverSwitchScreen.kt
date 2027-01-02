package com.jellycine.ui.screens.auth

import android.content.Context
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jellycine.preferences.Preferences
import com.jellycine.shared.R
import com.jellycine.ui.components.common.*
import com.jellycine.data.network.*
import com.jellycine.data.repository.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import com.jellycine.ui.theme.AppColors

var discoveredServerUrl: String? = null

private const val ARTWORK_FADE_MILLIS = 700
private const val ARTWORK_START_SCALE = 1.12f
private const val ARTWORK_DIM = 0.25f

private fun SavedServer.isActiveServer(activeServerId: String?): Boolean {
    return id == activeServerId
}

@Stable
class ServerSwitchDialogsState {
    var showServerSwitchDialog by mutableStateOf(false)
        private set
    var showUserSwitchDialog by mutableStateOf(false)
        private set
    var userSwitchUsers by mutableStateOf<List<SavedServer>>(emptyList())
        private set
    var userSwitchServerName by mutableStateOf<String?>(null)
        private set
    var userSwitchServerUrl by mutableStateOf<String?>(null)
        private set
    var serverPendingRemoval by mutableStateOf<SavedServer?>(null)
        private set

    fun openServers() {
        showServerSwitchDialog = true
    }

    fun dismissServers() {
        showServerSwitchDialog = false
    }

    fun openUsers(serverName: String?, users: List<SavedServer>) {
        showServerSwitchDialog = false
        userSwitchServerName = serverName
        userSwitchServerUrl = users.firstOrNull()?.serverUrl
        userSwitchUsers = users
        showUserSwitchDialog = true
    }

    fun dismissUsers() {
        showUserSwitchDialog = false
        userSwitchUsers = emptyList()
        userSwitchServerName = null
        userSwitchServerUrl = null
    }

    fun returnToServers() {
        showUserSwitchDialog = false
        userSwitchUsers = emptyList()
        userSwitchServerName = null
        userSwitchServerUrl = null
        showServerSwitchDialog = true
    }

    fun requestRemoval(server: SavedServer) {
        serverPendingRemoval = server
    }

    fun clearRemoval() {
        serverPendingRemoval = null
    }
}

@Composable
fun rememberServerSwitchDialogsState(): ServerSwitchDialogsState {
    return remember { ServerSwitchDialogsState() }
}

@Composable
fun ServerSwitchDialogsHost(
    state: ServerSwitchDialogsState,
    savedServers: List<SavedServer>,
    activeServerId: String?,
    currentServerName: String?,
    currentServerUrl: String?,
    isSwitching: Boolean,
    onAddServer: () -> Unit,
    onAddUser: (serverUrl: String, serverName: String?) -> Unit,
    onServerSelected: (SavedServer, () -> Unit) -> Unit,
    onRequestRemoveServer: (SavedServer) -> Unit = {},
    onRequestRemoveUser: (SavedServer) -> Unit = {},
    onRemoveServer: ((String, () -> Unit) -> Unit)? = null,
    showRemoveAction: Boolean = true,
    dismissServerDialogOnRequest: Boolean = true,
    dismissUserDialogOnRequest: Boolean = true,
    showServerCloseAction: Boolean = true,
    tvLayout: Boolean = false,
    onServerDialogDismiss: (() -> Unit)? = null,
    onUserDialogDismiss: (() -> Unit)? = null
) {
    val dismissServers = onServerDialogDismiss ?: state::dismissServers
    val dismissUsers = onUserDialogDismiss ?: state::dismissUsers

    if (state.showServerSwitchDialog) {
        ServerSwitchDialog(
            servers = savedServers,
            activeServerId = activeServerId,
            isSwitching = isSwitching,
            showRemoveAction = showRemoveAction,
            dismissOnRequest = dismissServerDialogOnRequest,
            showCloseAction = showServerCloseAction,
            onDismiss = dismissServers,
            onAddServer = {
                state.dismissServers()
                onAddServer()
            },
            onRequestRemoveServer = onRequestRemoveServer,
            onOpenServerUsers = { serverName, users ->
                state.openUsers(serverName, users)
            },
            onServerSelected = { server ->
                onServerSelected(server, state::dismissServers)
            }
        )
    }

    if (state.showUserSwitchDialog) {
        UserSwitchDialog(
            users = savedServers.filter { server -> state.userSwitchUsers.any { it.id == server.id } },
            activeServerId = activeServerId,
            serverName = state.userSwitchServerName,
            isSwitching = isSwitching,
            showRemoveAction = showRemoveAction,
            dismissOnRequest = dismissUserDialogOnRequest,
            tvLayout = tvLayout,
            onDismiss = dismissUsers,
            onAddUser = {
                val targetServerUrl = state.userSwitchServerUrl ?: currentServerUrl
                targetServerUrl
                    ?.takeIf { it.isNotBlank() }
                    ?.let { serverUrl ->
                        state.dismissUsers()
                        onAddUser(serverUrl, state.userSwitchServerName ?: currentServerName)
                    }
            },
            onRequestRemoveUser = onRequestRemoveUser,
            onUserSelected = { server ->
                onServerSelected(server, state::dismissUsers)
            }
        )
    }

    if (showRemoveAction && onRemoveServer != null) {
        state.serverPendingRemoval?.let { server ->
            RemoveServerConfirmDialog(
                server = server,
                isRemoving = isSwitching,
                tvLayout = tvLayout,
                onDismiss = {
                    if (!isSwitching) {
                        state.clearRemoval()
                    }
                },
                onConfirm = {
                    onRemoveServer(server.id, state::clearRemoval)
                }
            )
        }
    }
}

@Composable
fun ServerSwitchDialog(
    servers: List<SavedServer>,
    activeServerId: String?,
    isSwitching: Boolean,
    showRemoveAction: Boolean = true,
    dismissOnRequest: Boolean = true,
    showCloseAction: Boolean = true,
    onDismiss: () -> Unit,
    onAddServer: () -> Unit,
    onRequestRemoveServer: (SavedServer) -> Unit,
    onOpenServerUsers: (String, List<SavedServer>) -> Unit,
    onServerSelected: (SavedServer) -> Unit
) {
    val context = LocalContext.current
    var discoveryTrigger by remember { mutableStateOf(0) }
    var discoveredServers by remember { mutableStateOf<List<DiscoveredServer>>(emptyList()) }
    var isDiscovering by remember { mutableStateOf(false) }

    LaunchedEffect(discoveryTrigger) {
        isDiscovering = true
        discoveredServers = emptyList()
        val found = mutableListOf<DiscoveredServer>()
        try {
            ServerDiscovery.discoverServers(context).collect { server ->
                found.add(server)
                discoveredServers = found.toList()
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
        } finally {
            isDiscovering = false
        }
    }

    val savedServerKeys = remember(servers) {
        servers.map { canonicalServerUrlKey(it.serverUrl) }.toSet()
    }
    val newDiscoveredServers = remember(discoveredServers, savedServerKeys) {
        discoveredServers.filter { canonicalServerUrlKey(it.address) !in savedServerKeys }
    }

    val serverGroups = remember(servers, activeServerId) {
        servers
            .groupBy { canonicalServerUrlKey(it.serverUrl) }
            .map { (_, groupedUsers) ->
                val sortedUsers = groupedUsers.sortedWith(
                    compareByDescending<SavedServer> {
                        if (it.isActiveServer(activeServerId)) 1 else 0
                    }.thenBy { it.username.lowercase() }
                )
                val activeUser = sortedUsers.firstOrNull { it.isActiveServer(activeServerId) }
                val primary = activeUser ?: sortedUsers.first()
                ServerGroupUiModel(
                    serverName = primary.serverName,
                    serverUrl = primary.serverUrl,
                    users = sortedUsers,
                    activeUser = activeUser
                )
            }
            .sortedWith(
                compareByDescending<ServerGroupUiModel> { if (it.activeUser != null) 1 else 0 }
                    .thenBy { it.serverName.lowercase() }
            )
    }

    AmoledDialogFrame(
        dismissOnRequest = dismissOnRequest,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.settings_switch_server),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(24.dp))

            if (serverGroups.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_no_saved_servers),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    serverGroups.forEachIndexed { index, group ->
                        val hasMultipleUsers = group.users.size > 1
                        val singleUser = group.users.firstOrNull()
                        val clickGroup = !isSwitching && (hasMultipleUsers || singleUser != null)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = clickGroup) {
                                    if (hasMultipleUsers) {
                                        onOpenServerUsers(group.serverName, group.users)
                                    } else {
                                        singleUser?.let(onServerSelected)
                                    }
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = group.serverName.ifBlank { stringResource(R.string.settings_media_server) },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (group.activeUser != null) AppColors.Green else Color.White
                                )
                                Text(
                                    text = group.serverUrl,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                                if (hasMultipleUsers) {
                                    Text(
                                        text = pluralStringResource(
                                            R.plurals.settings_saved_users_count,
                                            group.users.size,
                                            group.users.size
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.58f)
                                    )
                                }
                            }
                            when {
                                isSwitching && group.activeUser != null -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = AppColors.Green
                                    )
                                }

                                hasMultipleUsers -> {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = stringResource(R.string.settings_change_user),
                                        tint = Color.White.copy(alpha = 0.48f)
                                    )
                                }

                                singleUser?.isActiveServer(activeServerId) == true -> {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = stringResource(R.string.settings_active_server),
                                        tint = AppColors.Green,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                else -> {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (showRemoveAction && singleUser != null) {
                                            IconButton(
                                                enabled = !isSwitching,
                                                onClick = { onRequestRemoveServer(singleUser) }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Delete,
                                                    contentDescription = stringResource(R.string.settings_remove_user),
                                                    tint = AppColors.Danger,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.48f)
                                        )
                                    }
                                }
                            }
                        }
                        if (index < serverGroups.lastIndex) {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
                        }
                    }
                }
            }

            val allDiscoveredAlreadySaved = !isDiscovering &&
                discoveredServers.isNotEmpty() && newDiscoveredServers.isEmpty()

            if (!allDiscoveredAlreadySaved) {
                HorizontalDivider(
                    color = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier.padding(vertical = 4.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.auth_discovered_servers),
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    if (isDiscovering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = AppColors.Orange
                        )
                    } else {
                        IconButton(
                            onClick = { discoveryTrigger++ },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.auth_discover_servers),
                                tint = AppColors.Orange,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (isDiscovering && newDiscoveredServers.isEmpty()) {
                    Text(
                        text = stringResource(R.string.auth_discovering),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.48f),
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else if (newDiscoveredServers.isEmpty()) {
                    Text(
                        text = stringResource(R.string.auth_no_servers_found),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.48f),
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    newDiscoveredServers.forEach { server ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isSwitching) {
                                discoveredServerUrl = server.address
                                onAddServer()
                            }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Dns,
                                contentDescription = null,
                                tint = AppColors.Orange,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = server.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = server.address,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.48f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (showCloseAction) Arrangement.SpaceBetween else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showCloseAction) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.settings_close), color = AppColors.TextBright)
                    }
                }

                TextButton(
                    enabled = !isSwitching,
                    onClick = onAddServer
                ) {
                    Text(stringResource(R.string.settings_add_server), color = AppColors.Orange)
                }
            }
        }
    }
}

private data class ServerGroupUiModel(
    val serverName: String,
    val serverUrl: String,
    val users: List<SavedServer>,
    val activeUser: SavedServer?
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserSwitchDialog(
    users: List<SavedServer>,
    activeServerId: String?,
    serverName: String?,
    isSwitching: Boolean,
    showRemoveAction: Boolean = true,
    dismissOnRequest: Boolean = true,
    tvLayout: Boolean = false,
    onDismiss: () -> Unit,
    onAddUser: () -> Unit,
    onRequestRemoveUser: (SavedServer) -> Unit,
    onUserSelected: (SavedServer) -> Unit
) {
    if (tvLayout) {
        Dialog(
            onDismissRequest = { if (dismissOnRequest) onDismiss() },
            properties = DialogProperties(
                dismissOnBackPress = dismissOnRequest,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false
            )
        ) {
            WhoWatching(
                users = users,
                activeServerId = activeServerId,
                serverName = serverName,
                isSwitching = isSwitching,
                showRemoveAction = showRemoveAction,
                tvLayout = tvLayout,
                onAddUser = onAddUser,
                onRequestRemoveUser = onRequestRemoveUser,
                onUserSelected = onUserSelected
            )
        }
        return
    }

    AmoledDialogFrame(
        dismissOnRequest = dismissOnRequest,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            WhoWatchingHeader(serverName)

            Spacer(modifier = Modifier.height(28.dp))

            if (users.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_no_saved_users_for_server),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f)
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val compactLayout = maxWidth < 640.dp
                    val activeUserIndex = remember(users, activeServerId) {
                        users.indexOfFirst { it.isActiveServer(activeServerId) }.coerceAtLeast(0)
                    }

                    if (compactLayout) {
                        val listState = rememberLazyListState()
                        val scope = rememberCoroutineScope()
                        val showLeftIndicator by remember(listState) {
                            derivedStateOf { listState.canScrollBackward }
                        }
                        val showRightIndicator by remember(listState) {
                            derivedStateOf { listState.canScrollForward }
                        }

                        LaunchedEffect(users, activeUserIndex) {
                            if (users.isNotEmpty()) {
                                listState.scrollToItem(activeUserIndex)
                            }
                        }

                        Box(modifier = Modifier.fillMaxWidth()) {
                            LazyRow(
                                state = listState,
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                items(items = users, key = { it.id }) { user ->
                                    WhoWatchingUserCard(
                                        user = user,
                                        activeServerId = activeServerId,
                                        isSwitching = isSwitching,
                                        showRemoveAction = showRemoveAction,
                                        onUserSelected = onUserSelected,
                                        onRequestRemoveUser = onRequestRemoveUser,
                                        modifier = Modifier.width(104.dp)
                                    )
                                }
                            }

                            if (showLeftIndicator) {
                                WhoWatchingScrollIndicator(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = 4.dp),
                                    rotateDegrees = 180f,
                                    onClick = {
                                        val targetIndex =
                                            (listState.firstVisibleItemIndex - 1).coerceAtLeast(0)
                                        scope.launch {
                                            listState.animateScrollToItem(targetIndex)
                                        }
                                    }
                                )
                            }

                            if (showRightIndicator) {
                                WhoWatchingScrollIndicator(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(end = 4.dp),
                                    onClick = {
                                        val targetIndex =
                                            (listState.firstVisibleItemIndex + 1)
                                                .coerceAtMost((users.lastIndex).coerceAtLeast(0))
                                        scope.launch {
                                            listState.animateScrollToItem(targetIndex)
                                        }
                                    }
                                )
                            }
                        }
                    } else {
                        val maxItemsPerRow = if (maxWidth >= 920.dp) 5 else 4

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(
                                space = 28.dp,
                                alignment = Alignment.CenterHorizontally
                            ),
                            verticalArrangement = Arrangement.spacedBy(24.dp),
                            maxItemsInEachRow = maxItemsPerRow
                        ) {
                            users.forEach { user ->
                                WhoWatchingUserCard(
                                    user = user,
                                    activeServerId = activeServerId,
                                    isSwitching = isSwitching,
                                    showRemoveAction = showRemoveAction,
                                    onUserSelected = onUserSelected,
                                    onRequestRemoveUser = onRequestRemoveUser,
                                    modifier = Modifier.width(112.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            OutlinedButton(
                enabled = !isSwitching,
                onClick = onAddUser,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = Color.White,
                    containerColor = Color.Black.copy(alpha = 0.08f)
                ),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PersonAddAlt1,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.settings_add_user),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

suspend fun shouldAskWhoWatching(context: Context): Boolean {
    if (!Preferences(context).isAskWhoWatchingEnabled()) return false
    val session = AuthRepositoryProvider.getInstance(context).observeActiveSession().first()
    return session.activeServerUsers.size > 1
}

@Composable
fun LaunchUserPicker(
    tvLayout: Boolean,
    onOpen: (route: String, closePicker: Boolean) -> Unit
) {
    val context = LocalContext.current
    val authRepository = remember { AuthRepositoryProvider.getInstance(context) }
    val viewModel: ServerSwitchViewModel = viewModel()
    val uiState by viewModel.uiState.collectAsState()
    val session by authRepository.observeActiveSession()
        .collectAsState(initial = authRepository.getActiveSessionSnapshot())
    val active = session.activeServer ?: return

    WhoWatching(
        users = session.activeServerUsers,
        activeServerId = session.activeServerId,
        serverName = active.serverName,
        isSwitching = uiState.isBusy,
        showRemoveAction = false,
        tvLayout = tvLayout,
        onAddUser = {
            val serverUrl = java.net.URLEncoder.encode(active.serverUrl, "UTF-8")
            val serverName = java.net.URLEncoder.encode(active.serverName, "UTF-8")
            onOpen("add_user?serverUrl=$serverUrl&serverName=$serverName", false)
        },
        onRequestRemoveUser = {},
        onUserSelected = { user ->
            viewModel.switchServer(
                serverId = user.id,
                activeServerId = session.activeServerId,
                onSwitchComplete = { onOpen("dashboard", true) },
                onSwitchFailed = { onOpen("auth", true) }
            )
        }
    )
}

@Composable
private fun WhoWatching(
    users: List<SavedServer>,
    activeServerId: String?,
    serverName: String?,
    isSwitching: Boolean,
    showRemoveAction: Boolean,
    tvLayout: Boolean,
    onAddUser: () -> Unit,
    onRequestRemoveUser: (SavedServer) -> Unit,
    onUserSelected: (SavedServer) -> Unit
) {
    val viewModel: ServerSwitchViewModel = viewModel()
    val activeIndex = users.indexOfFirst { it.isActiveServer(activeServerId) }.coerceAtLeast(0)
    var focusedIndex by remember { mutableIntStateOf(activeIndex) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    val focused = users.getOrNull(focusedIndex)
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val alignment = if (tvLayout) Alignment.Start else Alignment.CenterHorizontally
    var recentArtwork by remember { mutableStateOf<SavedArtwork?>(null) }
    val fallbackArtwork = recentArtwork.takeIf { focused?.artwork?.url == null }
    val artwork = fallbackArtwork ?: focused?.artwork
    val progress = artwork?.progress ?: 0f
    val recentlyAdded = stringResource(R.string.recently_added)

    LaunchedEffect(activeServerId) {
        viewModel.storeArtwork(activeServerId)
        recentArtwork = viewModel.recentArtwork()
    }

    LaunchedEffect(Unit) {
        listState.scrollToItem(activeIndex)
        if (tvLayout) focusRequester.requestFocus()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Crossfade(
            targetState = artwork?.url,
            animationSpec = tween(ARTWORK_FADE_MILLIS),
            label = "who_watching_artwork"
        ) { artworkUrl ->
            if (artworkUrl != null) {
                val scale = remember { Animatable(ARTWORK_START_SCALE) }
                LaunchedEffect(Unit) {
                    scale.animateTo(1f, tween(ARTWORK_FADE_MILLIS * 2))
                }
                LazyImageLoader(
                    imageUrl = artworkUrl,
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(scale.value),
                    cornerRadius = 0,
                    showShimmer = false
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.radialGradient(listOf(AppColors.SurfaceNavy, Color.Black)))
                )
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = ARTWORK_DIM))
                .then(
                    if (tvLayout) {
                        Modifier.background(
                            Brush.horizontalGradient(
                                0f to Color.Black,
                                0.35f to Color.Black.copy(alpha = 0.6f),
                                0.75f to Color.Transparent
                            )
                        )
                    } else {
                        Modifier
                    }
                )
                .background(
                    Brush.verticalGradient(
                        (if (tvLayout) 0.55f else 0.3f) to Color.Transparent,
                        (if (tvLayout) 1f else 0.85f) to Color.Black
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(vertical = 32.dp),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = alignment
        ) {
            Column(
                modifier = Modifier.padding(horizontal = if (tvLayout) 56.dp else 24.dp),
                horizontalAlignment = alignment
            ) {
                Text(
                    text = serverName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White.copy(alpha = 0.64f)
                )
                Text(
                    text = stringResource(R.string.settings_whos_watching),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                Text(
                    text = focused?.username?.ifBlank { stringResource(R.string.settings_unknown_username) }
                        ?: stringResource(R.string.settings_add_user),
                    style = if (tvLayout) MaterialTheme.typography.displayLarge else MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = fallbackArtwork?.let { "$recentlyAdded · ${it.title.orEmpty()}" }
                        ?: artwork?.title.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .width(260.dp)
                        .alpha(if (progress > 0f) 1f else 0f),
                    color = AppColors.Green,
                    trackColor = Color.White.copy(alpha = 0.2f),
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = artwork?.timeLeft.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.64f)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = if (tvLayout) 56.dp else 24.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp, alignment),
                verticalAlignment = Alignment.Bottom
            ) {
                items(count = users.size + 1) { index ->
                    val user = users.getOrNull(index)
                    WhoWatchingUser(
                        user = user,
                        focused = index == focusedIndex,
                        isSwitching = isSwitching,
                        isSelected = user != null && user.id == selectedId,
                        tvLayout = tvLayout,
                        modifier = if (index == activeIndex) Modifier.focusRequester(focusRequester) else Modifier,
                        onFocused = { focusedIndex = index },
                        onClick = {
                            if (user == null) {
                                onAddUser()
                            } else {
                                focusedIndex = index
                                selectedId = user.id
                                onUserSelected(user)
                            }
                        },
                        onRemove = user
                            ?.takeIf { showRemoveAction && !it.isActiveServer(activeServerId) }
                            ?.let { { onRequestRemoveUser(it) } }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WhoWatchingUser(
    user: SavedServer?,
    focused: Boolean,
    isSwitching: Boolean,
    isSelected: Boolean,
    tvLayout: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onRemove: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val focusedSize = if (tvLayout) 92.dp else 76.dp
    val size by animateDpAsState(
        targetValue = if (focused) {
            focusedSize
        } else {
            if (tvLayout) 64.dp else 54.dp
        },
        label = "who_watching_size"
    )
    val shape = RoundedCornerShape(percent = 26)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier.height(focusedSize),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = modifier
                    .size(size)
                    .onFocusChanged { if (it.isFocused) onFocused() }
                    .alpha(if (focused) 1f else 0.55f)
                    .border(3.dp, if (focused) Color.White else Color.Transparent, shape)
                    .clip(shape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .combinedClickable(
                        enabled = !isSwitching,
                        onLongClick = onRemove,
                        onClick = onClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (user != null) {
                    ProfileImageLoader(
                        imageUrl = user.profileImageUrl,
                        serverTypeRaw = user.serverTypeRaw,
                        modifier = Modifier.fillMaxSize(),
                        shape = RectangleShape
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.settings_add_user),
                        tint = Color.White,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(size / 4)
                    )
                }
                if (isSelected && isSwitching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 3.dp,
                        color = AppColors.Green
                    )
                }
            }
        }

        Text(
            text = user?.username ?: stringResource(R.string.settings_add_user),
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = if (focused) 1f else 0.64f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 92.dp)
        )
    }
}

@Composable
private fun WhoWatchingHeader(serverName: String?) {
    Text(
        text = serverName?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.app_name),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Medium,
        color = Color.White
    )

    Spacer(modifier = Modifier.height(14.dp))

    Text(
        text = stringResource(R.string.settings_whos_watching),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = Color.White
    )
}

@Composable
private fun WhoWatchingScrollIndicator(
    modifier: Modifier = Modifier,
    rotateDegrees: Float = 0f,
    onClick: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .clickable(
                enabled = onClick != null,
                indication = null,
                interactionSource = interactionSource
            ) { onClick?.invoke() }
            .background(
                color = Color.Black.copy(alpha = 0.48f),
                shape = CircleShape
            )
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.82f),
            modifier = Modifier
                .size(16.dp)
                .rotate(rotateDegrees)
        )
    }
}

@Composable
private fun WhoWatchingUserCard(
    user: SavedServer,
    activeServerId: String?,
    isSwitching: Boolean,
    showRemoveAction: Boolean,
    onUserSelected: (SavedServer) -> Unit,
    onRequestRemoveUser: (SavedServer) -> Unit,
    modifier: Modifier = Modifier
) {
    val isActiveUser = user.isActiveServer(activeServerId)
    val onRemove = user.takeIf { showRemoveAction && !isActiveUser }?.let { u -> { onRequestRemoveUser(u) } }
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier.clickable(
            enabled = !isSwitching,
            indication = null,
            interactionSource = interactionSource
        ) { onUserSelected(user) },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(96.dp),
            contentAlignment = Alignment.Center
        ) {
            ProfileImageLoader(
                imageUrl = user.profileImageUrl,
                serverTypeRaw = user.serverTypeRaw,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )

            if (onRemove != null) {
                FilledIconButton(
                    enabled = !isSwitching,
                    onClick = onRemove,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(28.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = AppColors.SurfaceNavy.copy(alpha = 0.80f),
                        contentColor = AppColors.Danger,
                        disabledContainerColor = AppColors.SurfaceNavy.copy(alpha = 0.53f),
                        disabledContentColor = AppColors.Danger.copy(alpha = 0.40f)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.settings_remove_user),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = user.username.ifBlank { stringResource(R.string.settings_unknown_username) },
            style = MaterialTheme.typography.titleSmall,
            color = if (isActiveUser) AppColors.Green else Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier.height(18.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                isSwitching && isActiveUser -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = AppColors.Green
                    )
                }

                isActiveUser -> {
                    Text(
                        text = stringResource(R.string.settings_watching),
                        style = MaterialTheme.typography.labelSmall,
                        color = AppColors.TextBright
                    )
                }
            }
        }
    }
}

@Composable
fun RemoveServerConfirmDialog(
    server: SavedServer,
    isRemoving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    tvLayout: Boolean = false
) {
    if (tvLayout) {
        RemoveUser(
            server = server,
            isRemoving = isRemoving,
            onDismiss = onDismiss,
            onConfirm = onConfirm
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.Black,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text(stringResource(R.string.settings_remove_saved_account)) },
        text = {
            Text(
                text = stringResource(
                    R.string.settings_remove_saved_account_message,
                    server.username,
                    server.serverName
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f)
            )
        },
        confirmButton = {
            TextButton(
                enabled = !isRemoving,
                onClick = onConfirm
            ) {
                if (isRemoving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = AppColors.Danger
                    )
                } else {
                    Text(stringResource(R.string.settings_remove), color = AppColors.Danger)
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isRemoving,
                onClick = onDismiss
            ) {
                Text(stringResource(R.string.cancel), color = AppColors.CyanLight)
            }
        }
    )
}

@Composable
private fun RemoveUser(
    server: SavedServer,
    isRemoving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    var freshPress by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    AmoledDialogFrame(
        dismissOnRequest = true,
        onDismiss = onDismiss,
        maxWidth = 400.dp,
        showGlow = false
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onPreviewKeyEvent { event ->
                    val isOk = event.key == Key.DirectionCenter || event.key == Key.Enter
                    if (isOk && event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
                        freshPress = true
                    }
                    isOk && !freshPress
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_remove_user_title, server.username),
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = stringResource(R.string.settings_remove_user_message, server.username),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                color = Color.White.copy(alpha = 0.64f)
            )
            Row(
                modifier = Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ConfirmButton(
                    label = stringResource(R.string.cancel),
                    contentColor = Color.White,
                    focusedContentColor = Color.Black,
                    modifier = Modifier.focusRequester(focusRequester),
                    onClick = onDismiss
                )
                ConfirmButton(
                    label = stringResource(R.string.settings_remove),
                    contentColor = AppColors.Danger,
                    isBusy = isRemoving,
                    onClick = onConfirm
                )
            }
        }
    }
}

@Composable
private fun ConfirmButton(
    label: String,
    contentColor: Color,
    focusedContentColor: Color = contentColor,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isBusy: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    val textColor = if (isFocused) focusedContentColor else contentColor

    Box(
        modifier = modifier
            .height(38.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .clip(shape)
            .background(if (isFocused) Color.White else Color.White.copy(alpha = 0.08f))
            .clickable(enabled = !isBusy, onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isBusy) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = textColor
            )
        } else {
            Text(
                text = label,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor
            )
        }
    }
}
