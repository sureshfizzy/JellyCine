package com.jellycine.app.ui.screens.dashboard.settings

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import com.google.zxing.*
import com.google.zxing.qrcode.QRCodeWriter
import com.jellycine.app.ui.screens.dashboard.media.*
import com.jellycine.shared.R
import com.jellycine.ui.screens.dashboard.settings.*
import com.jellycine.ui.theme.AppColors

private val SeerrKeyboardLift = 200.dp

internal data class SettingsLink(
    val title: String,
    val target: String,
    val caption: String = target
)

@Composable
private fun SettingsDrawer(
    onDismiss: () -> Unit,
    verticalSpacing: Dp,
    contentModifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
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
                    .background(Color.Black)
                    .then(contentModifier)
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(verticalSpacing),
                content = content
            )
        }
    }
}

@Composable
private fun SettingsPopup(
    width: Dp,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = AppColors.Surface,
    borderColor: Color = Color.Transparent,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = modifier
                .width(width)
                .background(containerColor, RoundedCornerShape(24.dp))
                .border(1.dp, borderColor, RoundedCornerShape(24.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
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

    SettingsDrawer(
        onDismiss = onDismiss,
        verticalSpacing = 2.dp,
        contentModifier = Modifier.verticalScroll(rememberScrollState())
    ) {
        SettingsText(
            text = title,
            size = 18.sp,
            weight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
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

        LaunchedEffect(Unit) {
            selectedFocusRequester.requestFocus()
        }
    }
}

internal class OptionChoice(
    val title: String,
    val options: List<String>,
    val selected: String,
    val onSelected: (String) -> Unit
)

internal fun <T> optionChoice(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelected: (T) -> Unit
) = OptionChoice(
    title = title,
    options = options.map { it.second },
    selected = options.firstOrNull { it.first == selected }?.second.orEmpty(),
    onSelected = { label -> options.firstOrNull { it.second == label }?.let { onSelected(it.first) } }
)

internal fun <T> choiceRow(
    key: String,
    icon: ImageVector,
    accentColor: Color,
    title: String,
    value: String,
    options: List<Pair<T, String>>,
    selected: T,
    choice: MutableState<OptionChoice?>,
    summary: String? = null,
    enabled: Boolean = true,
    onSelected: (T) -> Unit
) = SettingsRow(
    key = key,
    icon = icon,
    accentColor = accentColor,
    title = title,
    summary = summary,
    value = value,
    control = SettingsControl.Picker,
    enabled = enabled,
    onClick = { choice.value = optionChoice(title, options, selected, onSelected) }
)

@Composable
internal fun OptionChoiceDrawer(choice: MutableState<OptionChoice?>) {
    val active = choice.value ?: return
    val onDismiss = { choice.value = null }
    SettingsOptionDrawer(
        title = active.title,
        options = active.options,
        selected = active.selected,
        onSelected = { label ->
            active.onSelected(label)
            onDismiss()
        },
        onDismiss = onDismiss
    )
}

@Composable
internal fun SettingsStepperDrawer(
    title: String,
    summary: String,
    value: Int,
    valueRange: IntRange,
    step: Int,
    defaultValue: Int,
    valueLabel: @Composable (Int) -> String,
    onValueChange: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val valueFocusRequester = remember { FocusRequester() }
    var isValueFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)

    SettingsDrawer(onDismiss = onDismiss, verticalSpacing = 14.dp) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SettingsText(title, 18.sp, FontWeight.Bold)
            SettingsText(summary, 12.sp, color = MutedText, maxLines = 2)
        }
        Spacer(modifier = Modifier.height(40.dp))
        Row(
            modifier = Modifier
                .focusRequester(valueFocusRequester)
                .onFocusChanged { state -> isValueFocused = state.isFocused }
                .onHorizontalKeys { direction ->
                    onValueChange((value + direction * step).coerceIn(valueRange))
                }
                .clip(shape)
                .border(2.dp, if (isValueFocused) Color.White else Color.Transparent, shape)
                .clickable(onClick = onDismiss)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrailingIcon(Icons.Rounded.ChevronLeft)
            SettingsText(valueLabel(value), 28.sp, FontWeight.ExtraBold)
            TrailingIcon(Icons.Rounded.ChevronRight)
        }
        SettingsProgressBar(
            value = value,
            valueRange = valueRange,
            modifier = Modifier.width(240.dp)
        )
        SettingsText(
            text = "${valueLabel(valueRange.first)} – ${valueLabel(valueRange.last)}",
            size = 12.sp,
            color = MutedText
        )
        SettingsChip(
            label = stringResource(
                R.string.player_settings_default_value,
                valueLabel(defaultValue)
            ),
            onClick = { onValueChange(defaultValue) }
        )
        SettingsChip(
            label = stringResource(R.string.settings_close),
            onClick = onDismiss
        )

        LaunchedEffect(Unit) {
            valueFocusRequester.requestFocus()
        }
    }
}

