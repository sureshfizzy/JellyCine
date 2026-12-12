package com.jellycine.app.ui.screens.dashboard.memory

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jellycine.app.ui.screens.dashboard.*
import com.jellycine.app.ui.screens.detail.focusLift
import com.jellycine.data.model.*
import com.jellycine.data.repository.*
import com.jellycine.resources.*
import com.jellycine.ui.components.common.*
import com.jellycine.ui.components.screentime.*
import com.jellycine.ui.screens.dashboard.memory.*
import com.jellycine.ui.screens.screentime.*
import com.jellycine.ui.theme.AppColors
import com.jellycine.util.image.*
import org.jetbrains.compose.resources.stringResource

private const val PICK_COUNT = 5
private val CardShape = RoundedCornerShape(14.dp)
private val PosterShape = RoundedCornerShape(10.dp)
internal val PillShape = RoundedCornerShape(50)

@Composable
internal fun Modifier.focusSurface(
    shape: Shape,
    onClick: () -> Unit,
    scale: Float = 1.03f,
    idleBorder: Color = Color.Transparent,
    focusBorder: Color = Color.White
): Modifier {
    var focused by remember { mutableStateOf(false) }
    return this
        .then(focusLift(focused, scale))
        .onFocusChanged { focused = it.isFocused }
        .clip(shape)
        .border(2.dp, if (focused) focusBorder else idleBorder, shape)
        .clickable(interactionSource = null, indication = null, onClick = onClick)
}

@Composable
internal fun SkeletonBlock(modifier: Modifier, shape: Shape = PosterShape) {
    Box(modifier.clip(shape)) { ShimmerEffect(Modifier.fillMaxSize()) }
}

@Composable
internal fun Chip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        color = if (selected) Color.Black else Color.White,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = modifier
            .focusSurface(
                shape = PillShape,
                onClick = onClick,
                focusBorder = if (selected) AppColors.Accent else Color.White
            )
            .background(if (selected) Color.White else AppColors.CardSurface)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    )
}

