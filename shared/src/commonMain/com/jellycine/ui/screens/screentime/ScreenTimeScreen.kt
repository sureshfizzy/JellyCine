package com.jellycine.ui.screens.screentime

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.jellycine.data.model.*
import com.jellycine.data.repository.*
import com.jellycine.resources.*
import com.jellycine.ui.components.common.*
import com.jellycine.ui.components.screentime.*
import kotlinx.datetime.*
import org.jetbrains.compose.resources.stringResource
import com.jellycine.ui.theme.AppColors

private const val TYPE_MOVIE = "Movie"
private const val TYPE_EPISODE = "Episode"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun ScreenTimeScreen(
    viewModel: ScreenTimeViewModel,
    onBack: () -> Unit,
    onProfileClick: () -> Unit = {},
    onItemClick: (String) -> Unit = {}
) {
    val state by viewModel.screenTimeState.collectAsState()
    val profile by viewModel.profile.collectAsState()
    var dayFilter by remember { mutableStateOf<Int?>(null) }
    var hourFilter by remember { mutableStateOf<Int?>(null) }

    val timeFilteredItems = remember(state.items, dayFilter, hourFilter, state.stats?.dailyBreakdown) {
        var items = state.items
        dayFilter?.let { items = itemsInDayBucket(items, it, state.stats?.dailyBreakdown.orEmpty()) }
        hourFilter?.let { index ->
            val range = hourRanges.getOrNull(index)
            if (range != null) {
                items = items.filter { item -> parseItemHour(item.screenTimeDateString())?.let { it in range } == true }
            }
        }
        items
    }

    val entries = remember(timeFilteredItems) { groupWatchedItems(timeFilteredItems) }

    BackHandler { onBack() }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(Res.string.settings_screen_time)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = null
                        )
                    }
                },
                actions = {
                    UserProfileAvatar(
                        imageUrl = profile.imageUrl,
                        serverTypeRaw = profile.serverType,
                        imageHeaders = profile.imageHeaders,
                        onClick = onProfileClick,
                        modifier = Modifier.padding(end = 16.dp).size(34.dp)
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        }
    ) { innerPadding ->
        val screenWidth = containerWidthDp()
        val isTablet = isTabletLayout(screenWidth)
        val horizontalPadding = if (isTablet) 32.dp else 16.dp

        Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .then(if (isTablet) Modifier.widthIn(max = 720.dp) else Modifier.fillMaxWidth())
                .padding(horizontal = horizontalPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                DateRangeSubtitle(
                    period = state.period,
                    year = state.year,
                    monthOffset = state.monthOffset,
                    weekOffset = state.weekOffset,
                    onPrevious = {
                        when (state.period) {
                            ScreenTimePeriod.WEEK -> viewModel.loadScreenTime(state.period, state.year, weekOffset = state.weekOffset - 1)
                            ScreenTimePeriod.MONTH -> viewModel.loadScreenTime(state.period, state.year, state.monthOffset - 1)
                            ScreenTimePeriod.YEAR -> viewModel.loadScreenTime(state.period, state.year - 1)
                        }
                    },
                    onNext = {
                        when (state.period) {
                            ScreenTimePeriod.WEEK -> viewModel.loadScreenTime(state.period, state.year, weekOffset = state.weekOffset + 1)
                            ScreenTimePeriod.MONTH -> viewModel.loadScreenTime(state.period, state.year, state.monthOffset + 1)
                            ScreenTimePeriod.YEAR -> viewModel.loadScreenTime(state.period, state.year + 1)
                        }
                    }
                )
            }
            item {
                PeriodSelector(
                    selected = state.period,
                    onSelect = { dayFilter = null; hourFilter = null; viewModel.loadScreenTime(it, state.year) }
                )
            }

            if (state.isLoading) {
                item { LoadingShimmer() }
            } else if (state.stats != null) {
                val stats = state.stats!!

                val peakHoursData = dayFilter?.let {
                    computePeakHoursFromItems(itemsInDayBucket(state.items, it, stats.dailyBreakdown))
                } ?: stats.peakHours

                val dailyChart: @Composable () -> Unit = {
                    DailyBreakdownChart(
                        dailyData = stats.dailyBreakdown,
                        selectedIndex = dayFilter,
                        onBucketClick = { index -> dayFilter = if (dayFilter == index) null else index },
                        onClearSelection = { dayFilter = null }
                    )
                }
                val peakChart: @Composable () -> Unit = {
                    PeakHoursChart(
                        peakHours = peakHoursData,
                        selectedIndex = hourFilter,
                        onBucketClick = { index -> hourFilter = if (hourFilter == index) null else index },
                        onClearSelection = { hourFilter = null }
                    )
                }

                if (isTablet) {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SectionCard(modifier = Modifier.weight(1f), content = dailyChart)
                            SectionCard(modifier = Modifier.weight(1f), content = peakChart)
                        }
                    }
                } else {
                    item { SectionCard(content = dailyChart) }
                }

                val hasFilter = dayFilter != null || hourFilter != null
                val filteredTotal = if (hasFilter) timeFilteredItems.sumOf { it.runMinutes() } else stats.totalMinutes
                val filteredShows = if (hasFilter) timeFilteredItems.filter { it.type == TYPE_EPISODE }.sumOf { it.runMinutes() } else stats.showMinutes
                val filteredMovies = if (hasFilter) timeFilteredItems.filter { it.type == TYPE_MOVIE }.sumOf { it.runMinutes() } else stats.movieMinutes
                val showDelta = !hasFilter && stats.totalDelta != 0L && stats.totalDelta != stats.totalMinutes

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatCard(
                            label = stringResource(Res.string.screen_time_total),
                            value = formatMinutes(filteredTotal),
                            delta = if (showDelta) formatDelta(stats.totalDelta) else null,
                            compact = true,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        StatCard(
                            label = stringResource(Res.string.screen_time_shows),
                            value = formatMinutes(filteredShows),
                            compact = true,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        StatCard(
                            label = stringResource(Res.string.screen_time_movies),
                            value = formatMinutes(filteredMovies),
                            compact = true,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }

                if (!isTablet) {
                    item { SectionCard(content = peakChart) }
                }

                if (state.items.isEmpty()) {
                    item { EmptyWatched() }
                } else {
                    val listLabel = dayFilter?.let { dailyBucketAt(stats.dailyBreakdown, it)?.first }
                        ?: hourFilter?.let { peakLabels.getOrNull(it) }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (listLabel != null) stringResource(Res.string.screen_time_watched_in, listLabel) else stringResource(Res.string.screen_time_watched),
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${if (entries.size == 1) stringResource(Res.string.screen_time_title_one) else stringResource(Res.string.screen_time_titles, entries.size)} · ${formatMinutes(timeFilteredItems.sumOf { it.runMinutes() })}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                    items(entries, key = { it.key }) { entry ->
                        if (entry.episodes.size > 1) SeriesRow(entry, viewModel, onItemClick) else WatchedItemRow(entry.latest, viewModel, onItemClick)
                    }
                }

            } else if (state.error != null) {
                item {
                    Text(
                        text = state.error!!,
                        color = Color.White.copy(alpha = 0.6f),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(32.dp)) }
        }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScreenTimeChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FilterChip(
        modifier = modifier,
        selected = selected,
        onClick = onClick,
        label = { Text(label, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = AppColors.CyanLight.copy(alpha = 0.2f),
            selectedLabelColor = AppColors.CyanPale,
            containerColor = AppColors.Surface,
            labelColor = Color.White.copy(alpha = 0.7f)
        ),
        border = FilterChipDefaults.filterChipBorder(
            borderColor = Color.White.copy(alpha = 0.1f),
            selectedBorderColor = AppColors.CyanLight.copy(alpha = 0.5f),
            enabled = true,
            selected = selected
        )
    )
}

@Composable
private fun PeriodSelector(selected: ScreenTimePeriod, onSelect: (ScreenTimePeriod) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenTimePeriod.entries.forEach { period ->
            val label = when (period) {
                ScreenTimePeriod.WEEK -> stringResource(Res.string.screen_time_period_week)
                ScreenTimePeriod.MONTH -> stringResource(Res.string.screen_time_period_month)
                ScreenTimePeriod.YEAR -> stringResource(Res.string.screen_time_period_year)
            }
            ScreenTimeChip(label, selected == period, Modifier.weight(1f)) { onSelect(period) }
        }
    }
}

