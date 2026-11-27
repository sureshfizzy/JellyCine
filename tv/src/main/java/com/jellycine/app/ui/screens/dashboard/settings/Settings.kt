package com.jellycine.app.ui.screens.dashboard.settings

import android.content.*
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jellycine.app.BuildConfig
import com.jellycine.data.network.sameServerUrl
import com.jellycine.data.preferences.NetworkPreferences
import com.jellycine.data.repository.*
import com.jellycine.player.preferences.PlayerPreferences
import com.jellycine.preferences.Preferences
import com.jellycine.shared.R
import com.jellycine.ui.screens.auth.*
import com.jellycine.locale.openAppLanguageSettings
import com.jellycine.ui.screens.dashboard.settings.*

@Composable
fun Settings(
    onLogout: () -> Unit = {},
    onNavigateToPlayerSettings: () -> Unit = {},
    onNavigateToSubtitleSettings: () -> Unit = {},
    onNavigateToInterfaceSettings: () -> Unit = {},
    onNavigateToCacheSettings: () -> Unit = {},
    onNavigateToAbout: () -> Unit = {},
    onAddServer: () -> Unit = {},
    onAddUser: (serverUrl: String, serverName: String?) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val viewModel: SettingsViewModel = viewModel { createSettingsViewModel(context) }
    val playerViewModel: PlayerSettingsViewModel = viewModel { createPlayerSettingsViewModel(context) }
    val serverSwitchViewModel: ServerSwitchViewModel = viewModel {
        ServerSwitchViewModel(context.applicationContext as android.app.Application)
    }
    val uiState by viewModel.uiState.collectAsState()
    val playerState by playerViewModel.uiState.collectAsState()
    val serverSwitchUiState by serverSwitchViewModel.uiState.collectAsState()
    val serverSwitchDialogsState = rememberServerSwitchDialogsState()

    val preferences = remember { Preferences(context) }
    val featureCarouselEnabled by preferences.FeatureCarouselEnabled()
        .collectAsStateWithLifecycle(initialValue = preferences.isFeatureCarouselEnabled())
    val themeMusicMode by preferences.themeMusicMode()
        .collectAsStateWithLifecycle(initialValue = preferences.getThemeMusicMode())

    val playerPreferences = remember { PlayerPreferences(context) }
    var subtitleSize by remember { mutableStateOf(playerPreferences.getSubtitleTextSize()) }
    val subtitleColor = remember { playerPreferences.getSubtitleTextColor() }
    val subtitleBackground = remember { playerPreferences.getSubtitleBackgroundColor() }

    var showQualityDrawer by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showNetworkDialog by remember { mutableStateOf(false) }
    var editingNetworkTimeout by remember { mutableStateOf<NetworkTimeoutField?>(null) }
    val activeSavedServer = remember(uiState.savedServers, uiState.activeServerId) {
        uiState.savedServers.firstOrNull { it.id == uiState.activeServerId }
    }
    val usersForCurrentServer = remember(uiState.savedServers, uiState.serverUrl, uiState.activeServerId) {
        val currentServerUrl = uiState.serverUrl
        uiState.savedServers
            .filter { savedServer ->
                currentServerUrl != null &&
                    sameServerUrl(savedServer.serverUrl, currentServerUrl)
            }
            .sortedWith(
                compareByDescending<SavedServer> {
                    if (it.id == uiState.activeServerId) 1 else 0
                }
                    .thenBy { it.username.lowercase() }
            )
    }

    LaunchedEffect(Unit) {
        AuthRepositoryProvider.getInstance(context).savedServer()
        viewModel.loadNetworkPreferences()
        playerViewModel.loadSettings()
    }

    val user = uiState.user
    val username = user?.name ?: uiState.username ?: stringResource(R.string.settings_unknown_user)
    val serverName = user?.serverName ?: uiState.serverName
        ?: stringResource(R.string.settings_unknown_server)
    val isVideoTranscodingAllowed = user?.let { it.policy?.enableVideoPlaybackTranscoding ?: true }
        ?: playerState.isVideoTranscodingAllowed
    val isAudioTranscodingAllowed = user?.let { it.policy?.enableAudioPlaybackTranscoding ?: true }
        ?: playerState.isAudioTranscodingAllowed

    val enabled = stringResource(R.string.settings_enabled)
    val disabled = stringResource(R.string.settings_disabled)
    fun stateLabel(isEnabled: Boolean) = if (isEnabled) enabled else disabled

    val streamingQualitySetting = QuickSetting(
        icon = Icons.Rounded.HighQuality,
        accentColor = Color(0xFF8B5CF6),
        label = stringResource(R.string.player_settings_streaming_quality),
        value = playerState.streamingQuality,
        control = QuickSettingControl.Picker,
        onClick = { showQualityDrawer = true }
    )
    val chapterMarkersSetting = QuickSetting(
        icon = Icons.Rounded.Schedule,
        accentColor = Color(0xFF8B5CF6),
        label = stringResource(R.string.player_settings_chapter_markers),
        value = stateLabel(playerState.chapterMarkersEnabled),
        control = QuickSettingControl.Toggle(playerState.chapterMarkersEnabled),
        onClick = { playerViewModel.setChapterMarkersEnabled(!playerState.chapterMarkersEnabled) }
    )
    val quickSettings = listOf(
        if (isVideoTranscodingAllowed) streamingQualitySetting else chapterMarkersSetting,
        QuickSetting(
            icon = Icons.Rounded.SkipNext,
            accentColor = Color(0xFFEF4444),
            label = stringResource(R.string.player_settings_skip_intro),
            value = stateLabel(playerState.skipIntroEnabled),
            control = QuickSettingControl.Toggle(playerState.skipIntroEnabled),
            onClick = { playerViewModel.setSkipIntroEnabled(!playerState.skipIntroEnabled) }
        ),
        QuickSetting(
            icon = Icons.Rounded.FormatSize,
            accentColor = Color(0xFF6366F1),
            label = "${stringResource(R.string.subtitle_settings_title)} · " +
                stringResource(R.string.subtitle_settings_text_size),
            value = subtitleSize,
            control = QuickSettingControl.Cycle,
            onClick = {
                subtitleSize = PlayerPreferences.SUBTITLE_TEXT_SIZE_OPTIONS.after(subtitleSize)
                playerPreferences.setSubtitleTextSize(subtitleSize)
            }
        ),
        QuickSetting(
            icon = Icons.Rounded.MusicNote,
            accentColor = Color(0xFF8B5CF6),
            label = stringResource(R.string.interface_theme_music),
            value = stringResource(
                when (themeMusicMode) {
                    Preferences.THEME_MUSIC_ONCE -> R.string.interface_theme_music_once
                    Preferences.THEME_MUSIC_ENDLESS -> R.string.interface_theme_music_endless
                    else -> R.string.interface_theme_music_no
                }
            ),
            control = QuickSettingControl.Cycle,
            onClick = {
                preferences.setThemeMusicMode(ThemeMusicModes.after(themeMusicMode))
            }
        )
    )

    val areas = listOf(
        SettingsArea(
            key = "playback",
            icon = Icons.Rounded.PlayArrow,
            accentColor = Color(0xFF3B82F6),
            title = stringResource(R.string.player_settings_title),
            summary = if (isAudioTranscodingAllowed) {
                "${stringResource(R.string.player_settings_audio_quality)} · ${playerState.audioTranscodeMode}"
            } else {
                "${stringResource(R.string.player_settings_seek_forward)} · " + stringResource(
                    R.string.player_settings_seek_interval_value,
                    playerState.seekForwardIntervalSeconds
                )
            },
            onClick = onNavigateToPlayerSettings
        ),
        SettingsArea(
            key = "subtitles",
            icon = Icons.Rounded.Subtitles,
            accentColor = Color(0xFF6366F1),
            title = stringResource(R.string.subtitle_settings_title),
            summary = "$subtitleColor · $subtitleBackground",
            onClick = onNavigateToSubtitleSettings
        ),
        SettingsArea(
            key = "interface",
            icon = Icons.Rounded.DisplaySettings,
            accentColor = Color(0xFF8B5CF6),
            title = stringResource(R.string.settings_interface),
            summary = "${stringResource(R.string.interface_feature_carousel)} · " +
                stateLabel(featureCarouselEnabled),
            onClick = onNavigateToInterfaceSettings
        ),
        SettingsArea(
            key = "network",
            icon = Icons.Rounded.SettingsEthernet,
            accentColor = Color(0xFF06B6D4),
            title = stringResource(R.string.settings_network),
            summary = "${stringResource(R.string.settings_request_timeout)} · ${uiState.requestTimeoutMs} ms",
            opensScreen = false,
            onClick = { showNetworkDialog = true }
        ),
        SettingsArea(
            key = "cache",
            icon = Icons.Rounded.Storage,
            accentColor = Color(0xFF22D3EE),
            title = stringResource(R.string.settings_cache),
            summary = "${stringResource(R.string.cache_settings_cache_images)} · " + when {
                !uiState.imageCachingEnabled -> disabled
                uiState.imageMemoryCacheMb == NetworkPreferences.AUTO_IMAGE_MEMORY_CACHE_MB ->
                    stringResource(R.string.settings_auto)
                else -> stringResource(
                    R.string.cache_settings_cache_size_value_mb,
                    uiState.imageMemoryCacheMb
                )
            },
            onClick = onNavigateToCacheSettings
        ),
        SettingsArea(
            key = "about",
            icon = Icons.Rounded.Info,
            accentColor = Color(0xFF5AA9FA),
            title = stringResource(R.string.about_title),
            summary = "${stringResource(R.string.about_version_chip, BuildConfig.VERSION_NAME)} · ${Build.MODEL}",
            onClick = onNavigateToAbout
        )
    )

    SettingsContent(
        account = SettingsAccount(
            username = username,
            serverName = serverName,
            serverUrl = uiState.serverUrl,
            serverTypeRaw = activeSavedServer?.serverTypeRaw,
            profileImageUrl = uiState.profileImageUrl,
            isAdministrator = uiState.isAdministrator == true
        ),
        quickSettings = quickSettings,
        areas = areas,
        onSwitchUser = {
            serverSwitchDialogsState.openUsers(uiState.serverName, usersForCurrentServer)
        },
        onSwitchServer = serverSwitchDialogsState::openServers,
        onLogout = { showLogoutDialog = true },
        onLanguage = { openAppLanguageSettings(context) }
    )

    if (showQualityDrawer) {
        SettingsOptionDrawer(
            title = stringResource(R.string.player_settings_streaming_quality),
            options = PlayerPreferences.STREAMING_QUALITY_OPTIONS,
            selected = playerState.streamingQuality,
            onSelected = { quality ->
                playerViewModel.setStreamingQuality(quality)
                showQualityDrawer = false
            },
            onDismiss = { showQualityDrawer = false }
        )
    }

    if (showLogoutDialog) {
        LogoutConfirmDialog(
            username = username,
            serverName = serverName,
            onConfirm = {
                showLogoutDialog = false
                viewModel.logout(onLogout)
            },
            onDismiss = { showLogoutDialog = false }
        )
    }

    uiState.error?.let { error ->
        LaunchedEffect(error) {
            viewModel.clearError()
        }
    }

    if (showNetworkDialog) {
        NetworkSettingsDialog(
            requestTimeoutMs = uiState.requestTimeoutMs,
            connectionTimeoutMs = uiState.connectionTimeoutMs,
            socketTimeoutMs = uiState.socketTimeoutMs,
            onDismiss = { showNetworkDialog = false },
            onSelectField = { field ->
                showNetworkDialog = false
                editingNetworkTimeout = field
            }
        )
    }

    editingNetworkTimeout?.let { field ->
        val initialValue = when (field) {
            NetworkTimeoutField.REQUEST -> uiState.requestTimeoutMs
            NetworkTimeoutField.CONNECTION -> uiState.connectionTimeoutMs
            NetworkTimeoutField.SOCKET -> uiState.socketTimeoutMs
        }
        TimeoutValueDialog(
            field = field,
            initialValue = initialValue,
            onDismiss = { editingNetworkTimeout = null },
            onSave = { value ->
                when (field) {
                    NetworkTimeoutField.REQUEST -> viewModel.setRequestTimeoutMs(value)
                    NetworkTimeoutField.CONNECTION -> viewModel.setConnectionTimeoutMs(value)
                    NetworkTimeoutField.SOCKET -> viewModel.setSocketTimeoutMs(value)
                }
                editingNetworkTimeout = null
            }
        )
    }

    ServerSwitchDialogsHost(
        state = serverSwitchDialogsState,
        savedServers = uiState.savedServers,
        activeServerId = uiState.activeServerId,
        currentServerName = uiState.serverName,
        currentServerUrl = uiState.serverUrl,
        isSwitching = serverSwitchUiState.isBusy,
        onAddServer = onAddServer,
        onAddUser = onAddUser,
        onServerSelected = { server, dismissDialog ->
            serverSwitchViewModel.switchServer(
                serverId = server.id,
                activeServerId = uiState.activeServerId,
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

private val ThemeMusicModes = listOf(
    Preferences.THEME_MUSIC_NO,
    Preferences.THEME_MUSIC_ONCE,
    Preferences.THEME_MUSIC_ENDLESS
)

private fun List<String>.after(current: String): String = this[(indexOf(current) + 1) % size]

@Composable
fun CacheSettingsScreen(onBackPressed: () -> Unit = {}) {
    val context = LocalContext.current
    val viewModel: SettingsViewModel = viewModel { createSettingsViewModel(context) }
    com.jellycine.ui.screens.dashboard.settings.CacheSettingsScreen(
        viewModel = viewModel,
        onBackPressed = onBackPressed
    )
}

private fun createSettingsViewModel(context: Context): SettingsViewModel {
    return SettingsViewModel(
        authRepository = AuthRepositoryProvider.getInstance(context),
        mediaRepository = MediaRepositoryProvider.getInstance(context),
        preferences = Preferences(context),
        networkPreferences = NetworkPreferences(context)
    )
}

@Preview(showBackground = true)
@Composable
fun SettingsPreview() {
    Settings()
}

private enum class NetworkTimeoutField(val titleRes: Int) {
    REQUEST(R.string.settings_request_timeout),
    CONNECTION(R.string.settings_connection_timeout),
    SOCKET(R.string.settings_socket_timeout)
}

@Composable
private fun NetworkSettingsDialog(
    requestTimeoutMs: Int,
    connectionTimeoutMs: Int,
    socketTimeoutMs: Int,
    onDismiss: () -> Unit,
    onSelectField: (NetworkTimeoutField) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.Black,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text(stringResource(R.string.settings_network)) },
        text = {
            Column {
                NetworkDialogItem(
                    title = stringResource(R.string.settings_request_timeout),
                    value = "$requestTimeoutMs ms",
                    onClick = { onSelectField(NetworkTimeoutField.REQUEST) }
                )
                HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
                NetworkDialogItem(
                    title = stringResource(R.string.settings_connection_timeout),
                    value = "$connectionTimeoutMs ms",
                    onClick = { onSelectField(NetworkTimeoutField.CONNECTION) }
                )
                HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
                NetworkDialogItem(
                    title = stringResource(R.string.settings_socket_timeout),
                    value = "$socketTimeoutMs ms",
                    onClick = { onSelectField(NetworkTimeoutField.SOCKET) }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_close), color = Color(0xFF22D3EE))
            }
        }
    )
}

@Composable
private fun NetworkDialogItem(
    title: String,
    value: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f)
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.72f)
        )
    }
}

