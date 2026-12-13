package com.jellycine.app.ui.screens.detail

import android.content.*
import androidx.compose.runtime.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jellycine.app.ui.screens.player.PlayerScreen
import com.jellycine.data.model.BaseItemDto
import com.jellycine.data.repository.*
import com.jellycine.player.audio.ThemeMusicController
import com.jellycine.player.preferences.PlayerPreferences
import com.jellycine.preferences.Preferences
import com.jellycine.ui.screens.detail.*
import kotlinx.coroutines.*

internal class TvDetailPlatform(
    private val context: Context,
    private val mediaRepository: MediaRepository,
    authRepository: AuthRepository,
    private val preferences: Preferences,
    private val playerPreferences: PlayerPreferences,
    seerrRepository: SeerrRepository
) : DefaultDetailPlatform(
    trackPreferences = PlayerPreferencesTrackPreferences(playerPreferences),
    seerr = SeerrDetailSupport(seerrRepository, tvDialog = true),
    authRepository = authRepository
) {
    @Composable
    override fun Layout(state: DetailContentState) {
        TvDetailLayout(state)
    }

    override suspend fun loadBoxSetItems(
        boxSetId: String,
        mediaRepository: MediaRepository
    ): List<BaseItemDto> = mediaRepository.getUserItems(
        parentId = boxSetId,
        includeItemTypes = "Movie",
        sortBy = "SortName",
        sortOrder = "Ascending",
        fields = "Genres,CommunityRating,ProductionYear,Overview,UserData,People",
        recursive = true
    ).getOrNull()?.items.orEmpty()

    @Composable
    override fun rememberController(
        itemId: String,
        item: BaseItemDto?,
        episodeItem: BaseItemDto?,
        onEpisodePlaybackChanged: (String) -> Unit
    ): DetailController {
        val scope = rememberCoroutineScope()
        val lifecycleOwner = LocalLifecycleOwner.current
        val themeMusicController = remember { ThemeMusicController(context) }
        val controller = remember(itemId) {
            TvDetailController(itemId, scope, mediaRepository, playerPreferences)
        }
        controller.item = item
        controller.episodeItem = episodeItem
        controller.onEpisodePlaybackChanged = onEpisodePlaybackChanged

        DisposableEffect(lifecycleOwner, controller) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> controller.isLifecycleActive = true
                    Lifecycle.Event.ON_STOP -> controller.isLifecycleActive = false
                    else -> Unit
                }
            }
            controller.isLifecycleActive =
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }

        ThemeMusicEffect(
            support = remember(themeMusicController, controller) {
                ThemeMusicSupport(
                    player = themeMusicController,
                    mediaRepository = mediaRepository,
                    preferences = preferences,
                    isBlocked = { controller.coversContent },
                    isActive = { controller.isLifecycleActive }
                )
            },
            item = item,
            episodeItem = episodeItem
        )

        LaunchedEffect(controller.showPlayer, controller.playbackItemId, itemId) {
            if (!controller.showPlayer) {
                controller.previousEpisodeId = null
                controller.nextEpisodeId = null
                return@LaunchedEffect
            }

            val episodeNavigationIds =
                mediaRepository.getEpisodeNavigationIds(controller.playbackItemId ?: itemId)
            controller.previousEpisodeId = episodeNavigationIds.previousEpisodeId
            controller.nextEpisodeId = episodeNavigationIds.nextEpisodeId
        }

        return controller
    }
}