@Composable
private fun DateRangeSubtitle(
    period: ScreenTimePeriod,
    year: Int,
    monthOffset: Int = 0,
    weekOffset: Int = 0,
    onPrevious: () -> Unit = {},
    onNext: () -> Unit = {}
) {
    val today = currentLocalDate()
    val todayLabel = stringResource(Res.string.screen_time_today)
    val (rangeStart, rangeEnd) = resolveRange(period, today, year, monthOffset, weekOffset)

    val text = when (period) {
        ScreenTimePeriod.WEEK, ScreenTimePeriod.MONTH -> {
            val isCurrent = if (period == ScreenTimePeriod.WEEK) weekOffset == 0 else monthOffset == 0
            "${formatFullDate(rangeStart)}  –  ${if (isCurrent) todayLabel else formatFullDate(rangeEnd)}"
        }
        ScreenTimePeriod.YEAR -> if (year == today.year) "$year – $todayLabel" else year.toString()
    }
    val canGoNext = when (period) {
        ScreenTimePeriod.WEEK -> weekOffset < 0
        ScreenTimePeriod.MONTH -> monthOffset < 0
        ScreenTimePeriod.YEAR -> year < today.year
    }
    val canGoPrevious = when (period) {
        ScreenTimePeriod.WEEK -> {
            val currentWeekStart = weekStartOf(today)
            val monthFirstWeekStart = weekStartOf(LocalDate(today.year, today.month, 1))
            val minWeekOffset = -(monthFirstWeekStart.daysUntil(currentWeekStart) / 7)
            weekOffset > minWeekOffset
        }
        else -> true
    }

    Row(
        modifier = Modifier.fillMaxWidth().height(24.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.ChevronLeft, contentDescription = null, tint = if (canGoPrevious) Color.White else Color.White.copy(alpha = 0.3f), modifier = Modifier.size(18.dp).clickable(enabled = canGoPrevious) { onPrevious() })
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = if (canGoNext) Color.White else Color.White.copy(alpha = 0.3f), modifier = Modifier.size(18.dp).clickable(enabled = canGoNext) { onNext() })
    }
}

