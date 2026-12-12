package com.jellycine.app.ui.screens.dashboard.screentime

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.jellycine.app.ui.screens.dashboard.*
import com.jellycine.app.ui.screens.dashboard.memory.*
import com.jellycine.data.model.*
import com.jellycine.data.repository.*
import com.jellycine.resources.*
import com.jellycine.ui.components.common.*
import com.jellycine.ui.components.screentime.*
import com.jellycine.ui.screens.screentime.*
import com.jellycine.ui.theme.AppColors
import org.jetbrains.compose.resources.stringResource

private val CardShape = RoundedCornerShape(12.dp)
private val BarShape = RoundedCornerShape(6.dp)

@Composable
internal fun ScreenTime(
    initialPeriod: ScreenTimePeriod,
    onItemClick: (String) -> Unit,
    onDestinationSelected: (DashboardDestination) -> Unit
) {
    val context = LocalContext.current
    val mediaRepository = remember { MediaRepositoryProvider.getInstance(context) }
    val viewModel: ScreenTimeViewModel = viewModel { ScreenTimeViewModel(mediaRepository) }
    val state by viewModel.screenTimeState.collectAsStateWithLifecycle()
    val returnKey = rememberSaveable { mutableStateOf<String?>(null) }
    val periodFocus = remember { FocusRequester() }
    val contentFocus = remember { FocusRequester() }
    var requested by rememberSaveable { mutableStateOf(false) }
    var dayFilter by rememberSaveable { mutableStateOf<Int?>(null) }
    var hourFilter by rememberSaveable { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        if (!requested) {
            requested = true
            viewModel.loadScreenTime(initialPeriod)
        }
        if (returnKey.value == null) {
            withFrameNanos {}
            periodFocus.requestFocus()
        }
    }

    val stats = state.stats
    val filtered = remember(state.items, dayFilter, hourFilter, stats?.dailyBreakdown) {
        filterWatched(state.items, dayFilter, hourFilter, stats?.dailyBreakdown.orEmpty())
    }
    val dayParts = listOf(
        stringResource(Res.string.screen_time_morning),
        stringResource(Res.string.screen_time_afternoon),
        stringResource(Res.string.screen_time_evening),
        stringResource(Res.string.screen_time_night)
    )

    CompositionLocalProvider(LocalTvReturnFocus provides returnKey) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(contentFocus)
                    .focusRestorer()
                    .focusGroup()
                    .padding(start = TvNavInset + 48.dp, end = 40.dp, top = 18.dp)
            ) {
                Text(
                    stringResource(Res.string.settings_screen_time),
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.padding(top = 14.dp).fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Column(Modifier.width(390.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ScreenTimePeriod.entries.forEach { period ->
                                Chip(
                                    text = stringResource(period.chipLabel),
                                    selected = period == state.period,
                                    onClick = {
                                        dayFilter = null
                                        hourFilter = null
                                        viewModel.loadScreenTime(period, state.year)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(if (period == state.period) Modifier.focusRequester(periodFocus) else Modifier)
                                )
                            }
                        }
                        DateRange(state) { step ->
                            dayFilter = null
                            hourFilter = null
                            viewModel.shiftRange(state, step)
                        }
                        if (state.isLoading) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                repeat(3) { SkeletonBlock(Modifier.weight(1f).height(84.dp), CardShape) }
                            }
                            SkeletonBlock(Modifier.fillMaxWidth().height(150.dp), CardShape)
                            SkeletonBlock(Modifier.fillMaxWidth().height(110.dp), CardShape)
                        } else if (stats != null) {
                            val totals = watchTotals(stats, filtered, dayFilter != null || hourFilter != null)

                            Row(
                                modifier = Modifier.height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Stat(
                                    label = stringResource(Res.string.screen_time_total),
                                    minutes = totals.total,
                                    delta = totals.delta,
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                                Stat(stringResource(Res.string.screen_time_shows), totals.shows, Modifier.weight(1f).fillMaxHeight())
                                Stat(stringResource(Res.string.screen_time_movies), totals.movies, Modifier.weight(1f).fillMaxHeight())
                            }
                            DailyChart(stats.dailyBreakdown, dayFilter) { index ->
                                dayFilter = if (dayFilter == index) null else index
                            }
                            val peakHours = dayFilter?.let {
                                computePeakHoursFromItems(itemsInDayBucket(state.items, it, stats.dailyBreakdown))
                            } ?: stats.peakHours
                            PeakChart(peakHours.map { it.count }, dayParts, hourFilter) { index ->
                                hourFilter = if (hourFilter == index) null else index
                            }
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        if (state.isLoading) {
                            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SkeletonBlock(Modifier.padding(bottom = 2.dp).width(140.dp).height(18.dp), PillShape)
                                repeat(6) { SkeletonBlock(Modifier.fillMaxWidth().height(64.dp), CardShape) }
                            }
                        } else if (state.items.isEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(stringResource(Res.string.screen_time_empty_title), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Text(stringResource(Res.string.screen_time_empty_body), color = AppColors.SecondaryText, fontSize = 13.sp, textAlign = TextAlign.Center)
                            }
                        } else {
                            val entries = remember(filtered) { groupWatchedItems(filtered) }
                            val filterLabel = dayFilter?.let { dailyBucketAt(stats?.dailyBreakdown.orEmpty(), it)?.first }
                                ?: hourFilter?.let { dayParts.getOrNull(it) }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Text(
                                    if (filterLabel != null) stringResource(Res.string.screen_time_watched_in, filterLabel)
                                    else stringResource(Res.string.screen_time_watched),
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    watchedSummary(entries.size, filtered),
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                            LazyColumn(
                                contentPadding = PaddingValues(start = 4.dp, top = 2.dp, end = 4.dp, bottom = 40.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(entries, key = { it.key }) { entry ->
                                    WatchedRow(entry, viewModel, onItemClick)
                                }
                            }
                        }
                    }
                }
            }
            TvSidebarRail(
                destinations = remember { onlineDestinations() },
                currentRoute = DashboardDestination.Memory.route,
                onMoveRight = { runCatching { contentFocus.requestFocus() } },
                onDestinationSelected = onDestinationSelected,
                modifier = Modifier.align(Alignment.CenterStart)
            )
        }
    }
}

