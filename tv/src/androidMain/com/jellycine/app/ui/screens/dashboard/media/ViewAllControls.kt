package com.jellycine.app.ui.screens.dashboard.media

import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import com.jellycine.app.ui.screens.dashboard.TvNavInset
import com.jellycine.app.ui.screens.detail.focusLift
import com.jellycine.data.model.*
import com.jellycine.data.repository.*
import com.jellycine.shared.R
import com.jellycine.ui.screens.dashboard.media.*
import com.jellycine.util.image.rememberImageUrl
import kotlinx.coroutines.delay
import com.jellycine.ui.theme.AppColors

internal enum class ViewAllPanel { SORT, GENRES }

@StringRes
private fun SortOption.labelRes(): Int = when (sortBy to sortOrder) {
    "SortName" to "Ascending" -> R.string.view_all_sort_name_az
    "SortName" to "Descending" -> R.string.view_all_sort_name_za
    "ProductionYear" to "Descending" -> R.string.view_all_sort_year_newest
    "ProductionYear" to "Ascending" -> R.string.view_all_sort_year_oldest
    "CommunityRating" to "Descending" -> R.string.view_all_sort_rating_high
    "CommunityRating" to "Ascending" -> R.string.view_all_sort_rating_low
    else -> R.string.view_all_sort_recently_added
}

private val Letters = listOf('#') + ('A'..'Z')

@Composable
internal fun SpotlightHero(
    listItem: BaseItemDto?,
    position: String,
    mediaRepository: MediaRepository,
    loadLocalDetails: Boolean = false
) {
    var localItem by remember { mutableStateOf<BaseItemDto?>(null) }
    LaunchedEffect(listItem?.id, loadLocalDetails) {
        localItem = null
        val id = listItem?.id
        if (loadLocalDetails && id != null && !SeerrItemIds.isDetailId(id)) {
            delay(150)
            localItem = mediaRepository.getItemById(id).getOrNull()
        }
    }
    val item = localItem?.takeIf { it.id == listItem?.id } ?: listItem
    var backdropItemId by remember { mutableStateOf<String?>(null) }
    val targetBackdropItemId = item?.seriesId?.takeIf { it.isNotBlank() } ?: item?.id
    LaunchedEffect(targetBackdropItemId) {
        delay(50)
        backdropItemId = targetBackdropItemId
    }
    val backdropUrl = rememberImageUrl(
        itemId = backdropItemId,
        imageType = "Backdrop",
        width = 1280,
        quality = 90,
        enableImageEnhancers = false,
        mediaRepository = mediaRepository
    )
    val context = LocalContext.current
    var shownBackdropUrl by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(backdropUrl) {
        val url = backdropUrl ?: return@LaunchedEffect
        context.imageLoader.execute(ImageRequest.Builder(context).data(url).build())
        shownBackdropUrl = url
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(224.dp)
    ) {
        Crossfade(
            targetState = shownBackdropUrl,
            animationSpec = tween(150),
            label = "spotlight_backdrop"
        ) { url ->
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.12f to Color.Black,
                        0.6f to Color.Black.copy(alpha = 0.4f),
                        1f to Color.Black.copy(alpha = 0.15f)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.45f to Color.Transparent,
                        1f to Color.Black
                    )
                )
        )

        Text(
            text = position,
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 12.sp,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = TvNavInset + 16.dp, top = 16.dp)
        )

        if (item != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = TvNavInset + 16.dp, end = 48.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val isEpisode = item.type == "Episode"
                Text(
                    text = item.seriesName?.takeIf { isEpisode && it.isNotBlank() }
                        ?: item.name
                        ?: stringResource(R.string.search_result_unknown_title),
                    color = Color.White,
                    fontSize = 30.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 560.dp)
                )
                val details = listOfNotNull(
                    item.name?.takeIf { isEpisode },
                    item.productionYear?.toString(),
                    item.communityRating?.let { "★ %.1f".format(it) },
                    item.getFormattedRuntime().takeIf { item.runTimeTicks != null && item.type != "Series" },
                    item.genres?.firstOrNull()
                ).joinToString(" · ")
                Text(
                    text = details,
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.overview.orEmpty(),
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 470.dp)
                )
            }
        }
    }
}

