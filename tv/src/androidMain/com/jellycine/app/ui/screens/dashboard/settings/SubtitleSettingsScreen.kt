package com.jellycine.app.ui.screens.dashboard.settings

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.jellycine.app.ui.screens.dashboard.media.ViewAllAccent
import com.jellycine.player.preferences.PlayerPreferences
import com.jellycine.shared.R

private val StyleColor = SettingsPalette.Indigo
private val PositionColor = Color(0xFF0EA5E9)
private val PreviewHeight = 200.dp

private sealed interface SubtitleDetail {
    data class Choices(val options: List<String>, val selected: String) : SubtitleDetail
    data class Percent(val value: Int, val valueRange: IntRange, val defaultValue: Int) : SubtitleDetail
}

private data class SubtitleItem(
    val row: SettingsRow,
    val detail: SubtitleDetail
)

@Composable
fun SubtitleSettingsScreen() {
    val context = LocalContext.current
    val playerPreferences = remember { PlayerPreferences(context) }

    var textSize by remember { mutableStateOf(playerPreferences.getSubtitleTextSize()) }
    var textColor by remember { mutableStateOf(playerPreferences.getSubtitleTextColor()) }
    var backgroundColor by remember { mutableStateOf(playerPreferences.getSubtitleBackgroundColor()) }
    var edgeType by remember { mutableStateOf(playerPreferences.getSubtitleEdgeType()) }
    var textOpacityPercent by remember { mutableStateOf(playerPreferences.getSubtitleTextOpacityPercent()) }
    var bottomEdgePercent by remember {
        mutableStateOf(playerPreferences.getSubtitleBottomEdgePositionPercent())
    }
    var topEdgePercent by remember {
        mutableStateOf(playerPreferences.getSubtitleTopEdgePositionPercent())
    }
    var focusedKey by remember { mutableStateOf("size") }
    val firstRowFocusRequester = remember { FocusRequester() }

    val styleItems = listOf(
        choiceItem(
            key = "size",
            icon = Icons.Rounded.FormatSize,
            title = stringResource(R.string.subtitle_settings_text_size),
            options = PlayerPreferences.SUBTITLE_TEXT_SIZE_OPTIONS,
            selected = textSize,
            onSelected = {
                textSize = it
                playerPreferences.setSubtitleTextSize(it)
            }
        ),
        choiceItem(
            key = "color",
            icon = Icons.Rounded.Palette,
            title = stringResource(R.string.subtitle_settings_text_color),
            options = PlayerPreferences.SUBTITLE_TEXT_COLOR_OPTIONS,
            selected = textColor,
            onSelected = {
                textColor = it
                playerPreferences.setSubtitleTextColor(it)
            }
        ),
        choiceItem(
            key = "background",
            icon = Icons.Rounded.Brush,
            title = stringResource(R.string.subtitle_settings_background_color),
            options = PlayerPreferences.SUBTITLE_BACKGROUND_OPTIONS,
            selected = backgroundColor,
            onSelected = {
                backgroundColor = it
                playerPreferences.setSubtitleBackgroundColor(it)
            }
        ),
        choiceItem(
            key = "edge",
            icon = Icons.Rounded.BorderColor,
            title = stringResource(R.string.subtitle_settings_edge_type),
            options = PlayerPreferences.SUBTITLE_EDGE_TYPE_OPTIONS,
            selected = edgeType,
            onSelected = {
                edgeType = it
                playerPreferences.setSubtitleEdgeType(it)
            }
        ),
        percentItem(
            key = "opacity",
            icon = Icons.Rounded.Opacity,
            accentColor = StyleColor,
            title = stringResource(R.string.subtitle_settings_text_opacity),
            value = textOpacityPercent,
            valueRange = 0..100,
            defaultValue = PlayerPreferences.DEFAULT_SUBTITLE_TEXT_OPACITY_PERCENT,
            onValueChange = {
                textOpacityPercent = it
                playerPreferences.setSubtitleTextOpacityPercent(it)
            }
        )
    )
    val positionItems = listOf(
        percentItem(
            key = "bottom",
            icon = Icons.Rounded.VerticalAlignBottom,
            accentColor = PositionColor,
            title = stringResource(R.string.subtitle_settings_bottom_edge_position),
            value = bottomEdgePercent,
            valueRange = 0..50,
            defaultValue = PlayerPreferences.DEFAULT_SUBTITLE_BOTTOM_EDGE_PERCENT,
            onValueChange = {
                bottomEdgePercent = it
                playerPreferences.setSubtitleBottomEdgePositionPercent(it)
            }
        ),
        percentItem(
            key = "top",
            icon = Icons.Rounded.VerticalAlignTop,
            accentColor = PositionColor,
            title = stringResource(R.string.subtitle_settings_top_edge_position),
            value = topEdgePercent,
            valueRange = 0..50,
            defaultValue = PlayerPreferences.DEFAULT_SUBTITLE_TOP_EDGE_PERCENT,
            onValueChange = {
                topEdgePercent = it
                playerPreferences.setSubtitleTopEdgePositionPercent(it)
            }
        )
    )
    val sections = listOf(
        stringResource(R.string.subtitle_settings_section_style) to styleItems,
        stringResource(R.string.subtitle_settings_section_position) to positionItems
    )
    val focusedDetail = (styleItems + positionItems).first { it.row.key == focusedKey }.detail

    LaunchedEffect(Unit) {
        firstRowFocusRequester.requestFocus()
    }

    SettingsFrame(title = stringResource(R.string.subtitle_settings_title)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(
                modifier = Modifier
                    .width(500.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 6.dp, end = 6.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                sections.forEach { (label, items) ->
                    SettingsLabel(label)
                    items.forEach { item ->
                        val isFirst = item.row.key == styleItems.first().row.key
                        val isLast = item.row.key == positionItems.last().row.key
                        SettingsRowCard(
                            row = item.row,
                            minHeight = 50.dp,
                            onFocused = { focusedKey = item.row.key },
                            modifier = Modifier
                                .then(
                                    if (isFirst) {
                                        Modifier.focusRequester(firstRowFocusRequester)
                                    } else {
                                        Modifier
                                    }
                                )
                                .focusProperties {
                                    left = FocusRequester.Cancel
                                    right = FocusRequester.Cancel
                                    if (isFirst) up = FocusRequester.Cancel
                                    if (isLast) down = FocusRequester.Cancel
                                }
                        )
                    }
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardSurface)
                    .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SubtitlePreview(
                    textSize = textSize,
                    textColor = textColor,
                    backgroundColor = backgroundColor,
                    edgeType = edgeType,
                    opacityPercent = textOpacityPercent,
                    bottomEdgePercent = bottomEdgePercent,
                    topEdgePercent = topEdgePercent
                )
                SubtitleDetailContent(focusedDetail)
            }
        }
    }
}

