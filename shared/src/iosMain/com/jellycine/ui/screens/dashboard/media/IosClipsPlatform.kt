package com.jellycine.ui.screens.dashboard.media

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.*
import platform.AVFoundation.*
import platform.CoreGraphics.CGRectMake
import platform.Foundation.*
import platform.QuartzCore.CATransaction
import platform.UIKit.*

@Composable
actual fun rememberClipsPlatform(): ClipsPlatform = remember { IosClipsPlatform() }

private class IosClipsPlatform : ClipsPlatform {
    override val languageTag: String
        get() = (NSLocale.preferredLanguages.firstOrNull() as? String) ?: "en-US"

    override fun share(text: String) {
        var top = UIApplication.sharedApplication.keyWindow?.rootViewController ?: return
        while (true) top = top.presentedViewController ?: break
        top.presentViewController(
            UIActivityViewController(activityItems = listOf(text), applicationActivities = null),
            animated = true,
            completion = null
        )
    }

    @OptIn(ExperimentalForeignApi::class)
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
        val player = remember(streamUrl) {
            streamUrl?.let(NSURL::URLWithString)?.let { AVPlayer(playerItem = AVPlayerItem(uRL = it)) }
        }
        val playerLayer = remember { AVPlayerLayer().apply { videoGravity = AVLayerVideoGravityResizeAspectFill } }
        val currentOnCompleted by rememberUpdatedState(onCompleted)
        val currentIsActive by rememberUpdatedState(isActive)

        DisposableEffect(player) {
            playerLayer.player = player
            val observer = player?.currentItem?.let { item ->
                NSNotificationCenter.defaultCenter.addObserverForName(
                    name = AVPlayerItemDidPlayToEndTimeNotification,
                    `object` = item,
                    queue = NSOperationQueue.mainQueue
                ) { if (currentIsActive) currentOnCompleted() }
            }
            onDispose {
                observer?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
                player?.pause()
                player?.replaceCurrentItemWithPlayerItem(null)
                playerLayer.player = null
            }
        }
        LaunchedEffect(player, muted) { player?.muted = muted }
        LaunchedEffect(player, isActive, paused) {
            if (isActive && !paused) player?.play() else player?.pause()
        }

        UIKitView(
            factory = { ClipPlayerView(playerLayer) },
            modifier = modifier
        )
    }
}

@OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)
private class ClipPlayerView(private val playerLayer: AVPlayerLayer) : UIView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    init {
        layer.addSublayer(playerLayer)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        playerLayer.frame = bounds
        CATransaction.commit()
    }
}
