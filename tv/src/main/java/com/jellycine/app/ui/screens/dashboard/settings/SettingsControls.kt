package com.jellycine.app.ui.screens.dashboard.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import com.jellycine.app.ui.screens.dashboard.media.*
import com.jellycine.app.ui.screens.dashboard.rememberTvReturnTarget
import com.jellycine.shared.R
import com.jellycine.ui.components.common.ProfileImageLoader

private val CardSurface = Color.White.copy(alpha = 0.05f)
private val CardBorder = Color.White.copy(alpha = 0.08f)
private val MutedText = Color.White.copy(alpha = 0.64f)
private val AdminText = Color(0xFF4FD06B)
private val DangerText = Color(0xFFEF4444)

internal data class SettingsAccount(
    val username: String,
    val serverName: String,
    val serverUrl: String?,
    val serverTypeRaw: String?,
    val profileImageUrl: String?,
    val isAdministrator: Boolean
)

internal sealed interface QuickSettingControl {
    data object Picker : QuickSettingControl
    data object Cycle : QuickSettingControl
    data class Toggle(val checked: Boolean) : QuickSettingControl
}

internal data class QuickSetting(
    val icon: ImageVector,
    val accentColor: Color,
    val label: String,
    val value: String,
    val control: QuickSettingControl,
    val onClick: () -> Unit
)

internal data class SettingsArea(
    val key: String,
    val icon: ImageVector,
    val accentColor: Color,
    val title: String,
    val summary: String,
    val opensScreen: Boolean = true,
    val onClick: () -> Unit
)

@Composable
internal fun SettingsContent(
    account: SettingsAccount,
    quickSettings: List<QuickSetting>,
    areas: List<SettingsArea>,
    onSwitchUser: () -> Unit,
    onSwitchServer: () -> Unit,
    onLogout: () -> Unit,
    onLanguage: () -> Unit
) {
    val firstQuickSettingFocusRequester = remember { FocusRequester() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .focusRestorer(firstQuickSettingFocusRequester)
            .focusGroup()
            .verticalScroll(rememberScrollState())
            .padding(start = 30.dp, end = 44.dp, top = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.settings),
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            SettingsChip(
                label = stringResource(R.string.settings_language),
                icon = Icons.Rounded.Translate,
                onClick = onLanguage
            )
        }

        AccountBar(
            account = account,
            onSwitchUser = onSwitchUser,
            onSwitchServer = onSwitchServer,
            onLogout = onLogout
        )

        SettingsLabel(stringResource(R.string.settings_quick_settings))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            quickSettings.forEachIndexed { index, setting ->
                QuickSettingCard(
                    setting = setting,
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (index == 0) {
                                Modifier.focusRequester(firstQuickSettingFocusRequester)
                            } else {
                                Modifier
                            }
                        )
                )
            }
        }

        SettingsLabel(stringResource(R.string.settings_preferences))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            areas.chunked(3).forEach { rowAreas ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    rowAreas.forEach { area ->
                        AreaTile(area = area, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountBar(
    account: SettingsAccount,
    onSwitchUser: () -> Unit,
    onSwitchServer: () -> Unit,
    onLogout: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(CardSurface)
            .border(1.dp, CardBorder, shape)
            .padding(start = 6.dp, top = 6.dp, end = 16.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsCard(
            onClick = onSwitchUser,
            focusedScale = 1f,
            background = Color.Transparent,
            borderColor = Color.Transparent,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
                .height(64.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProfileImageLoader(
                    imageUrl = account.profileImageUrl,
                    serverTypeRaw = account.serverTypeRaw,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.1f))
                )
                Column {
                    SettingsText(account.username, 14.sp, FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (account.isAdministrator) {
                            SettingsText(
                                text = "${stringResource(R.string.settings_administrator)} ·",
                                size = 11.5.sp,
                                weight = FontWeight.SemiBold,
                                color = AdminText
                            )
                        }
                        SettingsText(
                            text = listOfNotNull(
                                account.serverName,
                                account.serverUrl?.substringAfter("://")?.trimEnd('/')
                            ).joinToString(" · "),
                            size = 11.5.sp,
                            color = MutedText
                        )
                    }
                }
            }
        }
        SettingsChip(
            label = stringResource(R.string.settings_switch_server),
            icon = Icons.Rounded.Dns,
            onClick = onSwitchServer
        )
        SettingsChip(
            label = stringResource(R.string.logout),
            icon = Icons.AutoMirrored.Rounded.Logout,
            color = DangerText,
            onClick = onLogout
        )
    }
}

@Composable
private fun QuickSettingCard(
    setting: QuickSetting,
    modifier: Modifier = Modifier
) {
    SettingsCard(onClick = setting.onClick, modifier = modifier.height(96.dp)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = setting.icon,
                    contentDescription = null,
                    tint = setting.accentColor,
                    modifier = Modifier.size(16.dp)
                )
                SettingsText(setting.label, 12.sp, color = MutedText)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsText(
                    text = setting.value,
                    size = 18.sp,
                    weight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                when (val control = setting.control) {
                    is QuickSettingControl.Toggle -> ToggleIndicator(control.checked)
                    QuickSettingControl.Cycle -> TrailingIcon(Icons.Rounded.Autorenew)
                    QuickSettingControl.Picker -> TrailingIcon(Icons.Rounded.ChevronRight)
                }
            }
        }
    }
}

