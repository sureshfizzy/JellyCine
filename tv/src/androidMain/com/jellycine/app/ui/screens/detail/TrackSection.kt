package com.jellycine.app.ui.screens.detail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import com.jellycine.ui.screens.detail.DetailContentState
import com.jellycine.ui.theme.AppColors

internal enum class DetailTrack { Video, Audio, Subtitles }

private fun DetailContentState.options(track: DetailTrack): List<String> = when (track) {
    DetailTrack.Video -> videoOptions
    DetailTrack.Audio -> audioOptions
    DetailTrack.Subtitles -> subtitleOptions.takeIf { it.size > 1 }.orEmpty()
}

private fun DetailContentState.selected(track: DetailTrack): String = when (track) {
    DetailTrack.Video -> displayedSelectedVideo
    DetailTrack.Audio -> selectedAudio
    DetailTrack.Subtitles -> selectedSubtitle
}.ifBlank { options(track).firstOrNull().orEmpty() }

private fun DetailContentState.select(track: DetailTrack, option: String) = when (track) {
    DetailTrack.Video -> onVideoOptionSelected(option)
    DetailTrack.Audio -> onAudioOptionSelected(option)
    DetailTrack.Subtitles -> onSubtitleOptionSelected(option)
}

internal fun DetailContentState.availableTracks() =
    DetailTrack.entries.filter { options(it).isNotEmpty() }

@Composable
internal fun TrackPills(
    state: DetailContentState,
    upFocusRequester: FocusRequester,
    onTrackClick: (DetailTrack) -> Unit,
    modifier: Modifier = Modifier
) {
    val tracks = state.availableTracks()
    if (tracks.isEmpty()) return
    val firstPillRequester = remember { FocusRequester() }

    Row(
        modifier = modifier
            .padding(top = 4.dp)
            .focusRow(firstPillRequester),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tracks.forEach { track ->
            TrackPill(
                label = track.name,
                value = state.selected(track),
                hasChoices = state.options(track).size > 1,
                onClick = { onTrackClick(track) },
                modifier = Modifier
                    .then(
                        if (track == tracks.first()) {
                            Modifier.focusRequester(firstPillRequester)
                        } else {
                            Modifier
                        }
                    )
                    .focusProperties { up = upFocusRequester }
            )
        }
    }
}

@Composable
internal fun TrackPill(
    label: String,
    value: String,
    hasChoices: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val contentColor = if (focused) Color.Black else Color.White

    Row(
        modifier = modifier
            .then(focusLift(focused))
            .onFocusChanged { focused = it.isFocused }
            .clip(CircleShape)
            .background(if (focused) Color.White else Color.Black.copy(alpha = 0.66f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            .clickable(onClick = onClick)
            .height(32.dp)
            .padding(start = 4.dp, end = if (hasChoices) 8.dp else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label.uppercase(),
            fontSize = 9.sp,
            lineHeight = 12.sp,
            letterSpacing = 0.8.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier
                .clip(CircleShape)
                .background(if (focused) Color.Black else Color.White.copy(alpha = 0.14f))
                .padding(horizontal = 9.dp, vertical = 5.dp)
        )
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 170.dp)
        )
        if (hasChoices) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
internal fun TrackPanel(
    state: DetailContentState,
    track: DetailTrack,
    onDismiss: () -> Unit
) {
    val options = state.options(track)
    val selectedIndex = options.indexOf(state.selected(track)).coerceAtLeast(0)
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (selectedIndex - 3).coerceAtLeast(0)
    )
    val selectedFocusRequester = remember { FocusRequester() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.CenterEnd
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(360.dp)
                    .clip(RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp))
                    .background(AppColors.Surface)
                    .padding(horizontal = 18.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = track.name,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(options) { index, option ->
                        val isSelected = index == selectedIndex
                        TrackChoice(
                            option = option,
                            detail = state.videoInlineMetaText.takeIf {
                                track == DetailTrack.Video && isSelected
                            },
                            isSelected = isSelected,
                            onClick = {
                                state.select(track, option)
                                onDismiss()
                            },
                            modifier = if (isSelected) {
                                Modifier.focusRequester(selectedFocusRequester)
                            } else {
                                Modifier
                            }
                        )
                    }
                }
            }
        }

        LaunchedEffect(Unit) {
            withFrameNanos {}
            runCatching { selectedFocusRequester.requestFocus() }
        }
    }
}

@Composable
private fun TrackChoice(
    option: String,
    detail: String?,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val separator = listOf(" / ", " - ").firstOrNull { it in option }
    val title = separator?.let { option.substringBefore(it) } ?: option
    val subtitle = separator?.let { option.substringAfter(it).replace(it, " · ") } ?: detail
    val shape = RoundedCornerShape(12.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(
                when {
                    focused -> Color.White.copy(alpha = 0.18f)
                    isSelected -> AppColors.Accent.copy(alpha = 0.19f)
                    else -> Color.Transparent
                }
            )
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = Color.White.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = AppColors.Accent,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
