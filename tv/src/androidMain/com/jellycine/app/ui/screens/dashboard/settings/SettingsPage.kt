package com.jellycine.app.ui.screens.dashboard.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.jellycine.app.ui.screens.dashboard.media.ViewAllAccent
import com.jellycine.shared.R

internal data class SettingsRow(
    val key: String,
    val icon: ImageVector,
    val accentColor: Color,
    val title: String,
    val control: SettingsControl,
    val summary: String? = null,
    val value: String? = null,
    val enabled: Boolean = true,
    val onAdjust: ((Int) -> Unit)? = null,
    val onClick: () -> Unit = {}
)

internal data class SettingsGroup(
    val key: String,
    val icon: ImageVector,
    val title: String,
    val rows: List<SettingsRow>
)

@Composable
internal fun SettingsFrame(
    title: String,
    detail: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(start = 44.dp, end = 44.dp, top = 18.dp)
    ) {
        SettingsText(
            text = stringResource(R.string.settings),
            size = 12.sp,
            color = Color.White.copy(alpha = 0.42f),
            modifier = Modifier.padding(start = 6.dp)
        )
        Row(
            modifier = Modifier.padding(start = 6.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            SettingsText(title, 26.sp, FontWeight.SemiBold)
            if (detail != null) {
                SettingsText(
                    text = detail,
                    size = 13.sp,
                    color = MutedText,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
        }
        content()
    }
}

@Composable
internal fun SettingsPage(
    title: String,
    groups: List<SettingsGroup>,
    detail: String? = null
) {
    var selectedKey by rememberSaveable { mutableStateOf(groups.first().key) }
    val selected = groups.firstOrNull { it.key == selectedKey } ?: groups.first()
    val hasMenu = groups.size > 1
    val groupKeys = groups.map { it.key }
    val menuFocusRequesters = remember(groupKeys) { groupKeys.associateWith { FocusRequester() } }
    val rowsFocusRequester = remember { FocusRequester() }
    val firstRowFocusRequester = remember { FocusRequester() }
    var rowsHaveFocus by remember { mutableStateOf(false) }

    BackHandler(enabled = hasMenu && rowsHaveFocus) {
        menuFocusRequesters.getValue(selected.key).requestFocus()
    }

    LaunchedEffect(Unit) {
        if (hasMenu) {
            menuFocusRequesters.getValue(selected.key).requestFocus()
        } else {
            rowsFocusRequester.requestFocus()
        }
    }

    SettingsFrame(title = title, detail = detail) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(
                modifier = Modifier
                    .width(220.dp)
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                groups.forEachIndexed { index, group ->
                    key(group.key) {
                        GroupItem(
                            group = group,
                            isSelected = group.key == selected.key,
                            isFocusable = hasMenu,
                            onFocused = { selectedKey = group.key },
                            onClick = { rowsFocusRequester.requestFocus() },
                            modifier = Modifier
                                .focusRequester(menuFocusRequesters.getValue(group.key))
                                .focusProperties {
                                    left = FocusRequester.Cancel
                                    right = rowsFocusRequester
                                    if (index == 0) up = FocusRequester.Cancel
                                    if (index == groups.lastIndex) down = FocusRequester.Cancel
                                }
                        )
                    }
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { state -> rowsHaveFocus = state.hasFocus }
                    .focusRequester(rowsFocusRequester)
                    .focusRestorer(firstRowFocusRequester)
                    .focusGroup()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                selected.rows.forEachIndexed { index, row ->
                    key(selected.key, row.key) {
                        SettingsRowCard(
                            row = row,
                            modifier = Modifier
                                .then(
                                    if (index == 0) {
                                        Modifier.focusRequester(firstRowFocusRequester)
                                    } else {
                                        Modifier
                                    }
                                )
                                .focusProperties {
                                    left = if (hasMenu) {
                                        menuFocusRequesters.getValue(selected.key)
                                    } else {
                                        FocusRequester.Cancel
                                    }
                                    right = FocusRequester.Cancel
                                    if (index == 0) up = FocusRequester.Cancel
                                    if (index == selected.rows.lastIndex) down = FocusRequester.Cancel
                                }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupItem(
    group: SettingsGroup,
    isSelected: Boolean,
    isFocusable: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused) onFocused()
            }
            .clip(shape)
            .background(
                when {
                    isFocused -> Color.White.copy(alpha = 0.07f)
                    isSelected -> ViewAllAccent.copy(alpha = 0.24f)
                    else -> Color.Transparent
                }
            )
            .border(2.dp, if (isFocused) Color.White else Color.Transparent, shape)
            .then(if (isFocusable) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = group.icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp)
        )
        SettingsText(group.title, 14.sp)
    }
}

@Composable
internal fun SettingsRowCard(
    row: SettingsRow,
    modifier: Modifier = Modifier,
    minHeight: Dp = 66.dp,
    onFocused: () -> Unit = {}
) {
    var isFocused by remember { mutableStateOf(false) }

    SettingsCard(
        onClick = { if (row.enabled) row.onClick() },
        focusedScale = 1.015f,
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused) onFocused()
            }
            .onHorizontalKeys(row.onAdjust)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .alpha(if (row.enabled) 1f else 0.38f)
                .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(row.accentColor.copy(alpha = 0.17f), RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = row.icon,
                    contentDescription = null,
                    tint = row.accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                SettingsText(row.title, 15.sp, FontWeight.Medium)
                row.summary?.let { summary ->
                    SettingsText(summary, 12.sp, color = MutedText, maxLines = 2)
                }
            }
            val showArrows = isFocused && row.control == SettingsControl.Adjust
            if (showArrows) TrailingIcon(Icons.Rounded.ChevronLeft)
            row.value?.let { value -> SettingsText(value, 14.sp, color = MutedText) }
            when (val control = row.control) {
                is SettingsControl.Toggle -> ToggleIndicator(control.checked)
                SettingsControl.Cycle -> TrailingIcon(Icons.Rounded.Autorenew)
                SettingsControl.Picker -> TrailingIcon(Icons.Rounded.ChevronRight)
                SettingsControl.Link -> TrailingIcon(Icons.Rounded.QrCode2)
                SettingsControl.Adjust, SettingsControl.Info -> Unit
            }
            if (showArrows) TrailingIcon(Icons.Rounded.ChevronRight)
        }
    }
}
