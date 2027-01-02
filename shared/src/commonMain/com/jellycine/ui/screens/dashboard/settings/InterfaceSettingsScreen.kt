package com.jellycine.ui.screens.dashboard.settings

import androidx.compose.ui.*
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jellycine.resources.*
import org.jetbrains.compose.resources.stringResource
import com.jellycine.preferences.Preferences
import com.jellycine.ui.components.common.*
import com.jellycine.data.repository.AuthRepository
import com.jellycine.ui.theme.AppColors

val TrailerLanguageOptions = listOf(
    "en" to "English",
    "hi" to "हिन्दी",
    "ta" to "தமிழ்",
    "te" to "తెలుగు",
    "ml" to "മലയാളം",
    "es" to "Español",
    "fr" to "Français",
    "de" to "Deutsch",
    "it" to "Italiano",
    "pt" to "Português",
    "ru" to "Русский",
    "ja" to "日本語",
    "ko" to "한국어",
    "zh" to "中文",
    "ar" to "العربية",
    "tr" to "Türkçe"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun InterfaceSettingsScreen(
    preferences: Preferences,
    authRepository: AuthRepository,
    onNavigateToHomeLayout: () -> Unit = {},
    onNavigateToLibraryLayout: () -> Unit = {},
    onBackPressed: () -> Unit = {},
    showAskWhoWatching: Boolean = false
) {
    val currentServerType by authRepository.getServerType().collectAsStateWithLifecycle(initialValue = null)
    val isEmbyServer = currentServerType.equals("EMBY", ignoreCase = true)
    val featureCarouselEnabled by preferences.FeatureCarouselEnabled()
        .collectAsStateWithLifecycle(
            initialValue = preferences.isFeatureCarouselEnabled()
        )
    val featureCarouselHeight by preferences.FeatureCarouselHeight()
        .collectAsStateWithLifecycle(
            initialValue = preferences.getFeatureCarouselHeight()
        )
    val trailerLanguage by preferences.trailerLanguage()
        .collectAsStateWithLifecycle(initialValue = preferences.getTrailerLanguage())
    val trailerLanguageAppLabel = stringResource(Res.string.interface_trailer_language_app)
    val autoplayTrailersEnabled by preferences.autoplayTrailersEnabled()
        .collectAsStateWithLifecycle(
            initialValue = preferences.isAutoplayTrailersEnabled()
        )
    val themeMusicMode by preferences.themeMusicMode()
        .collectAsStateWithLifecycle(initialValue = preferences.getThemeMusicMode())
    val themeMusicVolume by preferences.themeMusicVolume()
        .collectAsStateWithLifecycle(initialValue = preferences.getThemeMusicVolume())
    val posterEnhancersEnabled by preferences.PosterEnhancersEnabled()
        .collectAsStateWithLifecycle(
            initialValue = preferences.isPosterEnhancersEnabled()
        )
    val askWhoWatchingEnabled by preferences.AskWhoWatchingEnabled()
        .collectAsStateWithLifecycle(
            initialValue = preferences.isAskWhoWatchingEnabled()
        )
    val continueWatchingEnabled by preferences.ContinueWatchingEnabled()
        .collectAsStateWithLifecycle(
            initialValue = preferences.isContinueWatchingEnabled()
        )
    val nextUpEnabled by preferences.NextUpEnabled()
        .collectAsStateWithLifecycle(
            initialValue = preferences.isNextUpEnabled()
        )
    val mergeVersionsEnabled by preferences.MergeVersionsEnabled()
        .collectAsStateWithLifecycle(
            initialValue = preferences.isMergeVersionsEnabled()
        )
    val showReviewsEnabled by preferences.ShowReviewsEnabled()
        .collectAsStateWithLifecycle(
            initialValue = preferences.isShowReviewsEnabled()
        )
    val seerrStudiosEnabled by preferences.SeerrStudiosEnabled()
        .collectAsStateWithLifecycle(
            initialValue = preferences.isSeerrStudiosEnabled()
        )
    val seerrNetworksEnabled by preferences.SeerrNetworksEnabled()
        .collectAsStateWithLifecycle(
            initialValue = preferences.isSeerrNetworksEnabled()
        )

    BackHandler { onBackPressed() }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        stringResource(Res.string.settings_interface),
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackPressed) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(Res.string.cd_back_button),
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            item {
                SettingsLabel(text = stringResource(Res.string.interface_section_layout))
                SettingsSection {
                    ClickableSettingsItem(
                        icon = Icons.Rounded.ViewAgenda,
                        title = stringResource(Res.string.settings_home_layout),
                        subtitle = stringResource(Res.string.settings_home_layout_subtitle),
                        onClick = onNavigateToHomeLayout,
                        accentColor = AppColors.Purple,
                        showIconBackground = false
                    )
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                    ClickableSettingsItem(
                        icon = Icons.Rounded.VideoLibrary,
                        title = stringResource(Res.string.settings_library_layout),
                        subtitle = stringResource(Res.string.settings_library_layout_subtitle),
                        onClick = onNavigateToLibraryLayout,
                        accentColor = AppColors.Purple,
                        showIconBackground = false
                    )
                }
            }
            item {
                SettingsLabel(text = stringResource(Res.string.home))
                SettingsSection {
                    FeatureCarouselSettingsItem(
                        icon = Icons.Rounded.ViewCarousel,
                        title = stringResource(Res.string.interface_feature_carousel),
                        subtitle = stringResource(Res.string.interface_feature_carousel_subtitle),
                        checked = featureCarouselEnabled,
                        onCheckedChange = preferences::setFeatureCarouselEnabled,
                        selectedHeight = featureCarouselHeight,
                        onHeightSelected = preferences::setFeatureCarouselHeight,
                        autoplayTrailersChecked = autoplayTrailersEnabled,
                        onAutoplayTrailersCheckedChange = preferences::setFeatureCarouselAutoplayTrailersEnabled,
                        accentColor = AppColors.Purple
                    )
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                    if (showAskWhoWatching) {
                        InterfaceSwitchItem(
                            icon = Icons.Rounded.Group,
                            title = stringResource(Res.string.interface_ask_who_watching),
                            subtitle = stringResource(Res.string.interface_ask_who_watching_subtitle),
                            checked = askWhoWatchingEnabled,
                            onCheckedChange = preferences::setAskWhoWatchingEnabled,
                            accentColor = AppColors.Blue
                        )
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        )
                    }
                    InterfaceSwitchItem(
                        icon = Icons.Rounded.Schedule,
                        title = stringResource(Res.string.interface_continue_watching),
                        subtitle = stringResource(Res.string.interface_continue_watching_subtitle),
                        checked = continueWatchingEnabled,
                        onCheckedChange = preferences::setContinueWatchingEnabled,
                        accentColor = AppColors.Amber
                    )
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                    InterfaceSwitchItem(
                        icon = Icons.Rounded.SkipNext,
                        title = stringResource(Res.string.interface_next_up),
                        subtitle = stringResource(Res.string.interface_next_up_subtitle),
                        checked = nextUpEnabled,
                        onCheckedChange = preferences::setNextUpEnabled,
                        accentColor = AppColors.Blue
                    )
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                    InterfaceSwitchItem(
                        icon = Icons.Rounded.Business,
                        title = stringResource(Res.string.interface_seerr_studios),
                        subtitle = stringResource(Res.string.interface_seerr_studios_subtitle),
                        checked = seerrStudiosEnabled,
                        onCheckedChange = preferences::setSeerrStudiosEnabled,
                        accentColor = AppColors.Orange
                    )
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                    InterfaceSwitchItem(
                        icon = Icons.Rounded.Tv,
                        title = stringResource(Res.string.interface_seerr_networks),
                        subtitle = stringResource(Res.string.interface_seerr_networks_subtitle),
                        checked = seerrNetworksEnabled,
                        onCheckedChange = preferences::setSeerrNetworksEnabled,
                        accentColor = AppColors.Cyan
                    )
                }
            }
            item {
                SettingsLabel(text = stringResource(Res.string.interface_section_trailers_music))
                SettingsSection {
                    SelectionDialogSettingsItem(
                        icon = Icons.Rounded.Translate,
                        title = stringResource(Res.string.interface_trailer_language),
                        subtitle = TrailerLanguageOptions.firstOrNull { it.first == trailerLanguage }?.second
                            ?: trailerLanguageAppLabel,
                        selectedValue = trailerLanguage,
                        options = listOf(
                            SelectionOption(
                                Preferences.TRAILER_LANGUAGE_APP,
                                trailerLanguageAppLabel,
                                stringResource(Res.string.interface_trailer_language_subtitle),
                                isDefault = true
                            )
                        ) + TrailerLanguageOptions.map { (code, name) -> SelectionOption(code, name, "") },
                        onOptionSelected = preferences::setTrailerLanguage,
                        accentColor = AppColors.Purple
                    )
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                    ThemeMusicSettingsItem(
                        selectedMode = themeMusicMode,
                        onModeSelected = preferences::setThemeMusicMode,
                        accentColor = AppColors.Purple,
                        volume = themeMusicVolume,
                        onVolumeChanged = preferences::setThemeMusicVolume
                    )
                }
            }
            item {
                SettingsLabel(text = stringResource(Res.string.settings_section_details))
                SettingsSection {
                    InterfaceSwitchItem(
                        icon = Icons.AutoMirrored.Rounded.MergeType,
                        title = stringResource(Res.string.interface_merge_versions),
                        subtitle = stringResource(Res.string.interface_merge_versions_subtitle),
                        checked = mergeVersionsEnabled,
                        onCheckedChange = preferences::setMergeVersionsEnabled,
                        accentColor = AppColors.Teal
                    )
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                    InterfaceSwitchItem(
                        icon = Icons.Rounded.RateReview,
                        title = stringResource(Res.string.interface_show_reviews),
                        subtitle = stringResource(Res.string.interface_show_reviews_subtitle),
                        checked = showReviewsEnabled,
                        onCheckedChange = preferences::setShowReviewsEnabled,
                        accentColor = AppColors.BlueLight
                    )
                    if (isEmbyServer) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        )
                        InterfaceSwitchItem(
                            icon = Icons.Rounded.AutoFixHigh,
                            title = stringResource(Res.string.interface_emby_poster_overlays),
                            subtitle = stringResource(Res.string.interface_emby_poster_overlays_subtitle),
                            checked = posterEnhancersEnabled,
                            onCheckedChange = preferences::setPosterEnhancersEnabled,
                            accentColor = AppColors.Teal
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HomeLayoutSettingsScreen(
    preferences: Preferences,
    onBackPressed: () -> Unit = {}
) {
    val recentlyAddedLayout by preferences.RecentlyAddedLayout()
        .collectAsStateWithLifecycle(initialValue = preferences.getRecentlyAddedLayout())
    val hideWatchedEnabled by preferences.HideWatchedEnabled()
        .collectAsStateWithLifecycle(initialValue = preferences.isHideWatchedEnabled())

    SettingsSubPage(title = stringResource(Res.string.settings_home_layout), onBackPressed = onBackPressed) {
        item {
            SelectorSection(
                label = stringResource(Res.string.home_layout_recently_added),
                subtitle = stringResource(Res.string.home_layout_recently_added_subtitle),
                options = listOf(
                    Preferences.RECENTLY_ADDED_LIBRARIES to stringResource(Res.string.home_layout_libraries),
                    Preferences.RECENTLY_ADDED_MIXED to stringResource(Res.string.home_layout_mixed),
                    Preferences.RECENTLY_ADDED_TABS to stringResource(Res.string.home_layout_tabs),
                    Preferences.RECENTLY_ADDED_DATE to stringResource(Res.string.home_layout_by_date)
                ),
                selected = recentlyAddedLayout,
                onSelected = preferences::setRecentlyAddedLayout
            )
        }
        item {
            SettingsLabel(text = stringResource(Res.string.home_layout_extras))
            SettingsSection {
                InterfaceSwitchItem(
                    icon = Icons.Rounded.VisibilityOff,
                    title = stringResource(Res.string.home_layout_hide_watched),
                    subtitle = stringResource(Res.string.home_layout_hide_watched_subtitle),
                    checked = hideWatchedEnabled,
                    onCheckedChange = preferences::setHideWatchedEnabled,
                    accentColor = AppColors.SkyLight
                )
            }
        }
    }
}

@Composable
fun LibraryLayoutSettingsScreen(
    preferences: Preferences,
    onBackPressed: () -> Unit = {}
) {
    val libraryLayout by preferences.LibraryLayout()
        .collectAsStateWithLifecycle(initialValue = preferences.getLibraryLayout())
    val libraryCarousel by preferences.LibraryCarousel()
        .collectAsStateWithLifecycle(initialValue = preferences.getLibraryCarousel())

    SettingsSubPage(title = stringResource(Res.string.settings_library_layout), onBackPressed = onBackPressed) {
        item {
            SelectorSection(
                label = stringResource(Res.string.library_layout_style),
                subtitle = stringResource(Res.string.settings_library_layout_subtitle),
                options = listOf(
                    Preferences.LIBRARY_LAYOUT_TABS to stringResource(Res.string.home_layout_tabs),
                    Preferences.LIBRARY_LAYOUT_SPOTLIGHT to stringResource(Res.string.library_layout_spotlight)
                ),
                selected = libraryLayout,
                onSelected = preferences::setLibraryLayout
            )
        }
        if (libraryLayout == Preferences.LIBRARY_LAYOUT_SPOTLIGHT) {
            item {
                SelectorSection(
                    label = stringResource(Res.string.library_layout_carousel),
                    subtitle = stringResource(Res.string.library_layout_carousel_subtitle),
                    options = listOf(Preferences.LIBRARY_CAROUSEL_OFF to stringResource(Res.string.library_carousel_off)) +
                        carouselHeightOptions(),
                    selected = libraryCarousel,
                    onSelected = preferences::setLibraryCarousel
                )
            }
        }
    }
}

@Composable
private fun SelectorSection(
    label: String,
    subtitle: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelected: (String) -> Unit
) {
    SettingsLabel(text = label)
    SettingsSection {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f),
                modifier = Modifier.padding(bottom = 12.dp)
            )
            SegmentedSelector(
                options = options,
                selected = selected,
                onSelected = onSelected,
                accentColor = AppColors.Purple
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun SettingsSubPage(
    title: String,
    onBackPressed: () -> Unit,
    content: LazyListScope.() -> Unit
) {
    BackHandler { onBackPressed() }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        title,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackPressed) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(Res.string.cd_back_button),
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 96.dp),
            content = content
        )
    }
}

