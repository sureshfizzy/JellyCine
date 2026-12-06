package com.jellycine.ui.components.screentime

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jellycine.resources.*
import org.jetbrains.compose.resources.stringResource
import com.jellycine.ui.theme.AppColors

private val SubtextColor = Color.White.copy(alpha = 0.5f)

@Composable
fun StatCard(
    label: String,
    value: String,
    delta: String? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.Surface)
            .border(1.dp, AppColors.Border, RoundedCornerShape(16.dp))
            .padding(if (compact) 12.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = AppColors.CyanPale
        )
        Text(
            text = value,
            style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
        if (delta != null) {
            DeltaIndicator(delta = delta)
        }
    }
}

@Composable
fun DeltaIndicator(delta: String) {
    val noChangeLabel = stringResource(Res.string.screen_time_no_change)
    val isNoChange = delta == NO_CHANGE_SENTINEL
    val isPositive = delta.startsWith("+")
    val color = when {
        isNoChange -> SubtextColor
        isPositive -> AppColors.Green
        else -> AppColors.Danger
    }
    Text(
        text = if (isNoChange) noChangeLabel else delta,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        fontWeight = FontWeight.Medium
    )
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.Surface)
            .border(1.dp, AppColors.Border, RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        content()
    }
}

fun formatMinutes(minutes: Long): String {
    val hours = minutes / 60
    val mins = minutes % 60
    return when {
        hours == 0L -> "${mins}m"
        mins == 0L -> "${hours}h"
        else -> "${hours}h ${mins}m"
    }
}

private const val NO_CHANGE_SENTINEL = "__no_change__"

fun formatDelta(deltaMinutes: Long): String {
    if (deltaMinutes == 0L) return NO_CHANGE_SENTINEL
    val prefix = if (deltaMinutes > 0) "+" else "-"
    return "$prefix${formatMinutes(kotlin.math.abs(deltaMinutes))}"
}