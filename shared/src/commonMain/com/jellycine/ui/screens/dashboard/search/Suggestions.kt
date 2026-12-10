package com.jellycine.ui.screens.dashboard.search

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.jellycine.resources.*
import org.jetbrains.compose.resources.stringResource
import com.jellycine.ui.components.common.*
import com.jellycine.util.image.logoImage
import com.jellycine.data.model.BaseItemDto
import coil3.compose.*
import coil3.request.*
import com.jellycine.util.platformBitmapConfig
import kotlin.math.*
import com.jellycine.data.repository.MediaRepository
import com.jellycine.ui.theme.AppColors
import com.jellycine.util.image.imageTagFor
import kotlinx.coroutines.launch

const val SuggestionBackdropWidth = 1280
val SuggestionCardMaxWidth = 184.dp
private const val CoverflowSpread = 5.3f
val SuggestionCardScales = floatArrayOf(1f, 0.88f, 0.76f, 0.64f)
private val SuggestionCardShades = floatArrayOf(0f, 0.28f, 0.5f, 0.5f)
private val TabletDetailsHeight = 172.dp
private val TabletDotsHeight = 40.dp
private val TabletSectionGap = 28.dp
private val PortraitTopReserve = 120.dp
private val CoverflowTopReserve = 84.dp
private val BottomReserve = 120.dp
private val PortraitCardHeight = 660.dp
private val CoverflowCardWidth = 220.dp

private class TabletLayout(
    val carouselTop: Dp,
    val carouselHeight: Dp,
    val cardWidth: Dp,
    val detailsTop: Dp,
    val dotsTop: Dp,
    val coverflow: Boolean
)

@Composable
private fun tabletLayout(): TabletLayout? {
    val width = containerWidthDp()
    val height = containerHeightDp()
    if (!isTabletScreen(width, height)) return null
    val coverflow = width > height
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() +
        if (coverflow) CoverflowTopReserve else PortraitTopReserve
    val bottom = BottomReserve + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val available = height - top - bottom
    val maxCarouselHeight = if (coverflow) CoverflowCardWidth * 1.5f + 6.dp else PortraitCardHeight
    val carouselHeight = minOf(
        maxCarouselHeight,
        available - TabletDetailsHeight - TabletDotsHeight - TabletSectionGap
    )
    val group = carouselHeight + TabletSectionGap + TabletDetailsHeight + TabletDotsHeight
    val carouselTop = top + ((available - group) / 2).coerceAtLeast(0.dp)
    val detailsTop = carouselTop + carouselHeight + TabletSectionGap
    return TabletLayout(
        carouselTop = carouselTop,
        carouselHeight = carouselHeight,
        cardWidth = if (coverflow) (carouselHeight - 6.dp) / 1.5f else carouselHeight * 0.67f,
        detailsTop = detailsTop,
        dotsTop = detailsTop + TabletDetailsHeight + 12.dp,
        coverflow = coverflow
    )
}

@Composable
internal fun suggestionsPagerTopPadding() =
    WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 60.dp + 40.dp + 20.dp

@Composable
internal fun suggestionsPagerBottomPadding() =
    160.dp + 40.dp + 40.dp + 12.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