private fun choiceItem(
    key: String,
    icon: ImageVector,
    title: String,
    options: List<String>,
    selected: String,
    onSelected: (String) -> Unit
) = SubtitleItem(
    row = SettingsRow(
        key = key,
        icon = icon,
        accentColor = StyleColor,
        title = title,
        value = selected,
        control = SettingsControl.Cycle,
        onClick = { onSelected(options.after(selected)) }
    ),
    detail = SubtitleDetail.Choices(options, selected)
)

@Composable
private fun percentItem(
    key: String,
    icon: ImageVector,
    accentColor: Color,
    title: String,
    value: Int,
    valueRange: IntRange,
    defaultValue: Int,
    onValueChange: (Int) -> Unit
) = SubtitleItem(
    row = SettingsRow(
        key = key,
        icon = icon,
        accentColor = accentColor,
        title = title,
        value = stringResource(R.string.player_settings_percent_value, value),
        control = SettingsControl.Adjust,
        onAdjust = { direction -> onValueChange((value + direction * 5).coerceIn(valueRange)) },
        onClick = { onValueChange(defaultValue) }
    ),
    detail = SubtitleDetail.Percent(value, valueRange, defaultValue)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubtitleDetailContent(detail: SubtitleDetail) {
    when (detail) {
        is SubtitleDetail.Choices -> FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            detail.options.forEach { option ->
                val isSelected = option == detail.selected
                val shape = RoundedCornerShape(14.dp)
                SettingsText(
                    text = option,
                    size = 12.sp,
                    color = if (isSelected) Color.White else MutedText,
                    modifier = Modifier
                        .clip(shape)
                        .background(if (isSelected) ViewAllAccent else Color.Transparent)
                        .border(
                            1.dp,
                            if (isSelected) ViewAllAccent else Color.White.copy(alpha = 0.15f),
                            shape
                        )
                        .padding(horizontal = 11.dp, vertical = 4.dp)
                )
            }
        }
        is SubtitleDetail.Percent -> {
            SettingsProgressBar(
                value = detail.value,
                valueRange = detail.valueRange,
                modifier = Modifier.fillMaxWidth()
            )
            SettingsText(
                text = listOf(
                    stringResource(R.string.player_settings_percent_value, detail.valueRange.first) +
                        " – " +
                        stringResource(R.string.player_settings_percent_value, detail.valueRange.last),
                    stringResource(R.string.player_settings_default_percent, detail.defaultValue)
                ).joinToString(" · "),
                size = 12.sp,
                color = MutedText
            )
        }
    }
}