@Composable
internal fun ViewAllToolbar(
    uiState: ViewAllUiState,
    onOpenSort: () -> Unit,
    onOpenGenres: () -> Unit,
    onWatchFilterSelected: (WatchFilter) -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sortLabelRes = SortOption(uiState.sortBy, uiState.sortOrder).labelRes()
    val allChipFocusRequester = remember { FocusRequester() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .focusGroup()
            .padding(start = TvNavInset + 16.dp, end = 48.dp, top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ToolbarChip(onClick = onOpenSort) { color ->
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Sort,
                contentDescription = stringResource(R.string.view_all_sort),
                tint = color,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            ChipText(stringResource(sortLabelRes), color)
        }
        ToolbarDivider()
        listOf(
            WatchFilter.ALL to R.string.view_all_filter_all,
            WatchFilter.UNWATCHED to R.string.unwatched,
            WatchFilter.FAVORITES to R.string.favorites
        ).forEach { (filter, labelRes) ->
            ToolbarChip(
                modifier = if (filter == WatchFilter.ALL) {
                    Modifier.focusRequester(allChipFocusRequester)
                } else {
                    Modifier
                },
                isSelected = uiState.watchFilter == filter,
                onClick = { onWatchFilterSelected(filter) }
            ) { color ->
                ChipText(stringResource(labelRes), color)
            }
        }
        ToolbarDivider()
        ToolbarChip(
            isSelected = uiState.selectedGenres.isNotEmpty(),
            onClick = onOpenGenres
        ) { color ->
            val genresLabel = stringResource(R.string.view_all_genres)
            ChipText(
                if (uiState.selectedGenres.isEmpty()) {
                    genresLabel
                } else {
                    "$genresLabel · ${uiState.selectedGenres.size}"
                },
                color
            )
        }
        if (uiState.watchFilter != WatchFilter.ALL || uiState.selectedGenres.isNotEmpty()) {
            ToolbarChip(
                onClick = {
                    allChipFocusRequester.requestFocus()
                    onClearFilters()
                }
            ) { color ->
                ChipText(stringResource(R.string.view_all_clear_filters), color)
            }
        }
    }
}

@Composable
internal fun ToolbarChip(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    content: @Composable RowScope.(Color) -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    val background = when {
        isSelected -> Color.White
        isFocused -> Color.White.copy(alpha = 0.3f)
        else -> Color.White.copy(alpha = 0.12f)
    }

    Row(
        modifier = modifier
            .height(30.dp)
            .then(focusLift(isFocused, scale = 1.08f))
            .onFocusChanged { state -> isFocused = state.isFocused }
            .clip(shape)
            .background(background)
            .border(2.dp, if (isFocused) Color.White else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        content(if (isSelected) Color.Black else Color.White)
    }
}

@Composable
internal fun ChipText(text: String, color: Color) {
    Text(text = text, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
}

@Composable
private fun ToolbarDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .width(1.dp)
            .height(18.dp)
            .background(Color.White.copy(alpha = 0.15f))
    )
}

@Composable
internal fun AlphabetRail(
    onLetterSelected: (Char) -> Unit,
    onMoveLeft: () -> Boolean,
    modifier: Modifier = Modifier
) {
    val firstLetterFocusRequester = remember { FocusRequester() }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.DirectionLeft) {
                    onMoveLeft()
                } else {
                    false
                }
            }
            .focusRestorer(firstLetterFocusRequester)
            .focusGroup()
            .padding(end = 12.dp, top = 12.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Letters.forEach { letter ->
            var isFocused by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .width(22.dp)
                    .focusProperties { right = FocusRequester.Cancel }
                    .then(
                        if (letter == Letters.first()) {
                            Modifier.focusRequester(firstLetterFocusRequester)
                        } else {
                            Modifier
                        }
                    )
                    .onFocusChanged { state -> isFocused = state.isFocused }
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (isFocused) Color.White else Color.Transparent)
                    .clickable { onLetterSelected(letter) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = letter.toString(),
                    color = if (isFocused) Color.Black else Color.White.copy(alpha = 0.55f),
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
internal fun ViewAllDrawer(
    panel: ViewAllPanel,
    uiState: ViewAllUiState,
    onSortSelected: (String, String) -> Unit,
    onGenreToggle: (String) -> Unit,
    onClearFilters: () -> Unit,
    onDismiss: () -> Unit
) {
    val availableGenres = uiState.availableGenres
    val initialFocusRequester = remember { FocusRequester() }
    val initialFocusIndex = remember(panel) {
        when (panel) {
            ViewAllPanel.SORT -> ViewAllSortOptions.indexOfFirst {
                it.sortBy == uiState.sortBy && it.sortOrder == uiState.sortOrder
            }
            ViewAllPanel.GENRES -> availableGenres.indexOfFirst { it in uiState.selectedGenres }
        }.coerceAtLeast(0)
    }
    fun initialFocus(index: Int): Modifier = if (index == initialFocusIndex) {
        Modifier.focusRequester(initialFocusRequester)
    } else {
        Modifier
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(300.dp)
                    .fillMaxHeight()
                    .background(AppColors.Surface)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(
                        if (panel == ViewAllPanel.SORT) R.string.view_all_sort else R.string.view_all_genres
                    ),
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 10.dp)
                )

                when (panel) {
                    ViewAllPanel.SORT -> ViewAllSortOptions.forEachIndexed { index, option ->
                        DrawerOption(
                            label = stringResource(option.labelRes()),
                            isSelected = option.sortBy == uiState.sortBy &&
                                option.sortOrder == uiState.sortOrder,
                            modifier = initialFocus(index),
                            onClick = { onSortSelected(option.sortBy, option.sortOrder) }
                        )
                    }

                    ViewAllPanel.GENRES -> if (availableGenres.isEmpty()) {
                        Text(
                            text = stringResource(R.string.view_all_no_genres),
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 14.sp
                        )
                    } else {
                        availableGenres.forEachIndexed { index, genre ->
                            DrawerOption(
                                label = genre,
                                isSelected = genre in uiState.selectedGenres,
                                modifier = initialFocus(index),
                                onClick = { onGenreToggle(genre) }
                            )
                        }
                        if (uiState.selectedGenres.isNotEmpty()) {
                            DrawerOption(
                                label = stringResource(R.string.view_all_clear_filters),
                                isSelected = false,
                                modifier = Modifier.padding(top = 10.dp),
                                onClick = {
                                    initialFocusRequester.requestFocus()
                                    onClearFilters()
                                }
                            )
                        }
                    }
                }
            }
        }

        if (panel == ViewAllPanel.SORT || availableGenres.isNotEmpty()) {
            LaunchedEffect(Unit) {
                initialFocusRequester.requestFocus()
            }
        }
    }
}

