package com.jellycine.app.ui.screens.dashboard.settings

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jellycine.data.repository.MediaRepositoryProvider
import com.jellycine.player.preferences.PlayerPreferences
import com.jellycine.shared.R
import com.jellycine.ui.screens.dashboard.settings.*
import com.jellycine.ui.theme.AppColors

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
    val choice = remember { mutableStateOf<OptionChoice?>(null) }
    var stepper by remember { mutableStateOf<PlayerStepper?>(null) }
    val seekingColor = MaterialTheme.colorScheme.error
    val mpvActive = uiState.playerEngine == PlayerPreferences.PLAYER_ENGINE_MPV

    fun toggleRow(
        key: String,
        icon: ImageVector,
        title: String,
        summary: String,
        checked: Boolean,
        enabled: Boolean = true,
        onChange: (Boolean) -> Unit
    ) = SettingsRow(
        key = key,
        icon = icon,
        accentColor = AppColors.Amber,
        title = title,
        summary = summary,
        control = SettingsControl.Toggle(checked),
        enabled = enabled,
        onClick = { onChange(!checked) }
    )

    val engineRow = SettingsRow(
        key = "engine",
        icon = Icons.Rounded.VideoSettings,
        accentColor = AppColors.Orange,
        title = stringResource(R.string.player_settings_player_engine),
        value = uiState.playerEngine,
        control = SettingsControl.Cycle,
        onClick = {
            viewModel.setPlayerEngine(PlayerPreferences.PLAYER_ENGINE_OPTIONS.after(uiState.playerEngine))
        }
    )
    val playerGroup = SettingsGroup(
        key = "player",
        icon = Icons.Rounded.PlayCircle,
        title = stringResource(R.string.player_settings_section_player),
        rows = listOfNotNull(
            engineRow,
            choiceRow(
                key = "mpv_decoder",
                icon = Icons.Rounded.Speed,
                accentColor = AppColors.Orange,
                title = stringResource(R.string.player_settings_mpv_hardware_decoding),
                value = AndroidHardwareDecodingOptions.labelFor(uiState.mpvHardwareDecoding),
                options = AndroidHardwareDecodingOptions.map { it.value to it.label },
                selected = uiState.mpvHardwareDecoding,
                choice = choice,
                onSelected = viewModel::setMpvHardwareDecoding
            ).takeIf { mpvActive },
            choiceRow(
                key = "mpv_video_output",
                icon = Icons.Rounded.VideoSettings,
                accentColor = AppColors.Orange,
                title = stringResource(R.string.player_settings_mpv_video_output),
                value = uiState.mpvVideoOutput,
                options = PlayerPreferences.MPV_VIDEO_OUTPUT_OPTIONS.map { it to it },
                selected = uiState.mpvVideoOutput,
                choice = choice,
                onSelected = viewModel::setMpvVideoOutput
            ).takeIf { mpvActive },
            choiceRow(
                key = "mpv_audio_output",
                icon = Icons.Rounded.AudioFile,
                accentColor = AppColors.Orange,
                title = stringResource(R.string.player_settings_mpv_audio_output),
                value = AndroidAudioOutputOptions.labelFor(uiState.mpvAudioOutput),
                options = AndroidAudioOutputOptions.map { it.value to it.label },
                selected = uiState.mpvAudioOutput,
                choice = choice,
                onSelected = viewModel::setMpvAudioOutput
            ).takeIf { mpvActive }
        )
    )

    val renderingGroup = SettingsGroup(
        key = "rendering",
        icon = Icons.Rounded.Tune,
        title = "Rendering",
        rows = listOf(
            choiceRow(
                key = "upscale",
                icon = Icons.Rounded.Tune,
                accentColor = AppColors.Amber,
                title = "Upscale Filter",
                value = uiState.mpvUpscaleFilter,
                options = PlayerPreferences.MPV_UPSCALE_FILTER_OPTIONS.map { it to it },
                selected = uiState.mpvUpscaleFilter,
                choice = choice,
                onSelected = viewModel::setMpvUpscaleFilter
            ),
            choiceRow(
                key = "downscale",
                icon = Icons.Rounded.Tune,
                accentColor = AppColors.Amber,
                title = "Downscale Filter",
                value = uiState.mpvDownscaleFilter,
                options = PlayerPreferences.MPV_DOWNSCALE_FILTER_OPTIONS.map { it to it },
                selected = uiState.mpvDownscaleFilter,
                choice = choice,
                onSelected = viewModel::setMpvDownscaleFilter
            ),
            toggleRow(
                key = "hdr_to_sdr",
                icon = Icons.Rounded.HdrOn,
                title = "HDR to SDR Tonemapping",
                summary = "Tone map HDR content to SDR for accurate colors",
                checked = uiState.mpvHdrToSdrTonemapping,
                onChange = viewModel::setMpvHdrToSdrTonemapping
            ),
            choiceRow(
                key = "tone_mapping",
                icon = Icons.Rounded.Contrast,
                accentColor = AppColors.Amber,
                title = "Tone Mapping",
                value = uiState.mpvToneMapping,
                options = PlayerPreferences.MPV_TONE_MAPPING_OPTIONS.map { it to it },
                selected = uiState.mpvToneMapping,
                choice = choice,
                enabled = uiState.mpvHdrToSdrTonemapping,
                onSelected = viewModel::setMpvToneMapping
            ),
            toggleRow(
                key = "dynamic_peak",
                icon = Icons.Rounded.WbSunny,
                title = "Dynamic Brightness",
                summary = "Adapt tone mapping per scene",
                checked = uiState.mpvDynamicPeak,
                enabled = uiState.mpvHdrToSdrTonemapping,
                onChange = viewModel::setMpvDynamicPeak
            ),
            toggleRow(
                key = "smooth_motion",
                icon = Icons.Rounded.SlowMotionVideo,
                title = "Smooth Motion",
                summary = "Interpolate frames on high refresh displays",
                checked = uiState.mpvSmoothMotion,
                onChange = viewModel::setMpvSmoothMotion
            ),
            toggleRow(
                key = "deband",
                icon = Icons.Rounded.Gradient,
                title = "Deband",
                summary = "Reduce color banding in dark gradients",
                checked = uiState.mpvDeband,
                onChange = viewModel::setMpvDeband
            )
        )
    )

    val decodingGroup = SettingsGroup(
        key = "decoding",
        icon = Icons.Rounded.Speed,
        title = stringResource(R.string.player_settings_section_decoding),
        rows = listOf(
            SettingsRow(
                key = "hardware",
                icon = Icons.Rounded.Speed,
                accentColor = AppColors.Blue,
                title = stringResource(R.string.player_settings_hardware_acceleration),
                summary = stringResource(R.string.player_settings_hardware_acceleration_summary),
                control = SettingsControl.Toggle(uiState.hardwareDecodingEnabled),
                onClick = { viewModel.setHardwareDecodingEnabled(!uiState.hardwareDecodingEnabled) }
            ),
            SettingsRow(
                key = "async",
                icon = Icons.Rounded.Tune,
                accentColor = AppColors.Blue,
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
                accentColor = AppColors.Purple,
                title = stringResource(R.string.player_settings_streaming_quality),
                value = uiState.streamingQuality,
                control = SettingsControl.Picker,
                onClick = { showQualityDrawer = true }
            )
        } else {
            null
        },
        if (uiState.isAudioTranscodingAllowed) {
            choiceRow(
                key = "audio",
                icon = Icons.Rounded.AudioFile,
                accentColor = AppColors.Purple,
                title = stringResource(R.string.player_settings_audio_quality),
                value = uiState.audioTranscodeMode,
                options = PlayerPreferences.AUDIO_TRANSCODE_MODE_OPTIONS.map { it to it },
                selected = uiState.audioTranscodeMode,
                choice = choice,
                onSelected = viewModel::setAudioTranscodeMode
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
        rows = listOfNotNull(
            choiceRow(
                key = "decoder",
                icon = Icons.Rounded.VideoSettings,
                accentColor = AppColors.Orange,
                title = stringResource(R.string.player_settings_decoder_priority),
                value = decoderPriorityLabel(uiState.decoderPriority),
                options = DecoderPriorities.map { it to decoderPriorityLabel(it) },
                selected = uiState.decoderPriority,
                choice = choice,
                onSelected = viewModel::setDecoderPriority
            ).takeUnless { mpvActive },
            SettingsRow(
                key = "maximized",
                icon = Icons.Rounded.Fullscreen,
                accentColor = AppColors.Orange,
                title = stringResource(R.string.player_settings_start_maximized),
                summary = stringResource(R.string.player_settings_start_maximized_summary),
                control = SettingsControl.Toggle(uiState.startMaximized),
                onClick = { viewModel.setStartMaximized(!uiState.startMaximized) }
            )
        )
    )

    val seekIntervalOptions = SeekIntervals.map {
        it to stringResource(R.string.player_settings_seek_interval_value, it)
    }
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
            choiceRow(
                key = "seek_backward",
                icon = Icons.Rounded.FastRewind,
                accentColor = seekingColor,
                title = stringResource(R.string.player_settings_seek_backward),
                summary = stringResource(R.string.player_settings_seek_backward_summary),
                value = stringResource(
                    R.string.player_settings_seek_interval_value,
                    uiState.seekBackwardIntervalSeconds
                ),
                options = seekIntervalOptions,
                selected = uiState.seekBackwardIntervalSeconds,
                choice = choice,
                onSelected = viewModel::setSeekBackwardIntervalSeconds
            ),
            choiceRow(
                key = "seek_forward",
                icon = Icons.Rounded.FastForward,
                accentColor = seekingColor,
                title = stringResource(R.string.player_settings_seek_forward),
                summary = stringResource(R.string.player_settings_seek_forward_summary),
                value = stringResource(
                    R.string.player_settings_seek_interval_value,
                    uiState.seekForwardIntervalSeconds
                ),
                options = seekIntervalOptions,
                selected = uiState.seekForwardIntervalSeconds,
                choice = choice,
                onSelected = viewModel::setSeekForwardIntervalSeconds
            )
        )
    )

    val cacheGroup = SettingsGroup(
        key = "cache",
        icon = Icons.Rounded.Storage,
        title = stringResource(R.string.player_settings_section_player_cache),
        rows = listOfNotNull(
            SettingsRow(
                key = "next_episode",
                icon = Icons.Rounded.SkipNext,
                accentColor = AppColors.Cyan,
                title = stringResource(R.string.cache_settings_cache_next_episode),
                summary = stringResource(R.string.cache_settings_cache_next_episode_summary),
                control = SettingsControl.Toggle(uiState.cacheNextEpisodeEnabled),
                onClick = { viewModel.setCacheNextEpisodeEnabled(!uiState.cacheNextEpisodeEnabled) }
            ).takeUnless { mpvActive },
            SettingsRow(
                key = "cache_size",
                icon = Icons.Rounded.Storage,
                accentColor = AppColors.Cyan,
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
                accentColor = AppColors.Cyan,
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
            playerGroup,
            renderingGroup.takeIf { mpvActive },
            decodingGroup.takeUnless { mpvActive },
            transcodingGroup.takeIf { transcodingRows.isNotEmpty() },
            videoGroup,
            seekingGroup,
            cacheGroup
        )
    )

    OptionChoiceDrawer(choice)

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