@Composable
internal fun SettingsProgressBar(
    value: Int,
    valueRange: IntRange,
    modifier: Modifier = Modifier
) {
    val fraction = (value - valueRange.first).toFloat() / (valueRange.last - valueRange.first)

    Box(
        modifier = modifier
            .height(10.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.11f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(AppColors.Accent)
        )
    }
}

@Composable
internal fun SettingsLinkDialog(
    link: SettingsLink,
    onDismiss: () -> Unit
) {
    val closeFocusRequester = remember { FocusRequester() }

    SettingsPopup(width = 460.dp, onDismiss = onDismiss) {
        SettingsText(link.title, 18.sp, FontWeight.Bold)
        QrCode(
            content = link.target,
            modifier = Modifier.size(180.dp)
        )
        SettingsText(stringResource(R.string.settings_scan_qr_code), 13.sp)
        SettingsText(link.caption, 12.sp, color = MutedText, maxLines = 2)
        SettingsChip(
            label = stringResource(R.string.settings_close),
            modifier = Modifier.focusRequester(closeFocusRequester),
            onClick = onDismiss
        )

        LaunchedEffect(Unit) {
            closeFocusRequester.requestFocus()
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

    SettingsPopup(width = 420.dp, onDismiss = onDismiss) {
        SettingsText(stringResource(R.string.logout), 18.sp, FontWeight.Bold)
        SettingsText("$username · $serverName", 13.sp)
        SettingsText(
            text = stringResource(R.string.settings_sign_out_subtitle),
            size = 12.sp,
            color = MutedText,
            maxLines = 2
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

        LaunchedEffect(Unit) {
            cancelFocusRequester.requestFocus()
        }
    }
}

@Composable
internal fun SeerrDialog(
    seerr: SeerrUiState,
    onDismiss: () -> Unit,
    onConnect: (serverUrl: String, username: String, password: String) -> Unit,
    onDisconnect: () -> Unit,
    onRefreshStatus: () -> Unit
) {
    var serverUrl by rememberSaveable(seerr.serverUrl) { mutableStateOf(seerr.serverUrl.orEmpty()) }
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    val isConnected = seerr.isConnected
    val accent = seerrAccentColor(seerr.status)
    val canSubmit = !seerr.isBusy && serverUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank()
    val submit = { if (canSubmit) onConnect(serverUrl, username, password) }
    val firstFocusRequester = remember { FocusRequester() }
    var isTyping by remember { mutableStateOf(false) }

    SettingsPopup(
        width = if (isConnected) 460.dp else 600.dp,
        onDismiss = onDismiss,
        containerColor = Color.Black,
        borderColor = Color.White.copy(alpha = 0.12f),
        modifier = Modifier.padding(bottom = if (isTyping && !isConnected) SeerrKeyboardLift else 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Link,
                contentDescription = null,
                tint = accent,
                modifier = Modifier
                    .size(38.dp)
                    .background(accent.copy(alpha = 0.15f), RoundedCornerShape(11.dp))
                    .padding(10.dp)
            )
            Column {
                SettingsText(
                    stringResource(if (isConnected) R.string.settings_seerr else R.string.settings_seerr_dialog_title),
                    18.sp,
                    FontWeight.Bold
                )
                SettingsText(seerrSubtitle(seerr), 12.sp, color = MutedText, maxLines = 2)
            }
        }

        if (isConnected) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                SeerrDetailRow(
                    label = stringResource(R.string.settings_seerr_detail_status),
                    value = stringResource(R.string.settings_seerr_status_connected),
                    valueColor = accent
                )
                SeerrDetailRow(
                    label = stringResource(R.string.settings_seerr_detail_server),
                    value = seerr.serverUrl.orEmpty().removePrefix("https://").removePrefix("http://")
                )
                seerr.serverVersion?.takeIf { it.isNotBlank() }?.let { version ->
                    SeerrDetailRow(
                        label = stringResource(R.string.settings_seerr_detail_version),
                        value = version
                    )
                }
                seerr.requestLimits?.let { limits ->
                    SeerrDetailRow(
                        label = stringResource(R.string.settings_seerr_movie_limit),
                        value = formatSeerrLimit(limits.movieQuotaLimit, limits.movieQuotaDays)
                    )
                    SeerrDetailRow(
                        label = stringResource(R.string.settings_seerr_tv_limit),
                        value = formatSeerrLimit(limits.tvQuotaLimit, limits.tvQuotaDays)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsChip(
                    label = stringResource(R.string.settings_seerr_refresh_status),
                    icon = Icons.Rounded.Refresh,
                    modifier = Modifier.focusRequester(firstFocusRequester),
                    onClick = onRefreshStatus
                )
                SettingsChip(
                    label = stringResource(R.string.settings_seerr_disconnect),
                    icon = Icons.Rounded.LinkOff,
                    color = MaterialTheme.colorScheme.error,
                    onClick = onDisconnect
                )
            }
        } else {
            Column(
                modifier = Modifier.onFocusChanged { isTyping = it.hasFocus },
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SeerrField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = R.string.server_url,
                    icon = Icons.Rounded.Dns,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(firstFocusRequester),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SeerrField(
                        value = username,
                        onValueChange = { username = it },
                        label = R.string.settings_seerr_login_identifier,
                        icon = Icons.Rounded.Person,
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next)
                    )
                    SeerrField(
                        value = password,
                        onValueChange = { password = it },
                        label = R.string.password,
                        icon = Icons.Rounded.Lock,
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        visualTransformation = PasswordVisualTransformation()
                    )
                }
            }
            seerr.message
                ?.takeIf { seerr.status == SeerrConnectionStatus.ERROR && it.isNotBlank() }
                ?.let { message -> SettingsText(message, 12.sp, color = AppColors.DangerLight, maxLines = 2) }
            SettingsChip(
                label = stringResource(
                    if (seerr.hasSavedConnection) {
                        R.string.settings_seerr_reconnect
                    } else {
                        R.string.settings_seerr_connect_button
                    }
                ),
                color = if (canSubmit) Color.White else MutedText,
                onClick = submit
            )
        }

        LaunchedEffect(isConnected) {
            firstFocusRequester.requestFocus()
        }
    }
}

