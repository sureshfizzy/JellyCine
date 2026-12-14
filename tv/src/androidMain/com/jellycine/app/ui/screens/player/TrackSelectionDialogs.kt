package com.jellycine.app.ui.screens.player

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.jellycine.app.ui.screens.detail.focusLift
import com.jellycine.shared.R
import com.jellycine.data.model.AudioTranscodeMode
import com.jellycine.player.core.AudioTrackInfo
import com.jellycine.ui.screens.player.*

private val PanelColor = Color.Black.copy(alpha = 0.65f)

@Composable
fun AudioTrackSelectionDialog(
    isVisible: Boolean,
    audioTracks: List<AudioTrackInfo>,
    currentAudioTrack: AudioTrackInfo?,
    onTrackSelected: (String) -> Unit
) {
    if (!isVisible) return

    val title = stringResource(R.string.player_dialog_audio_title)
    OptionPanel(
        title = title,
        options = audioTrackOptions(audioTracks, title),
        selectedId = currentAudioTrack?.id,
        onSelect = onTrackSelected
    )
}

@Composable
fun StreamingQualitySelectionDialog(
    isVisible: Boolean,
    qualityOptions: List<String>,
    currentQuality: String,
    onQualitySelected: (String) -> Unit
) {
    if (!isVisible) return

    OptionPanel(
        title = stringResource(R.string.player_dialog_streaming_quality_title),
        summary = stringResource(R.string.player_dialog_streaming_quality_summary),
        options = streamingQualityOptions(qualityOptions),
        selectedId = currentQuality,
        onSelect = onQualitySelected
    )
}

@Composable
fun AudioTranscodingModeDialog(
    isVisible: Boolean,
    currentMode: AudioTranscodeMode,
    onModeSelected: (AudioTranscodeMode) -> Unit
) {
    if (!isVisible) return

    OptionPanel(
        title = stringResource(R.string.player_dialog_audio_transcoding_title),
        summary = stringResource(R.string.player_dialog_audio_transcoding_summary),
        options = audioTranscodeModeOptions(),
        selectedId = currentMode.preferenceValue,
        onSelect = { id -> onModeSelected(AudioTranscodeMode.fromPreferenceValue(id)) }
    )
}

@Composable
internal fun SidePanel(
    title: String,
    modifier: Modifier = Modifier,
    summary: String = "",
    scrimAlpha: Float = 0.5f,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = scrimAlpha))
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .align(Alignment.CenterEnd)
                .background(PanelColor)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(1.dp)
                    .background(Color.White.copy(alpha = 0.15f))
            )
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(340.dp)
                    .padding(start = 12.dp, end = 12.dp, top = 26.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                if (summary.isNotBlank()) {
                    Text(
                        text = summary,
                        color = Color.White.copy(alpha = 0.46f),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
                content()
            }
        }
    }
}

@Composable
private fun OptionPanel(
    title: String,
    options: List<TrackOption>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    summary: String = ""
) {
    val selectedIndex = options.indexOfFirst { it.id == selectedId }
    val initialIndex = selectedIndex.coerceAtLeast(0)
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (initialIndex - 3).coerceAtLeast(0)
    )
    val initialFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        withFrameNanos {}
        runCatching { initialFocusRequester.requestFocus() }
    }

    SidePanel(title = title, summary = summary) {
        if (options.isEmpty()) {
            Text(
                text = stringResource(R.string.player_dialog_no_tracks_available),
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        } else {
            PanelList(listState) {
                itemsIndexed(options, key = { _, option -> option.id }) { index, option ->
                    TrackItem(
                        option = option,
                        isSelected = index == selectedIndex,
                        onSelect = { onSelect(option.id) },
                        modifier = if (index == initialIndex) {
                            Modifier.focusRequester(initialFocusRequester)
                        } else {
                            Modifier
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun TrackItem(
    option: TrackOption,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    onAdjust: ((Int) -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(focusLift(isFocused, scale = 1.02f))
            .onFocusChanged { isFocused = it.isFocused }
            .onSelectKey(onSelect)
            .onPreviewKeyEvent { event ->
                val step = when (event.key) {
                    Key.DirectionLeft -> -1
                    Key.DirectionRight -> 1
                    else -> 0
                }
                if (onAdjust == null || step == 0) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyDown) onAdjust(step)
                true
            }
            .focusable()
            .background(
                color = if (isFocused) Color.White.copy(alpha = 0.14f) else Color.Transparent,
                shape = shape
            )
            .heightIn(min = 50.dp)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = option.title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (option.details.isNotEmpty()) {
                Text(
                    text = option.details,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (trailing != null) {
            trailing()
        } else if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun ColumnScope.PanelList(listState: LazyListState, content: LazyListScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content
        )
        if (listState.canScrollForward) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(
                        Brush.verticalGradient(0f to Color.Transparent, 0.75f to PanelColor)
                    ),
                contentAlignment = Alignment.BottomCenter
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
