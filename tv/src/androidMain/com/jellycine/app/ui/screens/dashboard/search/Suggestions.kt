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
import kotlinx.coroutines.launch
import kotlin.math.*

private val CarouselTop = 77.dp
private val CarouselHeight = 282.dp
private val DetailsTop = 382.dp
private val DetailsHeight = 112.dp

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
                width = SuggestionBackdropWidth,
                enableImageEnhancers = false
            )?.let { url ->
                context.imageLoader.enqueue(ImageRequest.Builder(context).data(url).build())
            }
        }
    }

    SuggestionsCoverflow(
        pagerState = pagerState,
        suggestions = suggestions,
        mediaRepository = mediaRepository,
        isFocused = isCarouselFocused,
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
    )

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
        SuggestionsCoverflowSkeleton(
            brush = brush,
            modifier = Modifier
                .padding(start = TvNavInset, top = CarouselTop, end = TvNavInset)
                .fillMaxWidth()
                .height(CarouselHeight)
        )

        SkeletonDetails(
            brush = brush,
            detailsTop = DetailsTop,
            bars = listOf(
                DpSize(200.dp, 32.dp) to 10.dp,
                DpSize(280.dp, 12.dp) to 56.dp,
                DpSize(520.dp, 12.dp) to 76.dp,
                DpSize(420.dp, 12.dp) to 94.dp
            ),
            dotsModifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp)
        )
    }
}