@Composable
private fun LoadingShimmer() {
    val shape = RoundedCornerShape(16.dp)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf(200, 140).forEach { h ->
            Box(Modifier.fillMaxWidth().height(h.dp).clip(shape)) { ShimmerEffect(Modifier.fillMaxSize()) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(2) { Box(Modifier.weight(1f).height(100.dp).clip(shape)) { ShimmerEffect(Modifier.fillMaxSize()) } }
        }
    }
}

@Composable
private fun WatchedItemRow(item: BaseItemDto, viewModel: ScreenTimeViewModel, onItemClick: (String) -> Unit) {
    val runtime = item.runMinutes()
    val watchedDate = remember(item.userData?.lastPlayedDate) {
        parseWatchedDate(item.userData?.lastPlayedDate)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AppColors.Surface)
            .clickable {
                val target = if (item.type == TYPE_EPISODE) item.seriesId ?: item.id else item.id
                target?.let(onItemClick)
            }
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WatchedPoster(item, viewModel)
        Column(modifier = Modifier.weight(1f)) {
            val title = if (item.type == TYPE_EPISODE) {
                listOfNotNull(item.seriesName, episodeLabel(item).ifEmpty { null }).joinToString(" · ").ifEmpty { item.name ?: "" }
            } else item.name ?: ""
            Text(title, style = MaterialTheme.typography.bodyMedium, color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.type == TYPE_EPISODE && !item.name.isNullOrBlank()) {
                Text(item.name!!, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (watchedDate != null) Text(watchedDate, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
        }
        if (runtime > 0) {
            Text(formatMinutes(runtime), style = MaterialTheme.typography.bodyMedium, color = AppColors.CyanPale, fontWeight = FontWeight.Bold)
        }
    }
}

private class WatchedEntry(val key: String, val episodes: List<BaseItemDto>, val latest: BaseItemDto)

private fun groupWatchedItems(items: List<BaseItemDto>): List<WatchedEntry> {
    val entries = mutableListOf<WatchedEntry>()
    val seriesAt = mutableMapOf<String, Int>()
    items.forEach { item ->
        val seriesKey = if (item.type == TYPE_EPISODE) item.seriesId ?: item.seriesName else null
        val id = item.id ?: item.hashCode().toString()
        if (seriesKey == null) {
            entries += WatchedEntry(id, listOf(item), item)
        } else {
            val at = seriesAt[seriesKey]
            if (at == null) {
                seriesAt[seriesKey] = entries.size
                entries += WatchedEntry("series-$seriesKey", listOf(item), item)
            } else {
                val old = entries[at]
                entries[at] = WatchedEntry(old.key, old.episodes + item, old.latest)
            }
        }
    }
    return entries
}

private fun episodeLabel(item: BaseItemDto) = buildString {
    item.parentIndexNumber?.let { append("S$it") }
    item.indexNumber?.let { append("E$it") }
}

@Composable
private fun WatchedPoster(item: BaseItemDto, viewModel: ScreenTimeViewModel) {
    var posterUrl by remember(item.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(item.id) {
        val itemId = item.id ?: return@LaunchedEffect
        posterUrl = viewModel.getItemImageUrl(itemId, item.seriesId, item.type)
    }
    AsyncImage(
        model = posterUrl,
        contentDescription = item.seriesName ?: item.name,
        contentScale = ContentScale.Crop,
        modifier = Modifier.size(width = 44.dp, height = 64.dp).clip(RoundedCornerShape(8.dp))
    )
}

@Composable
private fun SeriesRow(entry: WatchedEntry, viewModel: ScreenTimeViewModel, onItemClick: (String) -> Unit) {
    val latest = entry.latest
    var expanded by remember(entry.key) { mutableStateOf(false) }
    val watchedDate = remember(latest.userData?.lastPlayedDate) { parseWatchedDate(latest.userData?.lastPlayedDate) }
    val seasons = remember(entry.episodes) {
        entry.episodes.mapNotNull { it.parentIndexNumber }.distinct().sorted().joinToString(", ") { "S$it" }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AppColors.Surface)
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.clickable { (latest.seriesId ?: latest.id)?.let(onItemClick) },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WatchedPoster(latest, viewModel)
            Column(modifier = Modifier.weight(1f)) {
                Text(latest.seriesName ?: latest.name ?: "", style = MaterialTheme.typography.bodyMedium, color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(stringResource(Res.string.screen_time_episode_count, entry.episodes.size), seasons).filter { it.isNotEmpty() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.6f)
                )
                if (watchedDate != null) Text(watchedDate, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
            }
            Text(formatMinutes(entry.episodes.sumOf { it.runMinutes() }), style = MaterialTheme.typography.bodyMedium, color = AppColors.CyanPale, fontWeight = FontWeight.Bold)
            Icon(
                if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable { expanded = !expanded }.padding(6.dp).size(24.dp)
            )
        }
        if (expanded) {
            entry.episodes.forEach { ep ->
                val label = episodeLabel(ep)
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { (ep.seriesId ?: ep.id)?.let(onItemClick) }.padding(top = 10.dp, start = 56.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        listOf(label, ep.name.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · "),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(formatMinutes(ep.runMinutes()), style = MaterialTheme.typography.bodySmall, color = AppColors.CyanPale)
                }
            }
        }
    }
}

@Composable
private fun EmptyWatched() {
    SectionCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(36.dp))
            Text(stringResource(Res.string.screen_time_empty_title), style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
            Text(stringResource(Res.string.screen_time_empty_body), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center)
        }
    }
}

private val hourRanges = listOf(6..11, 12..17, 18..23, 0..5)

private fun parseWatchedDate(dateStr: String?): String? =
    parseScreenTimeDateTime(dateStr)?.let(::formatWatchedDateTime)

private fun parseItemDate(dateStr: String?) = parseScreenTimeDateTime(dateStr)?.date

private fun parseItemHour(dateStr: String?) = parseScreenTimeDateTime(dateStr)?.hour

private fun itemsInDayBucket(
    items: List<BaseItemDto>,
    bucketIndex: Int,
    dailyBreakdown: List<DailyWatchTime>
): List<BaseItemDto> {
    val epochDays = getDaysForBucket(bucketIndex, dailyBreakdown)
    return items.filter { item ->
        parseItemDate(item.screenTimeDateString())?.toEpochDays()?.toLong()?.let { it in epochDays } == true
    }
}

private fun getDaysForBucket(
    bucketIndex: Int,
    dailyBreakdown: List<DailyWatchTime>
): Set<Long> {
    if (dailyBreakdown.isEmpty()) return emptySet()
    fun dateOf(day: DailyWatchTime) = LocalDate.fromEpochDays(day.dateEpochDay.toInt())
    val grouped = when {
        dailyBreakdown.size <= 7 -> return dailyBreakdown.getOrNull(bucketIndex)?.let { setOf(it.dateEpochDay) } ?: emptySet()
        dailyBreakdown.size <= 31 ->
            dailyBreakdown.groupBy { weekOfMonth(dateOf(it)) }.entries.sortedBy { it.key }.map { it.value }
        else ->
            dailyBreakdown.groupBy { dateOf(it).month }.entries.sortedBy { it.key }.map { it.value }
    }
    return grouped.getOrNull(bucketIndex)?.map { it.dateEpochDay }?.toSet() ?: emptySet()
}

private val peakLabels = arrayOf("Morning", "Afternoon", "Evening", "Night")

private fun computePeakHoursFromItems(items: List<BaseItemDto>): List<PeakHourBucket> {
    val hours = items.mapNotNull { parseItemHour(it.screenTimeDateString()) }
    return hourRanges.mapIndexed { i, range -> PeakHourBucket(peakLabels[i], hours.count { it in range }) }
}
