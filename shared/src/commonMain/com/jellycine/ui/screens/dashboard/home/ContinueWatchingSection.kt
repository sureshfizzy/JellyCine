package com.jellycine.ui.screens.dashboard.home

import androidx.compose.foundation.*
import androidx.compose.ui.focus.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import coil3.request.*
import com.jellycine.data.model.BaseItemDto
import com.jellycine.data.repository.MediaRepository
import com.jellycine.resources.*
import com.jellycine.ui.components.common.*
import com.jellycine.util.formatRuntime
import org.jetbrains.compose.resources.*

@Composable
fun ContinueWatchingSection(
    titleRes: StringResource = Res.string.dashboard_continue_watching,
    errorMessageRes: StringResource = Res.string.dashboard_failed_continue_watching,
    items: List<BaseItemDto>,
    isLoading: Boolean,
    error: String?,
    mediaRepository: MediaRepository,
    imageHeaders: Map<String, String> = emptyMap(),
    initialFocusRequester: FocusRequester? = null,
    returnFocusRequester: FocusRequester? = null,
    onReturnTargetChanged: ((FocusRequester) -> Unit)? = null,
    restoreScrollPosition: Boolean = false,
    itemModifier: @Composable (BaseItemDto) -> Modifier = { Modifier },
    onItemClick: (BaseItemDto) -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black) // AMOLED black background
    ) {
        Text(
            text = stringResource(titleRes),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )

        when {
            isLoading -> Unit

            items.isNotEmpty() -> {
                val lazyRowState = rememberLazyListState()
                val flingBehavior = ScrollOptimization.rememberUltraSmoothFlingBehavior()
                val firstItemId = items.firstOrNull()?.id
                fun initialCount(): Int {
                    val restoredIndex = if (restoreScrollPosition) {
                        Snapshot.withoutReadObservation { lazyRowState.firstVisibleItemIndex }
                    } else 0
                    return items.size.coerceAtMost(restoredIndex + if (restoredIndex > 0) 8 else 4)
                }

                var renderedCount by remember(items) {
                    mutableIntStateOf(initialCount())
                }

                LaunchedEffect(items) {
                    renderedCount = initialCount()
                }

                var rowContent by rememberSaveable { mutableStateOf<String?>(null) }
                LaunchedEffect(firstItemId, items.size) {
                    val content = "$firstItemId:${items.size}"
                    val keepPosition = restoreScrollPosition &&
                        (rowContent == null || rowContent == content)
                    val hasScrolled = lazyRowState.firstVisibleItemIndex > 0 ||
                        lazyRowState.firstVisibleItemScrollOffset > 0
                    if (hasScrolled && !keepPosition) {
                        lazyRowState.scrollToItem(0)
                    }
                    rowContent = content
                }

                LaunchedEffect(lazyRowState, items) {
                    snapshotFlow {
                        lazyRowState.firstVisibleItemIndex + lazyRowState.layoutInfo.visibleItemsInfo.size
                    }.collect { visibleEnd ->
                        if (visibleEnd >= renderedCount - 2 && renderedCount < items.size) {
                            renderedCount = (renderedCount + 4).coerceAtMost(items.size)
                        }
                    }
                }

                val rowEntryFocusRequester = remember { FocusRequester() }
                LazyRow(
                    state = lazyRowState,
                    horizontalArrangement = Arrangement.spacedBy(ScrollOptimization.listItemSpacing),
                    contentPadding = ScrollOptimization.optimizedContentPadding,
                    flingBehavior = flingBehavior,
                    modifier = ScrollOptimization.getScrollContainerModifier()
                        .focusRestorer(rowEntryFocusRequester)
                        .focusGroup()
                ) {
                    items(
                        count = renderedCount.coerceAtMost(items.size),
                        key = { index -> "${items.getOrNull(index)?.id ?: "item"}_$index" }
                    ) { index ->
                        val item = items.getOrNull(index)
                        if (item != null) {
                            val cardFocusRequester = remember(item.id, index) { FocusRequester() }
                            val stableOnClick = remember(item.id) { { onItemClick(item) } }

                            Box {
                                ContinueWatchingCard(
                                    item = item,
                                    mediaRepository = mediaRepository,
                                    imageHeaders = imageHeaders,
                                    cardModifier = itemModifier(item).then(
                                        entryCardModifier(
                                            cardFocusRequester = cardFocusRequester,
                                            initialFocusRequester = initialFocusRequester.takeIf { index == 0 },
                                            returnFocusRequester = returnFocusRequester.takeIf { index == 0 },
                                            rowEntryFocusRequester = rowEntryFocusRequester.takeIf { index == 0 },
                                            onReturnTargetChanged = onReturnTargetChanged
                                        )
                                    ),
                                    onClick = stableOnClick
                                )
                            }
                        }
                    }
                }
            }

            error != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "!",
                            fontSize = 24.sp,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(errorMessageRes),
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = error,
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 12.sp
                        )

                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContinueWatchingCard(
    item: BaseItemDto,
    mediaRepository: MediaRepository,
    imageHeaders: Map<String, String> = emptyMap(),
    cardModifier: Modifier = Modifier,
    withinSeries: Boolean = false,
    showPlayRing: Boolean = false,
    onClick: () -> Unit = {}
) {
    val focus = LocalCardFocusStyle.current.card(RoundedCornerShape(12.dp))
    val stableItem = remember(item.id, item.userData) { StableBaseItem.from(item) }
    val unknownTitle = stringResource(Res.string.search_result_unknown_title)
    val unknownEpisode = stringResource(Res.string.search_result_unknown_episode)

    val itemName = remember(
        item.type,
        item.seriesName,
        item.seasonName,
        item.episodeTitle,
        item.parentIndexNumber,
        item.indexNumber,
        stableItem.name
    ) {
        if (withinSeries) {
            item.episodeDisplaySubtitle(unknownEpisode)
        } else {
            item.preferredDisplayTitle(
                unknownTitle = unknownTitle,
                unknownEpisode = unknownEpisode
            )
        }
    }
    val metadataText = remember(
        item.type,
        item.productionYear,
        item.parentIndexNumber,
        item.indexNumber,
        item.episodeTitle,
        item.name,
        item.seriesName,
        item.seasonName
    ) {
        if (withinSeries) return@remember formatRuntime(item.runTimeTicks)
        when (item.type) {
            "Movie" -> {
                item.productionYear?.toString().orEmpty()
            }
            "Episode" -> {
                item.episodeDisplaySubtitle()
            }
            "Series" -> {
                val year = item.productionYear ?: item.premiereDate?.take(4)?.toIntOrNull()
                year?.toString().orEmpty()
            }
            else -> ""
        }
    }
    val remainingText = item.remainingRuntimeText()

    Column(
        modifier = focus.container
            .width(200.dp)
            .height(180.dp)
    ) {
        Card(
            modifier = cardModifier
                .then(focus.art)
                .width(200.dp)
                .height(120.dp),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.Transparent
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            onClick = onClick
        ) {
            Box(
                modifier = Modifier.fillMaxSize()
            ) {
                ImageLoader(
                    itemId = stableItem.id,
                    seriesId = stableItem.seriesId,
                    imageType = if (withinSeries) "Primary" else "Thumb",
                    fallbackImageType = if (withinSeries) "Thumb" else "Backdrop",
                    extraFallbackImageTypes = listOf(if (withinSeries) "Backdrop" else "Primary"),
                    preferSeriesIdForThumbBackdrop = true,
                    preferSeriesIdForEpisodePrimary = !withinSeries,
                    allowRgb565 = false,
                    contentDescription = stableItem.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    cornerRadius = 12,
                    crossfadeMillis = 0,
                    mediaRepository = mediaRepository,
                    imageHeaders = imageHeaders,
                    imageMetadata = item,
                    itemType = stableItem.type, // Pass item type for proper episode handling
                    hasImageEnhancers = false,
                    imageTag = null
                )

                remainingText?.let { text ->
                    PosterTextBadge(
                        text = text,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(
                                top = if (stableItem.isWatched) 4.5.dp else 8.dp,
                                end = if (stableItem.isWatched) 28.dp else 4.dp
                            )
                    )
                }

                if (stableItem.isWatched) {
                    WatchedIndicatorBadge(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                    )
                }

                val progress = stableItem.userData?.playedPercentage?.let { percentage ->
                    (percentage.toFloat() / 100f).coerceIn(0f, 1f)
                }
                if (showPlayRing) {
                    ResumeRing(
                        progress = progress ?: 0f,
                        tint = Color.White,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                            .padding(2.dp)
                            .size(40.dp)
                    )
                } else if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .align(Alignment.BottomCenter),
                        color = Color.Red,
                        trackColor = Color.White.copy(alpha = 0.3f)
                    )
                }

            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp) // Fixed height for title area
                .padding(top = 8.dp, start = 4.dp, end = 4.dp),
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = itemName,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(4.dp))

            if (metadataText.isNotBlank()) {
                Text(
                    text = metadataText,
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
