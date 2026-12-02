package com.jellycine.app.ui.screens.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.jellycine.app.ui.screens.dashboard.settings.after
import com.jellycine.app.ui.screens.detail.*
import com.jellycine.data.model.*
import com.jellycine.data.repository.*
import com.jellycine.player.core.SubtitleTrackInfo
import com.jellycine.player.preferences.PlayerPreferences
import com.jellycine.shared.R
import com.jellycine.ui.screens.player.*
import com.jellycine.ui.theme.AppColors

private enum class SubtitleTab(val label: Int) {
    TRACKS(R.string.player_subtitles_tab_tracks),
    SEARCH(R.string.subtitle_search_action),
    ADJUST(R.string.player_subtitles_tab_adjust)
}

private class SubtitleSetting(
    val title: Int,
    val options: List<String>,
    val default: String,
    val read: () -> String,
    val save: (String) -> Unit
)

@Composable
fun SubtitleTrackSelectionDialog(
    isVisible: Boolean,
    itemId: String?,
    subtitleTracks: List<SubtitleTrackInfo>,
    currentSubtitleTrack: SubtitleTrackInfo?,
    onTrackSelected: (String) -> Unit,
    onSubtitleDownloaded: (Int?) -> Unit,
    onStyleChanged: () -> Unit
) {
    if (!isVisible) return

    val tabs = SubtitleTab.entries.filter { it != SubtitleTab.SEARCH || itemId != null }
    val tabFocus = remember { SubtitleTab.entries.associateWith { FocusRequester() } }
    var tab by remember { mutableStateOf(SubtitleTab.TRACKS) }
    val context = LocalContext.current
    val mediaRepository = remember { MediaRepositoryProvider.getInstance(context) }
    val search = itemId?.let { rememberSubtitleSearch(mediaRepository, it, onSubtitleDownloaded) }
    var language by remember { mutableStateOf(SubtitleLanguages.default(currentSubtitleTrack?.language)) }
    var searchOpened by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var pickingLanguage by remember { mutableStateOf(false) }
    val languageFocus = remember { FocusRequester() }

    LaunchedEffect(searchOpened, language, attempt) {
        if (searchOpened) search?.search(language.code)
    }

    LaunchedEffect(pickingLanguage) {
        if (pickingLanguage || tab != SubtitleTab.SEARCH) return@LaunchedEffect
        withFrameNanos {}
        runCatching { languageFocus.requestFocus() }
    }

    BackHandler(enabled = pickingLanguage) { pickingLanguage = false }

    LaunchedEffect(Unit) {
        withFrameNanos {}
        runCatching { tabFocus.getValue(SubtitleTab.TRACKS).requestFocus() }
    }

    SidePanel(
        title = stringResource(R.string.player_dialog_subtitles_title),
        modifier = Modifier.keepHorizontalFocus(),
        scrimAlpha = if (tab == SubtitleTab.ADJUST) 0f else 0.5f
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tabs.forEach { entry ->
                TabPill(
                    label = stringResource(entry.label),
                    isSelected = entry == tab,
                    onSelected = {
                        tab = entry
                        if (entry == SubtitleTab.SEARCH) searchOpened = true else pickingLanguage = false
                    },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(tabFocus.getValue(entry))
                )
            }
        }
        val firstRow = Modifier.focusProperties { up = tabFocus.getValue(tab) }
        when (tab) {
            SubtitleTab.TRACKS -> TrackList(subtitleTracks, currentSubtitleTrack, firstRow, onTrackSelected)
            SubtitleTab.SEARCH -> search?.let {
                if (pickingLanguage) {
                    LanguageList(language, firstRow) { picked ->
                        language = picked
                        pickingLanguage = false
                    }
                } else {
                    SearchList(
                        search = it,
                        language = language,
                        languageFocus = languageFocus,
                        onChooseLanguage = { pickingLanguage = true },
                        onRetry = { attempt++ },
                        firstRow = firstRow
                    )
                }
            }
            SubtitleTab.ADJUST -> StyleList(firstRow, onStyleChanged)
        }
    }
}

