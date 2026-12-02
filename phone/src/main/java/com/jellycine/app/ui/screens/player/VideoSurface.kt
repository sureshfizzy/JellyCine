package com.jellycine.app.ui.screens.player

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.*
import com.jellycine.player.mpv.*
import com.jellycine.player.preferences.PlayerPreferences
import kotlin.math.roundToInt
import com.jellycine.ui.screens.player.*

@UnstableApi
@Composable
fun VideoSurface(
    player: ExoPlayer?,
    mpvPlayer: MpvPlayerController? = null,
    lifecycle: Lifecycle.Event,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT,
    subtitleStyleVersion: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val animatedScale by animateFloatAsState(
        targetValue = scale,
        animationSpec = tween(durationMillis = 200),
        label = "video_scale"
    )
    val animatedOffsetX by animateFloatAsState(
        targetValue = offsetX,
        animationSpec = tween(durationMillis = 200),
        label = "video_offset_x"
    )
    val animatedOffsetY by animateFloatAsState(
        targetValue = offsetY,
        animationSpec = tween(durationMillis = 200),
        label = "video_offset_y"
    )
    val surfaceModifier = Modifier
        .fillMaxSize()
        .clip(RoundedCornerShape(0.dp))
        .graphicsLayer(
            scaleX = animatedScale,
            scaleY = animatedScale,
            translationX = animatedOffsetX,
            translationY = animatedOffsetY,
            clip = false
        )

    Box(
        modifier = modifier.background(Color.Black)
    ) {
        if (mpvPlayer != null) {
            MpvVideoSurface(
                player = mpvPlayer,
                lifecycle = lifecycle,
                resizeMode = resizeMode,
                modifier = surfaceModifier
            )
        } else if (player != null) {
            ExoPlayerView(
                player = player,
                lifecycle = lifecycle,
                resizeMode = resizeMode,
                subtitleStyleVersion = subtitleStyleVersion,
                modifier = surfaceModifier
            )
        }
    }
}

@UnstableApi
@Composable
private fun ExoPlayerView(
    player: ExoPlayer?,
    lifecycle: Lifecycle.Event,
    resizeMode: Int,
    subtitleStyleVersion: Int,
    modifier: Modifier
) {
    val context = LocalContext.current
    val playerPreferences = remember { PlayerPreferences(context) }

    AndroidView(
        factory = { viewContext ->
            PlayerView(viewContext).apply {
                useController = false
                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                setKeepContentOnPlayerReset(true)
                this.resizeMode = resizeMode
                setBackgroundColor(android.graphics.Color.BLACK)
                setPadding(0, 0, 0, 0)
                layoutParams = android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT
                )
                setDefaultArtwork(null)
            }
        },
        update = { playerView ->
            playerView.player = player
            playerView.resizeMode = resizeMode
            playerView.subtitleView?.tag = subtitleStyleVersion
            playerView.applySubtitlePreferences(playerPreferences)

            when (lifecycle) {
                Lifecycle.Event.ON_PAUSE -> {
                    playerView.onPause()
                    playerView.player?.pause()
                }
                Lifecycle.Event.ON_RESUME -> playerView.onResume()
                else -> Unit
            }
        },
        modifier = modifier
    )
}

@UnstableApi
private fun PlayerView.applySubtitlePreferences(playerPreferences: PlayerPreferences) {
    subtitleView?.apply {
        setApplyEmbeddedStyles(true)
        setApplyEmbeddedFontSizes(false)
        setFractionalTextSize(subtitleTextSizeFraction(playerPreferences.getSubtitleTextSize()))
        setStyle(
            CaptionStyleCompat(
                subtitleTextColorArgb(
                    playerPreferences.getSubtitleTextColor(),
                    playerPreferences.getSubtitleTextOpacityPercent()
                ),
                subtitleBackgroundColorArgb(playerPreferences.getSubtitleBackgroundColor()),
                android.graphics.Color.TRANSPARENT,
                subtitleEdgeType(playerPreferences.getSubtitleEdgeType()),
                subtitleEdgeColor(playerPreferences.getSubtitleEdgeType()),
                null
            )
        )
        setBottomPaddingFraction(
            playerPreferences.getSubtitlePosition().coerceIn(0, 50) / 100f
        )

        if (height > 0) {
            val topPaddingPx = (
                height * (playerPreferences.getSubtitleTopEdgePositionPercent().coerceIn(0, 50) / 100f)
                ).roundToInt()
            if (paddingTop != topPaddingPx) {
                setPadding(paddingLeft, topPaddingPx, paddingRight, paddingBottom)
            }
        }
    }
}
