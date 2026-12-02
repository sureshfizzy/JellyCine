package com.jellycine.ui.screens.player

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.jellycine.data.model.*
import com.jellycine.data.repository.MediaRepository
import com.jellycine.player.core.SubtitleTrackInfo
import com.jellycine.player.preferences.PlayerPreferences
import com.jellycine.resources.*
import com.jellycine.ui.theme.AppColors
import kotlinx.coroutines.*
import org.jetbrains.compose.resources.*

class SubtitleTools(
    val searchRepository: MediaRepository?,
    val onDownloaded: (Int?) -> Unit,
    val onStyleChanged: () -> Unit
)

private enum class SubtitleTab(val label: StringResource) {
    TRACKS(Res.string.player_subtitles_tab_tracks),
    SEARCH(Res.string.subtitle_search_action),
    ADJUST(Res.string.player_subtitles_tab_adjust)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SubtitleTrackSelectionDialog(
    isVisible: Boolean,
    itemId: String,
    preferences: PlayerPreferences,
    tools: SubtitleTools?,
    subtitleTracks: List<SubtitleTrackInfo>,
    currentSubtitleTrack: SubtitleTrackInfo?,
    onTrackSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember(isVisible) { mutableStateOf(SubtitleTab.TRACKS) }

    PlayerPanel(
        isVisible = isVisible,
        onDismiss = onDismiss,
        scrimAlpha = if (tab == SubtitleTab.ADJUST) 0f else 0.32f
    ) {
        val searchRepository = tools?.searchRepository
        val search = searchRepository?.let { rememberSubtitleSearch(it, itemId, tools.onDownloaded) }
        var language by remember { mutableStateOf(SubtitleLanguages.default(currentSubtitleTrack?.language)) }
        var searchOpened by remember { mutableStateOf(false) }
        var attempt by remember { mutableIntStateOf(0) }
        var pickingLanguage by remember { mutableStateOf(false) }
        val title = stringResource(Res.string.player_dialog_subtitles_title)

        LaunchedEffect(searchOpened, language, attempt) {
            if (searchOpened) search?.search(language.code)
        }

        BackHandler(enabled = pickingLanguage) { pickingLanguage = false }

        Column(modifier = Modifier.fillMaxWidth()) {
            PanelHeader(title, onDismiss)
            if (tools != null) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = PanelContentPadding, vertical = 4.dp)
                        .background(Color.White.copy(alpha = 0.07f), CircleShape)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    SubtitleTab.entries.filter { it != SubtitleTab.SEARCH || search != null }.forEach { entry ->
                        TabPill(
                            label = stringResource(entry.label),
                            isSelected = entry == tab,
                            onSelected = {
                                tab = entry
                                pickingLanguage = false
                                if (entry == SubtitleTab.SEARCH) searchOpened = true
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            when (tab) {
                SubtitleTab.TRACKS -> {
                    val numberOffset = if (subtitleTracks.firstOrNull()?.id == "off") 0 else 1
                    if (subtitleTracks.isEmpty()) {
                        PanelMessage(stringResource(Res.string.player_dialog_no_tracks_available))
                    }
                    val selectedIndex = subtitleTracks.indexOfFirst { it.id == currentSubtitleTrack?.id }
                    PanelList(initialIndex = if (selectedIndex < INITIAL_VISIBLE_ROWS) 0 else selectedIndex - 1) {
                        itemsIndexed(subtitleTracks, key = { _, track -> track.id }) { index, track ->
                            TrackRow(
                                option = subtitleTrackOption(track, fallbackTitle = "$title ${index + numberOffset}"),
                                isSelected = track.id == currentSubtitleTrack?.id,
                                onSelected = { onTrackSelected(track.id) }
                            )
                        }
                    }
                }
                SubtitleTab.SEARCH -> search?.let {
                    if (pickingLanguage) {
                        PanelList {
                            items(SubtitleLanguages.PRESETS, key = { preset -> preset.code }) { preset ->
                                TrackRow(
                                    option = TrackOption(preset.code, preset.name),
                                    isSelected = preset == language,
                                    onSelected = {
                                        language = preset
                                        pickingLanguage = false
                                    }
                                )
                            }
                        }
                    } else {
                        SearchList(
                            search = it,
                            language = language,
                            onChooseLanguage = { pickingLanguage = true },
                            onRetry = { attempt++ }
                        )
                    }
                }
                SubtitleTab.ADJUST -> tools?.let { StyleList(preferences, it.onStyleChanged) }
            }
        }
    }
}

@Composable
private fun ColumnScope.PanelList(initialIndex: Int = 0, content: LazyListScope.() -> Unit) {
    val listState = rememberLazyListState(initialIndex)
    Box(modifier = Modifier.weight(1f, fill = false)) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = PanelContentPadding,
                end = PanelContentPadding,
                top = 2.dp,
                bottom = 10.dp
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            content = content
        )
        if (listState.canScrollForward) {
            MoreBelowHint(Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun ColumnScope.SearchList(
    search: SubtitleSearch,
    language: SubtitleLanguage,
    onChooseLanguage: () -> Unit,
    onRetry: () -> Unit
) {
    PanelList {
        item {
            TrackRow(
                option = TrackOption("language", stringResource(Res.string.subtitle_search_language)),
                isSelected = false,
                onSelected = onChooseLanguage,
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = language.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        RowIcon(Icons.Rounded.ChevronRight)
                    }
                }
            )
        }
        if (search.downloadFailed) {
            item { PanelMessage(stringResource(Res.string.subtitle_search_download_error), AppColors.Danger) }
        }
        val state = search.uiState
        if (state == SubtitleSearchUiState.Loading) {
            item {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
                }
            }
            return@PanelList
        }
        val found = (state as? SubtitleSearchUiState.Results)?.items.orEmpty()
        if (found.isEmpty()) {
            item {
                if (state == SubtitleSearchUiState.Error) {
                    PanelMessage(stringResource(Res.string.subtitle_search_error), AppColors.Danger)
                } else {
                    PanelMessage(stringResource(Res.string.subtitle_search_empty))
                }
            }
            item {
                TrackRow(
                    option = TrackOption("retry", stringResource(Res.string.player_subtitles_search_again)),
                    isSelected = false,
                    onSelected = onRetry,
                    trailing = { RowIcon(Icons.Rounded.Refresh) }
                )
            }
        }
        items(found) { info ->
            val details = listOfNotNull(
                if (info.isHashMatch == true) stringResource(Res.string.subtitle_search_hash_match) else null,
                info.providerName,
                info.format?.uppercase(),
                info.downloadCount?.takeIf { it > 0 }?.let { stringResource(Res.string.subtitle_search_downloads, it) }
            ).joinToString(" \u00B7 ")
            TrackRow(
                option = TrackOption(info.id.orEmpty(), info.name ?: info.providerName.orEmpty(), details),
                isSelected = false,
                onSelected = { search.download(info) },
                trailing = {
                    when (info.id) {
                        search.downloadingId -> CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        search.downloadedId -> RowIcon(Icons.Rounded.CheckCircle, AppColors.Green)
                        else -> RowIcon(Icons.Rounded.CloudDownload)
                    }
                }
            )
        }
    }
}

@Composable
private fun ColumnScope.StyleList(preferences: PlayerPreferences, onStyleChanged: () -> Unit) {
    val settings = remember { subtitleSettings(preferences) }
    var values by remember { mutableStateOf(settings.map { it.read() }) }

    fun changed() {
        values = settings.map { it.read() }
        onStyleChanged()
    }

    PanelList {
        itemsIndexed(settings) { index, setting ->
            val position = setting.options.indexOf(values[index])
            fun set(next: Int) {
                setting.save(setting.options[next])
                changed()
            }
            TrackRow(
                option = TrackOption(index.toString(), stringResource(setting.title)),
                isSelected = false,
                onSelected = { set((position + 1) % setting.options.size) },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StepButton(Icons.Rounded.ChevronLeft, position > 0) { set((position - 1).coerceAtLeast(0)) }
                        Text(text = values[index], color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        StepButton(Icons.Rounded.ChevronRight, position < setting.options.lastIndex) {
                            set((position + 1).coerceAtMost(setting.options.lastIndex))
                        }
                    }
                }
            )
        }
        item {
            TrackRow(
                option = TrackOption("reset", stringResource(Res.string.player_subtitles_reset)),
                isSelected = false,
                onSelected = {
                    settings.forEach { it.save(it.default) }
                    changed()
                },
                trailing = { RowIcon(Icons.Rounded.RestartAlt) }
            )
        }
    }
}

@Composable
private fun TabPill(label: String, isSelected: Boolean, onSelected: () -> Unit, modifier: Modifier) {
    Box(
        modifier = modifier
            .height(32.dp)
            .clip(CircleShape)
            .background(if (isSelected) Color.White else Color.Transparent)
            .selectable(selected = isSelected, role = Role.Tab, onClick = onSelected),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isSelected) Color.Black else Color.White.copy(alpha = 0.72f),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun StepButton(icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(32.dp)) {
        RowIcon(icon, Color.White.copy(alpha = if (enabled) 1f else 0.3f))
    }
}

@Composable
private fun RowIcon(icon: ImageVector, color: Color = Color.White) {
    Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
}

@Composable
private fun PanelMessage(text: String, color: Color = Color.White.copy(alpha = 0.6f)) {
    Text(
        text = text,
        color = color,
        fontSize = 13.sp,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

class SubtitleSetting(
    val title: StringResource,
    val options: List<String>,
    val default: String,
    val read: () -> String,
    val save: (String) -> Unit
)

fun subtitleSettings(preferences: PlayerPreferences): List<SubtitleSetting> {
    fun percent(title: StringResource, max: Int, default: Int, read: () -> Int, save: (Int) -> Unit) = SubtitleSetting(
        title = title,
        options = (0..max step 5).map { "$it%" },
        default = "$default%",
        read = { "${read()}%" },
        save = { save(it.removeSuffix("%").toInt()) }
    )

    return listOf(
        SubtitleSetting(
            Res.string.subtitle_settings_text_size,
            PlayerPreferences.SUBTITLE_TEXT_SIZE_OPTIONS,
            PlayerPreferences.DEFAULT_SUBTITLE_TEXT_SIZE,
            preferences::getSubtitleTextSize,
            preferences::setSubtitleTextSize
        ),
        percent(
            Res.string.subtitle_settings_bottom_edge_position,
            50,
            PlayerPreferences.DEFAULT_SUBTITLE_BOTTOM_EDGE_PERCENT,
            preferences::getSubtitleBottomEdgePositionPercent,
            preferences::setSubtitleBottomEdgePositionPercent
        ),
        SubtitleSetting(
            Res.string.subtitle_settings_text_color,
            PlayerPreferences.SUBTITLE_TEXT_COLOR_OPTIONS,
            PlayerPreferences.DEFAULT_SUBTITLE_TEXT_COLOR,
            preferences::getSubtitleTextColor,
            preferences::setSubtitleTextColor
        ),
        SubtitleSetting(
            Res.string.subtitle_settings_edge_type,
            PlayerPreferences.SUBTITLE_EDGE_TYPE_OPTIONS,
            PlayerPreferences.DEFAULT_SUBTITLE_EDGE_TYPE,
            preferences::getSubtitleEdgeType,
            preferences::setSubtitleEdgeType
        ),
        SubtitleSetting(
            Res.string.subtitle_settings_background_color,
            PlayerPreferences.SUBTITLE_BACKGROUND_OPTIONS,
            PlayerPreferences.DEFAULT_SUBTITLE_BACKGROUND_COLOR,
            preferences::getSubtitleBackgroundColor,
            preferences::setSubtitleBackgroundColor
        ),
        percent(
            Res.string.subtitle_settings_text_opacity,
            100,
            PlayerPreferences.DEFAULT_SUBTITLE_TEXT_OPACITY_PERCENT,
            preferences::getSubtitleTextOpacityPercent,
            preferences::setSubtitleTextOpacityPercent
        )
    )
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
