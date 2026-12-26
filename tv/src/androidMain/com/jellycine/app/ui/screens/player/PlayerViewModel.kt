package com.jellycine.app.ui.screens.player

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.*
import androidx.lifecycle.*
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import com.jellycine.data.model.*
import com.jellycine.data.repository.MediaRepository
import com.jellycine.detail.*
import com.jellycine.player.audio.SpatializerHelper
import com.jellycine.player.core.*
import com.jellycine.player.mpv.*
import com.jellycine.player.preferences.PlayerPreferences
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import com.jellycine.ui.screens.player.MediaMetadataInfo

/**
 * Player ViewModel
 */
@UnstableApi
class PlayerViewModel(
    private val mediaRepository: MediaRepository
) : ViewModel() {
    private companion object {
        const val MPV_FALLBACK_FIRST_FRAME_TIMEOUT_MS = 2_500L
        val MPV_FALLBACK_ERROR_CODES =
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED until
                PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED
    }

    private val _playerState = MutableStateFlow(PlayerState())
    val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()
    private val _preferredStreamIndexes = MutableStateFlow(PreferredStreamIndexes())
    val preferredStreamIndexes: StateFlow<PreferredStreamIndexes> = _preferredStreamIndexes.asStateFlow()
    private val _playbackCompletedEvents = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val playbackCompletedEvents: SharedFlow<String> = _playbackCompletedEvents.asSharedFlow()

    var exoPlayer: ExoPlayer? = null
        private set
    private var mpvController: EnginePlayerController? = null
    val mpvPlayer: MpvPlayerController?
        get() = mpvController?.engine as? MpvPlayerController
    private var mpvStateJob: Job? = null
    private var mpvWatchdogJob: Job? = null
    private var remoteTrailerJob: Job? = null

    private val trackSelectionCoordinator = PlayerTrackSelection()
    private var playbackSession = PlaybackSessionContext()
    private val playbackReporter = PlayerPlaybackReporter(
        mediaRepository = mediaRepository,
        scope = viewModelScope,
        positionProvider = { exoPlayer?.currentPosition ?: 0L },
        isPausedProvider = { exoPlayer?.playWhenReady != true },
        onError = { message, error -> Log.e("PlayerPlaybackReporter", message, error) }
    )
    private var spatializerHelper: SpatializerHelper? = null
    private var playerContext: Context? = null
    private var apiMediaStreams: List<MediaStream>? = null
    private var defaultAudioStreamIndex: Int? = null
    private var defaultSubtitleStreamIndex: Int? = null
    private var hasHandledPlaybackCompletion = false
    private var videoTranscodingAllowed: Boolean? = null
    private var audioTranscodingAllowed: Boolean? = null
    private var audioDiagnosticsSignature: String? = null
    private var communityPlaybackSegmentsJob: Job? = null
    private var currentItemDetails: BaseItemDto? = null
    private var nextEpisodePrefetchJob: Job? = null
    private var nextEpisodePrefetchSignature: String? = null
    private var hasRenderedFirstFrame = false

    fun initializePlayer(
        context: Context,
        mediaId: String,
        initialItemDetails: BaseItemDto? = null,
        preferredAudioStreamIndex: Int? = null,
        preferredSubtitleStreamIndex: Int? = null,
        initialSeekPositionMs: Long? = null,
        startPlayback: Boolean = true
    ) {
        viewModelScope.launch {
            try {
                _playerState.value = _playerState.value.copy(
                    isLoading = true,
                    isPlaying = false,
                    playWhenReady = startPlayback,
                    hasStartedPlayback = false,
                    error = null
                )
                _playerState.value = _playerState.value.copy(
                    recapStartMs = null,
                    recapEndMs = null,
                    introStartMs = null,
                    introEndMs = null,
                    creditsStartMs = null,
                    creditsEndMs = null,
                    previewStartMs = null,
                    previewEndMs = null,
                    chapterMarkers = emptyList()
                )

                playerContext = context
                hasHandledPlaybackCompletion = false
                val playerPreferences = com.jellycine.player.preferences.PlayerPreferences(context)
                val playerEngine = playerPreferences.getPlayerEngine()
                if (playerEngine == PlayerPreferences.PLAYER_ENGINE_MPV) {
                    cancelNextEpisodePrefetch()
                    startMpv(
                        context = context,
                        mediaId = mediaId,
                        itemDetails = initialItemDetails?.takeIf { it.id == mediaId },
                        streamIndexes = PreferredStreamIndexes(preferredAudioStreamIndex, preferredSubtitleStreamIndex),
                        startPositionMs = initialSeekPositionMs,
                        startPlayback = startPlayback
                    )
                    return@launch
                }
                val resolvedPreferredAudioStreamIndex = preferredAudioStreamIndex
                    ?: playerPreferences.getPreferredAudioStreamIndex(mediaId)
                val activePreferredSubtitleStreamIndex = preferredSubtitleStreamIndex
                    ?: playerPreferences.getPreferredSubtitleStreamIndex(mediaId)
                val isVideoTranscodingAllowed = isVideoTranscodingAllowedForUser()
                val isAudioTranscodingAllowed = isAudioTranscodingAllowedForUser()
                val audioTranscodeMode = if (isAudioTranscodingAllowed) {
                    playerPreferences.getAudioTranscodeMode()
                } else {
                    AudioTranscodeMode.AUTO
                }
                val maxStreamingBitrate = if (isVideoTranscodingAllowed) {
                    playerPreferences.getMaxStreamingBitrate()
                } else {
                    null
                }
                val maxStreamingHeight = if (isVideoTranscodingAllowed) {
                    playerPreferences.getStreamingQualityMaxHeight()
                } else {
                    null
                }
                trackSelectionCoordinator.resetPendingSelections(
                    preferredAudioStreamIndex = resolvedPreferredAudioStreamIndex,
                    preferredSubtitleStreamIndex = activePreferredSubtitleStreamIndex
                )
                _preferredStreamIndexes.value = PreferredStreamIndexes(
                    audioStreamIndex = resolvedPreferredAudioStreamIndex,
                    subtitleStreamIndex = activePreferredSubtitleStreamIndex
                )

                audioDiagnosticsSignature = null
                currentItemDetails = null
                cancelNextEpisodePrefetch()
                playbackReporter.reset()
                communityPlaybackSegmentsJob?.cancel()
                communityPlaybackSegmentsJob = null
                hasRenderedFirstFrame = false
                spatializerHelper = SpatializerHelper(context)

                var itemDetails: BaseItemDto? = null
                var mediaTitle: String = "Unknown Title"
                var mediaLogoUrl: String? = null
                var seasonEpisodeLabel: String? = null
                var chapterMarkers: List<ChapterMarker> = emptyList()
                var resolvedStartPositionMs: Long? = null
                var introSegment: PlaybackSegmentWindow? = null
                var primaryMediaSource: MediaSource? = null
                var sessionPlaySessionId: String? = null
                var sessionMediaSourceId: String? = null
                var sessionMediaSourceContainer: String? = null
                var sessionMediaSourceBitrateKbps: Int? = null
                var sessionPlayMethod = PlayMethod.DIRECT_PLAY
                var sessionIsOfflinePlayback = false
                var streamingMediaSource: androidx.media3.exoplayer.source.MediaSource? = null
                var mediaItem: MediaItem? = null
                var setupFailed = false

                withContext(Dispatchers.IO) {
                    // Get item details to check for resume position
                    itemDetails = if (initialItemDetails?.id == mediaId) {
                        initialItemDetails
                    } else {
                        mediaRepository.getItemById(mediaId).getOrNull()
                    }
                    currentItemDetails = itemDetails
                    val resumePositionTicks = itemDetails?.userData?.playbackPositionTicks
                    val storedResumePositionMs = if (resumePositionTicks != null && resumePositionTicks > 0) {
                        resumePositionTicks / 10000L
                    } else {
                        null
                    }
                    mediaTitle = itemDetails?.name ?: "Unknown Title"
                    val logoSourceId = when {
                        itemDetails?.imageTags?.containsKey("Logo") == true && !itemDetails.id.isNullOrBlank() -> itemDetails.id
                        !itemDetails?.parentLogoItemId.isNullOrBlank() && !itemDetails?.parentLogoImageTag.isNullOrBlank() -> itemDetails?.parentLogoItemId
                        else -> null
                    }
                    mediaLogoUrl = logoSourceId?.let { sourceId ->
                        mediaRepository.getImageUrlString(
                            itemId = sourceId,
                            imageType = "Logo",
                            width = 320,
                            quality = 90,
                            enableImageEnhancers = false
                        )
                    }
                    seasonEpisodeLabel = itemDetails?.let { item ->
                        val isEpisodeItem = item.type.equals("Episode", ignoreCase = true)
                        val season = item.parentIndexNumber
                        val episode = item.indexNumber
                        if (isEpisodeItem && season != null && episode != null) {
                            val episodeName = item.episodeTitle
                                ?.takeIf { it.isNotBlank() }
                                ?: item.name?.takeIf { it.isNotBlank() }
                            buildString {
                                append("S")
                                append(season)
                                append(":E")
                                append(episode)
                                episodeName?.let {
                                    append(" - ")
                                    append(it)
                                }
                            }
                        } else {
                            null
                        }
                    }
                    chapterMarkers = PlaybackMarkerUtils.buildChapterMarkers(itemDetails?.chapters)
                    resolvedStartPositionMs = initialSeekPositionMs ?: storedResumePositionMs
                    introSegment = PlaybackMarkerUtils.extractIntroWindow(itemDetails?.chapters)

                    defaultAudioStreamIndex = null
                    defaultSubtitleStreamIndex = null

                    mediaItem = run {
                        sessionIsOfflinePlayback = false

                        // Get playback info first to obtain session details
                        val playbackInfoResult = mediaRepository.getPlaybackInfo(
                            itemId = mediaId,
                            maxStreamingBitrate = maxStreamingBitrate,
                            audioStreamIndex = resolvedPreferredAudioStreamIndex,
                            subtitleStreamIndex = activePreferredSubtitleStreamIndex,
                            audioTranscodeMode = audioTranscodeMode
                        )
                        if (playbackInfoResult.isFailure) {
                            val error = playbackInfoResult.exceptionOrNull()?.message ?: "Failed to get playback info"
                            _playerState.value = _playerState.value.copy(isLoading = false, error = error)
                            setupFailed = true
                            return@run null
                        }

                        val playbackInfo = playbackInfoResult.getOrNull()
                        if (playbackInfo == null) {
                            _playerState.value = _playerState.value.copy(isLoading = false, error = "Playback info is null")
                            setupFailed = true
                            return@run null
                        }

                        primaryMediaSource = playbackInfo.mediaSources?.firstOrNull()
                        defaultAudioStreamIndex = primaryMediaSource?.defaultAudioStreamIndex
                        defaultSubtitleStreamIndex = primaryMediaSource?.defaultSubtitleStreamIndex
                        sessionPlaySessionId = playbackInfo.playSessionId
                        sessionMediaSourceId = primaryMediaSource?.id
                        sessionMediaSourceContainer = primaryMediaSource?.container
                        sessionMediaSourceBitrateKbps = primaryMediaSource?.bitrate?.div(1000)
                        sessionPlayMethod = when {
                            primaryMediaSource?.supportsDirectPlay == true -> PlayMethod.DIRECT_PLAY
                            primaryMediaSource?.supportsDirectStream == true -> PlayMethod.DIRECT_STREAM
                            else -> PlayMethod.TRANSCODE
                        }

                        val playbackRequestResult = mediaRepository.getPlaybackRequest(
                            itemId = mediaId,
                            maxStreamingBitrate = maxStreamingBitrate,
                            maxStreamingHeight = maxStreamingHeight,
                            audioStreamIndex = resolvedPreferredAudioStreamIndex,
                            subtitleStreamIndex = activePreferredSubtitleStreamIndex,
                            audioTranscodeMode = audioTranscodeMode,
                            playbackInfo = playbackInfo
                        )
                        if (playbackRequestResult.isFailure) {
                            val error = playbackRequestResult.exceptionOrNull()?.message ?: "Failed to get playback request"
                            _playerState.value = _playerState.value.copy(isLoading = false, error = error)
                            setupFailed = true
                            return@run null
                        }

                        val playbackRequest = playbackRequestResult.getOrNull()
                        val streamingUrl = playbackRequest?.url
                        if (streamingUrl.isNullOrEmpty()) {
                            _playerState.value = _playerState.value.copy(isLoading = false, error = "Failed to get playback URL")
                            setupFailed = true
                            return@run null
                        }
                        val streamUri = Uri.parse(streamingUrl)
                        val streamPlaySessionId = streamUri.getQueryParameter("PlaySessionId")
                            ?: streamUri.getQueryParameter("playSessionId")
                        if (!streamPlaySessionId.isNullOrBlank()) {
                            sessionPlaySessionId = streamPlaySessionId
                        }
                        sessionPlayMethod = getPlayMethod(
                            streamingUrl = streamingUrl,
                            fallback = sessionPlayMethod
                        )

                        val activeSubtitleStreamIndex = (
                            activePreferredSubtitleStreamIndex
                                ?: primaryMediaSource?.defaultSubtitleStreamIndex
                            )?.takeIf { it >= 0 }
                        val activeSubtitleStream = primaryMediaSource
                            ?.mediaStreams
                            ?.firstOrNull { stream ->
                                stream.type == "Subtitle" &&
                                    stream.index == activeSubtitleStreamIndex
                            }

                        val streamingMediaItem = streamingMediaItem(
                            streamingUrl = streamingUrl,
                            itemId = mediaId,
                            mediaSourceId = sessionMediaSourceId,
                            selectedSubtitleStream = activeSubtitleStream,
                            requestHeaders = playbackRequest.requestHeaders
                        )
                        streamingMediaSource = PlayerUtils.createStreamingMediaSource(
                            context = context,
                            mediaItem = streamingMediaItem,
                            requestHeaders = playbackRequest.requestHeaders
                        )
                        streamingMediaItem
                    }
                }
                if (setupFailed) {
                    return@launch
                }

                exoPlayer = PlayerUtils.createPlayer(
                    context = context
                )
                playbackSession = PlaybackSessionContext(
                    mediaId = mediaId,
                    playSessionId = sessionPlaySessionId,
                    mediaSourceId = sessionMediaSourceId,
                    mediaSourceContainer = sessionMediaSourceContainer,
                    mediaSourceBitrateKbps = sessionMediaSourceBitrateKbps,
                    playMethod = sessionPlayMethod,
                    isOfflinePlayback = sessionIsOfflinePlayback
                )
                playbackReporter.updateSession(playbackSession)

                // Get media info for spatial audio analysis
                apiMediaStreams = mergeApiMediaStreams(
                    itemDetails = itemDetails,
                    playbackMediaSource = primaryMediaSource
                )

                val spatializationResult = apiMediaStreams?.let { streams ->
                    val audioStreams = streams.filter { it.type == "Audio" }
                    val primaryAudioStream = audioStreams.firstOrNull()
                    if (primaryAudioStream != null) {
                        val result = CodecCapabilityManager.canSpatializeAudioStream(context, primaryAudioStream)
                        result
                    } else {
                        null
                    }
                }

                exoPlayer?.apply {
                    addListener(playerListener)
                    if (streamingMediaSource != null) {
                        setMediaSource(streamingMediaSource!!)
                    } else {
                        setMediaItem(mediaItem!!)
                    }
                    prepare()

                    if (resolvedStartPositionMs != null && resolvedStartPositionMs > 0) {
                        seekTo(resolvedStartPositionMs)
                    }

                    playWhenReady = startPlayback
                }

                // Spatial audio analysis and device capabilities
                val spatialInfo = spatializerHelper?.getSpatialAudioInfo()
                val contentSupportsSpatialization = spatializationResult?.canSpatialize == true
                val deviceSpatializerEnabled = spatialInfo?.let { it.isAvailable && it.isEnabled } == true
                val shouldEnableSpatialAudio = contentSupportsSpatialization && deviceSpatializerEnabled

                // Update track information after player is ready
                updateTrackInformation()

                // Apply start maximized setting if enabled
                applyStartMaximizedSetting(context)

                _playerState.value = _playerState.value.copy(
                    isLoading = true,
                    isPlaying = false,
                    playWhenReady = startPlayback,
                    hasStartedPlayback = false,
                    mediaTitle = mediaTitle,
                    mediaLogoUrl = mediaLogoUrl,
                    seasonEpisodeLabel = seasonEpisodeLabel,
                    chapterMarkers = chapterMarkers,
                    introStartMs = introSegment?.startMs,
                    introEndMs = introSegment?.endMs,
                    isVideoTranscodingAllowed = isVideoTranscodingAllowed,
                    isAudioTranscodingAllowed = isAudioTranscodingAllowed,
                    currentAudioTranscodeMode = audioTranscodeMode,
                    spatializationResult = spatializationResult,
                    isSpatialAudioEnabled = shouldEnableSpatialAudio,
                    spatialAudioFormat = spatializationResult?.spatialFormat ?: "Stereo"
                )
                if (itemDetails != null) {
                    applyCommunityPlaybackSegments(mediaId = mediaId, itemDetails = itemDetails)
                }

            } catch (e: Exception) {
                Log.e("PlayerViewModel", "Player initialization failed", e)
                _playerState.value = _playerState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Unknown error occurred"
                )
            }
        }
    }

    fun initializeRemotePlayer(context: Context, remoteUrl: String, title: String?) {
        releasePlayer()
        playerContext = context
        _playerState.value = PlayerState(
            isLoading = true,
            playWhenReady = true,
            mediaTitle = title?.takeIf { it.isNotBlank() } ?: "Trailer"
        )
        remoteTrailerJob = viewModelScope.launch {
            try {
                val stream = RemoteTrailerUrl.resolve(remoteUrl)
                fun mediaSource(url: String, mimeType: String?) = PlayerUtils.createStreamingMediaSource(
                    context = context,
                    mediaItem = MediaItem.Builder().setUri(Uri.parse(url)).setMimeType(mimeType).build()
                )
                val videoSource = mediaSource(stream.url, stream.mimeType)
                val source = stream.audioUrl
                    ?.takeIf { it.isNotBlank() }
                    ?.let { MergingMediaSource(videoSource, mediaSource(it, stream.audioMimeType)) }
                    ?: videoSource

                exoPlayer = PlayerUtils.createPlayer(
                    context = context,
                    bufferOverride = PlayerUtils.PlaybackBufferOverride(
                        minBufferMs = 30_000,
                        maxBufferMs = 180_000,
                        bufferForPlaybackMs = 2_500,
                        bufferForPlaybackAfterRebufferMs = 5_000
                    )
                )
                exoPlayer?.apply {
                    addListener(playerListener)
                    trackSelectionParameters = trackSelectionParameters
                        .buildUpon()
                        .setForceHighestSupportedBitrate(true)
                        .build()
                    setMediaSource(source)
                    prepare()
                    playWhenReady = true
                }
                applyStartMaximizedSetting(context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PlayerViewModel", "Remote trailer initialization failed", e)
                _playerState.value = _playerState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Unable to play remote trailer",
                    playWhenReady = false,
                    isPlaying = false
                )
            }
        }
    }

    private fun applyCommunityPlaybackSegments(mediaId: String, itemDetails: BaseItemDto) {
        if (!itemDetails.type.equals("Episode", ignoreCase = true)) return

        communityPlaybackSegmentsJob?.cancel()
        communityPlaybackSegmentsJob = viewModelScope.launch {
            val playbackSegments = mediaRepository.getCommunityPlaybackSegments(itemDetails).getOrNull()
                ?: return@launch
            if (playbackSession.mediaId != mediaId) return@launch

            val currentState = _playerState.value
            _playerState.value = currentState.copy(
                recapStartMs = currentState.recapStartMs ?: playbackSegments.recap?.startMs,
                recapEndMs = currentState.recapEndMs ?: playbackSegments.recap?.endMs,
                introStartMs = currentState.introStartMs ?: playbackSegments.intro?.startMs,
                introEndMs = currentState.introEndMs ?: playbackSegments.intro?.endMs,
                creditsStartMs = currentState.creditsStartMs ?: playbackSegments.credits?.startMs,
                creditsEndMs = currentState.creditsEndMs ?: playbackSegments.credits?.endMs,
                previewStartMs = currentState.previewStartMs ?: playbackSegments.preview?.startMs,
                previewEndMs = currentState.previewEndMs ?: playbackSegments.preview?.endMs
            )
        }
    }

    fun seekTo(position: Long) {
        mpvController?.let { return it.seekTo(position) }
        exoPlayer?.seekTo(position)
        _playerState.value = _playerState.value.copy(currentPosition = position)
    }

    fun play() {
        mpvController?.let { return it.play() }
        exoPlayer?.play()
    }

    fun pause() {
        mpvController?.let { return it.pause() }
        exoPlayer?.pause()
        persistPosition()
    }

    fun seekToProgress(progress: Float) {
        val duration = getDuration()
        if (duration > 0L) {
            seekTo((duration * progress).toLong())
        }
    }

    fun seekBy(deltaMs: Long) {
        mpvController?.let { return it.seekBy(deltaMs) }
        val player = exoPlayer ?: return
        val duration = player.duration
        val targetPosition = if (duration > 0L) {
            (player.currentPosition + deltaMs).coerceIn(0L, duration)
        } else {
            (player.currentPosition + deltaMs).coerceAtLeast(0L)
        }
        seekTo(targetPosition)
    }

    fun getCurrentPosition(): Long =
        exoPlayer?.currentPosition ?: mpvController?.getCurrentPosition() ?: 0L

    fun getBufferedPosition(): Long =
        exoPlayer?.bufferedPosition?.coerceAtLeast(0L) ?: mpvController?.getBufferedPosition() ?: 0L

    fun isPlayingNow(): Boolean = exoPlayer?.isPlaying == true || mpvController?.isPlayingNow() == true

    fun getDuration(): Long =
        exoPlayer?.duration?.coerceAtLeast(0L) ?: mpvController?.getDuration() ?: 0L

    private fun currentMediaHasVideo(): Boolean =
        apiMediaStreams.isNullOrEmpty() || apiMediaStreams.orEmpty().any { stream ->
            stream.type.equals("Video", ignoreCase = true)
        }

    fun updateNextEpisodeCache(
        context: Context,
        nextEpisodeId: String?,
        preferredAudioStreamIndex: Int?,
        preferredSubtitleStreamIndex: Int?
    ) {
        val playerPreferences = PlayerPreferences(context)
        val targetEpisodeId = nextEpisodeId?.takeIf { it.isNotBlank() }
        if (
            targetEpisodeId == null ||
            mpvController != null ||
            targetEpisodeId == playbackSession.mediaId ||
            !playerPreferences.isCacheNextEpisodeEnabled()
        ) {
            cancelNextEpisodePrefetch()
            return
        }
        val prefetchSignature = buildString {
            append(targetEpisodeId)
            append('|')
            append(preferredAudioStreamIndex ?: "auto")
            append('|')
            append(preferredSubtitleStreamIndex ?: "auto")
            append('|')
            append(playerPreferences.getStreamingQuality())
            append('|')
            append(playerPreferences.getAudioTranscodeMode().name)
        }

        if (
            nextEpisodePrefetchSignature == prefetchSignature &&
            nextEpisodePrefetchJob?.isActive == true
        ) {
            return
        }

        cancelNextEpisodePrefetch()
        nextEpisodePrefetchSignature = prefetchSignature
        nextEpisodePrefetchJob = viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                prefetchNextEpisode(
                    context = context.applicationContext,
                    nextEpisodeId = targetEpisodeId,
                    preferredAudioStreamIndex = preferredAudioStreamIndex,
                    preferredSubtitleStreamIndex = preferredSubtitleStreamIndex,
                    playerPreferences = playerPreferences
                )
            }.onFailure { error ->
                Log.d("PlayerViewModel", "Skipping next-episode cache prefetch for $targetEpisodeId", error)
            }
        }
    }

    private suspend fun prefetchNextEpisode(
        context: Context,
        nextEpisodeId: String,
        preferredAudioStreamIndex: Int?,
        preferredSubtitleStreamIndex: Int?,
        playerPreferences: PlayerPreferences
    ) {
        val isVideoTranscodingAllowed = isVideoTranscodingAllowedForUser()
        val isAudioTranscodingAllowed = isAudioTranscodingAllowedForUser()
        val audioTranscodeMode = if (isAudioTranscodingAllowed) {
            playerPreferences.getAudioTranscodeMode()
        } else {
            AudioTranscodeMode.AUTO
        }
        val maxStreamingBitrate = if (isVideoTranscodingAllowed) {
            playerPreferences.getMaxStreamingBitrate()
        } else {
            null
        }
        val maxStreamingHeight = if (isVideoTranscodingAllowed) {
            playerPreferences.getStreamingQualityMaxHeight()
        } else {
            null
        }

        val playbackInfo = mediaRepository.getPlaybackInfo(
            itemId = nextEpisodeId,
            maxStreamingBitrate = maxStreamingBitrate,
            audioStreamIndex = preferredAudioStreamIndex,
            subtitleStreamIndex = preferredSubtitleStreamIndex,
            audioTranscodeMode = audioTranscodeMode
        ).getOrNull() ?: return

        val playbackRequest = mediaRepository.getPlaybackRequest(
            itemId = nextEpisodeId,
            maxStreamingBitrate = maxStreamingBitrate,
            maxStreamingHeight = maxStreamingHeight,
            audioStreamIndex = preferredAudioStreamIndex,
            subtitleStreamIndex = preferredSubtitleStreamIndex,
            audioTranscodeMode = audioTranscodeMode,
            playbackInfo = playbackInfo
        ).getOrNull() ?: return

        val streamingUrl = playbackRequest.url?.takeIf { it.isNotBlank() } ?: return
        val nextMediaItem = streamingMediaItem(streamingUrl = streamingUrl)
        val localConfiguration = nextMediaItem.localConfiguration ?: return
        val prefetchBytes = nextEpisodePrefetchBytes(
            playerPreferences = playerPreferences,
            sourceBitrate = playbackInfo.mediaSources?.firstOrNull()?.bitrate,
            maxStreamingBitrate = maxStreamingBitrate
        )

        PlayerUtils.prefetchStreamingMedia(
            context = context,
            streamUri = localConfiguration.uri,
            cacheKey = localConfiguration.customCacheKey,
            maxBytes = prefetchBytes,
            requestHeaders = playbackRequest.requestHeaders
        )
    }

    private fun nextEpisodePrefetchBytes(
        playerPreferences: PlayerPreferences,
        sourceBitrate: Int?,
        maxStreamingBitrate: Int?
    ): Long {
        val bitrateBitsPerSecond = when {
            maxStreamingBitrate != null && maxStreamingBitrate > 0 -> maxStreamingBitrate.toLong()
            sourceBitrate != null && sourceBitrate > 0 -> sourceBitrate.toLong()
            else -> 8_000_000L
        }.coerceAtLeast(2_000_000L)
        val prefetchWindowSeconds = minOf(playerPreferences.getPlayerCacheTimeSeconds(), 45)
        val desiredBytes = bitrateBitsPerSecond
            .times(prefetchWindowSeconds.toLong())
            .div(8L)
        val cacheBudgetBytes = playerPreferences.getPlayerCacheSizeMb()
            .toLong()
            .times(1024L * 1024L)
            .div(3L)

        return minOf(desiredBytes, cacheBudgetBytes).coerceAtLeast(8L * 1024L * 1024L)
    }

    private fun cancelNextEpisodePrefetch() {
        nextEpisodePrefetchJob?.cancel()
        nextEpisodePrefetchJob = null
        nextEpisodePrefetchSignature = null
    }

    private fun getPlayMethod(
        streamingUrl: String,
        fallback: PlayMethod
    ): PlayMethod {
        val streamUri = Uri.parse(streamingUrl)
        val path = streamUri.encodedPath.orEmpty().lowercase()
        val isTranscodingUrl =
            path.contains("master.m3u8") ||
                path.contains("transcode") ||
                path.contains("transcoding")

        if (isTranscodingUrl) {
            return PlayMethod.TRANSCODE
        }

        return when (streamUri.getQueryParameter("static")?.lowercase()) {
            "true" -> PlayMethod.DIRECT_PLAY
            "false" -> PlayMethod.DIRECT_STREAM
            else -> fallback
        }
    }

    private suspend fun isVideoTranscodingAllowedForUser(): Boolean {
        videoTranscodingAllowed?.let { return it }
        mediaRepository.loadPersistedHomeSnapshot()?.isVideoTranscodingAllowed?.let {
            videoTranscodingAllowed = it
            return it
        }

        val user = mediaRepository.getCurrentUser().getOrNull()
        val allowed = user?.policy?.enableVideoPlaybackTranscoding
            ?: user?.let { true }
            ?: false

        videoTranscodingAllowed = allowed
        mediaRepository.persistHomeSnapshot(isVideoTranscodingAllowed = allowed)
        return allowed
    }

    private suspend fun isAudioTranscodingAllowedForUser(): Boolean {
        audioTranscodingAllowed?.let { return it }
        mediaRepository.loadPersistedHomeSnapshot()?.isAudioTranscodingAllowed?.let {
            audioTranscodingAllowed = it
            return it
        }

        val user = mediaRepository.getCurrentUser().getOrNull()
        val allowed = user?.policy?.enableAudioPlaybackTranscoding
            ?: user?.let { true }
            ?: false

        audioTranscodingAllowed = allowed
        mediaRepository.persistHomeSnapshot(isAudioTranscodingAllowed = allowed)
        return allowed
    }

    fun togglePlayPause() {
        exoPlayer?.let { player ->
            if (player.isPlaying) {
                pause()
            } else {
                play()
            }
            playbackReporter.onPlaybackPauseStateChanged()
        }
    }

    fun setVolume(volume: Float) {
        exoPlayer?.volume = volume
        _playerState.value = _playerState.value.copy(volume = volume)
    }


    fun toggleControls() {
        _playerState.value = _playerState.value.copy(showControls = !_playerState.value.showControls)
    }

    private fun updateMpvWatchdog() {
        if (!isAwaitingFirstFrame()) {
            mpvWatchdogJob?.cancel()
            return
        }
        if (mpvWatchdogJob?.isActive == true) return

        mpvWatchdogJob = viewModelScope.launch {
            delay(MPV_FALLBACK_FIRST_FRAME_TIMEOUT_MS)
            if (isAwaitingFirstFrame()) {
                startMpvFallback()
            }
        }
    }

    private fun isAwaitingFirstFrame(): Boolean {
        val player = exoPlayer ?: return false
        return !hasRenderedFirstFrame &&
            currentMediaHasVideo() &&
            player.playWhenReady &&
            player.playbackState == Player.STATE_READY
    }

    private fun startMpvFallback(): Boolean {
        val context = playerContext ?: return false
        val mediaId = playbackSession.mediaId ?: return false
        val itemDetails = currentItemDetails
        val resumePositionMs = getCurrentPosition()
        val shouldResumePlaying = exoPlayer?.playWhenReady == true
        val streamIndexes = _preferredStreamIndexes.value

        releasePlayer()
        startMpv(
            context = context,
            mediaId = mediaId,
            itemDetails = itemDetails,
            streamIndexes = streamIndexes,
            startPositionMs = resumePositionMs,
            startPlayback = shouldResumePlaying
        )
        return true
    }

    private fun startMpv(
        context: Context,
        mediaId: String,
        itemDetails: BaseItemDto?,
        streamIndexes: PreferredStreamIndexes,
        startPositionMs: Long?,
        startPlayback: Boolean
    ) {
        playerContext = context
        val playerPreferences = PlayerPreferences(context)
        val controller = EnginePlayerController(
            mediaRepository = mediaRepository,
            preferences = playerPreferences,
            scope = viewModelScope,
            engineFactory = {
                MpvPlayerController(
                    context = context,
                    hardwareDecoding = playerPreferences.getMpvHardwareDecoding(),
                    videoOutput = playerPreferences.getMpvVideoOutput(),
                    audioOutput = playerPreferences.getMpvAudioOutput()
                )
            },
            onPlaybackCompleted = { _playbackCompletedEvents.tryEmit(it) }
        )
        mpvController = controller
        controller.start(
            mediaId = mediaId,
            initialItemDetails = itemDetails,
            preferredAudioStreamIndex = streamIndexes.audioStreamIndex,
            preferredSubtitleStreamIndex = streamIndexes.subtitleStreamIndex,
            initialSeekPositionMs = startPositionMs,
            startPlayback = startPlayback
        )
        mpvStateJob = viewModelScope.launch {
            launch { controller.playerState.collect { _playerState.value = it } }
            controller.preferredStreamIndexes.collect { _preferredStreamIndexes.value = it }
        }
    }

    fun releasePlayer() {
        remoteTrailerJob?.cancel()
        mpvWatchdogJob?.cancel()
        mpvStateJob?.cancel()
        mpvStateJob = null
        mpvController?.releasePlayer()
        mpvController = null
        persistPosition()
        playbackReporter.reportPlaybackStopped()
        cancelNextEpisodePrefetch()
        communityPlaybackSegmentsJob?.cancel()
        communityPlaybackSegmentsJob = null
        exoPlayer?.apply {
            removeListener(playerListener)
            release()
        }
        exoPlayer = null
        spatializerHelper?.cleanup()
        spatializerHelper = null
        playbackSession = PlaybackSessionContext()
        playbackReporter.reset()
        trackSelectionCoordinator.clear()
        apiMediaStreams = null
        defaultAudioStreamIndex = null
        defaultSubtitleStreamIndex = null
        playerContext = null
        hasHandledPlaybackCompletion = false
        hasRenderedFirstFrame = false
        audioDiagnosticsSignature = null
        _preferredStreamIndexes.value = PreferredStreamIndexes()
        _playerState.value = PlayerState()
    }

    private fun handlePlaybackCompleted() {
        if (hasHandledPlaybackCompletion) return
        hasHandledPlaybackCompletion = true
        persistPosition(markCompleted = true)
        playbackReporter.reportPlaybackStopped()
        playbackSession.mediaId?.let { completedMediaId ->
            _playbackCompletedEvents.tryEmit(completedMediaId)
        }
    }

    private fun persistPosition(markCompleted: Boolean = false) {
    }

    fun clearError() {
        _playerState.value = _playerState.value.copy(error = null)
    }


    /**
     * Update track information from ExoPlayer
     */
    private fun updateTrackInformation() {
        exoPlayer?.let { player ->
            try {
                val hdrFormat = playbackHdrFormat()
                val selectedAudioSignature = buildSelectedAudioSignature(player)
                if (selectedAudioSignature != null && selectedAudioSignature != audioDiagnosticsSignature) {
                    PlayerUtils.logAudioPlaybackDiagnostics(player, reason = "track_changed")
                    audioDiagnosticsSignature = selectedAudioSignature
                }
                val resolvedTracks = PlayerTrack.currentTrackState(
                    exoPlayer = player,
                    mediaStreams = apiMediaStreams,
                    isTranscoding = playbackSession.playMethod == PlayMethod.TRANSCODE,
                    selectedAudioStreamIndex = _preferredStreamIndexes.value.audioStreamIndex,
                    selectedSubtitleStreamIndex = _preferredStreamIndexes.value.subtitleStreamIndex,
                    defaultAudioStreamIndex = defaultAudioStreamIndex,
                    defaultSubtitleStreamIndex = defaultSubtitleStreamIndex
                )
                val syncedPreferredIndexes = trackSelectionCoordinator.syncPreferredIndexesFromCurrentTracks(
                    context = playerContext,
                    mediaId = playbackSession.mediaId,
                    currentAudioTrack = resolvedTracks.currentAudioTrack
                        ?.takeUnless { it.requiresPlaybackRestart },
                    currentSubtitleTrack = resolvedTracks.currentSubtitleTrack
                        ?.takeUnless { it.requiresPlaybackRestart },
                    currentPublished = _preferredStreamIndexes.value
                )
                if (syncedPreferredIndexes != _preferredStreamIndexes.value) {
                    _preferredStreamIndexes.value = syncedPreferredIndexes
                }

                _playerState.value = _playerState.value.copy(
                    availableAudioTracks = resolvedTracks.availableAudioTracks,
                    currentAudioTrack = resolvedTracks.currentAudioTrack,
                    availableSubtitleTracks = resolvedTracks.availableSubtitleTracks,
                    currentSubtitleTrack = resolvedTracks.currentSubtitleTrack,
                    availableVideoTracks = resolvedTracks.availableVideoTracks,
                    isHdrEnabled = hdrFormat.isNotBlank(),
                    hdrFormat = hdrFormat
                )
            } catch (e: Exception) {
                Log.e("PlayerViewModel", "Failed to update track information", e)
            }
        }
    }

    @UnstableApi
    private fun buildSelectedAudioSignature(player: ExoPlayer): String? {
        player.currentTracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type != C.TRACK_TYPE_AUDIO) return@forEachIndexed
            val trackIndex = (0 until group.mediaTrackGroup.length)
                .firstOrNull(group::isTrackSelected)
                ?: return@forEachIndexed
            val format = group.mediaTrackGroup.getFormat(trackIndex)
            return "$groupIndex:$trackIndex|${format.channelCount}|${format.bitrate}|${format.sampleRate}|${format.codecs ?: format.sampleMimeType.orEmpty()}"
        }
        return null
    }

    private fun applyPendingTrackSelectionsIfNeeded() {
        val player = exoPlayer ?: return
        val appliedAnySelection = trackSelectionCoordinator.applyInitialSelections(
            player = player,
            mediaStreams = apiMediaStreams,
            isTranscoding = playbackSession.playMethod == PlayMethod.TRANSCODE
        )
        if (appliedAnySelection) {
            viewModelScope.launch {
                delay(250)
                updateTrackInformation()
            }
        }
    }

    /**
     * Select audio track by ID
     */
    fun selectAudioTrack(trackId: String) {
        mpvController?.let { return it.selectAudioTrack(trackId) }
        if (trackId == _playerState.value.currentAudioTrack?.id) return
        val selectedTrack = _playerState.value.availableAudioTracks.firstOrNull { it.id == trackId } ?: return
        if (selectedTrack.requiresPlaybackRestart) {
            playbackTrackSelection(
                audioStreamIndex = selectedTrack.streamIndex,
                subtitleStreamIndex = _preferredStreamIndexes.value.subtitleStreamIndex
            )
            return
        }
        exoPlayer?.let { player ->
            val playerTrackId = selectedTrack.playerTrackId ?: return
            trackSelectionCoordinator.markManualTrackSelection()
            PlayerUtils.selectAudioTrack(player, playerTrackId)
            viewModelScope.launch {
                delay(500)
                updateTrackInformation()
            }
        }
    }

    /**
     * Select subtitle track by ID
     */
    fun selectSubtitleTrack(trackId: String) {
        mpvController?.let { return it.selectSubtitleTrack(trackId) }
        if (trackId == _playerState.value.currentSubtitleTrack?.id) return
        val selectedTrack = _playerState.value.availableSubtitleTracks.firstOrNull { it.id == trackId } ?: return
        if (selectedTrack.requiresPlaybackRestart) {
            playbackTrackSelection(
                audioStreamIndex = _preferredStreamIndexes.value.audioStreamIndex,
                subtitleStreamIndex = selectedTrack.streamIndex
            )
            return
        }
        exoPlayer?.let { player ->
            val playerTrackId = selectedTrack.playerTrackId ?: return
            trackSelectionCoordinator.markManualTrackSelection()
            PlayerUtils.selectSubtitleTrack(player, playerTrackId)
            viewModelScope.launch {
                delay(500)
                updateTrackInformation()
            }
        }
    }

    private fun playbackTrackSelection(
        audioStreamIndex: Int?,
        subtitleStreamIndex: Int?
    ) {
        val context = playerContext ?: return
        val mediaId = playbackSession.mediaId ?: return
        val resumePositionMs = getCurrentPosition()
        val shouldResumePlaying = isPlayingNow()

        com.jellycine.player.preferences.PlayerPreferences(context).apply {
            setPreferredAudioStreamIndex(mediaId, audioStreamIndex)
            setPreferredSubtitleStreamIndex(mediaId, subtitleStreamIndex)
        }

        releasePlayer()
        initializePlayer(
            context = context,
            mediaId = mediaId,
            initialItemDetails = currentItemDetails,
            preferredAudioStreamIndex = audioStreamIndex,
            preferredSubtitleStreamIndex = subtitleStreamIndex,
            initialSeekPositionMs = resumePositionMs,
            startPlayback = shouldResumePlaying
        )
    }

    // Aspect ratio states
    private var currentAspectRatio by mutableIntStateOf(0)
    private val aspectRatioModes = listOf("Fit", "Zoom", "Stretch")

    // Keep track of ExoPlayer resize mode
    private var currentResizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT

    /**
     * Toggle between fit and zoom modes
     * Uses ExoPlayer's native AspectRatioFrameLayout resize modes for proper aspect ratio handling
     */
    fun cycleAspectRatio() {
        mpvController?.let { return it.cycleAspectRatio() }
        currentAspectRatio = (currentAspectRatio + 1) % aspectRatioModes.size

        currentResizeMode = when (currentAspectRatio) {
            0 -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT // Respects video aspect ratio
            1 -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM // Fills screen, crops if needed
            2 -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL
            else -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
        }

        val mode = aspectRatioModes[currentAspectRatio]
        _playerState.value = _playerState.value.copy(
            aspectRatioMode = mode,
            videoScale = 1f,
            videoOffsetX = 0f,
            videoOffsetY = 0f
        )
    }

    /**
     * Get current resize mode for VideoSurface
     */
    fun getCurrentResizeMode(): Int = when {
        mpvController == null -> currentResizeMode
        _playerState.value.aspectRatioMode == "Zoom" -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        else -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
    }


    /**
     * Apply start maximized setting based on user preference
     * Uses ExoPlayer's native resize modes for proper aspect ratio handling
     */
    private fun applyStartMaximizedSetting(context: Context) {
        val playerPreferences = com.jellycine.player.preferences.PlayerPreferences(context)
        val startMaximized = playerPreferences.isStartMaximizedEnabled()

        if (startMaximized) {
            currentAspectRatio = 1 // Zoom mode
            currentResizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            _playerState.value = _playerState.value.copy(
                aspectRatioMode = "Zoom",
                videoScale = 1f,
                videoOffsetX = 0f,
                videoOffsetY = 0f
            )
        } else {
            currentAspectRatio = 0 // Fit mode
            currentResizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
            _playerState.value = _playerState.value.copy(
                aspectRatioMode = "Fit",
                videoScale = 1f,
                videoOffsetX = 0f,
                videoOffsetY = 0f
            )
        }
    }


    /**
     * Seek backward by the configured interval
     */
    fun seekBackward() {
        val seconds = com.jellycine.player.preferences.PlayerPreferences(playerContext ?: return)
            .getSeekBackwardIntervalSeconds()
        seekBy(deltaMs = -(seconds * 1000L))
    }

    /**
     * Seek forward by the configured interval
     */
    fun seekForward() {
        val seconds = com.jellycine.player.preferences.PlayerPreferences(playerContext ?: return)
            .getSeekForwardIntervalSeconds()
        seekBy(deltaMs = seconds * 1000L)
    }

    private val playerListener = object : Player.Listener {
        override fun onTracksChanged(tracks: Tracks) {
            applyPendingTrackSelectionsIfNeeded()
            updateTrackInformation()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val currentState = _playerState.value
            val wasPlaying = currentState.isPlaying
            val playWhenReady = exoPlayer?.playWhenReady == true
            val isNowPlaying = playbackState == Player.STATE_READY && playWhenReady
            val hasReportedStart = playbackReporter.hasReportedStart()
            val shouldShowLoading = when (playbackState) {
                Player.STATE_IDLE -> !hasReportedStart && currentState.error == null
                Player.STATE_BUFFERING -> playWhenReady || !hasReportedStart
                Player.STATE_READY -> playWhenReady && !hasRenderedFirstFrame
                else -> false
            }

            _playerState.value = currentState.copy(
                isLoading = shouldShowLoading,
                isPlaying = isNowPlaying,
                playWhenReady = playWhenReady,
                hasStartedPlayback = currentState.hasStartedPlayback || hasRenderedFirstFrame,
                duration = getDuration().takeIf { it > 0L } ?: currentState.duration
            )

            if (
                playbackState == Player.STATE_READY && isNowPlaying && !hasReportedStart &&
                (hasRenderedFirstFrame || !currentMediaHasVideo())
            ) {
                playbackReporter.reportPlaybackStatus()
            }

            if (wasPlaying != isNowPlaying) {
                playbackReporter.onPlaybackPauseStateChanged()
            }

            if (playbackState == Player.STATE_READY) {
                hasHandledPlaybackCompletion = false
                applyPendingTrackSelectionsIfNeeded()
                updateTrackInformation()
            }

            updateMpvWatchdog()

            if (playbackState == Player.STATE_ENDED) {
                handlePlaybackCompleted()
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            val currentState = _playerState.value
            val playbackState = exoPlayer?.playbackState ?: Player.STATE_IDLE
            val hasReportedStart = playbackReporter.hasReportedStart()
            val shouldShowLoading = when (playbackState) {
                Player.STATE_IDLE -> !hasReportedStart && currentState.error == null
                Player.STATE_BUFFERING -> playWhenReady || !hasReportedStart
                Player.STATE_READY -> playWhenReady && !hasRenderedFirstFrame
                else -> false
            }
            _playerState.value = currentState.copy(
                playWhenReady = playWhenReady,
                isPlaying = playWhenReady && playbackState == Player.STATE_READY,
                isLoading = shouldShowLoading
            )
            updateMpvWatchdog()
        }

        override fun onRenderedFirstFrame() {
            mpvWatchdogJob?.cancel()
            hasRenderedFirstFrame = true
            _playerState.value = _playerState.value.copy(
                isLoading = false,
                hasStartedPlayback = true,
                duration = getDuration().takeIf { it > 0L } ?: _playerState.value.duration
            )
            if (
                exoPlayer?.playWhenReady == true &&
                exoPlayer?.playbackState == Player.STATE_READY &&
                !playbackReporter.hasReportedStart()
            ) {
                playbackReporter.reportPlaybackStatus()
            }
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            hasRenderedFirstFrame = false
            if (error.errorCode in MPV_FALLBACK_ERROR_CODES && startMpvFallback()) {
                return
            }
            _playerState.value = _playerState.value.copy(
                error = error.errorCodeName,
                isLoading = false,
                playWhenReady = false,
                isPlaying = false
            )

            if (playbackReporter.hasReportedStart()) {
                playbackReporter.reportPlaybackStopped(failed = true)
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            _playerState.value = _playerState.value.copy(
                currentPosition = newPosition.positionMs,
                duration = getDuration()
            )

            if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                playbackReporter.onPlaybackPositionDiscontinuity()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        releasePlayer()
    }

    fun getHdrFormatInfo(): String {
        return PlayerMetadata.buildHdrFormatInfo(
            context = playerContext,
            exoPlayer = exoPlayer
        )
    }

    /**
     * Get unified media metadata information for the modern bubble dialog
     */
    fun getMediaMetadataInfo(): MediaMetadataInfo {
        val session = mpvController?.playbackSession ?: playbackSession
        return PlayerMetadata.buildMediaMetadataInfo(
            context = playerContext,
            exoPlayer = exoPlayer,
            mediaStreams = mpvController?.apiMediaStreams ?: apiMediaStreams,
            mediaSourceContainer = session.mediaSourceContainer,
            mediaSourceBitrateKbps = session.mediaSourceBitrateKbps,
            playMethodDisplayName = session.playMethod.displayName,
            hdrFormat = if (mpvController != null) _playerState.value.hdrFormat else playbackHdrFormat()
        )
    }

    private fun playbackHdrFormat(): String =
        if (playbackSession.playMethod == PlayMethod.TRANSCODE) {
            ""
        } else {
            CodecCapabilityManager.detectBestSourceHDRFormat(apiMediaStreams)
        }

    fun getSourceVideoHeight(): Int? {
        mpvController?.let { return it.getSourceVideoHeight() }
        return sourceVideoHeight(apiMediaStreams)
    }
}
