package com.jellycine.ui.screens.dashboard.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.crossfade
import com.jellycine.data.model.BaseItemDto
import com.jellycine.data.repository.MediaRepository
import com.jellycine.data.util.currentTimeMillis
import com.jellycine.data.util.ioDispatcher
import com.jellycine.preferences.Preferences
import com.jellycine.resources.Res
import com.jellycine.resources.app_name
import com.jellycine.resources.feature_logo_content_description
import com.jellycine.resources.feature_no_content
import com.jellycine.resources.jellycine_logo
import com.jellycine.resources.search_result_unknown_title
import com.jellycine.util.image.imageTagFor
import com.jellycine.util.platformBitmapConfig
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import com.jellycine.ui.theme.AppColors

data class FeatureCardImages(
    val lowBackdropUrl: String?,
    val backdropUrl: String?,
    val logoUrl: String?,
    val versionKey: String? = null
)

class FeatureHeroState {
    val imageCacheByItemId = mutableStateMapOf<String, FeatureCardImages>()
    val preloadedItemIds = mutableStateListOf<String>()
    val shownItemsByCategory = mutableMapOf<String, List<BaseItemDto>>()
}

private val TOP_BAR_CLEARANCE = 80.dp

@Composable
fun FeatureTab(
    mediaRepository: MediaRepository,
    imageHeaders: Map<String, String>,
    modifier: Modifier = Modifier,
    featuredItems: List<BaseItemDto> = emptyList(),
    lastShownItems: List<BaseItemDto> = emptyList(),
    isLoading: Boolean = true,
    error: String? = null,
    selectedCategory: String = HomeCategory.HOME,
    carouselHeight: String = Preferences.FEATURE_CAROUSEL_HEIGHT_LARGE,
    autoplayTrailersEnabled: Boolean = false,
    trailerLanguage: String = "",
    verticalParallaxOffsetPx: Float = 0f,
    onItemClick: (BaseItemDto) -> Unit = {},
    trailerPlayer: (@Composable (url: String, modifier: Modifier, onCompleted: () -> Unit) -> Unit)? = null,
    onFeaturedShown: ((List<BaseItemDto>) -> Unit)? = null,
    heroState: FeatureHeroState = remember { FeatureHeroState() },
    topBar: @Composable () -> Unit = {}
) {
    val context = LocalPlatformContext.current
    val density = LocalDensity.current
    val containerSize = LocalWindowInfo.current.containerSize
    val screenWidth = with(density) { containerSize.width.toDp() }
    val screenHeight = with(density) { containerSize.height.toDp() }
    val headers = remember(imageHeaders) {
        NetworkHeaders.Builder().apply {
            imageHeaders.forEach { (name, value) -> set(name, value) }
        }.build()
    }

    val featuredRowState = remember(
        selectedCategory,
        carouselHeight,
        screenWidth,
        screenHeight
    ) { LazyListState() }
    val featuredFlingBehavior = rememberSnapFlingBehavior(lazyListState = featuredRowState)
    val imageCacheByItemId = heroState.imageCacheByItemId
    val preloadedItemIds = heroState.preloadedItemIds
    val seededItems = remember(selectedCategory) {
        (heroState.shownItemsByCategory[selectedCategory] ?: lastShownItems).filter(::hasFeatureHeroAssets)
    }
    var stableFeaturedItems by remember(selectedCategory) { mutableStateOf(seededItems) }
    var seedWaitExpired by remember(selectedCategory) {
        mutableStateOf(seededItems.isEmpty() || seededItems.first().id.orEmpty() in preloadedItemIds)
    }
    LaunchedEffect(seededItems) {
        if (seededItems.isEmpty()) return@LaunchedEffect
        delay(1_500L)
        seedWaitExpired = true
    }
    val metadataQualifiedFeaturedItems = remember(featuredItems) {
        derivedStateOf {
            featuredItems.filter(::hasFeatureHeroAssets)
        }
    }
    val centeredCardIndex by remember(featuredRowState) {
        derivedStateOf {
            val layoutInfo = featuredRowState.layoutInfo
            if (layoutInfo.visibleItemsInfo.isEmpty()) return@derivedStateOf featuredRowState.firstVisibleItemIndex
            val viewportCenter = layoutInfo.viewportStartOffset + layoutInfo.viewportSize.width / 2
            layoutInfo.visibleItemsInfo.minByOrNull { item ->
                val itemCenter = item.offset + item.size / 2
                abs(itemCenter - viewportCenter)
            }?.index ?: featuredRowState.firstVisibleItemIndex
        }
    }
    val resolvedFeaturedItems = remember(
        metadataQualifiedFeaturedItems.value,
        stableFeaturedItems,
        preloadedItemIds.size
    ) {
        derivedStateOf {
            val targetItems = metadataQualifiedFeaturedItems.value
            if (targetItems.isEmpty()) return@derivedStateOf stableFeaturedItems
            if (stableFeaturedItems.isEmpty()) return@derivedStateOf targetItems

            val stableSize = stableFeaturedItems.size
            val heldIndices = featuredRowState.layoutInfo.visibleItemsInfo.map { it.index % stableSize }.toSet()
            buildList(stableSize) {
                for (i in 0 until stableSize) {
                    val target = targetItems.getOrNull(i)
                    if (target != null && target.id.orEmpty() in preloadedItemIds && i !in heldIndices) {
                        add(target)
                    } else {
                        add(stableFeaturedItems[i])
                    }
                }
            }
        }
    }

    LaunchedEffect(metadataQualifiedFeaturedItems.value, preloadedItemIds.size, centeredCardIndex) {
        val targetItems = metadataQualifiedFeaturedItems.value
        if (targetItems.isNotEmpty() && targetItems.all { it.id.orEmpty() in preloadedItemIds }) {
            stableFeaturedItems = if (stableFeaturedItems.size == targetItems.size) {
                resolvedFeaturedItems.value
            } else {
                targetItems
            }
        }
    }

    LaunchedEffect(resolvedFeaturedItems.value, centeredCardIndex) {
        val shown = resolvedFeaturedItems.value
        if (shown.isEmpty() || !shown.all { it.id.orEmpty() in preloadedItemIds }) return@LaunchedEffect
        val index = (centeredCardIndex + 1) % shown.size
        val rotated = shown.drop(index) + shown.take(index)
        heroState.shownItemsByCategory[selectedCategory] = rotated
        onFeaturedShown?.invoke(rotated)
    }

    val seedGateActive = !seedWaitExpired && resolvedFeaturedItems.value.isNotEmpty() &&
        resolvedFeaturedItems.value[centeredCardIndex % resolvedFeaturedItems.value.size].id.orEmpty() !in preloadedItemIds

    val featuredKeys = remember(resolvedFeaturedItems.value) {
        resolvedFeaturedItems.value.indices.map { it.toString() }
    }
    val isFeatureAssets = remember(
        isLoading,
        featuredItems,
        metadataQualifiedFeaturedItems.value,
        resolvedFeaturedItems.value
    ) {
        !isLoading &&
            featuredItems.isNotEmpty() &&
            metadataQualifiedFeaturedItems.value.isNotEmpty() &&
            resolvedFeaturedItems.value.isEmpty()
    }
    val infiniteStartIndex = remember(featuredKeys) {
        if (featuredKeys.isEmpty()) 0 else (Int.MAX_VALUE / 2) - ((Int.MAX_VALUE / 2) % featuredKeys.size)
    }
    var autoScroll by rememberSaveable(selectedCategory, carouselHeight) { mutableStateOf(false) }
    var isAutoScrolling by remember { mutableStateOf(false) }
    val isAutoplayAllowed = autoplayTrailersEnabled && trailerPlayer != null &&
            (carouselHeight == Preferences.FEATURE_CAROUSEL_HEIGHT_MEDIUM ||
             carouselHeight == Preferences.FEATURE_CAROUSEL_HEIGHT_SMALL)
    var currentPlayingTrailerUrl by remember { mutableStateOf<String?>(null) }
    var trailerPlaybackCompleted by remember { mutableStateOf(false) }
    var hasSeededCarousel by remember(
        selectedCategory,
        carouselHeight,
        screenWidth,
        screenHeight
    ) { mutableStateOf(false) }
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val heroSizing = remember(screenWidth, screenHeight, carouselHeight, statusBarTop) {
        val sizing = featureHeroSizing(
            heightMode = carouselHeight,
            screenWidth = screenWidth,
            screenHeight = screenHeight
        )
        if (sizing.carouselTopPadding > 0.dp) {
            sizing.copy(carouselTopPadding = maxOf(sizing.carouselTopPadding, statusBarTop + TOP_BAR_CLEARANCE))
        } else {
            sizing
        }
    }
    val heroHeight = heroSizing.height
    val heroViewportHeight = heroHeight + heroSizing.carouselTopPadding
    val heroCardWidth = remember(screenWidth, heroSizing) {
        heroSizing.compactCardWidth(screenWidth)
    }
    val carouselSidePadding = remember(screenWidth, heroSizing, heroCardWidth) {
        heroSizing.carouselSidePadding(screenWidth, heroCardWidth)
    }

    LaunchedEffect(featuredRowState, featuredKeys, isLoading, selectedCategory, infiniteStartIndex) {
        if (isLoading || resolvedFeaturedItems.value.size <= 1 || hasSeededCarousel) return@LaunchedEffect
        runCatching {
            featuredRowState.scrollToItem(infiniteStartIndex)
        }
        hasSeededCarousel = true
    }

    LaunchedEffect(metadataQualifiedFeaturedItems.value) {
        val preloadItems = (seededItems + metadataQualifiedFeaturedItems.value).distinctBy { it.id }
        if (preloadItems.isEmpty()) return@LaunchedEffect

        val imageLoader = SingletonImageLoader.get(context)
        coroutineScope {
            preloadItems.forEach { item ->
                val itemId = item.id ?: return@forEach
                val versionKey = listOfNotNull(
                    item.imageTagFor(imageType = "Backdrop", targetItemId = itemId),
                    item.imageTagFor(imageType = "Logo", targetItemId = itemId)
                ).distinct().takeIf { it.isNotEmpty() }?.joinToString("|")
                val cachedImages = imageCacheByItemId[itemId]
                if (cachedImages != null && cachedImages.versionKey == versionKey) return@forEach

                launch(ioDispatcher) {
                    val firstId = seededItems.firstOrNull()?.id
                    if (firstId != null && itemId != firstId) {
                        withTimeoutOrNull(2_000L) { snapshotFlow { firstId in preloadedItemIds }.first { it } }
                    }
                    val backdropTag = item.imageTagFor(
                        imageType = "Backdrop",
                        targetItemId = itemId
                    )
                    val logoTag = item.imageTagFor(
                        imageType = "Logo",
                        targetItemId = itemId
                    )
                    val lowBackdropUrl = mediaRepository.getImageUrlString(
                        itemId = itemId,
                        imageType = "Backdrop",
                        width = 640,
                        height = 360,
                        quality = 70,
                        imageTag = backdropTag
                    )
                    val backdropUrl = mediaRepository.getImageUrlString(
                        itemId = itemId,
                        imageType = "Backdrop",
                        width = 1600,
                        height = 900,
                        quality = 90,
                        imageTag = backdropTag
                    )
                    val logoUrl = mediaRepository.getImageUrlString(
                        itemId = itemId,
                        imageType = "Logo",
                        width = 720,
                        height = 320,
                        quality = 90,
                        imageTag = logoTag
                    )

                    withContext(Dispatchers.Main) {
                        imageCacheByItemId[itemId] = FeatureCardImages(
                            lowBackdropUrl = lowBackdropUrl,
                            backdropUrl = backdropUrl,
                            logoUrl = logoUrl,
                            versionKey = versionKey
                        )
                    }

                    var backdropLoaded = lowBackdropUrl.isNullOrBlank()
                    var logoLoaded = logoUrl.isNullOrBlank()

                    if (!lowBackdropUrl.isNullOrBlank()) {
                        val result = imageLoader.execute(
                            heroImageRequest(context, lowBackdropUrl, headers, crossfade = false, allowRgb565 = true)
                        )
                        backdropLoaded = result is SuccessResult
                    }

                    if (!logoUrl.isNullOrBlank()) {
                        val result = imageLoader.execute(
                            heroImageRequest(context, logoUrl, headers, crossfade = false, allowRgb565 = true)
                        )
                        logoLoaded = result is SuccessResult
                    }

                    if (backdropLoaded && logoLoaded) {
                        withContext(Dispatchers.Main) {
                            preloadedItemIds.add(itemId)
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(featuredKeys) {
        if (featuredKeys.isEmpty()) {
            autoScroll = false
            hasSeededCarousel = false
        }
    }

    LaunchedEffect(featuredKeys, isLoading, resolvedFeaturedItems.value.size) {
        if (autoScroll || isLoading) return@LaunchedEffect
        if (resolvedFeaturedItems.value.isNotEmpty()) {
            autoScroll = true
        }
    }

    LaunchedEffect(featuredRowState.isScrollInProgress) {
        if (featuredRowState.isScrollInProgress && !isAutoScrolling) {
            autoScroll = false
            currentPlayingTrailerUrl = null
            trailerPlaybackCompleted = false
        } else if (!featuredRowState.isScrollInProgress && !isAutoScrolling && !autoScroll) {
            delay(3000L)
            if (!featuredRowState.isScrollInProgress) {
                autoScroll = true
            }
        }
    }

    LaunchedEffect(
        featuredKeys,
        isLoading,
        autoScroll,
        autoplayTrailersEnabled,
        hasSeededCarousel
    ) {
        if (isLoading || resolvedFeaturedItems.value.size <= 1 || !autoScroll || !hasSeededCarousel) return@LaunchedEffect

        try {
            while (autoScroll) {
                val currentIndex = centeredCardIndex
                val itemIndex = currentIndex % resolvedFeaturedItems.value.size
                val currentItem = resolvedFeaturedItems.value.getOrNull(itemIndex)

                val shouldPlayTrailer = isAutoplayAllowed && currentItem != null
                val trailerUrl = currentItem?.let { mediaRepository.getLocalizedTrailerUrl(it, trailerLanguage) }
                    ?: currentItem?.remoteTrailers?.firstOrNull()?.url

                if (shouldPlayTrailer && !trailerUrl.isNullOrBlank()) {
                    currentPlayingTrailerUrl = trailerUrl
                    trailerPlaybackCompleted = false

                    val startTime = currentTimeMillis()
                    while (!trailerPlaybackCompleted &&
                           currentTimeMillis() - startTime < 60_000L &&
                           autoScroll) {
                        delay(1000L)
                    }

                    currentPlayingTrailerUrl = null
                    trailerPlaybackCompleted = false
                } else {
                    delay(10_000L)
                }

                if (!autoScroll) break

                val nextIndex = currentIndex + 1
                isAutoScrolling = true
                runCatching {
                    featuredRowState.animateScrollToItem(nextIndex)
                }
                isAutoScrolling = false
            }
        } finally {
            isAutoScrolling = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroViewportHeight)
        ) {
            when {
                seedGateActive ->
                    FeatureHeroSkeleton(
                        heroHeight = heroHeight,
                        modifier = Modifier.padding(top = heroSizing.carouselTopPadding)
                    )
                resolvedFeaturedItems.value.isNotEmpty() -> {
                    LazyRow(
                        state = featuredRowState,
                        modifier = Modifier
                            .fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = carouselSidePadding,
                            top = heroSizing.carouselTopPadding,
                            end = carouselSidePadding
                        ),
                        horizontalArrangement = Arrangement.spacedBy(heroSizing.carouselItemSpacing),
                        flingBehavior = featuredFlingBehavior
                    ) {
                        items(
                            count = Int.MAX_VALUE,
                            key = { index -> index }
                        ) { index ->
                            val item = resolvedFeaturedItems.value[index % resolvedFeaturedItems.value.size]
                            val cachedImages = item.id?.let { imageCacheByItemId[it] }
                            FeatureHeroCard(
                                item = item,
                                itemIndex = index,
                                listState = featuredRowState,
                                verticalParallaxOffsetPx = verticalParallaxOffsetPx,
                                images = cachedImages,
                                headers = headers,
                                onClick = { onItemClick(item) },
                                heroSizing = heroSizing,
                                modifier = heroCardWidth?.let { Modifier.width(it) }
                                    ?: Modifier.fillParentMaxWidth(heroSizing.cardWidthFraction),
                                isAutoplayTrailersEnabled = isAutoplayAllowed,
                                isCenteredCard = index == centeredCardIndex,
                                onTrailerCompleted = {
                                    trailerPlaybackCompleted = true
                                },
                                currentPlayingTrailerUrl = if (index == centeredCardIndex) currentPlayingTrailerUrl else null,
                                trailerPlayer = trailerPlayer
                            )
                        }
                    }
                }

                isLoading || isFeatureAssets -> FeatureHeroSkeleton(
                    heroHeight = heroHeight,
                    modifier = Modifier.padding(top = heroSizing.carouselTopPadding)
                )

                !error.isNullOrBlank() -> FeatureHeroError(
                    error = error,
                    heroHeight = heroHeight,
                    modifier = Modifier.padding(top = heroSizing.carouselTopPadding)
                )

                else -> FeatureHeroError(
                    error = stringResource(Res.string.feature_no_content),
                    heroHeight = heroHeight,
                    modifier = Modifier.padding(top = heroSizing.carouselTopPadding)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .align(Alignment.TopStart)
            ) {
                topBar()
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
    }
}

private fun hasFeatureHeroAssets(item: BaseItemDto): Boolean {
    val hasLogo = item.parentLogoImageTag?.isNotBlank() == true ||
        item.imageTags
            ?.any { (type, tag) -> type.equals("Logo", ignoreCase = true) && tag.isNotBlank() } == true

    val hasBackdrop = item.backdropImageTags?.any { it.isNotBlank() } == true ||
        item.parentBackdropImageTags?.any { it.isNotBlank() } == true ||
        item.imageTags
            ?.any { (type, tag) -> type.equals("Backdrop", ignoreCase = true) && tag.isNotBlank() } == true

    return hasLogo && hasBackdrop
}

@Composable
fun CategoryChipMenu(
    selectedCategory: String,
    onCategorySelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val menuOptions = remember(selectedCategory) {
        HomeCategory.all.filterNot { it == selectedCategory }
    }
    var expanded by remember { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "category_arrow"
    )
    val pillShape = RoundedCornerShape(18.dp)
    val glassGradient = Brush.horizontalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.12f),
            Color.White.copy(alpha = 0.05f)
        )
    )
    val glassBorder = Color.White.copy(alpha = 0.22f)

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .clip(pillShape)
                .background(glassGradient)
                .border(1.dp, glassBorder, pillShape)
                .clickable { expanded = true }
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Image(
                painter = painterResource(Res.drawable.jellycine_logo),
                contentDescription = stringResource(Res.string.app_name),
                modifier = Modifier.size(28.dp),
                contentScale = ContentScale.Fit
            )
            Text(
                text = stringResource(HomeCategory.titleRes(selectedCategory)),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer(rotationZ = arrowRotation)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = Color.Transparent,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            border = null,
            modifier = Modifier.background(Color.Transparent)
        ) {
            Column(
                modifier = Modifier.padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                menuOptions.forEach { category ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(pillShape)
                            .background(glassGradient)
                            .border(1.dp, glassBorder, pillShape)
                            .clickable {
                                expanded = false
                                onCategorySelected(category)
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(HomeCategory.titleRes(category)),
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer(rotationZ = -90f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureHeroCard(
    item: BaseItemDto,
    itemIndex: Int,
    listState: LazyListState,
    verticalParallaxOffsetPx: Float,
    images: FeatureCardImages?,
    headers: NetworkHeaders,
    onClick: () -> Unit,
    heroSizing: FeatureHeroSizing,
    modifier: Modifier = Modifier,
    isAutoplayTrailersEnabled: Boolean = false,
    isCenteredCard: Boolean = false,
    onTrailerCompleted: () -> Unit = {},
    currentPlayingTrailerUrl: String? = null,
    trailerPlayer: (@Composable (url: String, modifier: Modifier, onCompleted: () -> Unit) -> Unit)? = null
) {
    val context = LocalPlatformContext.current
    val itemName = item.name ?: stringResource(Res.string.search_result_unknown_title)
    var contentVisible by remember { mutableStateOf(true) }
    val logoAlpha by animateFloatAsState(
        targetValue = if (contentVisible) 1f else 0f,
        label = "hero_logo_alpha"
    )
    val metaAlpha by animateFloatAsState(
        targetValue = if (contentVisible) 1f else 0f,
        label = "hero_meta_alpha"
    )
    val metaOffset by animateFloatAsState(
        targetValue = if (contentVisible) 0f else 10f,
        label = "hero_meta_offset"
    )

    val lowBackdropUrl = images?.lowBackdropUrl ?: images?.backdropUrl
    val backdropUrl = images?.backdropUrl
    val logoUrl = images?.logoUrl
    var lowResImage by remember(item.id, lowBackdropUrl) { mutableStateOf(false) }
    val backdropParallaxShift = remember(verticalParallaxOffsetPx, heroSizing.backdropParallaxMultiplier) {
        verticalParallaxOffsetPx * heroSizing.backdropParallaxMultiplier
    }
    val isCompactHero = heroSizing.isCompact
    val pageOffset by remember(listState, itemIndex) {
        derivedStateOf {
            val visibleItemInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
            if (visibleItemInfo == null || visibleItemInfo.size == 0) {
                1f
            } else {
                visibleItemInfo.offset.toFloat() / visibleItemInfo.size.toFloat()
            }
        }
    }
    val scrollInfluence = if (isCompactHero) 0f else abs(pageOffset).coerceIn(0f, 1f)
    val contentAlpha = 1f - (0.35f * scrollInfluence)
    val contentScale = 1f - (0.05f * scrollInfluence)
    val contentShift = 12f * scrollInfluence

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(heroSizing.height),
        shape = RoundedCornerShape(heroSizing.cardCornerRadius),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (!lowBackdropUrl.isNullOrBlank()) {
                val lowPainter = rememberAsyncImagePainter(
                    model = heroImageRequest(context, lowBackdropUrl, headers, crossfade = false, allowRgb565 = true)
                )
                val lowState by lowPainter.state.collectAsState()
                LaunchedEffect(lowState) {
                    if (lowState is AsyncImagePainter.State.Success ||
                        lowState is AsyncImagePainter.State.Error
                    ) {
                        lowResImage = true
                    }
                }

                Image(
                    painter = lowPainter,
                    contentDescription = itemName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            translationY = backdropParallaxShift,
                            scaleX = heroSizing.backdropScale,
                            scaleY = heroSizing.backdropScale
                        )
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                )
            }

            if (!backdropUrl.isNullOrBlank() && lowResImage) {
                val highPainter = rememberAsyncImagePainter(
                    model = heroImageRequest(context, backdropUrl, headers, crossfade = true, allowRgb565 = true)
                )
                val highState by highPainter.state.collectAsState()
                val highResImage = highState is AsyncImagePainter.State.Success
                val highAlpha by animateFloatAsState(
                    targetValue = if (highResImage) 1f else 0f,
                    label = "hero_backdrop_high_alpha"
                )

                Image(
                    painter = highPainter,
                    contentDescription = itemName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            translationY = backdropParallaxShift,
                            alpha = highAlpha,
                            scaleX = heroSizing.backdropScale,
                            scaleY = heroSizing.backdropScale
                        )
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.50f to Color.Transparent,
                                0.78f to Color.Black.copy(alpha = heroSizing.lowerGradientAlpha),
                                1.0f to Color.Black.copy(alpha = 0.9f)
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(heroSizing.bottomFadeHeight)
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.5f to Color.Black.copy(alpha = heroSizing.bottomGradientAlpha),
                                1.0f to Color.Black
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(heroSizing.bottomEdgeHeight)
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.45f to Color.Black.copy(alpha = heroSizing.bottomEdgeAlpha * 0.22f),
                                0.78f to Color.Black.copy(alpha = heroSizing.bottomEdgeAlpha * 0.62f),
                                1.0f to Color.Black
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val radius = size.maxDimension * 0.72f
                        val brush = Brush.radialGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = heroSizing.vignetteAlpha)
                            ),
                            center = Offset(size.width / 2f, size.height / 2f),
                            radius = radius
                        )
                        onDrawBehind { drawRect(brush) }
                    }
            )

            if (isAutoplayTrailersEnabled && isCenteredCard) {
                val trailerUrl = currentPlayingTrailerUrl ?: item.remoteTrailers?.firstOrNull()?.url
                if (!trailerUrl.isNullOrBlank()) {
                    trailerPlayer?.invoke(trailerUrl, Modifier.fillMaxSize(), onTrailerCompleted)
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(
                        horizontal = heroSizing.contentHorizontalPadding,
                        vertical = heroSizing.contentVerticalPadding
                    )
                    .graphicsLayer(
                        alpha = contentAlpha,
                        scaleX = contentScale,
                        scaleY = contentScale,
                        translationY = contentShift
                    ),
                verticalArrangement = Arrangement.spacedBy(heroSizing.contentSpacing),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!logoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = heroImageRequest(context, logoUrl, headers, crossfade = false, allowRgb565 = false),
                        contentDescription = stringResource(
                            Res.string.feature_logo_content_description,
                            itemName
                        ),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .height(heroSizing.logoHeight)
                            .fillMaxWidth(heroSizing.logoWidthFraction)
                            .graphicsLayer(
                                alpha = logoAlpha
                            )
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .height(heroSizing.logoFallbackHeight)
                            .background(Color.Black, RoundedCornerShape(4.dp))
                    )
                }

                FeatureHeroMetadataRow(
                    item = item,
                    isCompactHero = isCompactHero,
                    metaAlpha = metaAlpha,
                    metaOffset = metaOffset
                )
            }
        }
    }
}

@Composable
private fun FeatureHeroSkeleton(
    heroHeight: Dp,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight),
        shape = RoundedCornerShape(0.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        )
    }
}

@Composable
private fun FeatureHeroError(
    error: String,
    heroHeight: Dp,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight),
        shape = RoundedCornerShape(0.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.Surface)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.76f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }
    }
}

private fun heroImageRequest(
    context: PlatformContext,
    url: String,
    headers: NetworkHeaders,
    crossfade: Boolean,
    allowRgb565: Boolean
): ImageRequest {
    return ImageRequest.Builder(context)
        .data(url)
        .httpHeaders(headers)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .networkCachePolicy(CachePolicy.ENABLED)
        .crossfade(crossfade)
        .platformBitmapConfig(allowRgb565)
        .build()
}