@Composable
private fun TimeoutValueDialog(
    field: NetworkTimeoutField,
    initialValue: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    var textValue by remember(initialValue) { mutableStateOf(initialValue.toString()) }
    val parsedValue = textValue.toIntOrNull()
    val isValid = parsedValue != null &&
        parsedValue in NetworkPreferences.MIN_TIMEOUT_MS..NetworkPreferences.MAX_TIMEOUT_MS
    val hasValidationError = textValue.isNotBlank() && !isValid

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.Black,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text(stringResource(field.titleRes)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = textValue,
                    onValueChange = { input ->
                        textValue = input.filter { it.isDigit() }.take(6)
                    },
                    label = { Text(stringResource(R.string.settings_milliseconds)) },
                    singleLine = true,
                    isError = hasValidationError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color.White.copy(alpha = 0.9f),
                        unfocusedLabelColor = Color.White.copy(alpha = 0.7f),
                        focusedBorderColor = Color(0xFF22D3EE),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                        cursorColor = Color(0xFF22D3EE),
                        errorBorderColor = Color(0xFFFF6B6B),
                        errorLabelColor = Color(0xFFFF6B6B),
                        errorCursorColor = Color(0xFFFF6B6B)
                    )
                )
                Text(
                    text = stringResource(
                        R.string.settings_allowed_range_ms,
                        NetworkPreferences.MIN_TIMEOUT_MS,
                        NetworkPreferences.MAX_TIMEOUT_MS
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f)
                )
                if (hasValidationError) {
                    Text(
                        text = stringResource(R.string.settings_enter_valid_milliseconds),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFF6B6B)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = isValid,
                onClick = { parsedValue?.let(onSave) }
            ) {
                Text(stringResource(R.string.settings_apply), color = Color(0xFF22D3EE))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = Color.White.copy(alpha = 0.8f))
            }
        }
    )
}
