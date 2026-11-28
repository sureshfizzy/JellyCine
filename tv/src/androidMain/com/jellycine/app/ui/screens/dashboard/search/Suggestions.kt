package com.jellycine.app.ui.screens.dashboard.search

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import coil3.imageLoader
import coil3.request.ImageRequest
import com.jellycine.app.ui.screens.dashboard.TvNavInset
import com.jellycine.data.model.BaseItemDto
import com.jellycine.data.repository.MediaRepository
import com.jellycine.ui.screens.dashboard.search.*
import com.jellycine.util.image.imageTagFor
import kotlinx.coroutines.launch
import kotlin.math.*

private val CarouselTop = 77.dp
private val CarouselHeight = 282.dp
private val DetailsTop = 382.dp
private val DetailsHeight = 112.dp
private const val BackdropWidth = 1280
private val CardScales = floatArrayOf(1f, 0.88f, 0.76f, 0.64f)
private val CardShades = floatArrayOf(0f, 0.28f, 0.5f, 0.5f)

@Composable
internal fun TvSuggestionsStories(
    suggestions: List<BaseItemDto>,
    onItemClick: (BaseItemDto) -> Unit,
    mediaRepository: MediaRepository,
    carouselFocusRequester: FocusRequester,
    onUpPressed: () -> Unit
) {
    SuggestionsStoriesView(
        mediaRepository = mediaRepository,
        suggestions = suggestions,
        onItemClick = onItemClick,
        background = { item ->
            SuggestionBackdrop(item = item, mediaRepository = mediaRepository)
        },
        carousel = { pagerState ->
            SuggestionsCarousel(
                pagerState = pagerState,
                suggestions = suggestions,
                mediaRepository = mediaRepository,
                focusRequester = carouselFocusRequester,
                onUpPressed = onUpPressed,
                onItemClick = onItemClick
            )
        },
        detailsModifier = Modifier
            .padding(top = DetailsTop)
            .fillMaxWidth()
            .height(DetailsHeight),
        dotsBottomPadding = 36.dp
    )
}

@Composable
private fun SuggestionsCarousel(
    pagerState: PagerState,
    suggestions: List<BaseItemDto>,
    mediaRepository: MediaRepository,
    focusRequester: FocusRequester,
    onUpPressed: () -> Unit,
    onItemClick: (BaseItemDto) -> Unit
) {
    val itemCount = suggestions.size
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    var isCarouselFocused by remember { mutableStateOf(false) }

    fun scrollBy(pages: Int) {
        coroutineScope.launch {
            pagerState.animateScrollToPage(
                page = pagerState.targetPage + pages,
                animationSpec = tween(220)
            )
        }
    }

    LaunchedEffect(pagerState.targetPage) {
        for (page in pagerState.targetPage - 2..pagerState.targetPage + 2) {
            val neighbour = suggestions[page.mod(itemCount)]
            val itemId = neighbour.id?.takeIf { neighbour.hasBackdrop() } ?: continue
            mediaRepository.getImageUrlString(
                itemId = itemId,
                imageType = "Backdrop",
                width = BackdropWidth,
                enableImageEnhancers = false
            )?.let { url ->
                context.imageLoader.enqueue(ImageRequest.Builder(context).data(url).build())
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .padding(start = TvNavInset, top = CarouselTop, end = TvNavInset)
            .fillMaxWidth()
            .height(CarouselHeight)
            .focusRequester(focusRequester)
            .onFocusChanged { state -> isCarouselFocused = state.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.DirectionLeft -> {
                            scrollBy(-1)
                            true
                        }
                        Key.DirectionRight -> {
                            scrollBy(1)
                            true
                        }
                        Key.DirectionUp -> {
                            onUpPressed()
                            true
                        }
                        Key.Enter, Key.NumPadEnter, Key.DirectionCenter -> {
                            onItemClick(suggestions[pagerState.targetPage.mod(itemCount)])
                            true
                        }
                        else -> false
                    }
                } else false
            }
            .focusable()
    ) {
        val cardWidth = suggestionCardWidth(maxWidth)
        val distances = suggestionDistances(maxWidth, cardWidth)
        val pageWidth = cardWidth + 6.dp

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = (maxWidth - pageWidth) / 2),
            pageSize = PageSize.Fixed(pageWidth),
            beyondViewportPageCount = 1,
            userScrollEnabled = false
        ) { page ->
            fun pageOffset() = (page - pagerState.currentPage) - pagerState.currentPageOffsetFraction

            val isLifted = isCarouselFocused && page == pagerState.targetPage
            val lift = animateFloatAsState(
                targetValue = if (isLifted) 1.04f else 1f,
                animationSpec = tween(140),
                label = "suggestion_lift"
            )
            SuggestionsCard(
                item = suggestions[page.mod(itemCount)],
                width = cardWidth,
                isLifted = isLifted,
                shade = { interpolate(CardShades, abs(pageOffset())) },
                mediaRepository = mediaRepository,
                modifier = Modifier.graphicsLayer {
                    val offset = pageOffset()
                    val distance = abs(offset)
                    val scale = interpolate(CardScales, distance) * lift.value
                    translationX = sign(offset) * interpolate(distances, distance).dp.toPx() -
                        offset * pageWidth.toPx()
                    scaleX = scale
                    scaleY = scale
                    alpha = (3f - distance).coerceIn(0f, 1f)
                }
            )
        }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
}