@Composable
fun SuggestionsStoriesView(
    mediaRepository: MediaRepository,
    suggestions: List<BaseItemDto>,
    onItemClick: (BaseItemDto) -> Unit,
    background: @Composable (BaseItemDto) -> Unit = { item ->
        if (isTabletScreen(containerWidthDp(), containerHeightDp())) {
            SuggestionBackdrop(item = item, mediaRepository = mediaRepository)
        } else {
            SuggestionsBackground(item = item, mediaRepository = mediaRepository)
        }
    },
    carousel: @Composable (PagerState) -> Unit = { pagerState ->
        val layout = tabletLayout()
        if (layout?.coverflow == true) {
            SuggestionsCoverflow(
                pagerState = pagerState,
                suggestions = suggestions,
                mediaRepository = mediaRepository,
                modifier = Modifier
                    .padding(top = layout.carouselTop)
                    .fillMaxWidth()
                    .height(layout.carouselHeight),
                cardMaxWidth = layout.cardWidth,
                userScrollEnabled = true,
                onItemClick = onItemClick
            )
        } else {
            SuggestionsPager(
                pagerState = pagerState,
                suggestions = suggestions,
                mediaRepository = mediaRepository,
                onItemClick = onItemClick,
                layout = layout
            )
        }
    },
    detailsModifier: Modifier? = null,
    dotsBottomPadding: Dp = 118.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
) {
    if (suggestions.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(Res.string.suggestions_empty),
                color = Color.Gray,
                fontSize = 16.sp
            )
        }
        return
    }

    val itemCount = suggestions.size
    val initialPage = remember(itemCount) {
        if (itemCount <= 1) {
            0
        } else {
            val midpoint = Int.MAX_VALUE / 2
            midpoint - (midpoint % itemCount)
        }
    }
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { if (itemCount <= 1) 1 else Int.MAX_VALUE }
    )
    val currentItemIndex = ((pagerState.currentPage % itemCount) + itemCount) % itemCount
    val detailsBottomPadding = 160.dp + WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()
    val tablet = if (detailsModifier == null) tabletLayout() else null

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        val currentItem = suggestions[currentItemIndex]

        background(currentItem)

        carousel(pagerState)

        SuggestionCrossfade(
            target = currentItem,
            modifier = detailsModifier ?: tablet?.let {
                Modifier
                    .padding(top = it.detailsTop)
                    .fillMaxWidth()
                    .height(TabletDetailsHeight)
            } ?: Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = detailsBottomPadding)
                .padding(horizontal = 32.dp)
                .fillMaxWidth()
                .height(80.dp),
            label = "suggestion_details"
        ) { item ->
            SuggestionDetails(
                item = item,
                mediaRepository = mediaRepository,
                expanded = detailsModifier != null || tablet != null,
                tablet = tablet != null
            )
        }

        if (suggestions.size > 1) {
            val totalPages = itemCount
            val maxVisibleDots = 7
            val visibleCount = minOf(totalPages, maxVisibleDots)
            val centerSlot = visibleCount / 2

            val slotWidth = 10.dp
            val slotHeight = 6.dp
            val slotSpacing = 7.dp
            val step = slotWidth + slotSpacing
            val offsetFraction = pagerState.currentPageOffsetFraction.coerceIn(-1f, 1f)
            val trackOffset = step * (-offsetFraction)

            Box(
                modifier = Modifier
                    .align(if (tablet != null) Alignment.TopCenter else Alignment.BottomCenter)
                    .padding(
                        top = tablet?.dotsTop ?: 0.dp,
                        bottom = if (tablet != null) 0.dp else dotsBottomPadding
                    ),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.offset(x = trackOffset),
                    horizontalArrangement = Arrangement.spacedBy(slotSpacing)
                ) {
                    repeat(visibleCount) { slot ->
                        val relative = slot - centerSlot
                        val distanceFromCenter = kotlin.math.abs(relative + offsetFraction)
                        val dotWidth = when {
                            distanceFromCenter < 0.6f -> 10.dp
                            distanceFromCenter < 1.6f -> 8.dp
                            else -> 6.dp
                        }
                        val dotAlpha = when {
                            distanceFromCenter < 0.6f -> 0.40f
                            distanceFromCenter < 1.6f -> 0.32f
                            else -> 0.24f
                        }

                        Box(
                            modifier = Modifier
                                .width(slotWidth)
                                .height(slotHeight)
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .width(dotWidth)
                                    .height(slotHeight)
                                    .background(
                                        color = Color.White.copy(alpha = dotAlpha),
                                        shape = CircleShape
                                    )
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .width(16.dp)
                        .height(slotHeight)
                        .background(
                            color = AppColors.Red,
                            shape = CircleShape
                        )
                        .graphicsLayer { shadowElevation = 6.dp.toPx() }
                )
            }
        }
    }
}

