package com.jellycine.ui.screens.dashboard.memory

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jellycine.data.model.*
import com.jellycine.data.repository.*
import com.jellycine.resources.*
import com.jellycine.ui.components.common.UserProfileAvatar
import com.jellycine.ui.components.screentime.*
import com.jellycine.ui.screens.dashboard.home.BrandHeader
import com.jellycine.ui.screens.screentime.*
import com.jellycine.util.formatRuntime
import com.jellycine.util.image.*
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.*

private val Surface = Color.White.copy(alpha = 0.05f)
private val Hairline = Color.White.copy(alpha = 0.08f)
private val Muted = Color.White.copy(alpha = 0.6f)
private val Positive = Color(0xFF7FE0A8)
private val Negative = Color(0xFFFF8A80)
private val GenreColors = listOf(Color(0xFFBEE8FF), AccentBlue, Color(0xFF22D3EE), Color(0xFF0E7490))
private val CardShape = RoundedCornerShape(12.dp)
private val Pill = RoundedCornerShape(50)

private val BaseItemDto.title: String get() = seriesName ?: name.orEmpty()

/** Episodes use their series artwork. */
private val BaseItemDto.artworkId: String? get() = seriesId ?: id

private class PeriodLabels(val title: StringResource, val comparedTo: StringResource, val fallbackNote: StringResource?)

private val ScreenTimePeriod.labels: PeriodLabels
    get() = when (this) {
        ScreenTimePeriod.WEEK ->
            PeriodLabels(Res.string.memory_period_week, Res.string.memory_vs_last_week, null)
        ScreenTimePeriod.MONTH ->
            PeriodLabels(Res.string.memory_period_month, Res.string.memory_vs_last_month, Res.string.memory_fallback_month)
        ScreenTimePeriod.YEAR ->
            PeriodLabels(Res.string.memory_period_year, Res.string.memory_vs_last_year, Res.string.memory_fallback_year)
    }

private val DayPart.sentence: StringResource
    get() = when (this) {
        DayPart.MORNING -> Res.string.memory_taste_mornings
        DayPart.AFTERNOON -> Res.string.memory_taste_afternoons
        DayPart.EVENING -> Res.string.memory_taste_evenings
        DayPart.NIGHT -> Res.string.memory_taste_nights
    }

/** The Memory tab: past watches on this day, a Screen Time summary, taste and rewatch picks. */
@Composable
fun MemoryScreen(
    mediaRepository: MediaRepository,
    authRepository: AuthRepository,
    modifier: Modifier = Modifier,
    onOpenScreenTime: (ScreenTimePeriod) -> Unit = {},
    onItemClick: (BaseItemDto) -> Unit = {}
) {
    val viewModel: MemoryViewModel = viewModel { MemoryViewModel(mediaRepository, authRepository) }
    val state by viewModel.state.collectAsState()

    LazyColumn(
        modifier = modifier.fillMaxSize().background(Color.Black),
        contentPadding = PaddingValues(bottom = 120.dp)
    ) {
        item(key = "header") {
            BrandHeader(
                serverName = state.serverName,
                modifier = Modifier.statusBarsPadding(),
                actions = {
                    UserProfileAvatar(
                        imageUrl = state.profileImageUrl,
                        serverTypeRaw = state.serverType,
                        imageHeaders = state.imageHeaders,
                        onClick = {},
                        modifier = Modifier.size(34.dp)
                    )
                }
            )
        }
        if (state.isLoading) return@LazyColumn

        if (state.history.isEmpty()) item(key = "empty") { EmptyMemory() }
        if (state.onThisDay.isNotEmpty()) {
            item(key = "on_this_day") { OnThisDay(state.onThisDay, mediaRepository, onItemClick) }
        }
        item(key = "screen_time") { ScreenTimeSummary(state.screenTime, onOpenScreenTime) }
        state.taste?.let { taste ->
            item(key = "taste") { Taste(taste, state.history.size, mediaRepository, onItemClick) }
        }
        if (state.rewatch.isNotEmpty()) {
            item(key = "rewatch") { Rewatch(state.rewatch, mediaRepository, onItemClick) }
        }
    }
}

