package com.jellycine.app.ui.screens.player

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.jellycine.app.ui.screens.detail.focusLift
import com.jellycine.shared.R
import com.jellycine.data.model.AudioTranscodeMode
import com.jellycine.player.core.AudioTrackInfo
import com.jellycine.player.core.SubtitleTrackInfo
import com.jellycine.player.preferences.PlayerPreferences
import com.jellycine.ui.screens.player.*

private val PanelColor = Color.Black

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
        options = audioTracks.mapIndexed { index, track ->
            audioTrackOption(track, fallbackTitle = "$title ${index + 1}")
        },
        selectedId = currentAudioTrack?.id,
        onSelect = onTrackSelected
    )
}

@Composable
fun SubtitleTrackSelectionDialog(
    isVisible: Boolean,
    subtitleTracks: List<SubtitleTrackInfo>,
    currentSubtitleTrack: SubtitleTrackInfo?,
    onTrackSelected: (String) -> Unit
) {
    if (!isVisible) return

    val title = stringResource(R.string.player_dialog_subtitles_title)
    val numberOffset = if (subtitleTracks.firstOrNull()?.id == "off") 0 else 1
    OptionPanel(
        title = title,
        options = subtitleTracks.mapIndexed { index, track ->
            subtitleTrackOption(track, fallbackTitle = "$title ${index + numberOffset}")
        },
        selectedId = currentSubtitleTrack?.id,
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

    val originalSummary = stringResource(R.string.player_dialog_streaming_quality_original_summary)
    OptionPanel(
        title = stringResource(R.string.player_dialog_streaming_quality_title),
        summary = stringResource(R.string.player_dialog_streaming_quality_summary),
        options = qualityOptions.map { quality ->
            TrackOption(
                id = quality,
                title = quality,
                details = if (quality.equals(PlayerPreferences.STREAMING_QUALITY_ORIGINAL, ignoreCase = true)) {
                    originalSummary
                } else ""
            )
        },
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
        options = AudioTranscodeMode.entries.map { mode ->
            TrackOption(
                id = mode.preferenceValue,
                title = mode.displayName,
                details = stringResource(
                    when (mode) {
                        AudioTranscodeMode.AUTO -> R.string.player_dialog_audio_mode_auto_summary
                        AudioTranscodeMode.STEREO -> R.string.player_dialog_audio_mode_stereo_summary
                        AudioTranscodeMode.SURROUND_5_1 -> R.string.player_dialog_audio_mode_surround_summary
                        AudioTranscodeMode.PASSTHROUGH -> R.string.player_dialog_audio_mode_passthrough_summary
                    }
                )
            )
        },
        selectedId = currentMode.preferenceValue,
        onSelect = { id ->
            AudioTranscodeMode.entries.firstOrNull { it.preferenceValue == id }?.let(onModeSelected)
        }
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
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
    }
}

@Composable
private fun TrackItem(
    option: TrackOption,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val contentColor = if (isFocused) Color.Black else Color.White
    val shape = RoundedCornerShape(12.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(focusLift(isFocused, scale = 1.02f))
            .onFocusChanged { isFocused = it.isFocused }
            .onSelectKey(onSelect)
            .focusable()
            .background(
                color = if (isFocused) Color.White else Color.Transparent,
                shape = shape
            )
            .border(
                width = 1.dp,
                color = if (isSelected && !isFocused) Color.White.copy(alpha = 0.7f) else Color.Transparent,
                shape = shape
            )
            .heightIn(min = 50.dp)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = option.title,
                    color = contentColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (option.isDefault) {
                    TrackTag(stringResource(R.string.subtitle_search_default), contentColor)
                }
                if (option.isForced) {
                    TrackTag(stringResource(R.string.subtitle_search_forced), contentColor)
                }
            }
            if (option.details.isNotEmpty()) {
                Text(
                    text = option.details,
                    color = contentColor.copy(alpha = 0.6f),
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun TrackTag(text: String, color: Color) {
    Text(
        text = text,
        color = color,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp)
    )
}
