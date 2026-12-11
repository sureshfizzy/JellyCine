package com.jellycine.app.ui.screens.dashboard.settings

import android.content.*
import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jellycine.data.network.sameServerUrl
import com.jellycine.data.preferences.NetworkPreferences
import com.jellycine.data.repository.*
import com.jellycine.player.preferences.PlayerPreferences
import com.jellycine.preferences.Preferences
import com.jellycine.shared.R
import com.jellycine.ui.screens.auth.*
import com.jellycine.locale.openAppLanguageSettings
import com.jellycine.ui.screens.dashboard.settings.*
import com.jellycine.ui.theme.AppColors

@Composable
fun Settings(
    onLogout: () -> Unit = {},
    onNavigateToPlayerSettings: () -> Unit = {},
    onNavigateToSubtitleSettings: () -> Unit = {},
    onNavigateToInterfaceSettings: () -> Unit = {},
    onNavigateToNetworkSettings: () -> Unit = {},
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

    var playerEngine by remember {
        mutableStateOf(playerPreferences.getPlayerEngine())
    }

    var showSeerrDialog by remember { mutableStateOf(false) }
    var showQualityDrawer by remember { mutableStateOf(false) }
    val choice = remember { mutableStateOf<OptionChoice?>(null) }
    var showLogoutDialog by remember { mutableStateOf(false) }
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

    LaunchedEffect(uiState.activeServerId) {
        viewModel.reloadSeerrConnection()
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
        accentColor = AppColors.Purple,
        label = stringResource(R.string.player_settings_streaming_quality),
        value = playerState.streamingQuality,
        control = SettingsControl.Picker,
        onClick = { showQualityDrawer = true }
    )
    val chapterMarkersSetting = QuickSetting(
        icon = Icons.Rounded.Schedule,
        accentColor = AppColors.Purple,
        label = stringResource(R.string.player_settings_chapter_markers),
        value = stateLabel(playerState.chapterMarkersEnabled),
        control = SettingsControl.Toggle(playerState.chapterMarkersEnabled),
        onClick = { playerViewModel.setChapterMarkersEnabled(!playerState.chapterMarkersEnabled) }
    )
    val subtitleSizeTitle = "${stringResource(R.string.subtitle_settings_title)} · " +
        stringResource(R.string.subtitle_settings_text_size)
    val themeMusicTitle = stringResource(R.string.interface_theme_music)
    val themeMusicOptions = ThemeMusicModes.map { it to stringResource(themeMusicLabel(it)) }
    val quickSettings = listOf(
        if (isVideoTranscodingAllowed) streamingQualitySetting else chapterMarkersSetting,
        QuickSetting(
            icon = Icons.Rounded.VideoSettings,
            accentColor = AppColors.Blue,
            label = stringResource(R.string.player_settings_player_engine),
            value = playerEngine,
            control = SettingsControl.Cycle,
            onClick = {
                playerEngine = PlayerPreferences.PLAYER_ENGINE_OPTIONS.after(playerEngine)
                playerPreferences.setPlayerEngine(playerEngine)
            }
        ),
        QuickSetting(
            icon = Icons.Rounded.SkipNext,
            accentColor = MaterialTheme.colorScheme.error,
            label = stringResource(R.string.player_settings_skip_intro),
            value = stateLabel(playerState.skipIntroEnabled),
            control = SettingsControl.Toggle(playerState.skipIntroEnabled),
            onClick = { playerViewModel.setSkipIntroEnabled(!playerState.skipIntroEnabled) }
        ),
        QuickSetting(
            icon = Icons.Rounded.FormatSize,
            accentColor = AppColors.Indigo,
            label = subtitleSizeTitle,
            value = subtitleSize,
            control = SettingsControl.Picker,
            onClick = {
                choice.value = optionChoice(
                    title = subtitleSizeTitle,
                    options = PlayerPreferences.SUBTITLE_TEXT_SIZE_OPTIONS.map { it to it },
                    selected = subtitleSize
                ) {
                    subtitleSize = it
                    playerPreferences.setSubtitleTextSize(it)
                }
            }
        ),
        QuickSetting(
            icon = Icons.Rounded.MusicNote,
            accentColor = AppColors.Purple,
            label = themeMusicTitle,
            value = stringResource(themeMusicLabel(themeMusicMode)),
            control = SettingsControl.Picker,
            onClick = {
                choice.value = optionChoice(
                    title = themeMusicTitle,
                    options = themeMusicOptions,
                    selected = themeMusicMode,
                    onSelected = preferences::setThemeMusicMode
                )
            }
        )
    )

    val areas = listOf(
        SettingsArea(
            key = "playback",
            icon = Icons.Rounded.PlayArrow,
            accentColor = AppColors.Blue,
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
            accentColor = AppColors.Indigo,
            title = stringResource(R.string.subtitle_settings_title),
            summary = "$subtitleColor · $subtitleBackground",
            onClick = onNavigateToSubtitleSettings
        ),
        SettingsArea(
            key = "interface",
            icon = Icons.Rounded.DisplaySettings,
            accentColor = AppColors.Purple,
            title = stringResource(R.string.settings_interface),
            summary = "${stringResource(R.string.interface_feature_carousel)} · " +
                stateLabel(featureCarouselEnabled),
            onClick = onNavigateToInterfaceSettings
        ),
        SettingsArea(
            key = "seerr",
            icon = Icons.Rounded.Link,
            accentColor = seerrAccentColor(uiState.seerr.status),
            title = stringResource(R.string.settings_seerr),
            summary = seerrSubtitle(uiState.seerr),
            onClick = { showSeerrDialog = true }
        ),
        SettingsArea(
            key = "network",
            icon = Icons.Rounded.SettingsEthernet,
            accentColor = AppColors.Cyan,
            title = stringResource(R.string.settings_network),
            summary = "${stringResource(R.string.settings_request_timeout)} · ${uiState.requestTimeoutMs} ms",
            onClick = onNavigateToNetworkSettings
        ),
        SettingsArea(
            key = "cache",
            icon = Icons.Rounded.Storage,
            accentColor = AppColors.CyanLight,
            title = stringResource(R.string.settings_cache),
            summary = "${stringResource(R.string.cache_settings_cache_images)} · " +
                if (uiState.imageCachingEnabled) {
                    imageCacheSizeLabel(uiState.imageMemoryCacheMb)
                } else {
                    disabled
                },
            onClick = onNavigateToCacheSettings
        ),
        SettingsArea(
            key = "about",
            icon = Icons.Rounded.Info,
            accentColor = AppColors.BlueLight,
            title = stringResource(R.string.about_title),
            summary = "${stringResource(R.string.about_version_chip, appVersionName(context))} · ${Build.MODEL}",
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

    OptionChoiceDrawer(choice)

    if (showSeerrDialog) {
        SeerrDialog(
            seerr = uiState.seerr,
            onDismiss = { showSeerrDialog = false },
            onConnect = { serverUrl, seerrUsername, password ->
                viewModel.connectSeerr(serverUrl, seerrUsername, password) { result ->
                    if (result.isSuccess) showSeerrDialog = false
                }
            },
            onDisconnect = {
                viewModel.disconnectSeerr()
                showSeerrDialog = false
            },
            onRefreshStatus = viewModel::refreshSeerrConnection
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

    ServerSwitchDialogsHost(
        state = serverSwitchDialogsState,
        savedServers = uiState.savedServers,
        activeServerId = uiState.activeServerId,
        currentServerName = uiState.serverName,
        currentServerUrl = uiState.serverUrl,
        isSwitching = serverSwitchUiState.isBusy,
        tvLayout = true,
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

internal fun createSettingsViewModel(context: Context): SettingsViewModel {
    return SettingsViewModel(
        authRepository = AuthRepositoryProvider.getInstance(context),
        mediaRepository = MediaRepositoryProvider.getInstance(context),
        preferences = Preferences(context),
        networkPreferences = NetworkPreferences(context),
        seerr = RepositorySettingsSeerrSource(SeerrRepository(context))
    )
}

@Preview(showBackground = true)
@Composable
fun SettingsPreview() {
    Settings()
}