@Composable
private fun Section(title: String, trailing: String? = null, content: @Composable () -> Unit) {
    Column(Modifier.padding(top = 24.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
            if (trailing != null) Text(trailing, fontSize = 12.sp, color = Muted)
        }
        content()
    }
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(CardShape)
            .background(Surface)
            .border(BorderStroke(1.dp, Hairline), CardShape)
            .then(modifier)
            .padding(14.dp),
        content = content
    )
}

@Composable
private fun PosterTile(
    item: BaseItemDto,
    mediaRepository: MediaRepository,
    modifier: Modifier,
    onClick: (BaseItemDto) -> Unit,
    caption: String? = null
) {
    val url = rememberImageUrl(
        itemId = item.artworkId, width = 360, quality = 85,
        enableImageEnhancers = false, mediaRepository = mediaRepository
    )
    Column(modifier.clickable { onClick(item) }) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(CardShape).background(Surface)) {
            JellyfinPosterImage(imageUrl = url, contentDescription = item.name, modifier = Modifier.fillMaxSize())
        }
        Text(
            item.title, fontSize = 11.sp, color = Color.White, maxLines = 2,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp)
        )
        if (caption != null) Text(caption, fontSize = 11.sp, color = Muted)
    }
}

@Composable
private fun EmptyMemory() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(stringResource(Res.string.memory_empty_title), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(stringResource(Res.string.memory_empty_message), fontSize = 13.sp, color = Muted)
    }
}