@Composable
fun Memory(
    onItemClick: (BaseItemDto) -> Unit,
    onOpenScreenTime: (ScreenTimePeriod) -> Unit,
    onOpenGenre: (String, String, String, String) -> Unit
) {
    val context = LocalContext.current
    val mediaRepository = remember { MediaRepositoryProvider.getInstance(context) }
    val authRepository = remember { AuthRepositoryProvider.getInstance(context) }
    val viewModel: MemoryViewModel = viewModel { MemoryViewModel(mediaRepository, authRepository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val openItem: (BaseItemDto) -> Unit = { item ->
        onItemClick(item.seriesId?.let { item.copy(id = it) } ?: item)
    }

    var range by rememberSaveable { mutableStateOf(TasteRange.YEAR) }
    var picked by rememberSaveable(range) { mutableIntStateOf(0) }
    val summary = state.taste[range]
    val taste = summary?.takeIf { it.titleCount >= MIN_TASTE_TITLES }
    val picker = state.picker.takeIf { taste == null }
    LaunchedEffect(state.isLoading, taste == null, state.libraries) {
        if (!state.isLoading && taste == null) viewModel.loadPicker()
    }

    val genre = taste?.genres?.getOrNull(picked)?.first ?: picker?.genres?.getOrNull(picked)?.first
    val titles = when {
        taste != null -> taste.picks[genre].orEmpty()
        else -> picker?.genres?.getOrNull(picked)?.second.orEmpty()
    }
    val library = if (taste != null) tasteLibrary(state.libraries, titles) else picker?.library
    val seeAllFocus = remember { FocusRequester() }
    val seeAllTarget = rememberTvReturnTarget("memory:see_all")

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 40.dp, top = 18.dp, bottom = 12.dp)) {
            Text(
                stringResource(Res.string.dashboard_memory),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.padding(top = 14.dp).fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Column(Modifier.width(292.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ScreenTimeCard(state.screenTime, state.isLoading, onOpenScreenTime)
                    if (state.isLoading) SkeletonBlock(Modifier.weight(1f).fillMaxWidth(), CardShape)
                    else TasteCard(
                        summary = summary,
                        taste = taste,
                        picker = picker,
                        range = range,
                        picked = picked,
                        onRange = { range = it },
                        onPick = { picked = it },
                        modifier = Modifier.weight(1f)
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (state.isLoading) {
                        SkeletonBlock(Modifier.fillMaxWidth().height(220.dp), CardShape)
                        SkeletonBlock(Modifier.width(160.dp).height(18.dp), PillShape)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            repeat(PICK_COUNT) { SkeletonBlock(Modifier.weight(1f).aspectRatio(2f / 3f)) }
                        }
                    }
                    if (!state.isLoading && state.history.isEmpty()) {
                        Column {
                            Text(stringResource(Res.string.memory_empty_title), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(stringResource(Res.string.memory_empty_message), fontSize = 12.sp, color = AppColors.SecondaryText)
                        }
                    }
                    if (state.onThisDay.isNotEmpty()) {
                        OnThisDay(state.onThisDay, mediaRepository, openItem)
                    }
                    if (genre != null) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (taste != null) stringResource(Res.string.memory_taste_picks, genre)
                                else stringResource(Res.string.memory_taste_top_rated, genre),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            if (library != null) {
                                Chip(
                                    text = stringResource(Res.string.memory_taste_see_all, genre) + "  ›",
                                    selected = false,
                                    modifier = seeAllTarget.modifier.focusRequester(seeAllFocus),
                                    onClick = {
                                        seeAllTarget.markSelected()
                                        openTasteGenre(library, genre, if (taste != null) titles else emptyList(), onOpenGenre)
                                    }
                                )
                            }
                        }
                        val rowCount = if (state.onThisDay.isEmpty()) 2 else 1
                        titles.take(PICK_COUNT * rowCount).chunked(PICK_COUNT).forEachIndexed { row, rowTitles ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                rowTitles.forEach { item ->
                                    key(item.id) {
                                        PickCard(
                                            item = item,
                                            mediaRepository = mediaRepository,
                                            onClick = openItem,
                                            modifier = Modifier
                                                .weight(1f)
                                                .focusProperties { if (row == 0 && library != null) up = seeAllFocus }
                                        )
                                    }
                                }
                                repeat(PICK_COUNT - rowTitles.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreenTimeCard(summary: ScreenTimeUiState?, loading: Boolean, onOpen: (ScreenTimePeriod) -> Unit) {
    val returnTarget = rememberTvReturnTarget("memory:screen_time")
    Column(
        modifier = returnTarget.modifier
            .fillMaxWidth()
            .focusSurface(
                shape = CardShape,
                onClick = {
                    returnTarget.markSelected()
                    onOpen(summary?.period ?: ScreenTimePeriod.WEEK)
                },
                idleBorder = AppColors.Border
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        val stats = summary?.stats
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                listOfNotNull(
                    stringResource(Res.string.settings_screen_time),
                    summary?.let { stringResource(it.period.labels.title) }
                ).joinToString(" · "),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = AppColors.SecondaryText, modifier = Modifier.size(18.dp))
        }
        if (loading) {
            SkeletonBlock(Modifier.width(120.dp).height(28.dp), PillShape)
            SkeletonBlock(Modifier.fillMaxWidth(0.7f).height(18.dp), PillShape)
            SkeletonBlock(Modifier.fillMaxWidth().height(32.dp))
            return@Column
        }
        if (summary == null || stats == null) {
            Text(stringResource(Res.string.memory_no_watch_title), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(stringResource(Res.string.memory_no_watch_message), color = AppColors.SecondaryText, fontSize = 12.sp)
            return@Column
        }
        Text(formatMinutes(stats.totalMinutes), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 28.sp)
        DeltaPill(stats.totalDelta, summary.period)
        summary.period.labels.fallbackNote?.let {
            Text(stringResource(it), color = AppColors.SecondaryText, fontSize = 11.sp)
        }
        val values = minutesPerBar(summary.period, stats)
        val peak = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
        Row(
            modifier = Modifier.fillMaxWidth().height(32.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            values.forEach { value ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight((value.toFloat() / peak).coerceAtLeast(0.08f))
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (value == peak) AppColors.SkyLight else AppColors.CyanDark)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TasteCard(
    summary: TasteSummary?,
    taste: TasteSummary?,
    picker: TastePicker?,
    range: TasteRange,
    picked: Int,
    onRange: (TasteRange) -> Unit,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, AppColors.Border, CardShape)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            listOfNotNull(
                stringResource(Res.string.memory_taste),
                summary?.let { stringResource(Res.string.memory_taste_from, it.titleCount) }
            ).joinToString(" · "),
            fontSize = 12.sp,
            color = AppColors.SecondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            if (taste != null) stringResource(Res.string.memory_taste_fan, taste.genres.first().first)
            else stringResource(Res.string.memory_picker_title),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val detail = when {
            taste != null -> taste.busiestDayPart?.let { stringResource(it.sentence) }
            summary != null -> stringResource(Res.string.memory_picker_progress, summary.titleCount, MIN_TASTE_TITLES)
            else -> stringResource(Res.string.memory_picker_new, MIN_TASTE_TITLES)
        }
        if (detail != null) Text(detail, fontSize = 12.sp, color = AppColors.SecondaryText)

        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.CenterStart) {
            if (taste != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    GenreRing(taste.genres, picked)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        taste.genres.forEachIndexed { index, (name, share) ->
                            Chip("$name  ${(share * 100).toInt()}%", index == picked, { onPick(index) })
                        }
                    }
                }
            } else if (picker != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    picker.genres.forEachIndexed { index, (name, _) ->
                        Chip(name, index == picked, { onPick(index) })
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TasteRange.entries.forEach { entry ->
                Chip(stringResource(entry.label), entry == range, { onRange(entry) })
            }
        }
    }
}

@Composable
private fun GenreRing(genres: List<Pair<String, Float>>, picked: Int) {
    Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val width = 14.dp.toPx()
            val arcSize = Size(size.width - width, size.height - width)
            val topLeft = Offset(width / 2, width / 2)
            drawArc(AppColors.Border, 0f, 360f, false, topLeft, arcSize, style = Stroke(width))
            var start = -90f
            genres.forEachIndexed { index, (_, share) ->
                val sweep = share * 360f
                drawArc(GenreColors[index], start, (sweep - 2f).coerceAtLeast(1f), false, topLeft, arcSize, style = Stroke(width))
                start += sweep
            }
        }
        Text(
            genres.getOrNull(picked)?.first.orEmpty(),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}

@Composable
private fun OnThisDay(
    entries: List<PlayedEntry>,
    mediaRepository: MediaRepository,
    onItemClick: (BaseItemDto) -> Unit
) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val index = selected.coerceIn(0, entries.lastIndex)
    val entry = entries[index]
    val item = entry.item
    val backdrop = rememberImageUrl(
        itemId = item.artworkId, imageType = "Backdrop", width = 900, quality = 80,
        enableImageEnhancers = false, mediaRepository = mediaRepository
    )
    val returnTarget = rememberTvReturnTarget("memory:on_this_day")
    val bannerFocus = remember { FocusRequester() }
    val yearFocus = remember { FocusRequester() }
    val hasYears = entries.size > 1

    Box(Modifier.fillMaxWidth().height(220.dp)) {
        Box(
            returnTarget.modifier
                .focusRequester(bannerFocus)
                .focusProperties { if (hasYears) right = yearFocus }
                .fillMaxSize()
                .focusSurface(
                    shape = CardShape,
                    onClick = {
                        returnTarget.markSelected()
                        onItemClick(item)
                    },
                    scale = 1.015f,
                    idleBorder = AppColors.Border
                )
        ) {
            JellyfinPosterImage(imageUrl = backdrop, contentDescription = item.name, modifier = Modifier.fillMaxSize())
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0.25f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.95f))
                )
            )
            Column(Modifier.align(Alignment.BottomStart).padding(start = 18.dp, bottom = 14.dp, end = 150.dp)) {
                Text(
                    yearsAgoText(entry),
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AppColors.CyanPale
                )
                Text(
                    item.title, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                    color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    watchedOnText(entry),
                    fontSize = 12.sp, color = AppColors.SecondaryText
                )
            }
        }
        if (hasYears) {
            Row(
                modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                entries.forEachIndexed { position, other ->
                    Chip(
                        text = other.date.year.toString(),
                        selected = position == index,
                        onClick = { selected = position },
                        modifier = Modifier
                            .then(if (position == index) Modifier.focusRequester(yearFocus) else Modifier)
                            .focusProperties { if (position == 0) left = bannerFocus }
                    )
                }
            }
        }
    }
}

@Composable
private fun PickCard(
    item: BaseItemDto,
    mediaRepository: MediaRepository,
    onClick: (BaseItemDto) -> Unit,
    modifier: Modifier = Modifier
) {
    val url = rememberImageUrl(
        itemId = item.artworkId, width = 360, quality = 85,
        enableImageEnhancers = false, mediaRepository = mediaRepository
    )
    val returnTarget = rememberTvReturnTarget("memory:pick:${item.id}")
    Column(modifier) {
        Box(
            returnTarget.modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .focusSurface(
                    shape = PosterShape,
                    onClick = {
                        returnTarget.markSelected()
                        onClick(item)
                    },
                    scale = 1.07f
                )
                .background(AppColors.CardSurface)
        ) {
            JellyfinPosterImage(imageUrl = url, contentDescription = item.name, modifier = Modifier.fillMaxSize())
        }
        Text(
            item.title, fontSize = 11.sp, color = Color.White, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp)
        )
    }
}