@Composable
internal fun DrawerOption(
    label: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape: Shape = RoundedCornerShape(7.dp)
    val color = if (isFocused) Color.Black else Color.White

    Row(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { state -> isFocused = state.isFocused }
            .clip(shape)
            .background(
                when {
                    isFocused -> Color.White
                    isSelected -> Color.White.copy(alpha = 0.12f)
                    else -> Color.Transparent
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = color, fontSize = 13.sp, modifier = Modifier.weight(1f))
        if (isSelected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
internal fun ViewAllMessage(
    title: String,
    message: String,
    actionLabel: String?,
    onAction: () -> Unit,
    requestFocus: Boolean = false,
    onFocusRequested: () -> Unit = {}
) {
    val actionFocusRequester = remember { FocusRequester() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
    ) {
        Text(text = title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        Text(text = message, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
        if (actionLabel != null) {
            ToolbarChip(
                onClick = onAction,
                modifier = Modifier.focusRequester(actionFocusRequester)
            ) { color ->
                ChipText(actionLabel, color)
            }
            if (requestFocus) {
                LaunchedEffect(Unit) {
                    actionFocusRequester.requestFocus()
                    onFocusRequested()
                }
            }
        }
    }
}

@Composable
internal fun Modifier.focusBorder(shape: Shape): Modifier {
    var isFocused by remember { mutableStateOf(false) }
    return onFocusChanged { state -> isFocused = state.isFocused }
        .border(
            width = 3.dp,
            color = if (isFocused) Color.White else Color.Transparent,
            shape = shape
        )
}