@Composable
private fun SettingsLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = Color.White,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
    )
}

@Composable
private fun FeatureCarouselSettingsItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    selectedHeight: String,
    onHeightSelected: (String) -> Unit,
    autoplayTrailersChecked: Boolean,
    onAutoplayTrailersCheckedChange: (Boolean) -> Unit,
    accentColor: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = accentSwitchColors(accentColor)
            )
        }

        if (checked) {
            Column(modifier = Modifier.padding(start = 34.dp)) {
                Text(
                    text = stringResource(Res.string.interface_feature_carousel_height),
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                )
                CarouselHeightSelector(
                    selectedHeight = selectedHeight,
                    onHeightSelected = onHeightSelected,
                    accentColor = accentColor
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(Res.string.interface_feature_carousel_autoplay_trailers),
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(Res.string.interface_feature_carousel_autoplay_trailers_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Switch(
                        checked = autoplayTrailersChecked,
                        onCheckedChange = onAutoplayTrailersCheckedChange,
                        colors = accentSwitchColors(accentColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun CarouselHeightSelector(
    selectedHeight: String,
    onHeightSelected: (String) -> Unit,
    accentColor: Color
) {
    SegmentedSelector(
        options = carouselHeightOptions(),
        selected = selectedHeight,
        onSelected = onHeightSelected,
        accentColor = accentColor
    )
}

@Composable
private fun carouselHeightOptions(): List<Pair<String, String>> = listOf(
    Preferences.FEATURE_CAROUSEL_HEIGHT_LARGE to stringResource(Res.string.interface_feature_carousel_height_large),
    Preferences.FEATURE_CAROUSEL_HEIGHT_MEDIUM to stringResource(Res.string.interface_feature_carousel_height_medium),
    Preferences.FEATURE_CAROUSEL_HEIGHT_SMALL to stringResource(Res.string.interface_feature_carousel_height_small)
)

@Composable
private fun SegmentedSelector(
    options: List<Pair<String, String>>,
    selected: String,
    onSelected: (String) -> Unit,
    accentColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = selected == option.first
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(
                        color = if (isSelected) accentColor else Color.Transparent
                    )
                    .clickable { onSelected(option.first) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = option.second,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.78f)
                )
            }
            if (index < options.lastIndex) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                )
            }
        }
    }
}

@Composable
private fun InterfaceSwitchItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accentColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f)
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = accentSwitchColors(accentColor)
        )
    }
}