@Composable
private fun SuggestionsBackground(item: BaseItemDto, mediaRepository: MediaRepository) {
    SuggestionImage(
        item = item,
        mediaRepository = mediaRepository,
        contentDescription = stringResource(Res.string.cd_backdrop),
        modifier = Modifier.fillMaxSize()
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.3f),
                        Color.Black.copy(alpha = 0.6f),
                        Color.Black.copy(alpha = 0.9f)
                    ),
                    radius = 1200f
                )
            )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.2f),
                        Color.Black.copy(alpha = 0.8f)
                    ),
                    startY = 0f,
                    endY = Float.POSITIVE_INFINITY
                )
            )
    )
}

@Composable
private fun SuggestionsPager(
    pagerState: PagerState,
    suggestions: List<BaseItemDto>,
    mediaRepository: MediaRepository,
    onItemClick: (BaseItemDto) -> Unit,
    layout: TabletLayout?
) {
    val itemCount = suggestions.size
    val currentItemIndex = pagerState.currentPage.mod(itemCount)
    val screenWidthDp = containerWidthDp()
    val horizontalContentPadding = layout?.let {
        ((screenWidthDp - it.cardWidth) / 2).coerceAtLeast(24.dp)
    } ?: 60.dp
    val pagerModifier = layout?.let {
        Modifier
            .fillMaxWidth()
            .padding(top = it.carouselTop)
            .height(it.carouselHeight)
    } ?: Modifier
        .fillMaxSize()
        .padding(top = suggestionsPagerTopPadding(), bottom = suggestionsPagerBottomPadding())

    HorizontalPager(
        state = pagerState,
        modifier = pagerModifier,
        contentPadding = PaddingValues(horizontal = horizontalContentPadding),
        pageSpacing = 16.dp,
        pageSize = layout?.let { PageSize.Fixed(it.cardWidth) } ?: PageSize.Fill
    ) { page ->
        val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
        val itemIndex = page.mod(itemCount)

        SuggestionsCard(
            item = suggestions[itemIndex],
            isActive = itemIndex == currentItemIndex,
            pageOffset = pageOffset,
            onItemClick = { onItemClick(suggestions[itemIndex]) },
            mediaRepository = mediaRepository,
            maxCardWidth = layout?.cardWidth ?: 280.dp
        )
    }
}

@Composable
private fun SuggestionsCard(
    item: BaseItemDto,
    isActive: Boolean,
    pageOffset: Float,
    onItemClick: () -> Unit,
    mediaRepository: MediaRepository,
    maxCardWidth: Dp
) {
    var isPressed by remember { mutableStateOf(false) }
    
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "pressScale"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val distance = kotlin.math.abs(pageOffset).coerceIn(0f, 1f)
                val rotation = pageOffset * 25f
                val translationX = pageOffset * 50f
                val scale = (1f - 0.15f * distance) * pressScale

                scaleX = scale
                scaleY = scale
                this.alpha = 1f - 0.4f * distance
                rotationY = rotation
                this.translationX = translationX
                cameraDistance = 12f * density
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        tryAwaitRelease()
                        isPressed = false
                    },
                    onTap = {
                        onItemClick()
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        val cardWidth = minOf(maxCardWidth, maxHeight * 0.67f)
        Card(
            modifier = Modifier
                .width(cardWidth)
                .aspectRatio(0.67f),
            colors = CardDefaults.cardColors(
                containerColor = Color.Black
            ),
            shape = RoundedCornerShape(20.dp),
            elevation = CardDefaults.cardElevation(
                defaultElevation = if (isActive) 12.dp else 6.dp
            )
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                SuggestionImage(
                    item = item,
                    mediaRepository = mediaRepository,
                    contentDescription = item.name,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(20.dp))
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.2f))
                )
            }
        }
    }
}

