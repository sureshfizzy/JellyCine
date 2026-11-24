package com.jellycine.ui.screens.dashboard.media

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.jellycine.data.model.*
import com.jellycine.data.repository.MediaRepository
import com.jellycine.preferences.Preferences
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.*
import kotlin.math.abs

private const val FEED_MAX_HEIGHT_PHONE = 720
const val CLIP_PLAYER_POOL_SIZE = 3
private val FLOATING_NAV_HEIGHT = 68.dp + 20.dp + 8.dp
private const val FIRST_BATCH_TITLES = 8
private const val MAX_TITLES_PER_BATCH = 30

interface ClipsPlatform {
    val languageTag: String

    fun share(text: String)

    /**
     * Plays the resolved [streamUrl] (null while it is still being resolved) filling the available
     * space. [slot] is stable per page (page % pool size) so platforms may reuse a small pool of
     * players. Calls [onCompleted] when playback ends.
     */
    @Composable
    fun ClipVideo(
        streamUrl: String?,
        slot: Int,
        isActive: Boolean,
        paused: Boolean,
        muted: Boolean,
        onCompleted: () -> Unit,
        modifier: Modifier
    )
}

@Composable
expect fun rememberClipsPlatform(): ClipsPlatform

private suspend fun MediaRepository.loadShorts(
    maxVideoHeight: Int,
    filters: ClipFeedFilters,
    titleLimit: Int = MAX_TITLES_PER_BATCH
): List<ClipFeedItem> = coroutineScope {
    val gate = Semaphore(6)
    getTrendingClips(filters)
        .take(titleLimit)
        .map { title ->
            async {
                gate.withPermit { searchShortClipKeys(title.title, maxVideoHeight) }
                    .map { key -> title.copy(youtubeKey = key) }
            }
        }
        .awaitAll()
        .flatten()
        .distinctBy { it.youtubeKey }
        .shuffled()
}

