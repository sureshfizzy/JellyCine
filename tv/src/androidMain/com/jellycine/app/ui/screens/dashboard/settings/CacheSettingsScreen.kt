package com.jellycine.app.ui.screens.dashboard.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jellycine.data.preferences.NetworkPreferences
import com.jellycine.shared.R
import com.jellycine.ui.screens.dashboard.settings.SettingsViewModel
import com.jellycine.ui.theme.AppColors

private val ImageCacheSizes = listOf(
    NetworkPreferences.AUTO_IMAGE_MEMORY_CACHE_MB,
    64,
    120,
    256,
    NetworkPreferences.MAX_IMAGE_MEMORY_CACHE_MB
)

@Composable
fun CacheSettingsScreen() {
    val context = LocalContext.current
    val viewModel: SettingsViewModel = viewModel { createSettingsViewModel(context) }
    val uiState by viewModel.uiState.collectAsState()
    val choice = remember { mutableStateOf<OptionChoice?>(null) }

    SettingsPage(
        title = stringResource(R.string.settings_cache),
        groups = listOf(
            SettingsGroup(
                key = "images",
                icon = Icons.Rounded.Image,
                title = stringResource(R.string.settings_section_images),
                rows = listOf(
                    SettingsRow(
                        key = "cache_images",
                        icon = Icons.Rounded.Image,
                        accentColor = AppColors.CyanLight,
                        title = stringResource(R.string.cache_settings_cache_images),
                        summary = stringResource(R.string.cache_settings_cache_images_summary),
                        control = SettingsControl.Toggle(uiState.imageCachingEnabled),
                        onClick = { viewModel.setImageCachingEnabled(!uiState.imageCachingEnabled) }
                    ),
                    choiceRow(
                        key = "cache_size",
                        icon = Icons.Rounded.SdCard,
                        accentColor = AppColors.BlueLight,
                        title = stringResource(R.string.cache_settings_cache_size),
                        value = imageCacheSizeLabel(uiState.imageMemoryCacheMb),
                        options = ImageCacheSizes.map { it to imageCacheSizeLabel(it) },
                        selected = uiState.imageMemoryCacheMb,
                        choice = choice,
                        enabled = uiState.imageCachingEnabled,
                        onSelected = viewModel::setImageMemoryCacheMb
                    )
                )
            )
        )
    )

    OptionChoiceDrawer(choice)
}
