package com.jellycine.app.ui.screens.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.core.view.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import coil3.SingletonImageLoader
import com.jellycine.app.ui.screens.detail.*
import com.jellycine.shared.R
import com.jellycine.data.model.*
import com.jellycine.data.repository.MediaRepositoryProvider
import com.jellycine.player.core.*
import com.jellycine.player.preferences.PlayerPreferences
import com.jellycine.ui.screens.player.*
import kotlinx.coroutines.delay

private const val PLAYER_POSITION_UPDATE_MS = 250L

private fun flushImgCache(context: Context) {
    runCatching {
        SingletonImageLoader.get(context).memoryCache?.clear()
    }
}

data class PlayerUiState(
    val controlsVisible: Boolean = true,
    val currentPosition: Long = 0L,
    val bufferedPosition: Long = 0L,
    val isPlaying: Boolean = false
)

@UnstableApi
@Composable
fun PlayerScreen(
    mediaId: String,
    initialItemDetails: BaseItemDto? = null,
    preferredAudioStreamIndex: Int? = null,
    preferredSubtitleStreamIndex: Int? = null,
    modifier: Modifier = Modifier,
    onPreferredStreamIndexesChanged: (Int?, Int?) -> Unit = { _, _ -> },
    onBackPressed: (() -> Unit)? = null,
    onPlaybackCompleted: ((String) -> Unit)? = null,
    previousEpisodeId: String? = null,
    onWatchPreviousEpisode: ((String) -> Unit)? = null,
    nextEpisodeId: String? = null,
    onWatchNextEpisode: ((String) -> Unit)? = null,
    remoteMediaUrl: String? = null,
    remoteMediaTitle: String? = null
) {
    val context = LocalContext.current
    val viewModel: PlayerViewModel = viewModel {
        PlayerViewModel(MediaRepositoryProvider.getInstance(context))
    }
    val currentView = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var uiState by remember { mutableStateOf(PlayerUiState()) }
    var lifecycle by remember { mutableStateOf(Lifecycle.Event.ON_CREATE) }
    var autoHideKey by remember { mutableStateOf(0) }
    var isScrubbing by remember { mutableStateOf(false) }
    var quickSeekSeconds by remember(mediaId) { mutableIntStateOf(0) }
    var dismissedCreditsPrompt by remember(mediaId) { mutableStateOf(false) }

    val hideSystemBars = {
        (context as? Activity)?.let { act ->
            val windowInsetsController = WindowCompat.getInsetsController(act.window, act.window.decorView)
            windowInsetsController.apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }

    val resetAutoHideTimer = {
        autoHideKey++
        hideSystemBars()
    }

    var showAudioTrackDialog by remember { mutableStateOf(false) }
    var showSubtitleTrackDialog by remember { mutableStateOf(false) }
    var showStreamingQualityDialog by remember { mutableStateOf(false) }
    var showAudioTranscodingDialog by remember { mutableStateOf(false) }
    var pendingStreamingQualitySelection by remember { mutableStateOf<String?>(null) }
    var showMediaInfo by remember { mutableStateOf(false) }
    var subtitleStyleVersion by remember { mutableIntStateOf(0) }
    val mediaInfoSnapshot = remember(showMediaInfo, viewModel) {
        if (showMediaInfo) viewModel.getMediaMetadataInfo() else null
    }

    val playerState by viewModel.playerState.collectAsState()
    val preferredStreamIndexes by viewModel.preferredStreamIndexes.collectAsState()
    val sourceVideoHeight = viewModel.getSourceVideoHeight()
    val availableStreamingQualityOptions = remember(
        sourceVideoHeight,
        playerState.isVideoTranscodingAllowed
    ) {
        if (playerState.isVideoTranscodingAllowed) {
            PlayerPreferences.getStreamingQualityOptions(sourceVideoHeight)
        } else {
            listOf(PlayerPreferences.STREAMING_QUALITY_ORIGINAL)
        }
    }

    val playerPreferences = remember { PlayerPreferences(context) }
    var currentStreamingQuality by remember { mutableStateOf(playerPreferences.getStreamingQuality()) }
    val skipIntroEnabled = remember { playerPreferences.isSkipIntroEnabled() }
    var currentAudioTranscodeMode by remember {
        mutableStateOf(playerPreferences.getAudioTranscodeMode())
    }
    val seekBackwardSeconds = playerPreferences.getSeekBackwardIntervalSeconds()
    val seekForwardSeconds = playerPreferences.getSeekForwardIntervalSeconds()
    val chapterMarkersEnabled = playerPreferences.areChapterMarkersEnabled()

    DisposableEffect(Unit) {
        currentView.keepScreenOn = true
        val activity = context as? Activity
        val originalRequestedOrientation = activity?.requestedOrientation
        activity?.let { act ->
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            act.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            hideSystemBars()
        }

        onDispose {
            currentView.keepScreenOn = false
            activity?.let { act ->
                act.requestedOrientation = originalRequestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                act.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val windowInsetsController = WindowCompat.getInsetsController(act.window, act.window.decorView)
                windowInsetsController.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            lifecycle = event
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val platform = remember(context) { AndroidPlayerPlatform(context) }
    val hdrPassthrough = remember { !playerPreferences.getMpvHdrToSdrTonemapping() }
    DisposableEffect(viewModel.mpvPlayer, playerState.isHdrEnabled, hdrPassthrough) {
        platform.setHdrMode(
            viewModel.mpvPlayer != null && playerState.isHdrEnabled && hdrPassthrough
        )
        onDispose { platform.setHdrMode(false) }
    }

    var initializedMediaId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(mediaId) {
        if (initializedMediaId == mediaId) return@LaunchedEffect

        try {
            flushImgCache(context)
            if (initializedMediaId != null) {
                viewModel.releasePlayer()
            }
            uiState = uiState.copy(currentPosition = 0L, bufferedPosition = 0L, isPlaying = false)
            if (remoteMediaUrl != null) {
                viewModel.initializeRemotePlayer(context, remoteMediaUrl, remoteMediaTitle)
            } else {
                viewModel.initializePlayer(
                    context = context,
                    mediaId = mediaId,
                    initialItemDetails = initialItemDetails,
                    preferredAudioStreamIndex = preferredAudioStreamIndex,
                    preferredSubtitleStreamIndex = preferredSubtitleStreamIndex
                )
            }
            initializedMediaId = mediaId
        } catch (e: Exception) {
        }
    }

    LaunchedEffect(viewModel, onPlaybackCompleted) {
        viewModel.playbackCompletedEvents.collect { completedMediaId ->
            onPlaybackCompleted?.invoke(completedMediaId)
        }
    }

    LaunchedEffect(viewModel.exoPlayer) {
        while (true) {
            val currentPosition = viewModel.getCurrentPosition()
            val bufferedPosition = viewModel.getBufferedPosition()
            val isPlayingNow = viewModel.isPlayingNow()
            if (uiState.currentPosition != currentPosition ||
                uiState.bufferedPosition != bufferedPosition ||
                uiState.isPlaying != isPlayingNow
            ) {
                uiState = uiState.copy(
                    currentPosition = currentPosition,
                    bufferedPosition = bufferedPosition,
                    isPlaying = isPlayingNow
                )
            }
            delay(PLAYER_POSITION_UPDATE_MS)
        }
    }

    LaunchedEffect(
        initializedMediaId,
        preferredStreamIndexes.audioStreamIndex,
        preferredStreamIndexes.subtitleStreamIndex
    ) {
        if (initializedMediaId == mediaId) {
            onPreferredStreamIndexesChanged(
                preferredStreamIndexes.audioStreamIndex,
                preferredStreamIndexes.subtitleStreamIndex
            )
        }
    }

    LaunchedEffect(playerState.currentAudioTranscodeMode) {
        currentAudioTranscodeMode = playerState.currentAudioTranscodeMode
    }

    val hasPlaybackSettings = playerState.isVideoTranscodingAllowed ||
        playerState.isAudioTranscodingAllowed
    val playbackDuration = viewModel.getDuration()
    val chapterMarkers = if (chapterMarkersEnabled) playerState.chapterMarkers else emptyList()
    val canWatchNextEpisode = !nextEpisodeId.isNullOrBlank() && onWatchNextEpisode != null
    val activeSkippableSegment = remember(
        skipIntroEnabled,
        playerState.recapStartMs,
        playerState.recapEndMs,
        playerState.introStartMs,
        playerState.introEndMs,
        playerState.creditsStartMs,
        playerState.creditsEndMs,
        playerState.previewStartMs,
        playerState.previewEndMs,
        playbackDuration,
        canWatchNextEpisode,
        uiState.currentPosition
    ) {
        if (!skipIntroEnabled) {
            null
        } else {
            playerState.findActiveSkippableSegment(
                positionMs = uiState.currentPosition,
                durationMs = playbackDuration,
                creditsFallbackMs = if (canWatchNextEpisode) PlayerConstants.CREDITS_FALLBACK_DURATION else 0L
            )
        }
    }
    val activeCreditsSegment = activeSkippableSegment?.takeIf {
        it.type == SkippableSegmentType.CREDITS
    }
    val canWatchPreviousEpisode = !previousEpisodeId.isNullOrBlank() && onWatchPreviousEpisode != null
    var nextEpisodeButtonProgress by remember(
        activeCreditsSegment?.startMs,
        activeCreditsSegment?.endMs,
        canWatchNextEpisode,
        dismissedCreditsPrompt
    ) {
        mutableFloatStateOf(0f)
    }

    LaunchedEffect(activeCreditsSegment?.startMs, activeCreditsSegment?.endMs) {
        if (activeCreditsSegment == null) {
            dismissedCreditsPrompt = false
        }
    }

    LaunchedEffect(
        activeCreditsSegment?.startMs,
        activeCreditsSegment?.endMs,
        canWatchNextEpisode,
        dismissedCreditsPrompt
    ) {
        nextEpisodeButtonProgress = 0f

        if (activeCreditsSegment == null || !canWatchNextEpisode || dismissedCreditsPrompt) {
            return@LaunchedEffect
        }

        val startNanos = withFrameNanos { it }
        while (nextEpisodeButtonProgress < 1f) {
            val elapsedMs = (withFrameNanos { it } - startNanos) / 1_000_000L
            nextEpisodeButtonProgress =
                (elapsedMs.toFloat() / PlayerConstants.NEXT_EPISODE_AUTOPLAY_DELAY.toFloat())
                    .coerceAtMost(1f)
        }

        nextEpisodeButtonProgress = 1f
        nextEpisodeId
            ?.takeIf { it.isNotBlank() }
            ?.let { onWatchNextEpisode?.invoke(it) }
    }

    LaunchedEffect(
        initializedMediaId,
        nextEpisodeId,
        activeCreditsSegment != null,
        canWatchNextEpisode,
        dismissedCreditsPrompt,
        preferredStreamIndexes.audioStreamIndex,
        preferredStreamIndexes.subtitleStreamIndex
    ) {
        viewModel.updateNextEpisodeCache(
            context = context,
            nextEpisodeId = nextEpisodeId.takeIf {
                initializedMediaId == mediaId &&
                    activeCreditsSegment != null &&
                    canWatchNextEpisode &&
                    !dismissedCreditsPrompt
            },
            preferredAudioStreamIndex = preferredStreamIndexes.audioStreamIndex,
            preferredSubtitleStreamIndex = preferredStreamIndexes.subtitleStreamIndex
        )
    }

    val restartPlayback: (Int?) -> Unit = { subtitleStreamIndex ->
        val resumePositionMs = viewModel.getCurrentPosition()
        val shouldResumePlaying = viewModel.isPlayingNow()
        val preferredAudio = preferredStreamIndexes.audioStreamIndex
        val preferredSubtitle = subtitleStreamIndex ?: preferredStreamIndexes.subtitleStreamIndex

        uiState = uiState.copy(controlsVisible = true)
        viewModel.releasePlayer()
        initializedMediaId = null
        viewModel.initializePlayer(
            context = context,
            mediaId = mediaId,
            initialItemDetails = initialItemDetails,
            preferredAudioStreamIndex = preferredAudio,
            preferredSubtitleStreamIndex = preferredSubtitle,
            initialSeekPositionMs = resumePositionMs,
            startPlayback = shouldResumePlaying
        )
        initializedMediaId = mediaId
    }

    val applyPlaybackSettingsSelection: (String, AudioTranscodeMode) -> Unit = applyPlaybackSettingsSelection@{ quality, audioMode ->
        val selectedQuality = quality.trim()
        val qualityChanged = selectedQuality.isNotEmpty() && selectedQuality != currentStreamingQuality
        val audioModeChanged = audioMode != currentAudioTranscodeMode

        pendingStreamingQualitySelection = null
        showStreamingQualityDialog = false
        showAudioTranscodingDialog = false

        if (selectedQuality.isEmpty()) return@applyPlaybackSettingsSelection

        playerPreferences.setStreamingQuality(selectedQuality)
        currentStreamingQuality = playerPreferences.getStreamingQuality()
        playerPreferences.setAudioTranscodeMode(audioMode)
        currentAudioTranscodeMode = playerPreferences.getAudioTranscodeMode()

        if (!qualityChanged && !audioModeChanged) {
            return@applyPlaybackSettingsSelection
        }

        restartPlayback(null)
    }

    val applyStreamingQualitySelection: (String) -> Unit = { selectedQuality ->
        if (!playerState.isVideoTranscodingAllowed) {
            pendingStreamingQualitySelection = null
            showAudioTranscodingDialog = false
            showStreamingQualityDialog = false
        } else {
            val selection = selectedQuality.trim()
            if (selection.isEmpty()) {
                pendingStreamingQualitySelection = null
                showAudioTranscodingDialog = false
                showStreamingQualityDialog = false
            } else {
                val needsAudioPrompt = playerState.isAudioTranscodingAllowed

                if (needsAudioPrompt) {
                    pendingStreamingQualitySelection = selection
                    showStreamingQualityDialog = false
                    showAudioTranscodingDialog = true
                } else {
                    applyPlaybackSettingsSelection(selection, currentAudioTranscodeMode)
                }
            }
        }
    }


    LaunchedEffect(
        uiState.controlsVisible,
        showAudioTrackDialog,
        showSubtitleTrackDialog,
        showStreamingQualityDialog,
        showAudioTranscodingDialog,
        showMediaInfo
    ) {
        if (
            uiState.controlsVisible ||
            showAudioTrackDialog ||
            showSubtitleTrackDialog ||
            showStreamingQualityDialog ||
            showAudioTranscodingDialog ||
            showMediaInfo
        ) {
            hideSystemBars()
        }
    }

    LaunchedEffect(
        playerState.isVideoTranscodingAllowed,
        playerState.isAudioTranscodingAllowed
    ) {
        if (!playerState.isVideoTranscodingAllowed) {
            pendingStreamingQualitySelection = null
            showAudioTranscodingDialog = false
            showStreamingQualityDialog = false
        }
        if (!playerState.isAudioTranscodingAllowed) {
            pendingStreamingQualitySelection = null
            showAudioTranscodingDialog = false
        }
    }

    val dialogboxOpen = showAudioTrackDialog || showSubtitleTrackDialog ||
        showStreamingQualityDialog || showAudioTranscodingDialog || showMediaInfo
    val showControls = uiState.controlsVisible && !dialogboxOpen
    val skipPromptVisible = !dialogboxOpen &&
        activeSkippableSegment != null &&
        activeSkippableSegment.type != SkippableSegmentType.CREDITS
    val creditsPromptVisible = activeCreditsSegment != null &&
        !dismissedCreditsPrompt &&
        !dialogboxOpen
    val promptVisible = skipPromptVisible || creditsPromptVisible

    val rootFocusRequester = remember { FocusRequester() }
    val promptFocusRequester = remember { FocusRequester() }
    val controlFocusRequesters = remember {
        PlayerControl.entries.associateWith { FocusRequester() }
    }
    val playPauseFocusRequester = controlFocusRequesters.getValue(PlayerControl.PLAY_PAUSE)
    var returnControl by remember(mediaId) { mutableStateOf<PlayerControl?>(null) }
    val availableReturnControl = returnControl?.takeIf {
        it != PlayerControl.SETTINGS || hasPlaybackSettings
    }
    var controlsWereShown by remember { mutableStateOf(false) }
    var backHidesControls by remember { mutableStateOf(false) }
    var controlsHaveFocus by remember { mutableStateOf(false) }

    val showControlsOverlay = {
        resetAutoHideTimer()
        quickSeekSeconds = 0
        uiState = uiState.copy(controlsVisible = true)
    }
    val hideControlsOverlay = {
        returnControl = null
        quickSeekSeconds = 0
        uiState = uiState.copy(controlsVisible = false)
    }
    val togglePlayback = {
        resetAutoHideTimer()
        if (playerState.playWhenReady) viewModel.pause() else viewModel.play()
    }

    LaunchedEffect(showControls, promptVisible, dialogboxOpen, controlsHaveFocus) {
        withFrameNanos {}
        val controlsOpened = showControls && !controlsWereShown
        controlsWereShown = showControls
        if (dialogboxOpen) return@LaunchedEffect

        val target = when {
            controlsOpened -> availableReturnControl?.let { controlFocusRequesters.getValue(it) }
                ?: promptFocusRequester.takeIf { promptVisible }
                ?: playPauseFocusRequester
            showControls -> playPauseFocusRequester.takeIf { !promptVisible && !controlsHaveFocus }
            promptVisible -> promptFocusRequester
            else -> rootFocusRequester
        }
        target?.let { runCatching { it.requestFocus() } }
    }

    LaunchedEffect(
        uiState.controlsVisible,
        playerState.hasStartedPlayback,
        autoHideKey,
        isScrubbing,
        dialogboxOpen,
        playerState.playWhenReady,
        playerState.error
    ) {
        if (
            uiState.controlsVisible &&
            playerState.hasStartedPlayback &&
            playerState.playWhenReady &&
            playerState.error == null &&
            !isScrubbing &&
            !dialogboxOpen
        ) {
            delay(PlayerConstants.CONTROLS_AUTO_HIDE_DELAY)
            hideControlsOverlay()
        }
    }

    LaunchedEffect(quickSeekSeconds, autoHideKey) {
        if (quickSeekSeconds != 0) {
            delay(PlayerConstants.CONTROLS_AUTO_HIDE_DELAY)
            quickSeekSeconds = 0
        }
    }

    BackHandler {
        when {
            dialogboxOpen -> {
                showAudioTrackDialog = false
                showSubtitleTrackDialog = false
                showStreamingQualityDialog = false
                showAudioTranscodingDialog = false
                showMediaInfo = false
            }
            showControls || quickSeekSeconds != 0 -> hideControlsOverlay()
            else -> {
                viewModel.releasePlayer()
                onBackPressed?.invoke()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Back && !dialogboxOpen) {
                    if (event.type == KeyEventType.KeyDown && showControls) {
                        backHidesControls = true
                        hideControlsOverlay()
                        return@onPreviewKeyEvent true
                    }
                    if (event.type == KeyEventType.KeyUp && backHidesControls) {
                        backHidesControls = false
                        return@onPreviewKeyEvent true
                    }
                }
                if (event.type != KeyEventType.KeyDown || dialogboxOpen) {
                    return@onPreviewKeyEvent false
                }

                when {
                    event.key == Key.Spacebar || event.key == Key.MediaPlayPause -> {
                        togglePlayback()
                        true
                    }
                    showControls -> {
                        resetAutoHideTimer()
                        false
                    }
                    promptVisible -> when (event.key) {
                        Key.DirectionUp, Key.DirectionDown -> {
                            returnControl = PlayerControl.PLAY_PAUSE
                            showControlsOverlay()
                            true
                        }
                        else -> false
                    }
                    else -> when (event.key) {
                        Key.Enter, Key.NumPadEnter, Key.DirectionCenter,
                        Key.DirectionUp, Key.DirectionDown -> {
                            showControlsOverlay()
                            true
                        }
                        Key.DirectionLeft -> {
                            resetAutoHideTimer()
                            viewModel.seekBackward()
                            quickSeekSeconds = quickSeekSeconds.coerceAtMost(0) - seekBackwardSeconds
                            true
                        }
                        Key.DirectionRight -> {
                            resetAutoHideTimer()
                            viewModel.seekForward()
                            quickSeekSeconds = quickSeekSeconds.coerceAtLeast(0) + seekForwardSeconds
                            true
                        }
                        else -> false
                    }
                }
            }
            .focusable()
    ) {
        VideoSurface(
            player = viewModel.exoPlayer,
            mpvPlayer = viewModel.mpvPlayer,
            lifecycle = lifecycle,
            resizeMode = viewModel.getCurrentResizeMode(),
            subtitleStyleVersion = subtitleStyleVersion,
            onToggleControls = {
                if (uiState.controlsVisible) hideControlsOverlay() else showControlsOverlay()
            },
            modifier = Modifier.fillMaxSize()
        )

        if (showControls) {
            val subtitlesTitle = stringResource(R.string.player_dialog_subtitles_title)
            val audioTitle = stringResource(R.string.player_dialog_audio_title)
            ControlsOverlay(
                title = playerState.mediaTitle,
                mediaLogoUrl = playerState.mediaLogoUrl,
                seasonEpisodeLabel = playerState.seasonEpisodeLabel,
                chapterMarkers = chapterMarkers,
                isPlaying = playerState.playWhenReady && playerState.error == null,
                isLoading = playerState.isLoading,
                currentPosition = uiState.currentPosition,
                bufferedPosition = uiState.bufferedPosition,
                duration = playbackDuration,
                onPlayPause = togglePlayback,
                onSeek = { progress ->
                    resetAutoHideTimer()
                    viewModel.seekToProgress(progress)
                },
                onScrubStateChange = { scrubbing ->
                    isScrubbing = scrubbing
                    resetAutoHideTimer()
                },
                hdrLabel = playerState.hdrFormat.takeIf { it.isNotBlank() },
                isSpatialAudioEnabled = playerState.isSpatialAudioEnabled,
                subtitleLabel = playerState.currentSubtitleTrack
                    ?.let { subtitleTrackOption(it, subtitlesTitle).title }
                    ?: "Off",
                audioLabel = playerState.currentAudioTrack
                    ?.let { audioTrackOption(it, audioTitle).title }
                    .orEmpty(),
                aspectRatioLabel = playerState.aspectRatioMode,
                settingsLabel = if (playerState.isVideoTranscodingAllowed) "Quality" else "Transcoding",
                settingsValue = if (playerState.isVideoTranscodingAllowed) {
                    currentStreamingQuality
                } else {
                    currentAudioTranscodeMode.displayName
                },
                onShowMediaInfo = {
                    resetAutoHideTimer()
                    returnControl = PlayerControl.MEDIA_INFO
                    showMediaInfo = true
                },
                showPlaybackSettingsButton = hasPlaybackSettings,
                onShowPlaybackSettings = {
                    resetAutoHideTimer()
                    returnControl = PlayerControl.SETTINGS
                    if (playerState.isVideoTranscodingAllowed) {
                        showStreamingQualityDialog = true
                    } else if (playerState.isAudioTranscodingAllowed) {
                        pendingStreamingQualitySelection = null
                        showAudioTranscodingDialog = true
                    }
                },
                onShowAudioTrackSelection = {
                    resetAutoHideTimer()
                    returnControl = PlayerControl.AUDIO
                    showAudioTrackDialog = true
                },
                onShowSubtitleTrackSelection = {
                    resetAutoHideTimer()
                    returnControl = PlayerControl.SUBTITLES
                    showSubtitleTrackDialog = true
                },
                onCycleAspectRatio = {
                    resetAutoHideTimer()
                    viewModel.cycleAspectRatio()
                },
                onSeekBackward = {
                    resetAutoHideTimer()
                    viewModel.seekBackward()
                },
                onSeekForward = {
                    resetAutoHideTimer()
                    viewModel.seekForward()
                },
                canPlayPreviousEpisode = canWatchPreviousEpisode,
                canPlayNextEpisode = canWatchNextEpisode,
                onPlayPreviousEpisode = {
                    resetAutoHideTimer()
                    previousEpisodeId
                        ?.takeIf { it.isNotBlank() }
                        ?.let { onWatchPreviousEpisode?.invoke(it) }
                },
                onPlayNextEpisode = {
                    resetAutoHideTimer()
                    nextEpisodeId
                        ?.takeIf { it.isNotBlank() }
                        ?.let { onWatchNextEpisode?.invoke(it) }
                },
                seekBackwardSeconds = seekBackwardSeconds,
                seekForwardSeconds = seekForwardSeconds,
                controlFocusRequesters = controlFocusRequesters,
                promptFocusRequester = if (promptVisible) promptFocusRequester else FocusRequester.Default,
                returnControl = availableReturnControl,
                modifier = Modifier
                    .fillMaxSize()
                    .onFocusChanged { controlsHaveFocus = it.hasFocus }
            )
        } else if (quickSeekSeconds != 0 && !dialogboxOpen) {
            QuickSeekOverlay(
                seekSeconds = quickSeekSeconds,
                currentPosition = uiState.currentPosition,
                bufferedPosition = uiState.bufferedPosition,
                duration = playbackDuration,
                chapterMarkers = chapterMarkers
            )
        }

        playerState.error?.takeIf { !dialogboxOpen }?.let { message ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = if (showControls) 96.dp else 0.dp)
                    .padding(horizontal = 48.dp)
                    .background(Color.Black.copy(alpha = 0.73f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "This video can't be played",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = message,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        val promptModifier = Modifier.focusProperties {
            if (showControls) up = playPauseFocusRequester
        }

        val promptPlacement = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 48.dp, bottom = if (showControls) 150.dp else 56.dp)

        AnimatedVisibility(
            visible = skipPromptVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = promptPlacement
        ) {
            PromptButton(
                label = stringResource(
                    when (activeSkippableSegment?.type) {
                        SkippableSegmentType.RECAP -> R.string.player_skip_recap
                        SkippableSegmentType.PREVIEW -> R.string.player_skip_preview
                        else -> R.string.player_skip_intro
                    }
                ),
                onClick = {
                    resetAutoHideTimer()
                    activeSkippableSegment?.seekToMs?.let(viewModel::seekTo)
                },
                modifier = promptModifier.focusRequester(promptFocusRequester)
            )
        }

        AnimatedVisibility(
            visible = creditsPromptVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = promptPlacement
        ) {
            Row(
                modifier = Modifier.keepHorizontalFocus(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PromptButton(
                    label = stringResource(R.string.player_watch_credits),
                    onClick = {
                        dismissedCreditsPrompt = true
                        hideControlsOverlay()
                    },
                    modifier = if (canWatchNextEpisode) {
                        promptModifier
                    } else {
                        promptModifier.focusRequester(promptFocusRequester)
                    }
                )

                if (canWatchNextEpisode) {
                    var isFocused by remember { mutableStateOf(false) }
                    val watchNextEpisode = {
                        resetAutoHideTimer()
                        nextEpisodeId
                            ?.takeIf { it.isNotBlank() }
                            ?.let { onWatchNextEpisode?.invoke(it) }
                        Unit
                    }
                    NextEpisodeProgressPill(
                        label = stringResource(R.string.player_watch_next_episode),
                        progressFraction = { nextEpisodeButtonProgress },
                        onClick = watchNextEpisode,
                        modifier = promptModifier
                            .height(40.dp)
                            .focusRequester(promptFocusRequester)
                            .then(focusLift(isFocused, scale = 1.07f))
                            .onFocusChanged { isFocused = it.isFocused }
                            .onSelectKey(watchNextEpisode)
                            .border(
                                width = 2.dp,
                                color = if (isFocused) Color.White else Color.Transparent,
                                shape = CircleShape
                            )
                    )
                }
            }
        }

        AudioTrackSelectionDialog(
            isVisible = showAudioTrackDialog,
            audioTracks = playerState.availableAudioTracks,
            currentAudioTrack = playerState.currentAudioTrack,
            onTrackSelected = { trackId ->
                viewModel.selectAudioTrack(trackId)
                showAudioTrackDialog = false
            }
        )

        SubtitleTrackSelectionDialog(
            isVisible = showSubtitleTrackDialog,
            itemId = mediaId.takeIf { remoteMediaUrl == null },
            subtitleTracks = playerState.availableSubtitleTracks,
            currentSubtitleTrack = playerState.currentSubtitleTrack,
            onTrackSelected = { trackId ->
                viewModel.selectSubtitleTrack(trackId)
                showSubtitleTrackDialog = false
            },
            onSubtitleDownloaded = { streamIndex ->
                if (streamIndex != null) {
                    playerPreferences.setPreferredSubtitleStreamIndex(mediaId, streamIndex)
                    showSubtitleTrackDialog = false
                }
                restartPlayback(streamIndex)
            },
            onStyleChanged = {
                subtitleStyleVersion++
                viewModel.mpvPlayer?.applySubtitlePreferences()
            }
        )

        StreamingQualitySelectionDialog(
            isVisible = showStreamingQualityDialog && playerState.isVideoTranscodingAllowed,
            qualityOptions = availableStreamingQualityOptions,
            currentQuality = currentStreamingQuality,
            onQualitySelected = applyStreamingQualitySelection
        )

        AudioTranscodingModeDialog(
            isVisible = showAudioTranscodingDialog && playerState.isAudioTranscodingAllowed,
            currentMode = currentAudioTranscodeMode,
            onModeSelected = { selectedMode ->
                val targetQuality = pendingStreamingQualitySelection ?: currentStreamingQuality
                applyPlaybackSettingsSelection(targetQuality, selectedMode)
            }
        )

        if (playerState.isLoading && !dialogboxOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.3f)),
                contentAlignment = Alignment.Center
            ) {
                if (!showControls) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(48.dp)
                    )
                }
            }
        }

        if (showMediaInfo) {
            mediaInfoSnapshot?.let { mediaInfo ->
                MediaInfoDialog(mediaInfo = mediaInfo)
            }
        }
    }
}

@Composable
private fun PromptButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .then(focusLift(isFocused, scale = 1.07f))
            .onFocusChanged { isFocused = it.isFocused }
            .onSelectKey(onClick)
            .focusable()
            .background(
                color = if (isFocused) Color.White else Color.Black.copy(alpha = 0.73f),
                shape = CircleShape
            )
            .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
            .height(40.dp)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isFocused) Color.Black else Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
