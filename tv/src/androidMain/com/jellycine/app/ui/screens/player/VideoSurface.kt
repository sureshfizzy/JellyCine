package com.jellycine.app.ui.screens.player

import android.annotation.SuppressLint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.jellycine.player.preferences.PlayerPreferences
import androidx.lifecycle.Lifecycle
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.*
import androidx.media3.common.util.UnstableApi
import com.jellycine.player.mpv.*
import kotlin.math.roundToInt
import com.jellycine.ui.screens.player.*

@UnstableApi
@SuppressLint("ClickableViewAccessibility")
@Composable
fun VideoSurface(
    player: ExoPlayer?,
    mpvPlayer: MpvPlayerController?,
    lifecycle: Lifecycle.Event,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT,
    subtitleStyleVersion: Int = 0,
    onToggleControls: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val playerPreferences = remember { PlayerPreferences(context) }

    Box(
        modifier = modifier.background(Color.Black)
    ) {
        if (mpvPlayer != null) {
            MpvVideoSurface(
                player = mpvPlayer,
                lifecycle = lifecycle,
                resizeMode = resizeMode,
                modifier = Modifier.fillMaxSize()
            )
            return@Box
        }

        AndroidView(
            factory = { context ->
                PlayerView(context).apply {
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

                    isFocusable = false
                    isFocusableInTouchMode = false
                    setOnClickListener { onToggleControls() }
                }
            },
            update = { playerView ->
                playerView.player = player
                playerView.resizeMode = resizeMode

                playerView.subtitleView?.apply {
                    tag = subtitleStyleVersion
                    setApplyEmbeddedStyles(true)
                    setApplyEmbeddedFontSizes(false)

                    setFractionalTextSize(
                        subtitleTextSizeFraction(playerPreferences.getSubtitleTextSize())
                    )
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
                        playerPreferences
                            .getSubtitleBottomEdgePositionPercent()
                            .coerceIn(0, 50) / 100f
                    )

                    if (playerView.height > 0) {
                        val topPaddingPx = (
                            playerView.height *
                                (playerPreferences.getSubtitleTopEdgePositionPercent().coerceIn(0, 50) / 100f)
                            ).roundToInt()
                        if (paddingTop != topPaddingPx) {
                            setPadding(paddingLeft, topPaddingPx, paddingRight, paddingBottom)
                        }
                    }
                }

                when (lifecycle) {
                    Lifecycle.Event.ON_PAUSE -> {
                        playerView.onPause()
                        playerView.player?.pause()
                    }
                    Lifecycle.Event.ON_RESUME -> {
                        playerView.onResume()
                    }
                    else -> Unit
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(0.dp))
        )

    }
}