@Composable
fun SuggestionImage(
    item: BaseItemDto,
    mediaRepository: MediaRepository,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    imageType: String = "Primary",
    width: Int? = null
) {
    val context = LocalPlatformContext.current
    val directUrl = item.imageUrl?.takeIf { it.isNotBlank() }
    val imageUrl by produceState(directUrl, item.id, directUrl, imageType) {
        value = directUrl ?: item.id?.let { itemId ->
            mediaRepository.getImageUrlString(
                itemId = itemId,
                imageType = imageType,
                width = width,
                enableImageEnhancers = false
            )
        } ?: value
    }
    val url = imageUrl ?: return
    SuggestionCrossfade(
        target = url,
        modifier = modifier,
        label = "suggestion_backdrop"
    ) { backdropUrl ->
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(backdropUrl)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .networkCachePolicy(CachePolicy.ENABLED)
                .platformBitmapConfig(allowRgb565 = true)
                .build(),
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
private fun SuggestionDetails(
    item: BaseItemDto,
    mediaRepository: MediaRepository,
    expanded: Boolean,
    tablet: Boolean
) {
    val context = LocalPlatformContext.current
    val logoUrl by produceState<String?>(null, item.id) {
        value = (logoImage(item = item, mediaRepository = mediaRepository)
            ?: mediaRepository.getTmdbLogoUrl(item)).orEmpty()
    }
    val logoWidth = if (tablet) 300.dp else if (expanded) 240.dp else 180.dp
    val logoHeight = if (tablet) 60.dp else if (expanded) 44.dp else 40.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.height(logoHeight), contentAlignment = Alignment.Center) {
            if (expanded && logoUrl?.isBlank() == true) {
                Text(
                    text = item.name.orEmpty(),
                    color = Color.White,
                    fontSize = if (tablet) 34.sp else 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            logoUrl?.takeIf { it.isNotBlank() }?.let { url ->
                AsyncImage(
                    model = ImageRequest.Builder(context).data(url).crossfade(300).build(),
                    contentDescription = item.name,
                    modifier = Modifier.size(width = logoWidth, height = logoHeight),
                    contentScale = ContentScale.Fit
                )
            }
        }
        Spacer(Modifier.height(if (tablet) 14.dp else if (expanded) 4.dp else 20.dp))
        Box(modifier = Modifier.height(if (tablet) 24.dp else 20.dp), contentAlignment = Alignment.Center) {
            SuggestionMeta(item = item, showGenres = expanded, tablet = tablet)
        }
        if (expanded) {
            if (tablet) Spacer(Modifier.height(12.dp))
            Text(
                text = item.overview.orEmpty(),
                color = Color.White.copy(alpha = 0.68f),
                fontSize = if (tablet) 16.sp else 13.sp,
                lineHeight = if (tablet) 24.sp else 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = if (tablet) 720.dp else 560.dp)
            )
        }
    }
}

@Composable
private fun SuggestionMeta(item: BaseItemDto, showGenres: Boolean, tablet: Boolean) {
    val typeText = when (item.type) {
        "Movie" -> stringResource(Res.string.suggestions_type_movie)
        "Series" -> stringResource(Res.string.suggestions_type_tv_series)
        else -> item.type ?: stringResource(Res.string.suggestions_type_media)
    }
    val yearText = item.productionYear ?: item.premiereDate?.take(4)?.toIntOrNull()
    val displayText = buildAnnotatedString {
        var needsSep = false
        item.communityRating?.let { rating ->
            withStyle(SpanStyle(color = AppColors.Danger)) { append("★ ") }
            append((round(rating * 10f) / 10f).toString())
            needsSep = true
        }
        yearText?.let {
            if (needsSep) append("  •  ")
            append(it.toString())
            needsSep = true
        }
        if (typeText.isNotBlank()) {
            if (needsSep) append("  •  ")
            append(typeText)
        }
        if (showGenres) {
            item.genres?.take(3)?.takeIf { it.isNotEmpty() }?.let { append("  •  ${it.joinToString(", ")}") }
        }
    }
    Text(
        text = displayText,
        color = Color.White.copy(alpha = 0.85f),
        fontSize = if (tablet) 16.sp else 13.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center
    )
}

private const val SuggestionFadeMillis = 600

@Composable
private fun <T> SuggestionCrossfade(
    target: T,
    modifier: Modifier = Modifier,
    label: String,
    content: @Composable (T) -> Unit
) {
    Crossfade(
        targetState = target,
        modifier = modifier,
        animationSpec = tween(durationMillis = SuggestionFadeMillis),
        label = label
    ) { value ->
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            content(value)
        }
    }
}

