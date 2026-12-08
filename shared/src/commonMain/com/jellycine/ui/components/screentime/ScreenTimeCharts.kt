package com.jellycine.ui.components.screentime

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import com.jellycine.data.model.*
import com.jellycine.resources.*
import com.jellycine.ui.screens.screentime.*
import com.jellycine.ui.theme.AppColors
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

private val SubtextColor = Color.White.copy(alpha = 0.68f)

data class ChartBucket(val label: String, val minutes: Long)

fun dailyBucketAt(dailyData: List<DailyWatchTime>, index: Int): Pair<String, Long>? =
    aggregateBuckets(dailyData).getOrNull(index)?.let { it.label to it.minutes }

@Composable
fun DailyBreakdownChart(
    dailyData: List<DailyWatchTime>,
    selectedIndex: Int? = null,
    onBucketClick: ((bucketIndex: Int) -> Unit)? = null,
    onClearSelection: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val buckets = aggregateBuckets(dailyData)
    val maxMinutes = buckets.maxOfOrNull { it.minutes } ?: 1L
    val averageMinutes = averageMinutes(buckets)
    val averageLabel = stringResource(Res.string.screen_time_average_short, formatMinutes(averageMinutes))

    val barStartX = remember { mutableFloatStateOf(0f) }
    val barWidthPx = remember { mutableFloatStateOf(0f) }
    val barSpacingPx = remember { mutableFloatStateOf(0f) }
    val barCountState = remember { mutableIntStateOf(0) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val selected = selectedIndex?.let { buckets.getOrNull(it) }
            Text(
                text = selected?.label ?: stringResource(Res.string.screen_time_daily_breakdown),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            if (selected != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = formatMinutes(selected.minutes),
                        style = MaterialTheme.typography.titleLarge,
                        color = AppColors.CyanPale,
                        fontWeight = FontWeight.Bold
                    )
                    if (onClearSelection != null) {
                        Text(
                            text = "✕",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White.copy(alpha = 0.6f),
                            modifier = Modifier.clickable { onClearSelection() }
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .then(
                    if (onBucketClick != null) Modifier.pointerInput(buckets.size) {
                        detectTapGestures { offset ->
                            val count = barCountState.intValue
                            if (count == 0) return@detectTapGestures
                            val bw = barWidthPx.floatValue
                            val bs = barSpacingPx.floatValue
                            val sx = barStartX.floatValue
                            val tappedIndex = ((offset.x - sx) / (bw + bs)).toInt()
                            if (tappedIndex in 0 until count && buckets.getOrNull(tappedIndex)?.minutes?.let { it > 0 } == true) onBucketClick(tappedIndex)
                        }
                    } else Modifier
                )
        ) {
            val barCount = buckets.size
            if (barCount == 0) return@Canvas

            val labelHeight = 24.dp.toPx()
            val topLabelHeight = 20.dp.toPx()
            val chartHeight = size.height - labelHeight - topLabelHeight
            val barSpacing = if (barCount <= 7) 6.dp.toPx() else 3.dp.toPx()
            val totalSpacing = barSpacing * (barCount - 1)
            val barWidth = ((size.width - totalSpacing) / barCount).coerceAtMost(40.dp.toPx())
            val totalBarsWidth = barWidth * barCount + totalSpacing
            val startX = (size.width - totalBarsWidth) / 2

            barStartX.floatValue = startX
            barWidthPx.floatValue = barWidth
            barSpacingPx.floatValue = barSpacing
            barCountState.intValue = barCount

            if (averageMinutes > 0) {
                val lineY = topLabelHeight + chartHeight - (averageMinutes.toFloat() / maxMinutes) * chartHeight
                drawLine(
                    color = Color.White.copy(alpha = 0.25f),
                    start = Offset(0f, lineY),
                    end = Offset(size.width, lineY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
                )
                val avgMeasured = textMeasurer.measure(averageLabel, style = TextStyle(fontSize = 9.sp, color = SubtextColor))
                drawText(avgMeasured, topLeft = Offset(size.width - avgMeasured.size.width, lineY - avgMeasured.size.height - 1.dp.toPx()))
            }

            buckets.forEachIndexed { index, bucket ->
                val x = startX + index * (barWidth + barSpacing)
                val barHeight = if (maxMinutes > 0)
                    (bucket.minutes.toFloat() / maxMinutes) * chartHeight
                else 0f

                if (bucket.minutes == 0L) {
                    drawRoundRect(
                        color = AppColors.CyanDark.copy(alpha = 0.35f),
                        topLeft = Offset(x, topLabelHeight + chartHeight - 3.dp.toPx()),
                        size = Size(barWidth, 3.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                }

                if (barHeight > 0) {
                    val barY = topLabelHeight + chartHeight - barHeight
                    val isSelected = selectedIndex == null || selectedIndex == index
                    val barColor = if (bucket.minutes == maxMinutes) AppColors.CyanLight else AppColors.CyanDark
                    drawRoundRect(
                        color = if (isSelected) barColor else barColor.copy(alpha = 0.25f),
                        topLeft = Offset(x, barY),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )

                    if (barCount <= 7) {
                        val timeLabel = formatMinutesShort(bucket.minutes)
                        val timeMeasured = textMeasurer.measure(
                            timeLabel,
                            style = TextStyle(fontSize = 9.sp, color = Color.White)
                        )
                        drawText(
                            textLayoutResult = timeMeasured,
                            topLeft = Offset(
                                x + (barWidth - timeMeasured.size.width) / 2,
                                barY - timeMeasured.size.height - 2.dp.toPx()
                            )
                        )
                    }
                }

                val dayMeasured = textMeasurer.measure(
                    bucket.label,
                    style = TextStyle(fontSize = 10.sp, color = SubtextColor)
                )
                drawText(
                    textLayoutResult = dayMeasured,
                    topLeft = Offset(
                        x + (barWidth - dayMeasured.size.width) / 2,
                        topLabelHeight + chartHeight + 6.dp.toPx()
                    )
                )
            }
        }
    }
}

fun averageMinutes(buckets: List<ChartBucket>): Long {
    val active = buckets.filter { it.minutes > 0 }
    return if (active.size >= 3) active.sumOf { it.minutes } / active.size else 0L
}

fun aggregateBuckets(dailyData: List<DailyWatchTime>): List<ChartBucket> {
    if (dailyData.isEmpty()) return emptyList()

    val days = dailyData.size
    fun dateOf(data: DailyWatchTime) = LocalDate.fromEpochDays(data.dateEpochDay.toInt())

    return when {
        days <= 7 -> dailyData.map { data ->
            ChartBucket(localizedShortDayName(dateOf(data).dayOfWeek), data.minutes)
        }
        days <= 31 -> {
            dailyData.groupBy { weekOfMonth(dateOf(it)) }
                .entries.sortedBy { it.key }
                .mapIndexed { index, (_, weekDays) -> ChartBucket("W${index + 1}", weekDays.sumOf { it.minutes }) }
        }
        else -> {
            dailyData.groupBy { dateOf(it).month }
                .entries.sortedBy { it.key }
                .map { (month, monthDays) -> ChartBucket(localizedShortMonthName(month), monthDays.sumOf { it.minutes }) }
        }
    }
}

@Composable
fun PeakHoursChart(
    peakHours: List<PeakHourBucket>,
    selectedIndex: Int? = null,
    onBucketClick: ((bucketIndex: Int) -> Unit)? = null,
    onClearSelection: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val maxCount = peakHours.maxOfOrNull { it.count } ?: 1

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(Res.string.screen_time_peak_hours),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            if (selectedIndex != null && onClearSelection != null) {
                Text(
                    text = "✕",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.clickable { onClearSelection() }
                )
            }
        }

        peakHours.forEachIndexed { index, bucket ->
            val localizedLabel = when (bucket.label) {
                "Morning" -> stringResource(Res.string.screen_time_morning)
                "Afternoon" -> stringResource(Res.string.screen_time_afternoon)
                "Evening" -> stringResource(Res.string.screen_time_evening)
                "Night" -> stringResource(Res.string.screen_time_night)
                else -> bucket.label
            }
            val isActive = selectedIndex == null || selectedIndex == index
            Row(
                modifier = Modifier.fillMaxWidth()
                    .then(if (onBucketClick != null) Modifier.clickable { onBucketClick(index) } else Modifier)
                    .then(if (!isActive) Modifier.alpha(0.3f) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = localizedLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(0.28f)
                )

                Box(modifier = Modifier.weight(0.58f)) {
                    val fraction = if (maxCount > 0) bucket.count.toFloat() / maxCount else 0f
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                    ) {
                        if (fraction > 0f) {
                            drawRoundRect(
                                color = AppColors.CyanLight,
                                topLeft = Offset.Zero,
                                size = Size(size.width * fraction, size.height),
                                cornerRadius = CornerRadius(4.dp.toPx())
                            )
                        } else {
                            drawRoundRect(
                                color = AppColors.CyanLight.copy(alpha = 0.15f),
                                topLeft = Offset.Zero,
                                size = Size(4.dp.toPx(), size.height),
                                cornerRadius = CornerRadius(4.dp.toPx())
                            )
                        }
                    }
                }

                Text(
                    text = bucket.count.toString(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(0.14f)
                )
            }
        }
    }
}

private fun formatMinutesShort(minutes: Long): String {
    val hours = minutes / 60
    val mins = minutes % 60
    return when {
        hours == 0L -> "${mins}m"
        mins == 0L -> "${hours}h"
        else -> "${hours}h${mins}m"
    }
}