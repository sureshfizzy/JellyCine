package com.jellycine.ui.screens.dashboard.memory

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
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
import com.jellycine.ui.components.common.*
import com.jellycine.ui.components.screentime.*
import com.jellycine.ui.screens.dashboard.home.*
import com.jellycine.ui.screens.screentime.*
import com.jellycine.util.formatRuntime
import com.jellycine.util.image.*
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.*
import com.jellycine.ui.theme.AppColors

const val MIN_TASTE_TITLES = 10
val GenreColors = listOf(AppColors.SkyLight, AppColors.CyanPale, AppColors.CyanLight, AppColors.CyanDark)
private val CardShape = RoundedCornerShape(12.dp)
private val Pill = RoundedCornerShape(50)

val BaseItemDto.title: String get() = seriesName ?: name.orEmpty()

/** Episodes use their series artwork. */
val BaseItemDto.artworkId: String? get() = seriesId ?: id

class PeriodLabels(val title: StringResource, val comparedTo: StringResource, val fallbackNote: StringResource?)

val ScreenTimePeriod.labels: PeriodLabels
    get() = when (this) {
        ScreenTimePeriod.WEEK ->
            PeriodLabels(Res.string.memory_period_week, Res.string.memory_vs_last_week, null)
        ScreenTimePeriod.MONTH ->
            PeriodLabels(Res.string.memory_period_month, Res.string.memory_vs_last_month, Res.string.memory_fallback_month)
        ScreenTimePeriod.YEAR ->
            PeriodLabels(Res.string.memory_period_year, Res.string.memory_vs_last_year, Res.string.memory_fallback_year)
    }

/** The Memory tab: past watches on this day, a Screen Time summary, and taste. */
@Composable
fun MemoryScreen(
    mediaRepository: MediaRepository,
    authRepository: AuthRepository,
    modifier: Modifier = Modifier,
    onOpenScreenTime: (ScreenTimePeriod) -> Unit = {},
    onProfileClick: () -> Unit = {},
    onOpenGenre: (String, String, String, String) -> Unit = { _, _, _, _ -> },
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
                    ProfileBadge(mediaRepository, authRepository, onProfileClick)
                }
            )
        }
        if (state.isLoading) {
            item(key = "skeleton") { MemorySkeleton() }
            return@LazyColumn
        }

        if (state.history.isEmpty()) item(key = "empty") { EmptyMemory() }
        if (state.onThisDay.isNotEmpty()) {
            item(key = "on_this_day") { OnThisDay(state.onThisDay, mediaRepository, onItemClick) }
        }
        item(key = "screen_time") { ScreenTimeSummary(state.screenTime, onOpenScreenTime) }
        item(key = "taste") {
            Taste(state.taste, state.libraries, state.picker, viewModel::loadPicker, mediaRepository, onOpenGenre, onItemClick)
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
            if (trailing != null) Text(trailing, fontSize = 12.sp, color = AppColors.TextBright)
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
            .background(AppColors.CardSurface)
            .border(BorderStroke(1.dp, AppColors.Border), CardShape)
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
    onClick: (BaseItemDto) -> Unit
) {
    val url = rememberImageUrl(
        itemId = item.artworkId, width = 360, quality = 85,
        enableImageEnhancers = false, mediaRepository = mediaRepository
    )
    Column(modifier.clickable { onClick(item) }) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(CardShape).background(AppColors.CardSurface)) {
            JellyfinPosterImage(imageUrl = url, contentDescription = item.name, modifier = Modifier.fillMaxSize())
        }
        Text(
            item.title, fontSize = 11.sp, color = Color.White, minLines = 2, maxLines = 2,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun SkeletonBlock(modifier: Modifier, shape: Shape = CardShape) {
    Box(modifier.clip(shape)) { ShimmerEffect(Modifier.fillMaxSize()) }
}

@Composable
private fun MemorySkeleton() {
    Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SkeletonBlock(Modifier.padding(horizontal = 16.dp).width(140.dp).height(20.dp), Pill)
        SkeletonBlock(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(96.dp))
    }
    Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SkeletonBlock(Modifier.padding(horizontal = 16.dp).width(100.dp).height(20.dp), Pill)
        Card {
            SkeletonBlock(Modifier.fillMaxWidth(0.5f).height(20.dp), Pill)
            SkeletonBlock(Modifier.padding(top = 12.dp).fillMaxWidth().height(12.dp), Pill)
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(3) { SkeletonBlock(Modifier.weight(1f).aspectRatio(2f / 3f)) }
            }
        }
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
        Text(stringResource(Res.string.memory_empty_message), fontSize = 13.sp, color = AppColors.TextBright)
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
                .border(BorderStroke(1.dp, AppColors.Border), CardShape)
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
                    yearsAgoText(entry),
                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = AppColors.CyanPale
                )
                Text(
                    item.title, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    watchedOnText(entry),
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
                Text(stringResource(Res.string.memory_no_watch_message), color = AppColors.TextBright, fontSize = 13.sp)
                return@Card
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(formatMinutes(stats.totalMinutes), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                    DeltaPill(stats.totalDelta, summary.period)
                    Text(
                        if (summary.items.size == 1) stringResource(Res.string.memory_title_count_one)
                        else stringResource(Res.string.memory_titles_count, summary.items.size),
                        color = AppColors.TextBright, fontSize = 12.sp
                    )
                    summary.period.labels.fallbackNote?.let {
                        Text(stringResource(it), color = AppColors.TextBright, fontSize = 12.sp)
                    }
                }
                Sparkline(summary.period, stats)
                Text("›", color = AppColors.TextBright, fontSize = 22.sp)
            }
        }
    }
}