fun BaseItemDto.hasBackdrop(): Boolean = imageTagFor(imageType = "Backdrop") != null

@Composable
fun SuggestionBackdrop(
    item: BaseItemDto,
    mediaRepository: MediaRepository
) {
    val hasBackdrop = item.hasBackdrop()

    SuggestionImage(
        item = item,
        mediaRepository = mediaRepository,
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
        imageType = if (hasBackdrop) "Backdrop" else "Primary",
        width = SuggestionBackdropWidth.takeIf { hasBackdrop }
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.8f),
                    0.3f to Color.Black.copy(alpha = 0.73f),
                    0.62f to Color.Black.copy(alpha = 0.8f),
                    0.94f to Color.Black
                )
            )
    )
}

fun suggestionCardWidth(containerWidth: Dp, maxCardWidth: Dp = SuggestionCardMaxWidth): Dp =
    minOf(maxCardWidth, (containerWidth - 112.dp) / 4.28f)

fun suggestionDistances(containerWidth: Dp, cardWidth: Dp): FloatArray {
    val spread = minOf(containerWidth, cardWidth * CoverflowSpread)
    val gap = (spread - 64.dp - cardWidth * 4.28f) / 4
    val near = cardWidth * 0.94f + gap
    val far = near + cardWidth * 0.82f + gap
    return floatArrayOf(0f, near.value, far.value, (far * 2 - near).value)
}

private fun interpolate(stops: FloatArray, distance: Float): Float {
    val lower = distance.toInt().coerceIn(0, stops.lastIndex - 1)
    val fraction = (distance - lower).coerceIn(0f, 1f)
    return stops[lower] + (stops[lower + 1] - stops[lower]) * fraction
}

@Composable
fun SuggestionsCoverflow(
    pagerState: PagerState,
    suggestions: List<BaseItemDto>,
    mediaRepository: MediaRepository,
    modifier: Modifier = Modifier,
    cardMaxWidth: Dp = SuggestionCardMaxWidth,
    isFocused: Boolean = false,
    userScrollEnabled: Boolean = false,
    onItemClick: ((BaseItemDto) -> Unit)? = null
) {
    val itemCount = suggestions.size
    val coroutineScope = rememberCoroutineScope()

    BoxWithConstraints(modifier = modifier) {
        val cardWidth = suggestionCardWidth(maxWidth, cardMaxWidth)
        val distances = suggestionDistances(maxWidth, cardWidth)
        val pageWidth = cardWidth + 6.dp

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = (maxWidth - pageWidth) / 2),
            pageSize = PageSize.Fixed(pageWidth),
            beyondViewportPageCount = 1,
            userScrollEnabled = userScrollEnabled
        ) { page ->
            fun pageOffset() = (page - pagerState.currentPage) - pagerState.currentPageOffsetFraction

            val isLifted = isFocused && page == pagerState.targetPage
            val lift = animateFloatAsState(
                targetValue = if (isLifted) 1.04f else 1f,
                animationSpec = tween(140),
                label = "suggestion_lift"
            )
            val item = suggestions[page.mod(itemCount)]
            CoverflowCard(
                item = item,
                width = cardWidth,
                isLifted = isLifted,
                shade = { interpolate(SuggestionCardShades, abs(pageOffset())) },
                mediaRepository = mediaRepository,
                modifier = Modifier
                    .graphicsLayer {
                        val offset = pageOffset()
                        val distance = abs(offset)
                        val scale = interpolate(SuggestionCardScales, distance) * lift.value
                        translationX = sign(offset) * interpolate(distances, distance).dp.toPx() -
                            offset * pageWidth.toPx()
                        scaleX = scale
                        scaleY = scale
                        alpha = (3f - distance).coerceIn(0f, 1f)
                    }
                    .then(
                        if (onItemClick == null) {
                            Modifier
                        } else {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (page == pagerState.currentPage) {
                                    onItemClick(item)
                                } else {
                                    coroutineScope.launch { pagerState.animateScrollToPage(page) }
                                }
                            }
                        }
                    )
            )
        }
    }
}

