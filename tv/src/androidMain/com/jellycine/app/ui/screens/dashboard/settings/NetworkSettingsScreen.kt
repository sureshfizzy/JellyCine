package com.jellycine.app.ui.screens.dashboard.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jellycine.shared.R
import com.jellycine.ui.screens.dashboard.settings.SettingsViewModel
import com.jellycine.ui.theme.AppColors

private val RequestTimeouts = listOf(10_000, 20_000, 30_000, 60_000, 120_000)
private val ConnectionTimeouts = listOf(3_000, 6_000, 10_000, 15_000, 30_000)
private val SocketTimeouts = listOf(5_000, 10_000, 20_000, 30_000, 60_000)

@Composable
fun NetworkSettingsScreen() {
    val context = LocalContext.current
    val viewModel: SettingsViewModel = viewModel { createSettingsViewModel(context) }
    val uiState by viewModel.uiState.collectAsState()
    val choice = remember { mutableStateOf<OptionChoice?>(null) }

    SettingsPage(
        title = stringResource(R.string.settings_network),
        groups = listOf(
            SettingsGroup(
                key = "timeouts",
                icon = Icons.Rounded.Timer,
                title = stringResource(R.string.settings_section_timeouts),
                rows = listOf(
                    timeoutRow(
                        key = "request",
                        icon = Icons.Rounded.Timer,
                        title = stringResource(R.string.settings_request_timeout),
                        timeoutMs = uiState.requestTimeoutMs,
                        presets = RequestTimeouts,
                        choice = choice,
                        onSelected = viewModel::setRequestTimeoutMs
                    ),
                    timeoutRow(
                        key = "connection",
                        icon = Icons.Rounded.Cable,
                        title = stringResource(R.string.settings_connection_timeout),
                        timeoutMs = uiState.connectionTimeoutMs,
                        presets = ConnectionTimeouts,
                        choice = choice,
                        onSelected = viewModel::setConnectionTimeoutMs
                    ),
                    timeoutRow(
                        key = "socket",
                        icon = Icons.Rounded.SwapVert,
                        title = stringResource(R.string.settings_socket_timeout),
                        timeoutMs = uiState.socketTimeoutMs,
                        presets = SocketTimeouts,
                        choice = choice,
                        onSelected = viewModel::setSocketTimeoutMs
                    )
                )
            )
        )
    )

    OptionChoiceDrawer(choice)
}

@Composable
private fun timeoutLabel(timeoutMs: Int) = if (timeoutMs % 1000 == 0) {
    stringResource(R.string.player_settings_seek_interval_value, timeoutMs / 1000)
} else {
    "$timeoutMs ms"
}

@Composable
private fun timeoutRow(
    key: String,
    icon: ImageVector,
    title: String,
    timeoutMs: Int,
    presets: List<Int>,
    choice: MutableState<OptionChoice?>,
    onSelected: (Int) -> Unit
) = choiceRow(
    key = key,
    icon = icon,
    accentColor = AppColors.Cyan,
    title = title,
    value = timeoutLabel(timeoutMs),
    options = presets.map { it to timeoutLabel(it) },
    selected = timeoutMs,
    choice = choice,
    onSelected = onSelected
)
