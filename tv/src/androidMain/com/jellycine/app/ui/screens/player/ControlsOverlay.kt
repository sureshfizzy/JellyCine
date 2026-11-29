package com.jellycine.app.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.jellycine.app.ui.screens.detail.*
import com.jellycine.shared.R
import com.jellycine.player.core.ChapterMarker
import com.jellycine.ui.screens.player.*
import kotlin.math.abs
import kotlin.math.roundToInt

private const val SEEK_BAR_HEIGHT_DP = 20
private const val SEEK_STEP_FRACTION = 0.01f

enum class PlayerControl { PLAY_PAUSE, AUDIO, SUBTITLES, SETTINGS, MEDIA_INFO }

internal fun Modifier.onSelectKey(onSelect: () -> Unit) = onPreviewKeyEvent { event ->
    val isSelect = event.key == Key.Enter ||
        event.key == Key.NumPadEnter ||
        event.key == Key.DirectionCenter
    if (isSelect && event.type == KeyEventType.KeyDown) onSelect()
    isSelect
}

@Composable
fun ControlsOverlay(
    title: String,
    mediaLogoUrl: String? = null,
    seasonEpisodeLabel: String? = null,
    chapterMarkers: List<ChapterMarker> = emptyList(),
    isPlaying: Boolean,
    currentPosition: Long,
    bufferedPosition: Long = 0L,
    duration: Long,
    onPlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    hdrLabel: String? = null,
    isSpatialAudioEnabled: Boolean = false,
    subtitleLabel: String = "",
    audioLabel: String = "",
    aspectRatioLabel: String = "",
    settingsLabel: String = "",
    settingsValue: String = "",
    showPlaybackSettingsButton: Boolean = true,
    onShowMediaInfo: () -> Unit = {},
    onShowPlaybackSettings: () -> Unit = {},
    onShowAudioTrackSelection: () -> Unit = {},
    onShowSubtitleTrackSelection: () -> Unit = {},
    onCycleAspectRatio: () -> Unit = {},
    onSeekBackward: () -> Unit = {},
    onSeekForward: () -> Unit = {},
    seekBackwardSeconds: Int = 30,
    seekForwardSeconds: Int = 30,
    canPlayPreviousEpisode: Boolean = false,
    canPlayNextEpisode: Boolean = false,
    onPlayPreviousEpisode: () -> Unit = {},
    onPlayNextEpisode: () -> Unit = {},
    onScrubStateChange: (Boolean) -> Unit = {},
    controlFocusRequesters: Map<PlayerControl, FocusRequester> = remember {
        PlayerControl.entries.associateWith { FocusRequester() }
    },
    promptFocusRequester: FocusRequester = FocusRequester.Default,
    returnControl: PlayerControl? = null
) {
    val playPauseFocus = controlFocusRequesters.getValue(PlayerControl.PLAY_PAUSE)
    val pillRowFocus = remember { FocusRequester() }
    val seekBarFocus = remember { FocusRequester() }

    val overlayGradient = remember {
        Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.80f),
            0.30f to Color.Transparent,
            0.54f to Color.Transparent,
            0.78f to Color.Black.copy(alpha = 0.60f),
            1f to Color.Black.copy(alpha = 0.93f)
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.25f))
            .background(overlayGradient)
    ) {
        PlayerTitle(
            title = title,
            mediaLogoUrl = mediaLogoUrl,
            seasonEpisodeLabel = seasonEpisodeLabel,
            hdrLabel = hdrLabel,
            isSpatialAudioEnabled = isSpatialAudioEnabled,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 48.dp, top = 30.dp)
        )

        val transportFocus = Modifier.focusProperties {
            up = promptFocusRequester
            down = pillRowFocus
        }

        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .focusRow(playPauseFocus),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (canPlayPreviousEpisode) {
                CircleButton(
                    onClick = onPlayPreviousEpisode,
                    icon = Icons.Filled.SkipPrevious,
                    contentDescription = stringResource(R.string.player_previous_episode),
                    modifier = transportFocus
                )
            }

            CircleButton(
                onClick = onSeekBackward,
                icon = replayIcon(seekBackwardSeconds),
                contentDescription = "Rewind $seekBackwardSeconds seconds",
                modifier = transportFocus
            )

            Box(contentAlignment = Alignment.Center) {
                CircleButton(
                    onClick = onPlayPause,
                    icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    modifier = transportFocus.focusRequester(playPauseFocus),
                    size = 70.dp,
                    iconSize = 44.dp
                )
                if (isLoading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 3.dp,
                        modifier = Modifier.requiredSize(88.dp)
                    )
                }
            }

            CircleButton(
                onClick = onSeekForward,
                icon = replayforwardIcon(seekForwardSeconds),
                contentDescription = "Forward $seekForwardSeconds seconds",
                modifier = transportFocus,
                iconModifier = Modifier.graphicsLayer {
                    if (seekForwardSeconds != 5 &&
                        seekForwardSeconds != 10 &&
                        seekForwardSeconds != 30
                    ) {
                        scaleX = -1f
                    }
                }
            )

            if (canPlayNextEpisode) {
                CircleButton(
                    onClick = onPlayNextEpisode,
                    icon = Icons.Filled.SkipNext,
                    contentDescription = stringResource(R.string.player_next_episode),
                    modifier = transportFocus
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 48.dp)
                .padding(bottom = 34.dp)
                .align(Alignment.BottomCenter),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val pillFocus = Modifier.focusProperties {
                up = playPauseFocus
                down = seekBarFocus
            }
            fun pill(control: PlayerControl, onClick: () -> Unit) = pillFocus
                .focusRequester(controlFocusRequesters.getValue(control))
                .onSelectKey(onClick)

            val pillRowFallback = returnControl?.takeIf { it != PlayerControl.PLAY_PAUSE }
                ?: PlayerControl.AUDIO

            Row(
                modifier = Modifier
                    .focusRequester(pillRowFocus)
                    .focusRow(controlFocusRequesters.getValue(pillRowFallback)),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrackPill(
                    label = stringResource(R.string.player_dialog_audio_title),
                    value = audioLabel,
                    hasChoices = false,
                    onClick = onShowAudioTrackSelection,
                    modifier = pill(PlayerControl.AUDIO, onShowAudioTrackSelection)
                )
                TrackPill(
                    label = stringResource(R.string.player_dialog_subtitles_title),
                    value = subtitleLabel,
                    hasChoices = false,
                    onClick = onShowSubtitleTrackSelection,
                    modifier = pill(PlayerControl.SUBTITLES, onShowSubtitleTrackSelection)
                )
                if (showPlaybackSettingsButton) {
                    TrackPill(
                        label = settingsLabel,
                        value = settingsValue,
                        hasChoices = false,
                        onClick = onShowPlaybackSettings,
                        modifier = pill(PlayerControl.SETTINGS, onShowPlaybackSettings)
                    )
                }
                TrackPill(
                    label = "Screen",
                    value = aspectRatioLabel,
                    hasChoices = false,
                    onClick = onCycleAspectRatio,
                    modifier = pillFocus.onSelectKey(onCycleAspectRatio)
                )
                CircleButton(
                    onClick = onShowMediaInfo,
                    icon = Icons.Outlined.Info,
                    contentDescription = "Media Info",
                    modifier = pillFocus.focusRequester(
                        controlFocusRequesters.getValue(PlayerControl.MEDIA_INFO)
                    ),
                    size = 40.dp,
                    iconSize = 22.dp
                )
            }

            SeekBar(
                currentPosition = currentPosition,
                bufferedPosition = bufferedPosition,
                duration = duration,
                chapterMarkers = chapterMarkers,
                onSeek = onSeek,
                onScrubStateChange = onScrubStateChange,
                modifier = Modifier
                    .focusRequester(seekBarFocus)
                    .focusProperties { up = pillRowFocus }
            )
        }
    }
}