@Composable
private fun CoverflowCard(
    item: BaseItemDto,
    width: Dp,
    isLifted: Boolean,
    shade: () -> Float,
    mediaRepository: MediaRepository,
    modifier: Modifier = Modifier
) {
    val artShape = RoundedCornerShape(13.dp)

    Box(
        modifier = modifier
            .requiredSize(width + 6.dp, width * 1.5f + 6.dp)
            .border(
                width = 1.dp,
                color = if (isLifted) Color.White.copy(alpha = 0.4f) else Color.Transparent,
                shape = RoundedCornerShape(16.dp)
            )
            .padding(3.dp)
            .shadow(if (isLifted) 14.dp else 0.dp, artShape)
            .clip(artShape)
    ) {
        SuggestionImage(
            item = item,
            mediaRepository = mediaRepository,
            contentDescription = item.name,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = shade() }
                .background(Color.Black)
        )
    }
}

@Composable
fun SuggestionsCoverflowSkeleton(
    brush: Brush,
    modifier: Modifier = Modifier,
    cardMaxWidth: Dp = SuggestionCardMaxWidth
) {
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val cardWidth = suggestionCardWidth(maxWidth, cardMaxWidth)
        val distances = suggestionDistances(maxWidth, cardWidth)

        for (step in -2..2) {
            val width = cardWidth * SuggestionCardScales[abs(step)]
            Box(
                modifier = Modifier
                    .offset(x = (distances[abs(step)] * step.sign).dp)
                    .size(width, width * 1.5f)
                    .background(brush, RoundedCornerShape(13.dp))
            )
        }
    }
}

@Composable
internal fun TabletShimmer(brush: Brush) {
    val layout = tabletLayout() ?: return

    Box(Modifier.fillMaxSize().background(AppColors.SurfaceDim)) {
        if (layout.coverflow) {
            SuggestionsCoverflowSkeleton(
                brush = brush,
                modifier = Modifier
                    .padding(top = layout.carouselTop)
                    .fillMaxWidth()
                    .height(layout.carouselHeight),
                cardMaxWidth = layout.cardWidth
            )
        } else {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = layout.carouselTop)
                    .size(layout.cardWidth, layout.carouselHeight)
                    .background(brush, RoundedCornerShape(20.dp))
            )
        }

        SkeletonDetails(
            brush = brush,
            detailsTop = layout.detailsTop,
            bars = listOf(
                DpSize(240.dp, 32.dp) to 22.dp,
                DpSize(340.dp, 14.dp) to 87.dp,
                DpSize(560.dp, 14.dp) to 122.dp,
                DpSize(460.dp, 14.dp) to 146.dp
            ),
            dotsModifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = layout.dotsTop)
        )
    }
}

@Composable
fun BoxScope.SkeletonDetails(
    brush: Brush,
    detailsTop: Dp,
    bars: List<Pair<DpSize, Dp>>,
    dotsModifier: Modifier
) {
    bars.forEach { (size, offset) ->
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = detailsTop + offset)
                .size(size)
                .background(brush, RoundedCornerShape(6.dp))
        )
    }

    Row(modifier = dotsModifier, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        repeat(7) { dot ->
            Box(
                Modifier
                    .size(width = if (dot == 3) 16.dp else 6.dp, height = 6.dp)
                    .background(brush, RoundedCornerShape(3.dp))
            )
        }
    }
}