@Composable
private fun AreaTile(
    area: SettingsArea,
    modifier: Modifier = Modifier
) {
    val returnTarget = rememberTvReturnTarget("settings:${area.key}")

    SettingsCard(
        onClick = {
            if (area.opensScreen) returnTarget.markSelected()
            area.onClick()
        },
        modifier = modifier
            .height(78.dp)
            .then(returnTarget.modifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(area.accentColor.copy(alpha = 0.17f), RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = area.icon,
                    contentDescription = null,
                    tint = area.accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                SettingsText(area.title, 16.sp, FontWeight.SemiBold)
                SettingsText(area.summary, 12.sp, color = MutedText)
            }
            TrailingIcon(Icons.Rounded.ChevronRight)
        }
    }
}

@Composable
private fun SettingsCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusedScale: Float = 1.035f,
    background: Color = CardSurface,
    borderColor: Color = CardBorder,
    content: @Composable BoxScope.() -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (isFocused) focusedScale else 1f, label = "settings_card_scale")
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = modifier
            .scale(scale)
            .onFocusChanged { state -> isFocused = state.isFocused }
            .clip(shape)
            .background(background)
            .border(2.dp, if (isFocused) Color.White else borderColor, shape)
            .clickable(onClick = onClick),
        content = content
    )
}

@Composable
private fun SettingsChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    color: Color = Color.White
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    val contentColor = if (isFocused) Color.Black else color

    Row(
        modifier = modifier
            .height(30.dp)
            .onFocusChanged { state -> isFocused = state.isFocused }
            .clip(shape)
            .background(if (isFocused) Color.White else Color.Transparent)
            .border(2.dp, if (isFocused) Color.White else Color.White.copy(alpha = 0.15f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
        }
        SettingsText(label, 13.sp, color = contentColor)
    }
}

@Composable
private fun SettingsText(
    text: String,
    size: TextUnit,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Color.White,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        color = color,
        fontSize = size,
        lineHeight = size * 1.35f,
        fontWeight = weight,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@Composable
private fun SettingsLabel(text: String) {
    Text(
        text = text.uppercase(),
        color = Color.White.copy(alpha = 0.42f),
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.9.sp,
        modifier = Modifier.padding(start = 2.dp, top = 6.dp)
    )
}

@Composable
private fun TrailingIcon(icon: ImageVector) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = Color.White,
        modifier = Modifier.size(18.dp)
    )
}

@Composable
private fun ToggleIndicator(checked: Boolean) {
    Box(
        modifier = Modifier
            .size(width = 34.dp, height = 20.dp)
            .background(if (checked) ViewAllAccent else Color.White.copy(alpha = 0.17f), CircleShape)
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .background(Color.White, CircleShape)
        )
    }
}

@Composable
internal fun SettingsOptionDrawer(
    title: String,
    options: List<String>,
    selected: String,
    onSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val selectedFocusRequester = remember { FocusRequester() }
    val selectedIndex = remember { options.indexOf(selected).coerceAtLeast(0) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(320.dp)
                    .fillMaxHeight()
                    .background(Color(0xFF121214))
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                options.forEachIndexed { index, option ->
                    DrawerOption(
                        label = option,
                        isSelected = option == selected,
                        modifier = if (index == selectedIndex) {
                            Modifier.focusRequester(selectedFocusRequester)
                        } else {
                            Modifier
                        },
                        onClick = { onSelected(option) }
                    )
                }
            }
        }

        LaunchedEffect(Unit) {
            selectedFocusRequester.requestFocus()
        }
    }
}

@Composable
internal fun LogoutConfirmDialog(
    username: String,
    serverName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val cancelFocusRequester = remember { FocusRequester() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .width(420.dp)
                .background(Color(0xFF121214), RoundedCornerShape(24.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.logout),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "$username · $serverName",
                color = Color.White,
                fontSize = 13.sp
            )
            Text(
                text = stringResource(R.string.settings_sign_out_subtitle),
                color = MutedText,
                fontSize = 12.sp
            )
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsChip(
                    label = stringResource(R.string.cancel),
                    modifier = Modifier.focusRequester(cancelFocusRequester),
                    onClick = onDismiss
                )
                SettingsChip(
                    label = stringResource(R.string.logout),
                    onClick = onConfirm
                )
            }
        }

        LaunchedEffect(Unit) {
            cancelFocusRequester.requestFocus()
        }
    }
}
