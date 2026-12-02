package com.jellycine.app.ui.screens.dashboard.settings

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import com.google.zxing.*
import com.google.zxing.qrcode.QRCodeWriter
import com.jellycine.app.ui.screens.dashboard.media.*
import com.jellycine.shared.R
import com.jellycine.ui.theme.AppColors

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
                    .background(AppColors.Surface)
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
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .width(width)
                .background(AppColors.Surface, RoundedCornerShape(24.dp))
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
