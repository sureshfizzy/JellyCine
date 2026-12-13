package com.jellycine.ui.screens.dashboard.search

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import coil3.*
import coil3.compose.LocalPlatformContext
import coil3.request.*
import com.jellycine.data.model.BaseItemDto
import com.jellycine.data.repository.MediaRepository
import com.jellycine.ui.components.common.*
import com.jellycine.util.image.logoImage
import com.jellycine.util.platformBitmapConfig
import kotlinx.coroutines.launch
import com.jellycine.ui.theme.AppColors

private fun buildImmersiveImageRequest(
    context: PlatformContext,
    imageUrl: String
): ImageRequest {
    return ImageRequest.Builder(context)
        .data(imageUrl)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .networkCachePolicy(CachePolicy.ENABLED)
        .crossfade(false)
        .platformBitmapConfig(allowRgb565 = true)
        .build()
}

@Composable
fun ImmersiveSection(
    mediaRepository: MediaRepository,
    movies: List<BaseItemDto>,
    isLoading: Boolean,
    onItemClick: (BaseItemDto) -> Unit,
    modifier: Modifier = Modifier,
    discoveryTabs: List<SearchDiscoveryTab> = emptyList(),
    selectedDiscoveryTab: SearchDiscoveryTab? = null,
    onDiscoveryTabClick: (SearchDiscoveryTab) -> Unit = {},
    placeholder: @Composable () -> Unit = { SuggestionsShimmer() },
    stories: @Composable () -> Unit = {
        SuggestionsStoriesView(
            mediaRepository = mediaRepository,
            suggestions = movies,
            onItemClick = onItemClick
        )
    }
) {
    val context = LocalPlatformContext.current
    val imageLoader = SingletonImageLoader.get(context)
    val firstMovie = movies.firstOrNull()
    var isFirstImageReady by remember(isLoading, firstMovie?.id) {
        mutableStateOf(isLoading || firstMovie?.id == null)
    }

    LaunchedEffect(isLoading, firstMovie?.id) {
        if (isLoading) {
            isFirstImageReady = false
            return@LaunchedEffect
        }

        val itemId = firstMovie?.id
        if (itemId.isNullOrBlank()) {
            isFirstImageReady = true
            return@LaunchedEffect
        }

        isFirstImageReady = false
        val firstImageUrl = runCatching {
            firstMovie.imageUrl ?: mediaRepository.getImageUrlString(
                itemId = itemId,
                imageType = "Primary",
                enableImageEnhancers = false
            )
        }.getOrNull()

        firstImageUrl?.takeIf { it.isNotBlank() }?.let { imageUrl ->
            runCatching {
                imageLoader.execute(buildImmersiveImageRequest(context, imageUrl))
            }
        }

        val firstLogoUrl = firstMovie.let { movie ->
            runCatching {
                logoImage(item = movie, mediaRepository = mediaRepository)
                    ?: mediaRepository.getTmdbLogoUrl(movie)
            }.getOrNull()
        }
        firstLogoUrl?.takeIf { it.isNotBlank() }?.let { logoUrl ->
            runCatching {
                imageLoader.enqueue(buildImmersiveImageRequest(context, logoUrl))
            }
        }

        isFirstImageReady = true

        launch {
            val prioritizedIds = buildList {
                movies.getOrNull(1)?.id?.let(::add)
                movies.lastOrNull()?.id?.let(::add)
                movies.asSequence()
                    .drop(2)
                    .mapNotNull { it.id }
                    .forEach(::add)
            }
                .distinct()
                .take(10)

            prioritizedIds.firstOrNull()?.let { immersiveImageId ->
                val immersiveItem = movies.firstOrNull { item -> item.id == immersiveImageId }
                val immersiveImageUrl = runCatching {
                    immersiveItem?.imageUrl ?: mediaRepository.getImageUrlString(
                        itemId = immersiveImageId,
                        imageType = "Primary",
                        enableImageEnhancers = false
                    )
                }.getOrNull()

                immersiveImageUrl?.takeIf { it.isNotBlank() }?.let { imageUrl ->
                    runCatching {
                        imageLoader.execute(
                            buildImmersiveImageRequest(context, imageUrl)
                        )
                    }
                }
            }

            prioritizedIds.drop(1).forEach { backgroundItemId ->
                val backgroundItem = movies.firstOrNull { item -> item.id == backgroundItemId }
                val backgroundImageUrl = runCatching {
                    backgroundItem?.imageUrl ?: mediaRepository.getImageUrlString(
                        itemId = backgroundItemId,
                        imageType = "Primary",
                        enableImageEnhancers = false
                    )
                }.getOrNull()

                backgroundImageUrl?.takeIf { it.isNotBlank() }?.let { imageUrl ->
                    imageLoader.enqueue(
                        buildImmersiveImageRequest(context, imageUrl)
                    )
                }

                val logoUrl = backgroundItem?.let { bgItem ->
                    runCatching {
                        logoImage(item = bgItem, mediaRepository = mediaRepository)
                            ?: mediaRepository.getTmdbLogoUrl(bgItem)
                    }.getOrNull()
                }
                logoUrl?.takeIf { it.isNotBlank() }?.let { url ->
                    imageLoader.enqueue(buildImmersiveImageRequest(context, url))
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(containerHeightDp())
    ) {
        if (isLoading || !isFirstImageReady) {
            placeholder()
        } else {
            stories()
        }

        if (discoveryTabs.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(top = 60.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 24.dp)
            ) {
                items(discoveryTabs) { tab ->
                    DiscoveryTabChip(
                        tab = tab,
                        selected = tab == selectedDiscoveryTab,
                        onClick = { onDiscoveryTabClick(tab) }
                    )
                }
            }
        }
    }
}

@Composable
fun suggestionsShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val offset by transition.animateFloat(
        initialValue = -1f, targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "offset"
    )
    return Brush.linearGradient(
        listOf(AppColors.SurfaceDim, AppColors.Surface, AppColors.SurfaceRaised, AppColors.Surface, AppColors.SurfaceDim),
        start = androidx.compose.ui.geometry.Offset(offset * 1000f, 0f),
        end = androidx.compose.ui.geometry.Offset(offset * 1000f + 600f, 0f)
    )
}

@Composable
private fun SuggestionsShimmer() {
    val brush = suggestionsShimmerBrush()
    if (isTabletScreen(containerWidthDp(), containerHeightDp())) {
        TabletShimmer(brush)
        return
    }
    val navBarPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize().background(AppColors.SurfaceDim)) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(top = suggestionsPagerTopPadding(), bottom = suggestionsPagerBottomPadding()),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.width(minOf(280.dp, maxHeight * 0.67f)).aspectRatio(0.67f).background(brush, RoundedCornerShape(20.dp)))
        }
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 200.dp + navBarPadding),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.width(140.dp).height(28.dp).background(brush, RoundedCornerShape(6.dp)))
        }
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 160.dp + navBarPadding),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.width(180.dp).height(12.dp).background(brush, RoundedCornerShape(6.dp)))
        }
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 118.dp + navBarPadding),
            contentAlignment = Alignment.Center
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(5) { i ->
                    val w = if (i == 2) 16.dp else if (i == 1 || i == 3) 8.dp else 6.dp
                    Box(Modifier.width(w).height(6.dp).background(brush, RoundedCornerShape(3.dp)))
                }
            }
        }
    }
}

@Composable
fun DiscoveryTabChip(
    tab: SearchDiscoveryTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    PillChip(label = tab.label(), selected = selected, onClick = onClick, modifier = modifier)
}

@Composable
fun PillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier
            .graphicsLayer {
                val scale = if (focused) 1.08f else 1f
                scaleX = scale
                scaleY = scale
            }
            .alpha(if (enabled) 1f else 0.45f)
            .onFocusChanged { focused = it.isFocused }
            .selectable(selected = selected, enabled = enabled, onClick = onClick),
        color = when {
            focused -> Color.White.copy(alpha = 0.3f)
            selected -> Color.White
            else -> Color.White.copy(alpha = 0.12f)
        },
        contentColor = if (selected && !focused) Color.Black else Color.White,
        border = if (focused) BorderStroke(2.dp, Color.White) else null,
        shape = MaterialTheme.shapes.extraLarge
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}