@Composable
private fun ColumnScope.TrackList(
    tracks: List<SubtitleTrackInfo>,
    currentTrack: SubtitleTrackInfo?,
    firstRow: Modifier,
    onTrackSelected: (String) -> Unit
) {
    val title = stringResource(R.string.player_dialog_subtitles_title)
    val numberOffset = if (tracks.firstOrNull()?.id == "off") 0 else 1
    val selectedIndex = tracks.indexOfFirst { it.id == currentTrack?.id }

    PanelList(rememberLazyListState()) {
        itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
            TrackItem(
                option = subtitleTrackOption(track, fallbackTitle = "$title ${index + numberOffset}"),
                isSelected = index == selectedIndex,
                onSelect = { onTrackSelected(track.id) },
                onAdjust = {},
                modifier = if (index == 0) firstRow else Modifier
            )
        }
    }
}

@Composable
private fun ColumnScope.SearchList(
    search: SubtitleSearch,
    language: SubtitleLanguage,
    languageFocus: FocusRequester,
    onChooseLanguage: () -> Unit,
    onRetry: () -> Unit,
    firstRow: Modifier
) {
    PanelList(rememberLazyListState()) {
        item {
            TrackItem(
                option = TrackOption("language", stringResource(R.string.subtitle_search_language)),
                isSelected = false,
                onSelect = onChooseLanguage,
                onAdjust = {},
                trailing = { color ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = language.name, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        RowIcon(Icons.Rounded.ChevronRight, color)
                    }
                },
                modifier = firstRow.focusRequester(languageFocus)
            )
        }
        if (search.downloadFailed) {
            item { PanelMessage(stringResource(R.string.subtitle_search_download_error), AppColors.Danger) }
        }
        val state = search.uiState
        if (state == SubtitleSearchUiState.Loading) {
            item {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(30.dp))
                }
            }
            return@PanelList
        }
        val found = (state as? SubtitleSearchUiState.Results)?.items.orEmpty()
        if (found.isEmpty()) {
            item {
                if (state == SubtitleSearchUiState.Error) {
                    PanelMessage(stringResource(R.string.subtitle_search_error), AppColors.Danger)
                } else {
                    PanelMessage(stringResource(R.string.subtitle_search_empty))
                }
            }
            item {
                TrackItem(
                    option = TrackOption("retry", stringResource(R.string.player_subtitles_search_again)),
                    isSelected = false,
                    onSelect = {
                        languageFocus.requestFocus()
                        onRetry()
                    },
                    onAdjust = {},
                    trailing = { color -> RowIcon(Icons.Rounded.Refresh, color) }
                )
            }
        }
        items(found) { info ->
            val details = listOfNotNull(
                if (info.isHashMatch == true) stringResource(R.string.subtitle_search_hash_match) else null,
                info.providerName,
                info.format?.uppercase(),
                info.downloadCount?.takeIf { it > 0 }?.let { stringResource(R.string.subtitle_search_downloads, it) }
            ).joinToString(" \u00B7 ")
            TrackItem(
                option = TrackOption(info.id.orEmpty(), info.name ?: info.providerName.orEmpty(), details),
                isSelected = false,
                onSelect = { search.download(info) },
                onAdjust = {},
                trailing = { color ->
                    when (info.id) {
                        search.downloadingId -> CircularProgressIndicator(color = color, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        search.downloadedId -> RowIcon(Icons.Rounded.CheckCircle, AppColors.Green)
                        else -> RowIcon(Icons.Rounded.CloudDownload, color)
                    }
                }
            )
        }
    }
}

@Composable
private fun ColumnScope.LanguageList(
    selected: SubtitleLanguage,
    firstRow: Modifier,
    onPicked: (SubtitleLanguage) -> Unit
) {
    val languages = SubtitleLanguages.PRESETS
    val selectedIndex = languages.indexOf(selected).coerceAtLeast(0)
    val selectedFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        withFrameNanos {}
        runCatching { selectedFocus.requestFocus() }
    }

    PanelList(rememberLazyListState((selectedIndex - 3).coerceAtLeast(0))) {
        itemsIndexed(languages, key = { _, language -> language.code }) { index, language ->
            TrackItem(
                option = TrackOption(language.code, language.name),
                isSelected = index == selectedIndex,
                onSelect = { onPicked(language) },
                onAdjust = {},
                modifier = Modifier
                    .then(if (index == selectedIndex) Modifier.focusRequester(selectedFocus) else Modifier)
                    .then(if (index == 0) firstRow else Modifier)
            )
        }
    }
}