@Composable
private fun PlayerTitle(
    title: String,
    mediaLogoUrl: String?,
    seasonEpisodeLabel: String?,
    hdrLabel: String?,
    isSpatialAudioEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val logoRequest = remember(context, mediaLogoUrl) {
        mediaLogoUrl?.takeIf { it.isNotBlank() }?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .size(coil3.size.Size(480, 140))
                .build()
        }
    }

    Column(
        modifier = modifier.widthIn(max = 560.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (logoRequest != null) {
            AsyncImage(
                model = logoRequest,
                contentDescription = "$title logo",
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart,
                modifier = Modifier
                    .height(32.dp)
                    .widthIn(min = 32.dp, max = 220.dp)
            )
        } else if (title.isNotBlank()) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!seasonEpisodeLabel.isNullOrBlank()) {
                Text(
                    text = seasonEpisodeLabel,
                    color = Color.White.copy(alpha = 0.82f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            if (hdrLabel != null) {
                PlayerBadge(
                    text = hdrLabel,
                    color = Color.White,
                    background = Color.White.copy(alpha = 0.12f)
                )
            }
            if (isSpatialAudioEnabled) {
                PlayerBadge(
                    text = "Spatial Audio",
                    color = Color(0xFF4FD06B),
                    background = Color(0xFF4FD06B).copy(alpha = 0.19f),
                    icon = ImageVector.vectorResource(R.drawable.ic_spatial_audio)
                )
            }
        }
    }
}

@Composable
private fun PlayerBadge(
    text: String,
    color: Color,
    background: Color,
    icon: ImageVector? = null
) {
    Row(
        modifier = Modifier
            .background(background, RoundedCornerShape(5.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun CircleButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    iconSize: Dp = 30.dp,
    iconModifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .then(focusLift(isFocused, scale = 1.1f))
            .size(size)
            .onFocusChanged { isFocused = it.isFocused }
            .onSelectKey(onClick)
            .focusable()
            .background(
                color = if (isFocused) Color.White else Color.Black.copy(alpha = 0.53f),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isFocused) Color.Black else Color.White,
            modifier = iconModifier.size(iconSize)
        )
    }
}

@Composable
private fun SeekBar(
    currentPosition: Long,
    bufferedPosition: Long,
    duration: Long,
    chapterMarkers: List<ChapterMarker>,
    onSeek: (Float) -> Unit,
    onScrubStateChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = progressOf(currentPosition, duration)
    var isFocused by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableFloatStateOf(progress) }
    var isScrubbing by remember { mutableStateOf(false) }

    LaunchedEffect(progress) {
        if (!isScrubbing) {
            scrubProgress = progress
        }
    }

    val scrubPosition = (duration * scrubProgress).toLong()

    fun cancelScrub() {
        isScrubbing = false
        scrubProgress = progress
        onScrubStateChange(false)
    }

    SeekRow(
        position = if (isScrubbing) scrubPosition else currentPosition,
        duration = duration,
        modifier = modifier
            .onFocusChanged {
                isFocused = it.isFocused
                if (!it.isFocused && isScrubbing) {
                    cancelScrub()
                }
            }
            .onPreviewKeyEvent { event ->
                if (!isFocused) return@onPreviewKeyEvent false
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false

                when (event.key) {
                    Key.DirectionLeft, Key.DirectionRight -> {
                        if (!isScrubbing) {
                            isScrubbing = true
                            scrubProgress = progress
                            onScrubStateChange(true)
                        }
                        val step = if (event.key == Key.DirectionLeft) {
                            -SEEK_STEP_FRACTION
                        } else {
                            SEEK_STEP_FRACTION
                        }
                        scrubProgress = (scrubProgress + step).coerceIn(0f, 1f)
                        true
                    }
                    Key.Enter, Key.NumPadEnter, Key.DirectionCenter -> {
                        if (isScrubbing) {
                            isScrubbing = false
                            onSeek(scrubProgress)
                            onScrubStateChange(false)
                        }
                        true
                    }
                    Key.Back -> {
                        if (isScrubbing) {
                            cancelScrub()
                            true
                        } else false
                    }
                    else -> false
                }
            }
            .focusable()
    ) {
        SeekTrack(
            progress = scrubProgress,
            bufferedProgress = progressOf(bufferedPosition, duration),
            duration = duration,
            chapterMarkers = chapterMarkers,
            isFocused = isFocused,
            showThumb = isFocused || isScrubbing,
            bubbleText = formatTime(scrubPosition).takeIf { isScrubbing && duration > 0L },
            bubbleCaption = "Select to jump"
        )
    }
}

@Composable
fun QuickSeekOverlay(
    seekSeconds: Int,
    currentPosition: Long,
    bufferedPosition: Long,
    duration: Long,
    chapterMarkers: List<ChapterMarker>,
    modifier: Modifier = Modifier
) {
    val gradient = remember {
        Brush.verticalGradient(
            0.74f to Color.Transparent,
            1f to Color.Black.copy(alpha = 0.80f)
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(gradient)
    ) {
        SeekRow(
            position = currentPosition,
            duration = duration,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 48.dp, end = 48.dp, bottom = 34.dp)
        ) {
            SeekTrack(
                progress = progressOf(currentPosition, duration),
                bufferedProgress = progressOf(bufferedPosition, duration),
                duration = duration,
                chapterMarkers = chapterMarkers,
                isFocused = false,
                showThumb = true,
                bubbleText = if (seekSeconds > 0) "+${seekSeconds}s" else "${seekSeconds}s"
            )
        }
    }
}

@Composable
private fun SeekRow(
    position: Long,
    duration: Long,
    modifier: Modifier = Modifier,
    track: @Composable () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(SEEK_BAR_HEIGHT_DP.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = formatTime(position),
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.widthIn(min = 48.dp)
        )
        Box(modifier = Modifier.weight(1f)) {
            track()
        }
        Text(
            text = formatTime(duration),
            color = Color.White.copy(alpha = 0.74f),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SeekTrack(
    progress: Float,
    bufferedProgress: Float,
    duration: Long,
    chapterMarkers: List<ChapterMarker>,
    isFocused: Boolean,
    showThumb: Boolean,
    bubbleText: String?,
    bubbleCaption: String? = null
) {
    val trackHeight by animateDpAsState(
        targetValue = if (isFocused) 10.dp else 6.dp,
        label = "seekTrackHeight"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(SEEK_BAR_HEIGHT_DP.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val yOffset = size.height / 2
            val trackInset = trackHeight.toPx() / 2f
            val trackStart = Offset(trackInset, yOffset)
            val trackEnd = Offset(size.width - trackInset, yOffset)
            val currentTrackHeight = trackHeight.toPx()
            val markerSpacingPx = 8.dp.toPx()
            val markerStrokeWidth = 2.dp.toPx()
            val markerVerticalInset = 1.dp.toPx()

            // Background full track
            drawLine(
                color = Color.White.copy(alpha = 0.20f),
                start = trackStart,
                end = trackEnd,
                strokeWidth = currentTrackHeight,
                cap = StrokeCap.Round
            )

            // Buffered progress track
            if (bufferedProgress > 0f) {
                val bufferedX = trackStart.x + (trackEnd.x - trackStart.x) * bufferedProgress
                drawLine(
                    color = Color.White.copy(alpha = 0.33f),
                    start = trackStart,
                    end = Offset(bufferedX, yOffset),
                    strokeWidth = currentTrackHeight,
                    cap = StrokeCap.Round
                )
            }

            // Played progress track
            if (progress > 0f) {
                val progressX = trackStart.x + (trackEnd.x - trackStart.x) * progress
                drawLine(
                    color = Color.White,
                    start = trackStart,
                    end = Offset(progressX, yOffset),
                    strokeWidth = currentTrackHeight,
                    cap = StrokeCap.Round
                )
            }

            if (duration > 0L && chapterMarkers.isNotEmpty()) {
                var lastMarkerX = Float.NEGATIVE_INFINITY
                chapterMarkers.forEach { marker ->
                    val markerProgress = (marker.positionMs.toFloat() / duration.toFloat())
                        .coerceIn(0f, 1f)
                    if (markerProgress <= 0f || markerProgress >= 1f) return@forEach

                    val markerX = trackStart.x + (trackEnd.x - trackStart.x) * markerProgress
                    if (abs(markerX - lastMarkerX) < markerSpacingPx) return@forEach

                    drawLine(
                        color = Color.Black.copy(alpha = 0.66f),
                        start = Offset(markerX, yOffset - currentTrackHeight / 2f + markerVerticalInset),
                        end = Offset(markerX, yOffset + currentTrackHeight / 2f - markerVerticalInset),
                        strokeWidth = markerStrokeWidth,
                        cap = StrokeCap.Round
                    )
                    lastMarkerX = markerX
                }
            }

            if (showThumb) {
                drawCircle(
                    color = Color.White,
                    radius = 9.dp.toPx(),
                    center = Offset(trackStart.x + (trackEnd.x - trackStart.x) * progress, yOffset)
                )
            }
        }

        AnimatedVisibility(
            visible = bubbleText != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(Constraints())
                val maxX = (constraints.maxWidth - placeable.width).coerceAtLeast(0)
                val x = (constraints.maxWidth * progress - placeable.width / 2f)
                    .roundToInt()
                    .coerceIn(0, maxX)
                layout(constraints.maxWidth, 0) {
                    placeable.place(x, -placeable.height - 6.dp.roundToPx())
                }
            }
        ) {
            Column(
                modifier = Modifier
                    .background(Color.White, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = bubbleText.orEmpty(),
                    color = Color.Black,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                if (bubbleCaption != null) {
                    Text(
                        text = bubbleCaption,
                        color = Color.Black.copy(alpha = 0.53f),
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

private fun progressOf(position: Long, duration: Long): Float =
    if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f

@Preview(
    name = "TV Controls - Playing",
    showBackground = true,
    widthDp = 960,
    heightDp = 540,
    backgroundColor = 0xFF000000
)
@Composable
fun ControlsOverlayPreviewPlaying() {
    ControlsOverlay(
        title = "The Matrix Reloaded",
        chapterMarkers = listOf(
            ChapterMarker(positionMs = 540000L, label = "Chapter 1"),
            ChapterMarker(positionMs = 1740000L, label = "Chapter 2"),
            ChapterMarker(positionMs = 3120000L, label = "Chapter 3")
        ),
        isPlaying = true,
        currentPosition = 1800000L,
        duration = 8280000L,
        onPlayPause = { },
        onSeek = { },
        isSpatialAudioEnabled = true,
        onShowMediaInfo = { },
        onShowAudioTrackSelection = { },
        onShowSubtitleTrackSelection = { },
        onCycleAspectRatio = { },
        onSeekBackward = { },
        onSeekForward = { },
        canPlayPreviousEpisode = true,
        canPlayNextEpisode = true
    )
}

@Preview(
    name = "TV Controls - Paused",
    showBackground = true,
    widthDp = 960,
    heightDp = 540,
    backgroundColor = 0xFF000000
)
@Composable
fun ControlsOverlayPreviewPaused() {
    ControlsOverlay(
        title = "Inception",
        chapterMarkers = listOf(
            ChapterMarker(positionMs = 600000L, label = "Dream 1"),
            ChapterMarker(positionMs = 2520000L, label = "Dream 2"),
            ChapterMarker(positionMs = 5100000L, label = "Dream 3")
        ),
        isPlaying = false,
        currentPosition = 3600000L,
        duration = 8880000L,
        onPlayPause = { },
        onSeek = { },
        isSpatialAudioEnabled = false,
        onShowMediaInfo = { },
        onShowAudioTrackSelection = { },
        onShowSubtitleTrackSelection = { },
        onCycleAspectRatio = { },
        onSeekBackward = { },
        onSeekForward = { }
    )
}
