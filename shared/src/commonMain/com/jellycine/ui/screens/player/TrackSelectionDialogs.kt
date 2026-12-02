package com.jellycine.ui.screens.player

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.jellycine.data.model.*
import com.jellycine.data.repository.MediaRepository
import com.jellycine.player.core.*
import com.jellycine.player.preferences.PlayerPreferences
import com.jellycine.resources.*
import kotlinx.coroutines.*
import org.jetbrains.compose.resources.stringResource

private val PanelColor = Color.Black
private val PanelEdgeColor = Color.White.copy(alpha = 0.18f)
private val PanelShape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)
private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val PanelWidth = 300.dp
private val PanelContentPadding = 10.dp
private val SheetMaxWidth = 560.dp
private const val PANEL_ANIMATION_MS = 200
private const val INITIAL_VISIBLE_ROWS = 4

@Composable
fun AudioTrackSelectionDialog(
    isVisible: Boolean,
    audioTracks: List<AudioTrackInfo>,
    currentAudioTrack: AudioTrackInfo?,
    onTrackSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    PlayerPanel(isVisible = isVisible, onDismiss = onDismiss) {
        val title = stringResource(Res.string.player_dialog_audio_title)
        TrackPanelContent(
            title = title,
            options = audioTracks.mapIndexed { index, track ->
                audioTrackOption(track, fallbackTitle = "$title ${index + 1}")
            },
            selectedId = currentAudioTrack?.id,
            onOptionSelected = onTrackSelected,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun SubtitleTrackSelectionDialog(
    isVisible: Boolean,
    subtitleTracks: List<SubtitleTrackInfo>,
    currentSubtitleTrack: SubtitleTrackInfo?,
    onTrackSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    PlayerPanel(isVisible = isVisible, onDismiss = onDismiss) {
        val title = stringResource(Res.string.player_dialog_subtitles_title)
        val numberOffset = if (subtitleTracks.firstOrNull()?.id == "off") 0 else 1
        TrackPanelContent(
            title = title,
            options = subtitleTracks.mapIndexed { index, track ->
                subtitleTrackOption(track, fallbackTitle = "$title ${index + numberOffset}")
            },
            selectedId = currentSubtitleTrack?.id,
            onOptionSelected = onTrackSelected,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun StreamingQualitySelectionDialog(
    isVisible: Boolean,
    qualityOptions: List<String>,
    currentQuality: String,
    onQualitySelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    PlayerPanel(isVisible = isVisible, onDismiss = onDismiss) {
        TrackPanelContent(
            title = stringResource(Res.string.player_dialog_streaming_quality_title),
            summary = stringResource(Res.string.player_dialog_streaming_quality_summary),
            options = qualityOptions.map { quality ->
                TrackOption(
                    id = quality,
                    title = quality,
                    details = if (quality.equals(PlayerPreferences.STREAMING_QUALITY_ORIGINAL, ignoreCase = true)) {
                        stringResource(Res.string.player_dialog_streaming_quality_original_summary)
                    } else {
                        ""
                    }
                )
            },
            selectedId = currentQuality,
            onOptionSelected = onQualitySelected,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun AudioTranscodingModeDialog(
    isVisible: Boolean,
    currentMode: AudioTranscodeMode,
    onModeSelected: (AudioTranscodeMode) -> Unit,
    onDismiss: () -> Unit
) {
    PlayerPanel(isVisible = isVisible, onDismiss = onDismiss) {
        TrackPanelContent(
            title = stringResource(Res.string.player_dialog_audio_transcoding_title),
            summary = stringResource(Res.string.player_dialog_audio_transcoding_summary),
            options = AudioTranscodeMode.entries.map { mode ->
                TrackOption(
                    id = mode.preferenceValue,
                    title = mode.displayName,
                    details = stringResource(
                        when (mode) {
                            AudioTranscodeMode.AUTO -> Res.string.player_dialog_audio_mode_auto_summary
                            AudioTranscodeMode.STEREO -> Res.string.player_dialog_audio_mode_stereo_summary
                            AudioTranscodeMode.SURROUND_5_1 -> Res.string.player_dialog_audio_mode_surround_summary
                            AudioTranscodeMode.PASSTHROUGH -> Res.string.player_dialog_audio_mode_passthrough_summary
                        }
                    )
                )
            },
            selectedId = currentMode.preferenceValue,
            onOptionSelected = { id ->
                AudioTranscodeMode.entries.firstOrNull { it.preferenceValue == id }?.let(onModeSelected)
            },
            onDismiss = onDismiss
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PlayerPanel(
    isVisible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = isVisible,
        modifier = Modifier.fillMaxSize(),
        enter = fadeIn(tween(PANEL_ANIMATION_MS)),
        exit = fadeOut(tween(PANEL_ANIMATION_MS))
    ) {
        BackHandler(enabled = isVisible, onBack = onDismiss)

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isLandscape = maxWidth > maxHeight
            val sheetMaxHeight = maxHeight * 0.6f
            val edgeColors = listOf(PanelEdgeColor, Color.Transparent)
            val edgeBrush = when {
                !isLandscape -> Brush.verticalGradient(edgeColors)
                LocalLayoutDirection.current == LayoutDirection.Rtl -> Brush.horizontalGradient(edgeColors.reversed())
                else -> Brush.horizontalGradient(edgeColors)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f))
                    .pointerInput(onDismiss) { detectTapGestures { onDismiss() } }
            )

            Surface(
                modifier = if (isLandscape) {
                    Modifier
                        .align(Alignment.CenterEnd)
                        .slideFromEnd(this@AnimatedVisibility)
                        .fillMaxHeight()
                } else {
                    Modifier
                        .align(Alignment.BottomCenter)
                        .slideFromBottom(this@AnimatedVisibility)
                        .widthIn(max = SheetMaxWidth)
                        .fillMaxWidth()
                        .heightIn(max = sheetMaxHeight)
                },
                shape = if (isLandscape) PanelShape else SheetShape,
                color = PanelColor,
                contentColor = Color.White,
                border = BorderStroke(1.dp, edgeBrush)
            ) {
                Box(
                    modifier = if (isLandscape) {
                        // iOS safe areas cover both sides in landscape; the cutout is only on its real side.
                        Modifier
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
                            .windowInsetsPadding(
                                WindowInsets.displayCutout
                                    .only(WindowInsetsSides.End)
                                    .exclude(WindowInsets(left = PanelContentPadding, right = PanelContentPadding))
                            )
                            .width(PanelWidth)
                    } else {
                        Modifier.windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                        )
                    }
                ) {
                    ProvideTextStyle(LocalTextStyle.current.copy(letterSpacing = 0.sp)) {
                        content()
                    }
                }
            }
        }
    }
}

@Composable
private fun Modifier.slideFromEnd(scope: AnimatedVisibilityScope): Modifier {
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    return with(scope) {
        animateEnterExit(
            enter = slideInHorizontally(tween(PANEL_ANIMATION_MS)) { it * direction },
            exit = slideOutHorizontally(tween(PANEL_ANIMATION_MS)) { it * direction }
        )
    }
}

@Composable
private fun Modifier.slideFromBottom(scope: AnimatedVisibilityScope): Modifier {
    return with(scope) {
        animateEnterExit(
            enter = slideInVertically(tween(PANEL_ANIMATION_MS)) { it },
            exit = slideOutVertically(tween(PANEL_ANIMATION_MS)) { it }
        )
    }
}

@Composable
private fun TrackPanelContent(
    title: String,
    options: List<TrackOption>,
    selectedId: String?,
    onOptionSelected: (String) -> Unit,
    onDismiss: () -> Unit,
    summary: String = ""
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 10.dp, top = 8.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                color = Color.White,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = onDismiss) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .background(Color.White.copy(alpha = 0.1f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (summary.isNotBlank()) {
            Text(
                text = summary,
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(start = 22.dp, end = 22.dp, bottom = 10.dp)
            )
        }

        if (options.isEmpty()) {
            Text(
                text = stringResource(Res.string.player_dialog_no_tracks_available),
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 14.sp,
                modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 6.dp, bottom = 22.dp)
            )
        } else {
            val selectedIndex = options.indexOfFirst { it.id == selectedId }
            val listState = rememberLazyListState(
                initialFirstVisibleItemIndex = if (selectedIndex < INITIAL_VISIBLE_ROWS) 0 else selectedIndex - 1
            )
            Box(modifier = Modifier.weight(1f, fill = false)) {
                LazyColumn(
                    modifier = Modifier.selectableGroup(),
                    state = listState,
                    contentPadding = PaddingValues(
                        start = PanelContentPadding,
                        end = PanelContentPadding,
                        top = 2.dp,
                        bottom = 10.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(items = options, key = { _, option -> option.id }) { index, option ->
                        TrackRow(
                            option = option,
                            isSelected = index == selectedIndex,
                            onSelected = { onOptionSelected(option.id) }
                        )
                    }
                }
                if (listState.canScrollForward) {
                    MoreBelowHint(Modifier.align(Alignment.BottomCenter))
                }
            }
        }
    }
}

@Composable
private fun MoreBelowHint(modifier: Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.7f to PanelColor)),
        contentAlignment = Alignment.BottomCenter
    ) {
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun TrackRow(
    option: TrackOption,
    isSelected: Boolean,
    onSelected: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isSelected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onSelected)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = option.title,
                    modifier = Modifier.weight(1f, fill = false),
                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.88f),
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (option.isDefault) TrackTag(stringResource(Res.string.subtitle_search_default))
                if (option.isForced) TrackTag(stringResource(Res.string.subtitle_search_forced))
            }
            if (option.details.isNotEmpty()) {
                Text(
                    text = option.details,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (isSelected) {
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
private fun TrackTag(text: String) {
    Text(
        text = text,
        color = Color.White.copy(alpha = 0.75f),
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        modifier = Modifier
            .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp)
    )
}

data class TrackOption(
    val id: String,
    val title: String,
    val details: String = "",
    val isDefault: Boolean = false,
    val isForced: Boolean = false
)

fun audioTrackOption(track: AudioTrackInfo, fallbackTitle: String): TrackOption {
    val codec = track.codec
        ?.takeIf { it.isNotBlank() }
        ?.takeUnless { track.label.contains(it, ignoreCase = true) }
        ?.let(::audioCodecName)
        ?.takeUnless { track.label.contains(it, ignoreCase = true) }
    val channels = audioChannelName(track.channelCount)
        ?.takeUnless { track.label.contains(it, ignoreCase = true) || channelLayout.containsMatchIn(track.label) }

    return trackOption(
        id = track.id,
        label = track.label,
        language = track.language,
        extraDetails = listOfNotNull(codec, channels),
        fallbackTitle = fallbackTitle
    )
}

fun subtitleTrackOption(track: SubtitleTrackInfo, fallbackTitle: String): TrackOption {
    return trackOption(
        id = track.id,
        label = track.label,
        language = track.language,
        isDefault = track.isDefault,
        isForced = track.isForced,
        fallbackTitle = fallbackTitle
    )
}

/** Splits a server label such as "English - Dolby Digital - 5.1 - Default" into title, details and tags. */
private fun trackOption(
    id: String,
    label: String,
    language: String?,
    fallbackTitle: String,
    extraDetails: List<String> = emptyList(),
    isDefault: Boolean = false,
    isForced: Boolean = false
): TrackOption {
    val parts = label.split(" - ").map { it.trim() }.filter { it.isNotEmpty() }
    val text = parts.filterNot { it.equals("Default", ignoreCase = true) || it.equals("Forced", ignoreCase = true) }
    val remaining = text.joinToString(" ")

    fun hasTag(tag: String, flag: Boolean) =
        parts.any { it.equals(tag, ignoreCase = true) } || (flag && !remaining.contains(tag, ignoreCase = true))

    return TrackOption(
        id = id,
        title = text.firstOrNull() ?: languageName(language) ?: fallbackTitle,
        details = (text.drop(1).map(::formatName) + extraDetails).joinToString(" \u00B7 "),
        isDefault = hasTag("Default", isDefault),
        isForced = hasTag("Forced", isForced)
    )
}

private fun languageName(code: String?): String? {
    val language = code?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) } ?: return null
    return SubtitleLanguages.byCode(language)?.name ?: language.uppercase()
}

private fun formatName(detail: String): String = when (detail.uppercase()) {
    "SUBRIP" -> "SRT"
    "PGSSUB" -> "PGS"
    "DVDSUB" -> "VobSub"
    else -> detail
}

private val channelLayout = Regex("""\b\d\.\d\b""")

private fun audioChannelName(channelCount: Int): String? = when {
    channelCount <= 0 -> null
    channelCount == 1 -> "Mono"
    channelCount == 2 -> "Stereo"
    channelCount == 6 -> "5.1"
    channelCount == 8 -> "7.1"
    else -> "${channelCount}ch"
}

private fun audioCodecName(codec: String): String {
    val name = codec.lowercase()
    return when {
        name == "aac" || name.startsWith("mp4a") -> "AAC"
        name == "eac3" || name == "ec-3" -> "Dolby Digital Plus"
        name == "ac3" || name == "ac-3" -> "Dolby Digital"
        name == "truehd" -> "Dolby TrueHD"
        name == "dtshd" -> "DTS-HD"
        name == "opus" -> "Opus"
        name == "vorbis" -> "Vorbis"
        else -> codec.uppercase()
    }
}

sealed interface SubtitleSearchUiState {
    data object Loading : SubtitleSearchUiState
    data class Results(val items: List<RemoteSubtitleInfo>) : SubtitleSearchUiState
    data object Error : SubtitleSearchUiState
}

class SubtitleSearch(
    private val mediaRepository: MediaRepository,
    private val itemId: String,
    private val scope: CoroutineScope,
    private val onDownloaded: (Int?) -> Unit
) {
    var uiState by mutableStateOf<SubtitleSearchUiState>(SubtitleSearchUiState.Loading)
        private set
    var downloadingId by mutableStateOf<String?>(null)
        private set
    var downloadedId by mutableStateOf<String?>(null)
        private set
    var downloadFailed by mutableStateOf(false)
        private set

    suspend fun search(language: String) {
        uiState = SubtitleSearchUiState.Loading
        downloadedId = null
        downloadFailed = false
        val result = mediaRepository.searchRemoteSubtitles(itemId, language)
        currentCoroutineContext().ensureActive()
        uiState = result.fold(
            onSuccess = { SubtitleSearchUiState.Results(it) },
            onFailure = { SubtitleSearchUiState.Error }
        )
    }

    fun download(info: RemoteSubtitleInfo) {
        val subtitleId = info.id ?: return
        if (downloadingId != null || downloadedId == subtitleId) return
        downloadingId = subtitleId
        downloadFailed = false
        scope.launch {
            val existing = mediaRepository.getSubtitleTracks(itemId).getOrNull()?.map { it.path }
            val result = mediaRepository.downloadRemoteSubtitle(itemId, subtitleId)
            val addedIndex = if (result.isSuccess && existing != null) addedStreamIndex(existing) else null
            downloadingId = null
            if (result.isSuccess) {
                downloadedId = subtitleId
                onDownloaded(addedIndex)
            } else {
                downloadFailed = true
            }
        }
    }

    private suspend fun addedStreamIndex(existing: List<String?>): Int? {
        repeat(10) {
            val added = mediaRepository.getSubtitleTracks(itemId).getOrNull()
                ?.firstOrNull { it.path != null && it.path !in existing }
            if (added != null) return added.index
            delay(1000)
        }
        return null
    }
}

@Composable
fun rememberSubtitleSearch(
    mediaRepository: MediaRepository,
    itemId: String,
    onDownloaded: (Int?) -> Unit
): SubtitleSearch {
    val scope = rememberCoroutineScope()
    val currentOnDownloaded by rememberUpdatedState(onDownloaded)
    return remember(itemId) {
        SubtitleSearch(mediaRepository, itemId, scope) { currentOnDownloaded(it) }
    }
}