@Composable
private fun SeerrDetailRow(
    label: String,
    value: String,
    valueColor: Color = Color.White
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsText(label, 13.sp, color = MutedText)
        SettingsText(value, 13.sp, FontWeight.SemiBold, color = valueColor)
    }
}

@Composable
private fun SeerrField(
    value: String,
    onValueChange: (String) -> Unit,
    label: Int,
    icon: ImageVector,
    keyboardOptions: KeyboardOptions,
    modifier: Modifier = Modifier,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.onFocusChanged { isFocused = it.isFocused },
        singleLine = true,
        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
        cursorBrush = SolidColor(Color.White),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .height(46.dp)
                    .background(Color.White.copy(alpha = if (isFocused) 0.10f else 0.06f), shape)
                    .border(2.dp, if (isFocused) Color.White else Color.Transparent, shape)
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = null, tint = MutedText, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    SettingsText(stringResource(label), 10.sp, color = MutedText)
                    innerTextField()
                }
            }
        }
    )
}

@Composable
private fun QrCode(
    content: String,
    modifier: Modifier = Modifier
) {
    val matrix = remember(content) {
        QRCodeWriter().encode(
            content,
            BarcodeFormat.QR_CODE,
            0,
            0,
            mapOf(EncodeHintType.MARGIN to 0)
        )
    }

    Canvas(
        modifier = modifier
            .background(Color.White, RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        val cell = size.minDimension / matrix.width
        for (x in 0 until matrix.width) {
            for (y in 0 until matrix.height) {
                if (matrix[x, y]) {
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(x * cell, y * cell),
                        size = Size(cell + 0.5f, cell + 0.5f)
                    )
                }
            }
        }
    }
}