@Stable
private class TvDetailController(
    private val itemId: String,
    private val scope: CoroutineScope,
    private val mediaRepository: MediaRepository,
    private val playerPreferences: PlayerPreferences
) : DetailController {
    var item: BaseItemDto? = null
    var episodeItem: BaseItemDto? = null
    var onEpisodePlaybackChanged: (String) -> Unit = {}

    var isLifecycleActive by mutableStateOf(true)
    var showPlayer by mutableStateOf(false)
    var playbackItemId by mutableStateOf<String?>(null)
    var previousEpisodeId by mutableStateOf<String?>(null)
    var nextEpisodeId by mutableStateOf<String?>(null)
    private var preferredAudioStreamIndex by mutableStateOf<Int?>(null)
    private var preferredSubtitleStreamIndex by mutableStateOf<Int?>(null)
    private var syncVersion by mutableIntStateOf(0)

    private var remoteTrailerUrl by mutableStateOf<String?>(null)
    private var remoteTrailerTitle by mutableStateOf<String?>(null)

    override val coversContent: Boolean get() = showPlayer || remoteTrailerUrl != null
    override val trackSelectionSyncVersion: Int get() = syncVersion

    override fun play(
        item: BaseItemDto?,
        fallbackItemId: String,
        audioStreamIndex: Int?,
        subtitleStreamIndex: Int?
    ) {
        preferredAudioStreamIndex = audioStreamIndex
        preferredSubtitleStreamIndex = subtitleStreamIndex
        playbackItemId = item?.id?.takeIf { it.isNotBlank() } ?: fallbackItemId
        showPlayer = true
    }

    override fun playRemoteTrailer(url: String, title: String?) {
        if (url.isBlank()) return
        remoteTrailerUrl = url
        remoteTrailerTitle = title
    }

    override fun openCast() {}

    override fun onPreferredStreamIndexesChanged(audioStreamIndex: Int?, subtitleStreamIndex: Int?) {
        preferredAudioStreamIndex = audioStreamIndex
        preferredSubtitleStreamIndex = subtitleStreamIndex
    }

    override fun handleBack(): Boolean {
        if (remoteTrailerUrl != null) {
            remoteTrailerUrl = null
            return true
        }
        if (!showPlayer) return false
        closePlayer()
        return true
    }

    private fun closePlayer() {
        val playedItemId = playbackItemId ?: itemId
        preferredAudioStreamIndex = playerPreferences.getPreferredAudioStreamIndex(playedItemId)
        preferredSubtitleStreamIndex = playerPreferences.getPreferredSubtitleStreamIndex(playedItemId)
        syncVersion += 1
        showPlayer = false
        playbackItemId = null
    }

    private fun playEpisode(episodeId: String) {
        playbackItemId = episodeId
        previousEpisodeId = null
        nextEpisodeId = null
        onEpisodePlaybackChanged(episodeId)
    }

    @Composable
    override fun Content() {
        val activeTrailerUrl = remoteTrailerUrl
        if (activeTrailerUrl != null) {
            PlayerScreen(
                mediaId = "remote_trailer_${activeTrailerUrl.hashCode()}",
                remoteMediaUrl = activeTrailerUrl,
                remoteMediaTitle = remoteTrailerTitle ?: item?.name ?: episodeItem?.name,
                onBackPressed = { remoteTrailerUrl = null }
            )
            return
        }
        if (!showPlayer) return
        val activePlaybackId = playbackItemId ?: itemId
        PlayerScreen(
            mediaId = activePlaybackId,
            initialItemDetails = listOfNotNull(item, episodeItem).firstOrNull { it.id == activePlaybackId },
            preferredAudioStreamIndex = preferredAudioStreamIndex,
            preferredSubtitleStreamIndex = preferredSubtitleStreamIndex,
            onPreferredStreamIndexesChanged = ::onPreferredStreamIndexesChanged,
            onBackPressed = ::closePlayer,
            previousEpisodeId = previousEpisodeId,
            onWatchPreviousEpisode = ::playEpisode,
            nextEpisodeId = nextEpisodeId,
            onWatchNextEpisode = ::playEpisode,
            onPlaybackCompleted = { completedItemId ->
                scope.launch {
                    val nextId = mediaRepository.getNextEpisodeId(completedItemId) ?: return@launch
                    playEpisode(nextId)
                }
            }
        )
    }

    @Composable
    override fun Overlays() {}
}