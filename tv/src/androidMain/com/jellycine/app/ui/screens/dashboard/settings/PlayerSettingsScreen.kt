package com.jellycine.app.ui.screens.dashboard.settings

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jellycine.data.repository.MediaRepositoryProvider
import com.jellycine.player.preferences.PlayerPreferences
import com.jellycine.shared.R
import com.jellycine.ui.screens.dashboard.settings.PlayerSettingsViewModel

private val DecodingColor = SettingsPalette.Blue
private val TranscodingColor = SettingsPalette.Purple
private val VideoColor = Color(0xFFF97316)
private val CacheColor = SettingsPalette.Cyan

private val DecoderPriorities = listOf(
    PlayerPreferences.DECODER_PRIORITY_HARDWARE,
    PlayerPreferences.DECODER_PRIORITY_SOFTWARE,
    PlayerPreferences.DECODER_PRIORITY_AUTO
)

private val SeekIntervals =
    (PlayerPreferences.MIN_SEEK_INTERVAL_SECONDS..PlayerPreferences.MAX_SEEK_INTERVAL_SECONDS step
        PlayerPreferences.SEEK_INTERVAL_STEP_SECONDS).toList()

private enum class PlayerStepper { CACHE_SIZE, CACHE_TIME }

fun createPlayerSettingsViewModel(context: Context): PlayerSettingsViewModel {
    return PlayerSettingsViewModel(
        playerPreferences = PlayerPreferences(context),
        mediaRepository = MediaRepositoryProvider.getInstance(context)
    )
}