@Composable
private fun SubtitlePreview(
    textSize: String,
    textColor: String,
    backgroundColor: String,
    edgeType: String,
    opacityPercent: Int,
    bottomEdgePercent: Int,
    topEdgePercent: Int
) {
    val fontSize = when (textSize) {
        PlayerPreferences.SUBTITLE_TEXT_SIZE_SMALL -> 14.sp
        PlayerPreferences.SUBTITLE_TEXT_SIZE_LARGE -> 21.sp
        PlayerPreferences.SUBTITLE_TEXT_SIZE_EXTRA_LARGE -> 26.sp
        else -> 17.sp
    }
    val color = when (textColor) {
        PlayerPreferences.SUBTITLE_TEXT_COLOR_YELLOW -> Color(0xFFFFE14D)
        PlayerPreferences.SUBTITLE_TEXT_COLOR_GREEN -> Color(0xFF4EE06A)
        PlayerPreferences.SUBTITLE_TEXT_COLOR_CYAN -> Color(0xFF4FE3EE)
        PlayerPreferences.SUBTITLE_TEXT_COLOR_BLACK -> Color.Black
        else -> Color.White
    }
    val background = when (backgroundColor) {
        PlayerPreferences.SUBTITLE_BACKGROUND_BLACK -> Color.Black
        PlayerPreferences.SUBTITLE_BACKGROUND_WHITE -> Color.White
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(PreviewHeight)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF35506B), Color(0xFF1B2430), Color(0xFF0B0D10))
                )
            )
    ) {
        SubtitleLine(
            text = stringResource(R.string.subtitle_settings_top_edge_position),
            fontSize = fontSize * 0.75f,
            color = color,
            background = background,
            edgeType = edgeType,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = PreviewHeight * (topEdgePercent / 100f))
                .alpha(opacityPercent / 100f)
        )
        SubtitleLine(
            text = stringResource(R.string.settings_subtitle_preview),
            fontSize = fontSize,
            color = color,
            background = background,
            edgeType = edgeType,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = PreviewHeight * (bottomEdgePercent / 100f))
                .alpha(opacityPercent / 100f)
        )
    }
}

@Composable
private fun SubtitleLine(
    text: String,
    fontSize: TextUnit,
    color: Color,
    background: Color,
    edgeType: String,
    modifier: Modifier = Modifier
) {
    val shadow = when (edgeType) {
        PlayerPreferences.SUBTITLE_EDGE_TYPE_DROP_SHADOW -> Shadow(Color.Black, Offset(4f, 6f), 8f)
        PlayerPreferences.SUBTITLE_EDGE_TYPE_RAISED -> Shadow(Color.Black, Offset(2f, 4f), 0.1f)
        PlayerPreferences.SUBTITLE_EDGE_TYPE_DEPRESSED -> Shadow(Color.Black, Offset(-2f, -4f), 0.1f)
        else -> null
    }
    val style = LocalTextStyle.current.copy(
        fontSize = fontSize,
        lineHeight = fontSize * 1.25f,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center
    )

    Box(
        modifier = modifier
            .padding(horizontal = 8.dp)
            .background(background, RoundedCornerShape(3.dp))
            .padding(horizontal = 6.dp)
    ) {
        if (edgeType == PlayerPreferences.SUBTITLE_EDGE_TYPE_OUTLINE) {
            Text(
                text = text,
                color = Color.Black,
                style = style.copy(drawStyle = Stroke(width = 6f))
            )
        }
        Text(
            text = text,
            color = color,
            style = style.copy(shadow = shadow)
        )
    }
}
