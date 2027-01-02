package com.jellycine.app.ui.screens.dashboard.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jellycine.data.repository.AuthRepositoryProvider
import com.jellycine.preferences.Preferences
import com.jellycine.ui.screens.dashboard.settings.TrailerLanguageOptions
import com.jellycine.shared.R
import kotlin.math.roundToInt
import com.jellycine.ui.theme.AppColors

private val RecentlyAddedLabels = mapOf(
    Preferences.RECENTLY_ADDED_LIBRARIES to R.string.home_layout_libraries,
    Preferences.RECENTLY_ADDED_MIXED to R.string.home_layout_mixed,
    Preferences.RECENTLY_ADDED_TABS to R.string.home_layout_tabs,
    Preferences.RECENTLY_ADDED_DATE to R.string.home_layout_by_date
)

private val LibraryLayoutLabels = mapOf(
    Preferences.LIBRARY_LAYOUT_TABS to R.string.home_layout_tabs,
    Preferences.LIBRARY_LAYOUT_SPOTLIGHT to R.string.library_layout_spotlight
)

@Composable
fun InterfaceSettingsScreen() {
    val context = LocalContext.current
    val preferences = remember { Preferences(context) }
    val authRepository = remember { AuthRepositoryProvider.getInstance(context) }
    val currentServerType by authRepository.getServerType().collectAsStateWithLifecycle(initialValue = null)
    val isEmbyServer = currentServerType.equals("EMBY", ignoreCase = true)
    val featureCarouselEnabled by preferences.FeatureCarouselEnabled()
        .collectAsStateWithLifecycle(initialValue = preferences.isFeatureCarouselEnabled())
    val autoplayTrailersEnabled by preferences.autoplayTrailersEnabled()
        .collectAsStateWithLifecycle(initialValue = preferences.isAutoplayTrailersEnabled())
    val posterEnhancersEnabled by preferences.PosterEnhancersEnabled()
        .collectAsStateWithLifecycle(initialValue = preferences.isPosterEnhancersEnabled())
    val askWhoWatchingEnabled by preferences.AskWhoWatchingEnabled()
        .collectAsStateWithLifecycle(initialValue = preferences.isAskWhoWatchingEnabled())
    val continueWatchingEnabled by preferences.ContinueWatchingEnabled()
        .collectAsStateWithLifecycle(initialValue = preferences.isContinueWatchingEnabled())
    val nextUpEnabled by preferences.NextUpEnabled()
        .collectAsStateWithLifecycle(initialValue = preferences.isNextUpEnabled())
    val recentlyAddedLayout by preferences.RecentlyAddedLayout()
        .collectAsStateWithLifecycle(initialValue = preferences.getRecentlyAddedLayout())
    val hideWatchedEnabled by preferences.HideWatchedEnabled()
        .collectAsStateWithLifecycle(initialValue = preferences.isHideWatchedEnabled())
    val libraryLayout by preferences.LibraryLayout()
        .collectAsStateWithLifecycle(initialValue = preferences.getLibraryLayout())
    val mergeVersionsEnabled by preferences.MergeVersionsEnabled()
        .collectAsStateWithLifecycle(initialValue = preferences.isMergeVersionsEnabled())
    val themeMusicMode by preferences.themeMusicMode()
        .collectAsStateWithLifecycle(initialValue = preferences.getThemeMusicMode())
    val trailerLanguage by preferences.trailerLanguage()
        .collectAsStateWithLifecycle(initialValue = preferences.getTrailerLanguage())
    val trailerLanguageAppLabel = stringResource(R.string.interface_trailer_language_app)
    val themeMusicVolume by preferences.themeMusicVolume()
        .collectAsStateWithLifecycle(initialValue = preferences.getThemeMusicVolume())
    val volumePercent = (themeMusicVolume * 100).roundToInt()
    val seerrStudiosEnabled by preferences.SeerrStudiosEnabled()
        .collectAsStateWithLifecycle(initialValue = preferences.isSeerrStudiosEnabled())
    val seerrNetworksEnabled by preferences.SeerrNetworksEnabled()
        .collectAsStateWithLifecycle(initialValue = preferences.isSeerrNetworksEnabled())
    val cardExpandEnabled by preferences.TvCardExpandEnabled()
        .collectAsStateWithLifecycle(initialValue = preferences.isTvCardExpandEnabled())
    var showVolumeDrawer by remember { mutableStateOf(false) }
    val choice = remember { mutableStateOf<OptionChoice?>(null) }

    val homeGroup = SettingsGroup(
        key = "home",
        icon = Icons.Rounded.Home,
        title = stringResource(R.string.home),
        rows = listOf(
            SettingsRow(
                key = "carousel",
                icon = Icons.Rounded.ViewCarousel,
                accentColor = AppColors.Purple,
                title = stringResource(R.string.interface_feature_carousel),
                summary = stringResource(R.string.interface_feature_carousel_subtitle),
                control = SettingsControl.Toggle(featureCarouselEnabled),
                onClick = { preferences.setFeatureCarouselEnabled(!featureCarouselEnabled) }
            ),
            SettingsRow(
                key = "autoplay_trailers",
                icon = Icons.Rounded.PlayCircle,
                accentColor = AppColors.Purple,
                title = stringResource(R.string.interface_feature_carousel_autoplay_trailers),
                summary = stringResource(R.string.interface_feature_carousel_autoplay_trailers_subtitle),
                control = SettingsControl.Toggle(autoplayTrailersEnabled),
                enabled = featureCarouselEnabled,
                onClick = { preferences.setFeatureCarouselAutoplayTrailersEnabled(!autoplayTrailersEnabled) }
            ),
            SettingsRow(
                key = "ask_who_watching",
                icon = Icons.Rounded.Group,
                accentColor = AppColors.Blue,
                title = stringResource(R.string.interface_ask_who_watching),
                summary = stringResource(R.string.interface_ask_who_watching_subtitle),
                control = SettingsControl.Toggle(askWhoWatchingEnabled),
                onClick = { preferences.setAskWhoWatchingEnabled(!askWhoWatchingEnabled) }
            ),
            SettingsRow(
                key = "continue_watching",
                icon = Icons.Rounded.Schedule,
                accentColor = AppColors.Amber,
                title = stringResource(R.string.interface_continue_watching),
                summary = stringResource(R.string.interface_continue_watching_subtitle),
                control = SettingsControl.Toggle(continueWatchingEnabled),
                onClick = { preferences.setContinueWatchingEnabled(!continueWatchingEnabled) }
            ),
            SettingsRow(
                key = "next_up",
                icon = Icons.Rounded.SkipNext,
                accentColor = AppColors.Blue,
                title = stringResource(R.string.interface_next_up),
                summary = stringResource(R.string.interface_next_up_subtitle),
                control = SettingsControl.Toggle(nextUpEnabled),
                onClick = { preferences.setNextUpEnabled(!nextUpEnabled) }
            ),
            SettingsRow(
                key = "card_expand",
                icon = Icons.Rounded.OpenInFull,
                accentColor = AppColors.Blue,
                title = stringResource(R.string.interface_card_expand),
                summary = stringResource(R.string.interface_card_expand_subtitle),
                control = SettingsControl.Toggle(cardExpandEnabled),
                onClick = { preferences.setTvCardExpandEnabled(!cardExpandEnabled) }
            ),
            SettingsRow(
                key = "studios",
                icon = Icons.Rounded.Business,
                accentColor = AppColors.Teal,
                title = stringResource(R.string.interface_seerr_studios),
                summary = stringResource(R.string.interface_seerr_studios_subtitle),
                control = SettingsControl.Toggle(seerrStudiosEnabled),
                onClick = { preferences.setSeerrStudiosEnabled(!seerrStudiosEnabled) }
            ),
            SettingsRow(
                key = "networks",
                icon = Icons.Rounded.LiveTv,
                accentColor = AppColors.Teal,
                title = stringResource(R.string.interface_seerr_networks),
                summary = stringResource(R.string.interface_seerr_networks_subtitle),
                control = SettingsControl.Toggle(seerrNetworksEnabled),
                onClick = { preferences.setSeerrNetworksEnabled(!seerrNetworksEnabled) }
            )
        )
    )

    val homeLayoutGroup = SettingsGroup(
        key = "home_layout",
        icon = Icons.Rounded.ViewAgenda,
        title = stringResource(R.string.settings_home_layout),
        rows = listOf(
            choiceRow(
                key = "recently_added",
                icon = Icons.Rounded.ViewAgenda,
                accentColor = AppColors.Purple,
                title = stringResource(R.string.home_layout_recently_added),
                summary = stringResource(R.string.home_layout_recently_added_subtitle),
                value = stringResource(RecentlyAddedLabels.getValue(recentlyAddedLayout)),
                options = RecentlyAddedLabels.map { (layout, label) -> layout to stringResource(label) },
                selected = recentlyAddedLayout,
                choice = choice,
                onSelected = preferences::setRecentlyAddedLayout
            ),
            SettingsRow(
                key = "hide_watched",
                icon = Icons.Rounded.VisibilityOff,
                accentColor = AppColors.Blue,
                title = stringResource(R.string.home_layout_hide_watched),
                summary = stringResource(R.string.home_layout_hide_watched_subtitle),
                control = SettingsControl.Toggle(hideWatchedEnabled),
                onClick = { preferences.setHideWatchedEnabled(!hideWatchedEnabled) }
            )
        )
    )

    val libraryLayoutGroup = SettingsGroup(
        key = "library_layout",
        icon = Icons.Rounded.GridView,
        title = stringResource(R.string.settings_library_layout),
        rows = listOf(
            choiceRow(
                key = "library_layout_style",
                icon = Icons.Rounded.GridView,
                accentColor = AppColors.Teal,
                title = stringResource(R.string.library_layout_style),
                summary = stringResource(R.string.settings_library_layout_subtitle),
                value = stringResource(LibraryLayoutLabels.getValue(libraryLayout)),
                options = LibraryLayoutLabels.map { (layout, label) -> layout to stringResource(label) },
                selected = libraryLayout,
                choice = choice,
                onSelected = preferences::setLibraryLayout
            )
        )
    )

    val detailsGroup = SettingsGroup(
        key = "details",
        icon = Icons.Rounded.Movie,
        title = stringResource(R.string.settings_section_details),
        rows = listOfNotNull(
            choiceRow(
                key = "theme_music",
                icon = Icons.Rounded.MusicNote,
                accentColor = AppColors.Purple,
                title = stringResource(R.string.interface_theme_music),
                summary = stringResource(R.string.interface_theme_music_subtitle),
                value = stringResource(themeMusicLabel(themeMusicMode)),
                options = ThemeMusicModes.map { it to stringResource(themeMusicLabel(it)) },
                selected = themeMusicMode,
                choice = choice,
                onSelected = preferences::setThemeMusicMode
            ),
            SettingsRow(
                key = "theme_music_volume",
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                accentColor = AppColors.Purple,
                title = stringResource(R.string.interface_theme_music_volume),
                summary = stringResource(R.string.interface_theme_music),
                value = stringResource(R.string.player_settings_percent_value, volumePercent),
                control = SettingsControl.Picker,
                enabled = themeMusicMode != Preferences.THEME_MUSIC_NO,
                onClick = { showVolumeDrawer = true }
            ),
            choiceRow(
                key = "trailer_language",
                icon = Icons.Rounded.Translate,
                accentColor = AppColors.Purple,
                title = stringResource(R.string.interface_trailer_language),
                summary = stringResource(R.string.interface_trailer_language_subtitle),
                value = TrailerLanguageOptions.firstOrNull { it.first == trailerLanguage }?.second
                    ?: trailerLanguageAppLabel,
                options = listOf(Preferences.TRAILER_LANGUAGE_APP to trailerLanguageAppLabel) +
                    TrailerLanguageOptions,
                selected = trailerLanguage,
                choice = choice,
                onSelected = preferences::setTrailerLanguage
            ),
            SettingsRow(
                key = "merge_versions",
                icon = Icons.Rounded.MergeType,
                accentColor = AppColors.Teal,
                title = stringResource(R.string.interface_merge_versions),
                summary = stringResource(R.string.interface_merge_versions_subtitle),
                control = SettingsControl.Toggle(mergeVersionsEnabled),
                onClick = { preferences.setMergeVersionsEnabled(!mergeVersionsEnabled) }
            ),
            if (isEmbyServer) {
                SettingsRow(
                    key = "poster_overlays",
                    icon = Icons.Rounded.AutoFixHigh,
                    accentColor = AppColors.Teal,
                    title = stringResource(R.string.interface_emby_poster_overlays),
                    summary = stringResource(R.string.interface_emby_poster_overlays_subtitle),
                    control = SettingsControl.Toggle(posterEnhancersEnabled),
                    onClick = { preferences.setPosterEnhancersEnabled(!posterEnhancersEnabled) }
                )
            } else {
                null
            }
        )
    )

    SettingsPage(
        title = stringResource(R.string.settings_interface),
        groups = listOf(homeGroup, homeLayoutGroup, libraryLayoutGroup, detailsGroup)
    )

    OptionChoiceDrawer(choice)

    if (showVolumeDrawer) {
        SettingsStepperDrawer(
            title = stringResource(R.string.interface_theme_music_volume),
            summary = stringResource(R.string.interface_theme_music),
            value = volumePercent,
            valueRange = 0..100,
            step = 5,
            defaultValue = (Preferences.DEFAULT_THEME_MUSIC_VOLUME * 100).roundToInt(),
            valueLabel = { stringResource(R.string.player_settings_percent_value, it) },
            onValueChange = { preferences.setThemeMusicVolume(it / 100f) },
            onDismiss = { showVolumeDrawer = false }
        )
    }
}