@Composable
internal fun SuggestionsSkeleton() {
    val brush = suggestionsShimmerBrush()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .padding(start = TvNavInset, top = CarouselTop, end = TvNavInset)
                .fillMaxWidth()
                .height(CarouselHeight),
            contentAlignment = Alignment.Center
        ) {
            val cardWidth = suggestionCardWidth(maxWidth)
            val distances = suggestionDistances(maxWidth, cardWidth)

            for (step in -2..2) {
                val width = cardWidth * CardScales[abs(step)]
                Box(
                    modifier = Modifier
                        .offset(x = (distances[abs(step)] * step.sign).dp)
                        .size(width, width * 1.5f)
                        .background(brush, RoundedCornerShape(13.dp))
                )
            }
        }

        listOf(
            DpSize(200.dp, 32.dp) to 10.dp,
            DpSize(280.dp, 12.dp) to 56.dp,
            DpSize(520.dp, 12.dp) to 76.dp,
            DpSize(420.dp, 12.dp) to 94.dp
        ).forEach { (size, offset) ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = DetailsTop + offset)
                    .size(size)
                    .background(brush, RoundedCornerShape(6.dp))
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            repeat(7) { dot ->
                Box(
                    modifier = Modifier
                        .size(width = if (dot == 3) 16.dp else 6.dp, height = 6.dp)
                        .background(brush, RoundedCornerShape(3.dp))
                )
            }
        }
    }
}

private fun suggestionCardWidth(containerWidth: Dp): Dp =
    minOf(184.dp, (containerWidth - 112.dp) / 4.28f)

private fun suggestionDistances(containerWidth: Dp, cardWidth: Dp): FloatArray {
    val gap = (containerWidth - 64.dp - cardWidth * 4.28f) / 4
    val near = cardWidth * 0.94f + gap
    val far = near + cardWidth * 0.82f + gap
    return floatArrayOf(0f, near.value, far.value, (far * 2 - near).value)
}

private fun interpolate(stops: FloatArray, distance: Float): Float {
    val lower = distance.toInt().coerceIn(0, stops.lastIndex - 1)
    val fraction = (distance - lower).coerceIn(0f, 1f)
    return stops[lower] + (stops[lower + 1] - stops[lower]) * fraction
}

private fun BaseItemDto.hasBackdrop(): Boolean = imageTagFor(imageType = "Backdrop") != null

@Composable
private fun SuggestionBackdrop(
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
        width = BackdropWidth.takeIf { hasBackdrop }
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

@Composable
private fun SuggestionsCard(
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