@Composable
fun DeltaPill(deltaMinutes: Long, period: ScreenTimePeriod) {
    val comparedTo = stringResource(period.labels.comparedTo)
    val color = when {
        deltaMinutes > 0 -> AppColors.Mint
        deltaMinutes < 0 -> AppColors.Danger
        else -> AppColors.TextBright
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
    val values = minutesPerBar(period, stats)
    val peak = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)

    Row(Modifier.height(36.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
        values.forEach { value ->
            Box(
                Modifier
                    .width(6.dp)
                    .fillMaxHeight((value.toFloat() / peak).coerceAtLeast(0.1f))
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (value == peak) AppColors.CyanPale else AppColors.CyanPale.copy(alpha = 0.4f))
            )
        }
    }
}

fun minutesPerBar(period: ScreenTimePeriod, stats: ScreenTimeStats): List<Long> =
    stats.dailyBreakdown.groupBy { day ->
        val date = LocalDate.fromEpochDays(day.dateEpochDay.toInt())
        when (period) {
            ScreenTimePeriod.WEEK -> date.day
            ScreenTimePeriod.MONTH -> weekOfMonth(date)
            ScreenTimePeriod.YEAR -> date.month.ordinal
        }
    }.values.map { days -> days.sumOf { it.minutes } }

@Composable
fun yearsAgoText(entry: PlayedEntry): String {
    val yearsAgo = currentLocalDate().year - entry.date.year
    return if (yearsAgo == 1) stringResource(Res.string.memory_year_ago_today)
    else stringResource(Res.string.memory_years_ago_today, yearsAgo)
}

fun watchedOnText(entry: PlayedEntry): String =
    "${formatFullDate(entry.date)} · ${formatRuntime(entry.item.runTimeTicks)}"

fun openTasteGenre(
    library: BaseItemDto,
    genre: String,
    watched: List<BaseItemDto>,
    onOpenGenre: (String, String, String, String) -> Unit
) {
    SmartRowRegistry.putWatched(genre, watched)
    onOpenGenre(viewAllContentType(library.collectionType), libraryViewAllParentId(library).orEmpty(), library.name.orEmpty(), genre)
}

fun tasteLibrary(libraries: List<BaseItemDto>, picks: List<BaseItemDto>): BaseItemDto? =
    libraries.firstOrNull {
        it.collectionType == if (picks.firstOrNull()?.type == "Movie") "movies" else "tvshows"
    }

val DayPart.sentence: StringResource
    get() = when (this) {
        DayPart.MORNING -> Res.string.memory_taste_mornings
        DayPart.AFTERNOON -> Res.string.memory_taste_afternoons
        DayPart.EVENING -> Res.string.memory_taste_evenings
        DayPart.NIGHT -> Res.string.memory_taste_nights
    }