@Composable
private fun DateRange(state: ScreenTimeUiState, onShift: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        RangeArrow(
            icon = Icons.Rounded.ChevronLeft,
            enabled = hasPreviousRange(state.period, state.weekOffset),
            onClick = { onShift(-1) }
        )
        Text(
            screenTimeRangeText(state.period, state.year, state.monthOffset, state.weekOffset),
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        RangeArrow(
            icon = Icons.Rounded.ChevronRight,
            enabled = hasNextRange(state.period, state.year, state.monthOffset, state.weekOffset),
            onClick = { onShift(1) }
        )
    }
}

@Composable
private fun RangeArrow(icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (enabled) Color.White else Color.White.copy(alpha = 0.3f),
        modifier = Modifier
            .focusSurface(shape = CircleShape, onClick = { if (enabled) onClick() })
            .padding(4.dp)
            .size(20.dp)
    )
}

@Composable
private fun Stat(label: String, minutes: Long, modifier: Modifier = Modifier, delta: Long? = null) {
    Column(
        modifier = modifier
            .border(1.dp, AppColors.Border, CardShape)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(label, color = AppColors.SecondaryText, fontSize = 11.sp)
        Text(formatMinutes(minutes), color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        if (delta != null) {
            Text(
                formatDelta(delta),
                color = if (delta > 0) AppColors.Green else AppColors.Danger,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun DailyChart(dailyData: List<DailyWatchTime>, selected: Int?, onSelect: (Int) -> Unit) {
    val buckets = aggregateBuckets(dailyData)
    val max = (buckets.maxOfOrNull { it.minutes } ?: 0L).coerceAtLeast(1L)
    val average = averageMinutes(buckets)
    val chosen = selected?.let { buckets.getOrNull(it) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, AppColors.Border, CardShape)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                chosen?.label ?: stringResource(Res.string.screen_time_daily_breakdown),
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            val summary = chosen?.let { formatMinutes(it.minutes) }
                ?: average.takeIf { it > 0 }?.let { stringResource(Res.string.screen_time_average_short, formatMinutes(it)) }
            Text(summary.orEmpty(), color = AppColors.CyanPale, fontSize = 11.sp)
        }
        Row(
            modifier = Modifier.padding(top = 6.dp).fillMaxWidth().height(84.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            buckets.forEachIndexed { index, bucket ->
                val color = if (bucket.minutes == max) AppColors.SkyLight else AppColors.CyanDark
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .focusSurface(shape = BarShape, onClick = { onSelect(index) })
                        .padding(horizontal = 3.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight((bucket.minutes.toFloat() / max).coerceAtLeast(0.03f))
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(color.copy(alpha = if (selected == null || selected == index) 1f else 0.3f))
                        )
                    }
                    Text(bucket.label, color = AppColors.SecondaryText, fontSize = 9.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun PeakChart(counts: List<Int>, labels: List<String>, selected: Int?, onSelect: (Int) -> Unit) {
    val max = (counts.maxOrNull() ?: 0).coerceAtLeast(1)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, AppColors.Border, CardShape)
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Text(
            stringResource(Res.string.screen_time_peak_hours),
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
        )
        counts.forEachIndexed { index, count ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .focusSurface(shape = BarShape, onClick = { onSelect(index) }, scale = 1.01f)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(labels.getOrNull(index).orEmpty(), color = Color.White, fontSize = 12.sp, maxLines = 1, modifier = Modifier.width(72.dp))
                Box(Modifier.weight(1f).height(9.dp).clip(PillShape).background(AppColors.SkyLight.copy(alpha = 0.15f))) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(count.toFloat() / max)
                            .clip(PillShape)
                            .background(AppColors.SkyLight.copy(alpha = if (selected == null || selected == index) 1f else 0.3f))
                    )
                }
                Text(count.toString(), color = Color.White, fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.width(24.dp))
            }
        }
    }
}

@Composable
private fun WatchedRow(entry: WatchedEntry, viewModel: ScreenTimeViewModel, onItemClick: (String) -> Unit) {
    val latest = entry.latest
    val isSeries = entry.episodes.size > 1
    var expanded by rememberSaveable(entry.key) { mutableStateOf(false) }
    val returnTarget = rememberTvReturnTarget("screen_time:${entry.key}")
    val watchedDate = parseScreenTimeDateTime(latest.userData?.lastPlayedDate)?.let(::formatWatchedDateTime)
    val targetId = if (latest.type == "Episode") latest.seriesId ?: latest.id else latest.id
    var posterUrl by remember(latest.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(latest.id) {
        posterUrl = latest.id?.let { viewModel.getItemImageUrl(it, latest.seriesId, latest.type) }
    }
    val title = if (isSeries) latest.seriesName ?: latest.name.orEmpty() else watchedTitle(latest)
    val subtitle = if (isSeries) episodesSummary(entry.episodes) else latest.name.takeIf { latest.type == "Episode" }

    Column {
        Row(
            modifier = returnTarget.modifier
                .fillMaxWidth()
                .focusSurface(
                    shape = CardShape,
                    onClick = {
                        if (isSeries) {
                            expanded = !expanded
                        } else {
                            returnTarget.markSelected()
                            targetId?.let(onItemClick)
                        }
                    },
                    scale = 1.01f
                )
                .background(AppColors.CardSurface)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = posterUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(width = 38.dp, height = 54.dp).clip(BarShape)
            )
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(subtitle, watchedDate).filter { it.isNotBlank() }.joinToString(" · "),
                    color = AppColors.SecondaryText,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                formatMinutes(entry.episodes.sumOf { it.runMinutes() }),
                color = AppColors.CyanPale,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            if (isSeries) {
                Icon(
                    if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = AppColors.SecondaryText,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (isSeries && expanded) {
            entry.episodes.forEach { episode ->
                Row(
                    modifier = Modifier
                        .padding(start = 58.dp, top = 4.dp)
                        .fillMaxWidth()
                        .focusSurface(
                            shape = BarShape,
                            onClick = {
                                returnTarget.markSelected()
                                targetId?.let(onItemClick)
                            },
                            scale = 1.01f
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        episodeTitle(episode),
                        color = AppColors.TextBright,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(formatMinutes(episode.runMinutes()), color = AppColors.CyanPale, fontSize = 11.sp)
                }
            }
        }
    }
}