@Composable
private fun OnThisDay(
    entries: List<PlayedEntry>,
    mediaRepository: MediaRepository,
    onItemClick: (BaseItemDto) -> Unit
) {
    var selected by remember { mutableStateOf(0) }
    val entry = entries[selected.coerceIn(0, entries.lastIndex)]
    val item = entry.item
    val yearsAgo = currentLocalDate().year - entry.date.year
    val backdrop = rememberImageUrl(
        itemId = item.artworkId, imageType = "Backdrop", width = 900, quality = 80,
        enableImageEnhancers = false, mediaRepository = mediaRepository
    )

    Section(stringResource(Res.string.memory_on_this_day), stringResource(Res.string.memory_on_this_day_subtitle)) {
        Box(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .height(210.dp)
                .clip(CardShape)
                .border(BorderStroke(1.dp, Hairline), CardShape)
                .clickable { onItemClick(item) }
        ) {
            JellyfinPosterImage(imageUrl = backdrop, contentDescription = item.name, modifier = Modifier.fillMaxSize())
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f)), startY = 120f)
                )
            )
            Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                Text(
                    if (yearsAgo == 1) stringResource(Res.string.memory_year_ago_today)
                    else stringResource(Res.string.memory_years_ago_today, yearsAgo),
                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = AccentBlue
                )
                Text(
                    item.title, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${formatFullDate(entry.date)} · ${formatRuntime(item.runTimeTicks)}",
                    fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f)
                )
                if (entries.size > 1) {
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        entries.forEachIndexed { index, other ->
                            Text(
                                other.date.year.toString(), fontSize = 12.sp,
                                color = if (index == selected) Color.Black else Color.White,
                                modifier = Modifier
                                    .clip(Pill)
                                    .background(if (index == selected) Color.White else Color.White.copy(alpha = 0.12f))
                                    .clickable { selected = index }
                                    .padding(horizontal = 11.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreenTimeSummary(summary: ScreenTimeUiState?, onOpen: (ScreenTimePeriod) -> Unit) {
    val title = summary?.period?.labels?.title ?: Res.string.settings_screen_time
    Section(stringResource(title)) {
        Card(Modifier.clickable { onOpen(summary?.period ?: ScreenTimePeriod.WEEK) }) {
            val stats = summary?.stats
            if (summary == null || stats == null) {
                Text(stringResource(Res.string.memory_no_watch_title), color = Color.White, fontWeight = FontWeight.Bold)
                Text(stringResource(Res.string.memory_no_watch_message), color = Muted, fontSize = 13.sp)
                return@Card
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(formatMinutes(stats.totalMinutes), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                    DeltaPill(stats.totalDelta, summary.period)
                    Text(
                        if (summary.items.size == 1) stringResource(Res.string.memory_title_count_one)
                        else stringResource(Res.string.memory_titles_count, summary.items.size),
                        color = Muted, fontSize = 12.sp
                    )
                    summary.period.labels.fallbackNote?.let {
                        Text(stringResource(it), color = Muted, fontSize = 12.sp)
                    }
                }
                Sparkline(summary.period, stats)
                Text("›", color = Muted, fontSize = 22.sp)
            }
        }
    }
}

@Composable
private fun DeltaPill(deltaMinutes: Long, period: ScreenTimePeriod) {
    val comparedTo = stringResource(period.labels.comparedTo)
    val color = when {
        deltaMinutes > 0 -> Positive
        deltaMinutes < 0 -> Negative
        else -> Muted
    }
    val change = when {
        deltaMinutes > 0 -> "▲ ${formatMinutes(deltaMinutes)}"
        deltaMinutes < 0 -> "▼ ${formatMinutes(-deltaMinutes)}"
        else -> stringResource(Res.string.screen_time_no_change)
    }
    Text(
        "$change $comparedTo", color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(Pill).background(color.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
private fun Sparkline(period: ScreenTimePeriod, stats: ScreenTimeStats) {
    val values = stats.dailyBreakdown.groupBy { day ->
        val date = LocalDate.fromEpochDays(day.dateEpochDay.toInt())
        when (period) {
            ScreenTimePeriod.WEEK -> date.day
            ScreenTimePeriod.MONTH -> weekOfMonth(date)
            ScreenTimePeriod.YEAR -> date.month.ordinal
        }
    }.values.map { days -> days.sumOf { it.minutes } }
    val peak = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)

    Row(Modifier.height(36.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
        values.forEach { value ->
            Box(
                Modifier
                    .width(6.dp)
                    .fillMaxHeight((value.toFloat() / peak).coerceAtLeast(0.1f))
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (value == peak) AccentBlue else AccentBlue.copy(alpha = 0.4f))
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Taste(
    taste: TasteSummary,
    watchCount: Int,
    mediaRepository: MediaRepository,
    onItemClick: (BaseItemDto) -> Unit
) {
    val topGenre = taste.genres.first().first
    Section(stringResource(Res.string.memory_taste), stringResource(Res.string.memory_taste_from, watchCount)) {
        Card {
            Text(
                stringResource(Res.string.memory_taste_fan, topGenre),
                fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White
            )
            taste.busiestDayPart?.let { Text(stringResource(it.sentence), fontSize = 12.sp, color = Muted) }
            Row(
                Modifier.padding(top = 12.dp).fillMaxWidth().height(12.dp).clip(Pill).background(Hairline),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                taste.genres.forEachIndexed { index, (_, share) ->
                    Box(Modifier.weight(share.coerceAtLeast(0.02f)).fillMaxHeight().background(GenreColors[index]))
                }
                val rest = 1f - taste.genres.sumOf { it.second.toDouble() }.toFloat()
                if (rest > 0.01f) Spacer(Modifier.weight(rest))
            }
            FlowRow(
                modifier = Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                taste.genres.forEachIndexed { index, (name, share) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(GenreColors[index]))
                        Text("  $name ", fontSize = 12.5.sp, color = Muted)
                        Text("${(share * 100).toInt()}%", fontSize = 12.5.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Text(
                stringResource(Res.string.memory_shaped_by),
                fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                taste.shapedBy.forEach { PosterTile(it, mediaRepository, Modifier.weight(1f), onItemClick) }
                repeat(GenreColors.size - taste.shapedBy.size) { Spacer(Modifier.weight(1f)) }
            }
            taste.favoriteDecade?.let {
                Text(
                    stringResource(Res.string.memory_taste_decade, it), fontSize = 11.5.sp, color = Muted,
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .border(BorderStroke(1.dp, Hairline), Pill)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun Rewatch(
    entries: List<PlayedEntry>,
    mediaRepository: MediaRepository,
    onItemClick: (BaseItemDto) -> Unit
) {
    val thisYear = currentLocalDate().year
    Section(stringResource(Res.string.memory_rewatch), stringResource(Res.string.memory_rewatch_subtitle, REWATCH_MIN_YEARS)) {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(entries, key = { it.item.id.orEmpty() }) { entry ->
                PosterTile(
                    entry.item, mediaRepository, Modifier.width(112.dp), onItemClick,
                    caption = stringResource(Res.string.memory_last_seen_years, thisYear - entry.date.year)
                )
            }
        }
    }
}