package com.jellycine.ui.screens.dashboard.media

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.*
import androidx.media3.exoplayer.*
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import java.util.Locale

@Composable
actual fun rememberClipsPlatform(): ClipsPlatform {
    val context = LocalContext.current
    val players = remember { List(CLIP_PLAYER_POOL_SIZE) { createClipPlayer(context) } }
    DisposableEffect(players) {
        onDispose { players.forEach { it.release() } }
    }
    return remember(context, players) { AndroidClipsPlatform(context, players) }
}

private class AndroidClipsPlatform(
    private val context: Context,
    private val players: List<ExoPlayer>
) : ClipsPlatform {
    override val languageTag: String
        get() = Locale.getDefault().toLanguageTag()

    override fun share(text: String) {
        runCatching {
            val send = Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text)
            context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    @Composable
    override fun ClipVideo(
        streamUrl: String?,
        slot: Int,
        isActive: Boolean,
        paused: Boolean,
        muted: Boolean,
        onCompleted: () -> Unit,
        modifier: Modifier
    ) {
        val player = players[slot % players.size]
        var owns by remember(streamUrl) { mutableStateOf(false) }
        var hasFrame by remember(streamUrl) { mutableStateOf(false) }
        val currentOnCompleted by rememberUpdatedState(onCompleted)
        val currentIsActive by rememberUpdatedState(isActive)

        DisposableEffect(player, streamUrl) {
            if (streamUrl == null) return@DisposableEffect onDispose {}
            val listener = object : Player.Listener {
                private fun mine() = player.currentMediaItem?.mediaId == streamUrl

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    owns = mediaItem?.mediaId == streamUrl
                }

                override fun onRenderedFirstFrame() {
                    if (mine()) hasFrame = true
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED && mine() && currentIsActive) currentOnCompleted()
                }
            }
            player.addListener(listener)
            if (player.currentMediaItem?.mediaId != streamUrl) {
                player.setMediaItem(MediaItem.Builder().setMediaId(streamUrl).setUri(streamUrl).build())
                player.prepare()
            }
            owns = true
            hasFrame = player.videoSize.width > 0
            onDispose {
                player.removeListener(listener)
                if (player.currentMediaItem?.mediaId == streamUrl) player.pause()
            }
        }
        LaunchedEffect(player, owns, isActive, paused) {
            if (owns) player.playWhenReady = isActive && !paused
        }
        LaunchedEffect(player, muted) { player.volume = if (muted) 0f else 1f }

        val alpha by animateFloatAsState(
            targetValue = if (isActive && hasFrame) 1f else 0f,
            animationSpec = tween(durationMillis = 300),
            label = "clipAlpha"
        )
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    keepScreenOn = true
                }
            },
            update = { view ->
                view.player = if (owns) player else null
                view.alpha = alpha
            },
            modifier = modifier
        )
    }
}

@OptIn(UnstableApi::class)
private fun createClipPlayer(context: Context): ExoPlayer {
    // Googlevideo throttles ranged-less requests, so ask for the whole file up front.
    val dataSource = DefaultDataSource.Factory(
        context,
        DefaultHttpDataSource.Factory().setDefaultRequestProperties(mapOf("Range" to "bytes=0-"))
    )
    val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(15_000, 60_000, 1_500, 3_000)
        .build()
    return ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
        .setLoadControl(loadControl)
        .build()
        .apply {
            repeatMode = Player.REPEAT_MODE_OFF
            setHandleAudioBecomingNoisy(false)
        }
}