val TasteRange.label: StringResource
    get() = when (this) {
        TasteRange.MONTH -> Res.string.memory_taste_range_month
        TasteRange.YEAR -> Res.string.memory_taste_range_year
        TasteRange.ALL -> Res.string.memory_taste_range_all
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Taste(
    summaries: Map<TasteRange, TasteSummary?>,
    libraries: List<BaseItemDto>,
    picker: TastePicker?,
    onNeedPicker: () -> Unit,
    mediaRepository: MediaRepository,
    onOpenGenre: (String, String, String, String) -> Unit,
    onItemClick: (BaseItemDto) -> Unit
) {
    var range by rememberSaveable { mutableStateOf(TasteRange.YEAR) }
    var rangeOpen by remember { mutableStateOf(false) }
    var picked by remember(range) { mutableStateOf(0) }
    val summary = summaries[range]
    val taste = summary?.takeIf { it.titleCount >= MIN_TASTE_TITLES }
    val selected = taste?.genres?.getOrNull(picked)?.first
    LaunchedEffect(taste == null, libraries) { if (taste == null) onNeedPicker() }
    Section(
        stringResource(Res.string.memory_taste),
        summary?.let { stringResource(Res.string.memory_taste_from, it.titleCount) }
    ) {
        Card {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    if (taste != null) {
                        Text(
                            stringResource(Res.string.memory_taste_fan, taste.genres.first().first),
                            fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White
                        )
                        taste.busiestDayPart?.let { Text(stringResource(it.sentence), fontSize = 12.sp, color = AppColors.TextBright) }
                    } else {
                        Text(
                            stringResource(Res.string.memory_picker_title),
                            fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White
                        )
                        Text(
                            if (summary != null) {
                                stringResource(Res.string.memory_picker_progress, summary.titleCount, MIN_TASTE_TITLES)
                            } else {
                                stringResource(Res.string.memory_picker_new, MIN_TASTE_TITLES)
                            },
                            fontSize = 12.sp, color = AppColors.TextBright
                        )
                    }
                }
                RangeSwitch(range, rangeOpen, { rangeOpen = true }) {
                    range = it
                    rangeOpen = false
                }
            }
            if (taste != null && selected != null) {
                Row(
                    Modifier.padding(top = 12.dp).fillMaxWidth().height(12.dp).clip(Pill).background(AppColors.Border),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    taste.genres.forEachIndexed { index, (_, share) ->
                        Box(Modifier.weight(share.coerceAtLeast(0.02f)).fillMaxHeight().background(GenreColors[index]))
                    }
                    val rest = 1f - taste.genres.sumOf { it.second.toDouble() }.toFloat()
                    if (rest > 0.01f) Spacer(Modifier.weight(rest))
                }
                GenreChip(taste.genres, picked) { picked = it }
                val picks = taste.picks[selected].orEmpty()
                val library = tasteLibrary(libraries, picks)
                val openGenre = library?.let { { openTasteGenre(it, selected, picks, onOpenGenre) } }
                PickedTitles(stringResource(Res.string.memory_taste_picks, selected), selected, picks, openGenre, mediaRepository, onItemClick)
            } else if (picker != null) {
                GenreChip(picker.genres.map { it.first to null }, picked) { picked = it }
                picker.genres.getOrNull(picked)?.let { (name, titles) ->
                    val library = picker.library
                    PickedTitles(
                        stringResource(Res.string.memory_taste_top_rated, name), name, titles,
                        { openTasteGenre(library, name, emptyList(), onOpenGenre) },
                        mediaRepository, onItemClick
                    )
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.PickedTitles(
    label: String,
    genre: String,
    titles: List<BaseItemDto>,
    openGenre: (() -> Unit)?,
    mediaRepository: MediaRepository,
    onItemClick: (BaseItemDto) -> Unit
) {
    Row(
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp).fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp, color = AppColors.TextBright, modifier = Modifier.weight(1f))
        if (openGenre != null && titles.size > GenreColors.size) {
            Icon(
                Icons.Rounded.ChevronRight, contentDescription = stringResource(Res.string.memory_taste_see_all, genre),
                tint = Color.White,
                modifier = Modifier.size(22.dp).clip(CircleShape).clickable(onClick = openGenre)
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        titles.take(GenreColors.size).forEach { PosterTile(it, mediaRepository, Modifier.weight(1f), onItemClick) }
        repeat(GenreColors.size - titles.size) { Spacer(Modifier.weight(1f)) }
    }
    if (openGenre != null) Row(
        modifier = Modifier
            .padding(top = 14.dp)
            .fillMaxWidth()
            .clip(CardShape)
            .background(AppColors.Border)
            .clickable(onClick = openGenre)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            stringResource(Res.string.memory_taste_see_all, genre),
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White
        )
        Text("\u203A", fontSize = 13.sp, color = Color.White)
    }
}

@Composable
private fun RangeSwitch(
    range: TasteRange,
    open: Boolean,
    onOpen: () -> Unit,
    onSelect: (TasteRange) -> Unit
) {
    Row(
        modifier = Modifier.clip(Pill).border(BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)), Pill)
    ) {
        if (open) {
            TasteRange.entries.forEach { entry ->
                Text(
                    stringResource(entry.label),
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = if (entry == range) Color.Black else AppColors.TextBright,
                    modifier = Modifier
                        .background(if (entry == range) Color.White else Color.Transparent)
                        .clickable { onSelect(entry) }
                        .padding(horizontal = 11.dp, vertical = 5.dp)
                )
            }
        } else {
            Text(
                stringResource(range.label) + " \u2304",
                fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                modifier = Modifier.clickable(onClick = onOpen).padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun GenreChip(genres: List<Pair<String, Float?>>, picked: Int, onPick: (Int) -> Unit) {
    FlowRow(
        modifier = Modifier.padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        genres.forEachIndexed { index, (name, share) ->
            val selected = index == picked
            val borderColor = if (selected) Color.White.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.13f)
            Row(
                modifier = Modifier
                    .clip(Pill)
                    .background(if (selected) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                    .border(BorderStroke(1.dp, borderColor), Pill)
                    .clickable { onPick(index) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (share != null) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(GenreColors[index]))
                    Text("  $name ", fontSize = 12.5.sp, color = AppColors.TextBright, maxLines = 1)
                    Text("${(share * 100).toInt()}%", fontSize = 12.5.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                } else {
                    Text(name, fontSize = 12.5.sp, color = AppColors.TextBright, maxLines = 1)
                }
            }
        }
    }
}