@Composable
fun ClipsFeedScreen(
    mediaRepository: MediaRepository,
    preferences: Preferences,
    modifier: Modifier = Modifier,
    topOverlay: @Composable () -> Unit = {}
) {
    val platform = rememberClipsPlatform()
    val density = LocalDensity.current
    val screenWidthDp = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
    val isTablet = screenWidthDp >= 600.dp
    val maxQuality by preferences.clipsMaxQuality()
        .collectAsStateWithLifecycle(initialValue = preferences.getClipsMaxQuality())
    val contentType by preferences.clipsContentType()
        .collectAsStateWithLifecycle(initialValue = preferences.getClipsContentType())
    val trendingWindow by preferences.clipsTrendingWindow()
        .collectAsStateWithLifecycle(initialValue = preferences.getClipsTrendingWindow())
    val language = platform.languageTag.takeIf { it != "und" && it.isNotBlank() } ?: "en-US"
    val excludedGenres by preferences.clipsExcludedGenres()
        .collectAsStateWithLifecycle(initialValue = preferences.getClipsExcludedGenres())
    val feedMaxHeight = when {
        maxQuality > 0 -> maxQuality
        isTablet -> Int.MAX_VALUE
        else -> FEED_MAX_HEIGHT_PHONE
    }
    val filters = remember(contentType, trendingWindow, language, excludedGenres) {
        ClipFeedFilters(
            window = trendingWindow,
            mediaType = contentType,
            language = language,
            excludedGenreIds = excludedGenres
        )
    }
    val scope = rememberCoroutineScope()

    var clips by remember { mutableStateOf<List<ClipFeedItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isAppending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var muted by rememberSaveable {
        mutableStateOf(preferences.isClipsMuted())
    }

    LaunchedEffect(filters, feedMaxHeight) {
        clips = emptyList()
        error = null
        isAppending = false
        isLoading = true
        val first = withContext(Dispatchers.Default) {
            mediaRepository.loadShorts(feedMaxHeight, filters, FIRST_BATCH_TITLES)
        }
        if (first.isEmpty()) {
            error = "Couldn't load clips. Check your connection and try again."
        } else {
            clips = first
        }
        isLoading = false
        if (first.isNotEmpty()) {
            isAppending = true
            val more = withContext(Dispatchers.Default) {
                mediaRepository.loadShorts(feedMaxHeight, filters)
            }
            val existing = clips.mapTo(HashSet()) { it.youtubeKey }
            clips = clips + more.filter { it.youtubeKey !in existing }
            isAppending = false
        }
    }

    val pagerState = rememberPagerState(pageCount = { clips.size })

    LaunchedEffect(pagerState, clips, filters, feedMaxHeight) {
        snapshotFlow { pagerState.currentPage }.collect { current ->
            for (offset in 1..2) {
                clips.getOrNull(current + offset)?.let { ahead ->
                    launch { mediaRepository.getClipStreamUrl(ahead.youtubeWatchUrl, feedMaxHeight) }
                }
            }
            if (current >= clips.size - 3 && !isAppending) {
                isAppending = true
                val more = withContext(Dispatchers.Default) {
                    mediaRepository.loadShorts(feedMaxHeight, filters)
                }
                if (more.isNotEmpty()) {
                    val existing = clips.mapTo(HashSet()) { it.youtubeKey }
                    clips = clips + more.filter { it.youtubeKey !in existing }
                }
                isAppending = false
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        when {
            isLoading && clips.isEmpty() -> {
                ClipsFeedLoader()
            }

            error != null && clips.isEmpty() -> {
                Text(
                    text = error.orEmpty(),
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 14.sp,
                    modifier = Modifier.padding(32.dp)
                )
            }

            else -> {
                VerticalPager(
                    state = pagerState,
                    beyondViewportPageCount = 0,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val clip = clips[page]
                    val advance = {
                        if (page + 1 < clips.size && pagerState.currentPage == page) {
                            scope.launch { pagerState.animateScrollToPage(page + 1) }
                        }
                    }
                    ClipPage(
                        clip = clip,
                        mediaRepository = mediaRepository,
                        platform = platform,
                        slot = page % CLIP_PLAYER_POOL_SIZE,
                        isActive = pagerState.currentPage == page,
                        loadEnabled = abs(pagerState.currentPage - page) <= 1,
                        maxVideoHeight = feedMaxHeight,
                        muted = muted,
                        onToggleMute = {
                            muted = !muted
                            preferences.setClipsMuted(muted)
                        },
                        onCompleted = advance
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
        ) {
            topOverlay()
        }
    }
}

private const val LOADER_STEP_MS = 2200L
private const val LOADER_LAST_STEP_DELAY_MS = 6000L
private val LOADING_STEPS = listOf(
    "Finding what's trending",
    "Searching for the best short clips",
    "Picking clips worth your time",
    "Queuing up your feed",
    "Taking a bit longer than usual…"
)

@Composable
private fun ClipsFeedLoader(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "clipsLoader")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing)),
        label = "rotation"
    )
    val sweep by transition.animateFloat(
        initialValue = 70f,
        targetValue = 250f,
        animationSpec = infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "sweep"
    )
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (step < LOADING_STEPS.lastIndex) {
            delay(if (step == LOADING_STEPS.lastIndex - 1) LOADER_LAST_STEP_DELAY_MS else LOADER_STEP_MS)
            step++
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(modifier = Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 3.dp.toPx()
                    drawCircle(
                        color = Color.White.copy(alpha = 0.1f),
                        radius = (size.minDimension - stroke) / 2f,
                        style = Stroke(width = stroke)
                    )
                    rotate(rotation) {
                        drawArc(
                            brush = Brush.sweepGradient(listOf(Color.Transparent, Color.White)),
                            startAngle = 0f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = Offset(stroke / 2f, stroke / 2f),
                            size = Size(size.width - stroke, size.height - stroke),
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "Loading clips",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            AnimatedContent(
                targetState = step,
                transitionSpec = { fadeIn(tween(450)) togetherWith fadeOut(tween(300)) },
                label = "loaderStep"
            ) { index ->
                Text(
                    text = LOADING_STEPS[index],
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )
            }
        }
    }
}

@Composable
private fun ClipPage(
    clip: ClipFeedItem,
    mediaRepository: MediaRepository,
    platform: ClipsPlatform,
    slot: Int,
    isActive: Boolean,
    loadEnabled: Boolean,
    maxVideoHeight: Int,
    muted: Boolean,
    onToggleMute: () -> Unit,
    onCompleted: () -> Unit
) {
    var expanded by remember(clip.youtubeKey) { mutableStateOf(false) }
    var paused by remember(clip.youtubeKey) { mutableStateOf(false) }
    var streamUrl by remember(clip.youtubeKey, maxVideoHeight) { mutableStateOf<String?>(null) }
    LaunchedEffect(clip.youtubeKey, maxVideoHeight, loadEnabled) {
        if (loadEnabled && streamUrl == null) {
            streamUrl = mediaRepository.getClipStreamUrl(clip.youtubeWatchUrl, maxVideoHeight)
        }
    }
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val contentBottom = navInset + FLOATING_NAV_HEIGHT

    Box(modifier = Modifier.fillMaxSize()) {
        AsyncImage(
            model = clip.backdropUrl ?: clip.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        platform.ClipVideo(
            streamUrl = streamUrl,
            slot = slot,
            isActive = isActive,
            paused = paused,
            muted = muted,
            onCompleted = onCompleted,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (isActive) paused = !paused
                }
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.45f),
                        0.22f to Color.Transparent,
                        0.4f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.95f)
                    )
                )
        )

        AnimatedVisibility(
            visible = paused && isActive,
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + scaleOut(targetScale = 0.8f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Play",
                    tint = Color.White,
                    modifier = Modifier.size(44.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = contentBottom + 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.4f))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                    .clickable(onClick = onToggleMute),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                    contentDescription = if (muted) "Unmute" else "Mute",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.4f))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                    .clickable {
                        platform.share("${clip.title} ${clip.youtubeWatchUrl}")
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = "Share",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            AsyncImage(
                model = clip.posterUrl ?: clip.thumbnailUrl,
                contentDescription = clip.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(46.dp)
                    .height(66.dp)
                    .shadow(elevation = 8.dp, shape = RoundedCornerShape(8.dp), clip = false)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.5.dp, Color.White, RoundedCornerShape(8.dp))
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.76f)
                .padding(start = 20.dp, bottom = contentBottom + 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (clip.mediaType.equals("tv", true)) "SERIES" else "MOVIE",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.18f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
            Text(
                text = clip.title,
                color = Color.White,
                fontSize = 26.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (clip.genreLine.isNotBlank()) {
                Text(
                    text = clip.genreLine,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val synopsis = clip.overview
            if (!synopsis.isNullOrBlank()) {
                Text(
                    text = synopsis,
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    maxLines = if (expanded) 8 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .animateContentSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { expanded = !expanded }
                )
            }
        }
    }
}