@Composable
private fun ColumnScope.StyleList(firstRow: Modifier, onStyleChanged: () -> Unit) {
    val context = LocalContext.current
    val preferences = remember { PlayerPreferences(context) }
    val settings = remember { subtitleSettings(preferences) }
    var values by remember { mutableStateOf(settings.map { it.read() }) }

    fun changed() {
        values = settings.map { it.read() }
        onStyleChanged()
    }

    PanelList(rememberLazyListState()) {
        itemsIndexed(settings) { index, setting ->
            val value = values[index]
            fun set(next: String) {
                setting.save(next)
                changed()
            }
            TrackItem(
                option = TrackOption(setting.title.toString(), stringResource(setting.title)),
                isSelected = false,
                onSelect = { set(setting.options.after(value)) },
                onAdjust = { step ->
                    val next = (setting.options.indexOf(value) + step).coerceIn(setting.options.indices)
                    set(setting.options[next])
                },
                trailing = { color -> StepperValue(value, color) },
                modifier = if (index == 0) firstRow else Modifier
            )
        }
        item {
            TrackItem(
                option = TrackOption("reset", stringResource(R.string.player_subtitles_reset)),
                isSelected = false,
                onSelect = {
                    settings.forEach { it.save(it.default) }
                    changed()
                },
                onAdjust = {},
                trailing = { color -> RowIcon(Icons.Rounded.RestartAlt, color) }
            )
        }
    }
}

private fun subtitleSettings(preferences: PlayerPreferences): List<SubtitleSetting> {
    fun percent(title: Int, max: Int, default: Int, read: () -> Int, save: (Int) -> Unit) = SubtitleSetting(
        title = title,
        options = (0..max step 5).map { "$it%" },
        default = "$default%",
        read = { "${read()}%" },
        save = { save(it.removeSuffix("%").toInt()) }
    )

    return listOf(
        SubtitleSetting(
            R.string.subtitle_settings_text_size,
            PlayerPreferences.SUBTITLE_TEXT_SIZE_OPTIONS,
            PlayerPreferences.DEFAULT_SUBTITLE_TEXT_SIZE,
            preferences::getSubtitleTextSize,
            preferences::setSubtitleTextSize
        ),
        percent(
            R.string.subtitle_settings_bottom_edge_position,
            50,
            PlayerPreferences.DEFAULT_SUBTITLE_BOTTOM_EDGE_PERCENT,
            preferences::getSubtitleBottomEdgePositionPercent,
            preferences::setSubtitleBottomEdgePositionPercent
        ),
        SubtitleSetting(
            R.string.subtitle_settings_text_color,
            PlayerPreferences.SUBTITLE_TEXT_COLOR_OPTIONS,
            PlayerPreferences.DEFAULT_SUBTITLE_TEXT_COLOR,
            preferences::getSubtitleTextColor,
            preferences::setSubtitleTextColor
        ),
        SubtitleSetting(
            R.string.subtitle_settings_edge_type,
            PlayerPreferences.SUBTITLE_EDGE_TYPE_OPTIONS,
            PlayerPreferences.DEFAULT_SUBTITLE_EDGE_TYPE,
            preferences::getSubtitleEdgeType,
            preferences::setSubtitleEdgeType
        ),
        SubtitleSetting(
            R.string.subtitle_settings_background_color,
            PlayerPreferences.SUBTITLE_BACKGROUND_OPTIONS,
            PlayerPreferences.DEFAULT_SUBTITLE_BACKGROUND_COLOR,
            preferences::getSubtitleBackgroundColor,
            preferences::setSubtitleBackgroundColor
        ),
        percent(
            R.string.subtitle_settings_text_opacity,
            100,
            PlayerPreferences.DEFAULT_SUBTITLE_TEXT_OPACITY_PERCENT,
            preferences::getSubtitleTextOpacityPercent,
            preferences::setSubtitleTextOpacityPercent
        )
    )
}

@Composable
private fun TabPill(
    label: String,
    isSelected: Boolean,
    onSelected: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onSelected()
            }
            .onSelectKey(onSelected)
            .focusable()
            .background(
                color = when {
                    isFocused -> Color.White
                    isSelected -> Color.White.copy(alpha = 0.14f)
                    else -> Color.Transparent
                },
                shape = CircleShape
            )
            .height(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isFocused) Color.Black else Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun StepperValue(value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RowIcon(Icons.Rounded.ChevronLeft, color)
        Text(text = value, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        RowIcon(Icons.Rounded.ChevronRight, color)
    }
}

@Composable
private fun RowIcon(icon: ImageVector, color: Color) {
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