@Composable
fun PlayerSettingsScreen() {
    val context = LocalContext.current
    val viewModel: PlayerSettingsViewModel = viewModel { createPlayerSettingsViewModel(context) }
    val uiState by viewModel.uiState.collectAsState()
    var showQualityDrawer by remember { mutableStateOf(false) }
    var stepper by remember { mutableStateOf<PlayerStepper?>(null) }
    val seekingColor = MaterialTheme.colorScheme.error

    val decodingGroup = SettingsGroup(
        key = "decoding",
        icon = Icons.Rounded.Speed,
        title = stringResource(R.string.player_settings_section_decoding),
        rows = listOf(
            SettingsRow(
                key = "hardware",
                icon = Icons.Rounded.Speed,
                accentColor = DecodingColor,
                title = stringResource(R.string.player_settings_hardware_acceleration),
                summary = stringResource(R.string.player_settings_hardware_acceleration_summary),
                control = SettingsControl.Toggle(uiState.hardwareDecodingEnabled),
                onClick = { viewModel.setHardwareDecodingEnabled(!uiState.hardwareDecodingEnabled) }
            ),
            SettingsRow(
                key = "async",
                icon = Icons.Rounded.Tune,
                accentColor = DecodingColor,
                title = stringResource(R.string.player_settings_async_mediacodec),
                summary = stringResource(R.string.player_settings_async_mediacodec_summary),
                control = SettingsControl.Toggle(uiState.asyncMediaCodecEnabled),
                enabled = uiState.hardwareDecodingEnabled,
                onClick = { viewModel.setAsyncMediaCodecEnabled(!uiState.asyncMediaCodecEnabled) }
            )
        )
    )

    val transcodingRows = listOfNotNull(
        if (uiState.isVideoTranscodingAllowed) {
            SettingsRow(
                key = "quality",
                icon = Icons.Rounded.HighQuality,
                accentColor = TranscodingColor,
                title = stringResource(R.string.player_settings_streaming_quality),
                value = uiState.streamingQuality,
                control = SettingsControl.Picker,
                onClick = { showQualityDrawer = true }
            )
        } else {
            null
        },
        if (uiState.isAudioTranscodingAllowed) {
            SettingsRow(
                key = "audio",
                icon = Icons.Rounded.AudioFile,
                accentColor = TranscodingColor,
                title = stringResource(R.string.player_settings_audio_quality),
                value = uiState.audioTranscodeMode,
                control = SettingsControl.Cycle,
                onClick = {
                    viewModel.setAudioTranscodeMode(
                        PlayerPreferences.AUDIO_TRANSCODE_MODE_OPTIONS.after(uiState.audioTranscodeMode)
                    )
                }
            )
        } else {
            null
        }
    )
    val transcodingGroup = SettingsGroup(
        key = "transcoding",
        icon = Icons.Rounded.HighQuality,
        title = stringResource(R.string.player_settings_section_transcoding),
        rows = transcodingRows
    )

    val videoGroup = SettingsGroup(
        key = "video",
        icon = Icons.Rounded.VideoSettings,
        title = stringResource(R.string.player_settings_section_video),
        rows = listOf(
            SettingsRow(
                key = "decoder",
                icon = Icons.Rounded.VideoSettings,
                accentColor = VideoColor,
                title = stringResource(R.string.player_settings_decoder_priority),
                value = decoderPriorityLabel(uiState.decoderPriority),
                control = SettingsControl.Cycle,
                onClick = { viewModel.setDecoderPriority(DecoderPriorities.after(uiState.decoderPriority)) }
            ),
            SettingsRow(
                key = "maximized",
                icon = Icons.Rounded.Fullscreen,
                accentColor = VideoColor,
                title = stringResource(R.string.player_settings_start_maximized),
                summary = stringResource(R.string.player_settings_start_maximized_summary),
                control = SettingsControl.Toggle(uiState.startMaximized),
                onClick = { viewModel.setStartMaximized(!uiState.startMaximized) }
            )
        )
    )

    val seekingGroup = SettingsGroup(
        key = "seeking",
        icon = Icons.Rounded.FastForward,
        title = stringResource(R.string.player_settings_section_seeking),
        rows = listOf(
            SettingsRow(
                key = "skip_intro",
                icon = Icons.Rounded.SkipNext,
                accentColor = seekingColor,
                title = stringResource(R.string.player_settings_skip_intro),
                summary = stringResource(R.string.player_settings_skip_intro_summary),
                control = SettingsControl.Toggle(uiState.skipIntroEnabled),
                onClick = { viewModel.setSkipIntroEnabled(!uiState.skipIntroEnabled) }
            ),
            SettingsRow(
                key = "chapters",
                icon = Icons.Rounded.Schedule,
                accentColor = seekingColor,
                title = stringResource(R.string.player_settings_chapter_markers),
                summary = stringResource(R.string.player_settings_chapter_markers_summary),
                control = SettingsControl.Toggle(uiState.chapterMarkersEnabled),
                onClick = { viewModel.setChapterMarkersEnabled(!uiState.chapterMarkersEnabled) }
            ),
            SettingsRow(
                key = "seek_backward",
                icon = Icons.Rounded.FastRewind,
                accentColor = seekingColor,
                title = stringResource(R.string.player_settings_seek_backward),
                summary = stringResource(R.string.player_settings_seek_backward_summary),
                value = stringResource(
                    R.string.player_settings_seek_interval_value,
                    uiState.seekBackwardIntervalSeconds
                ),
                control = SettingsControl.Cycle,
                onClick = {
                    viewModel.setSeekBackwardIntervalSeconds(
                        SeekIntervals.after(uiState.seekBackwardIntervalSeconds)
                    )
                }
            ),
            SettingsRow(
                key = "seek_forward",
                icon = Icons.Rounded.FastForward,
                accentColor = seekingColor,
                title = stringResource(R.string.player_settings_seek_forward),
                summary = stringResource(R.string.player_settings_seek_forward_summary),
                value = stringResource(
                    R.string.player_settings_seek_interval_value,
                    uiState.seekForwardIntervalSeconds
                ),
                control = SettingsControl.Cycle,
                onClick = {
                    viewModel.setSeekForwardIntervalSeconds(
                        SeekIntervals.after(uiState.seekForwardIntervalSeconds)
                    )
                }
            )
        )
    )

    val cacheGroup = SettingsGroup(
        key = "cache",
        icon = Icons.Rounded.Storage,
        title = stringResource(R.string.player_settings_section_player_cache),
        rows = listOf(
            SettingsRow(
                key = "next_episode",
                icon = Icons.Rounded.SkipNext,
                accentColor = CacheColor,
                title = stringResource(R.string.cache_settings_cache_next_episode),
                summary = stringResource(R.string.cache_settings_cache_next_episode_summary),
                control = SettingsControl.Toggle(uiState.cacheNextEpisodeEnabled),
                onClick = { viewModel.setCacheNextEpisodeEnabled(!uiState.cacheNextEpisodeEnabled) }
            ),
            SettingsRow(
                key = "cache_size",
                icon = Icons.Rounded.Storage,
                accentColor = CacheColor,
                title = stringResource(R.string.player_settings_player_cache_size),
                summary = stringResource(R.string.player_settings_player_cache_size_summary),
                value = stringResource(
                    R.string.player_settings_player_cache_size_value,
                    uiState.playerCacheSizeMb
                ),
                control = SettingsControl.Picker,
                onClick = { stepper = PlayerStepper.CACHE_SIZE }
            ),
            SettingsRow(
                key = "cache_time",
                icon = Icons.Rounded.Schedule,
                accentColor = CacheColor,
                title = stringResource(R.string.player_settings_player_cache_time),
                summary = stringResource(R.string.player_settings_player_cache_time_summary),
                value = stringResource(
                    R.string.player_settings_player_cache_time_value,
                    uiState.playerCacheTimeSeconds
                ),
                control = SettingsControl.Picker,
                onClick = { stepper = PlayerStepper.CACHE_TIME }
            )
        )
    )

    SettingsPage(
        title = stringResource(R.string.player_settings_title),
        groups = listOfNotNull(
            decodingGroup,
            transcodingGroup.takeIf { transcodingRows.isNotEmpty() },
            videoGroup,
            seekingGroup,
            cacheGroup
        )
    )

    if (showQualityDrawer) {
        SettingsOptionDrawer(
            title = stringResource(R.string.player_settings_streaming_quality),
            options = PlayerPreferences.STREAMING_QUALITY_OPTIONS,
            selected = uiState.streamingQuality,
            onSelected = { quality ->
                viewModel.setStreamingQuality(quality)
                showQualityDrawer = false
            },
            onDismiss = { showQualityDrawer = false }
        )
    }

    when (stepper) {
        PlayerStepper.CACHE_SIZE -> SettingsStepperDrawer(
            title = stringResource(R.string.player_settings_player_cache_size),
            summary = stringResource(R.string.player_settings_player_cache_size_summary),
            value = uiState.playerCacheSizeMb,
            valueRange = PlayerPreferences.MIN_PLAYER_CACHE_SIZE_MB..PlayerPreferences.MAX_PLAYER_CACHE_SIZE_MB,
            step = PlayerPreferences.PLAYER_CACHE_SIZE_STEP_MB,
            defaultValue = PlayerPreferences.DEFAULT_PLAYER_CACHE_SIZE_MB,
            valueLabel = { stringResource(R.string.player_settings_player_cache_size_value, it) },
            onValueChange = viewModel::setPlayerCacheSizeMb,
            onDismiss = { stepper = null }
        )
        PlayerStepper.CACHE_TIME -> SettingsStepperDrawer(
            title = stringResource(R.string.player_settings_player_cache_time),
            summary = stringResource(R.string.player_settings_player_cache_time_summary),
            value = uiState.playerCacheTimeSeconds,
            valueRange = PlayerPreferences.MIN_PLAYER_CACHE_TIME_SECONDS..PlayerPreferences.MAX_PLAYER_CACHE_TIME_SECONDS,
            step = PlayerPreferences.PLAYER_CACHE_TIME_STEP_SECONDS,
            defaultValue = PlayerPreferences.DEFAULT_PLAYER_CACHE_TIME_SECONDS,
            valueLabel = { stringResource(R.string.player_settings_player_cache_time_value, it) },
            onValueChange = viewModel::setPlayerCacheTimeSeconds,
            onDismiss = { stepper = null }
        )
        null -> Unit
    }
}

@Preview(showBackground = true)
@Composable
fun PlayerSettingsScreenPreview() {
    PlayerSettingsScreen()
}

@Composable
private fun decoderPriorityLabel(value: String): String {
    return when (value) {
        PlayerPreferences.DECODER_PRIORITY_HARDWARE -> stringResource(R.string.player_settings_decoder_priority_hardware_first)
        PlayerPreferences.DECODER_PRIORITY_SOFTWARE -> stringResource(R.string.player_settings_decoder_priority_software_first)
        else -> stringResource(R.string.settings_auto)
    }
}
