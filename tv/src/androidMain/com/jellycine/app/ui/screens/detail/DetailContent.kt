package com.jellycine.app.ui.screens.detail

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import com.jellycine.detail.CodecUtils
import com.jellycine.shared.R
import com.jellycine.ui.components.common.*
import com.jellycine.ui.screens.detail.*
import com.jellycine.util.formatDecimal
import com.jellycine.util.image.JellyfinPosterImage
import com.jellycine.ui.theme.AppColors

private val EdgePadding = 48.dp
private val RowTopInset = 68.dp
private val FirstRowPeek = 158.dp
private val PosterRowPeek = 270.dp
private val UpNextRowHeight = 250.dp
private val SeasonRowSpacing = 24.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TvDetailLayout(state: DetailContentState) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val insetPx = with(LocalDensity.current) { RowTopInset.roundToPx() }
    val detailScroll = remember(scrollState, insetPx) { DetailScroll(scrollState, scope, insetPx) }
    val primaryFocusRequester = remember { FocusRequester() }
    var showOverview by remember { mutableStateOf(false) }
    var openTrack by remember { mutableStateOf<DetailTrack?>(null) }
    var openedPersonId by rememberSaveable { mutableStateOf<String?>(null) }
    val returningPersonId = remember { openedPersonId }
    val castRowRequester = remember { FocusRequester() }
    val upNextRequester = remember { FocusRequester() }
    val seriesProgress = rememberSeriesProgress(
        seriesId = state.item.id.takeIf { state.isLibrarySeries },
        mediaRepository = state.mediaRepository
    )
    val canRestoreFocus = when {
        state.isLibrarySeries -> seriesProgress != null
        returningPersonId != null && state.item.type == "BoxSet" -> state.boxSetCast.isNotEmpty()
        else -> true
    }

    fun focusStart() {
        val focusedUpNext = !seriesProgress?.upNext.isNullOrEmpty() &&
            runCatching { upNextRequester.requestFocus() }.getOrDefault(false)
        if (!focusedUpNext) {
            runCatching { primaryFocusRequester.requestFocus() }
        }
    }

    val isScrolled by remember { derivedStateOf { scrollState.value > 0 } }
    val scrolledFraction by animateFloatAsState(targetValue = if (isScrolled) 1f else 0f)
    val firstRowPeek = when {
        state.boxSetItems.isNotEmpty() -> PosterRowPeek
        state.isLibrarySeries -> 0.dp
        else -> FirstRowPeek
    }

    LaunchedEffect(canRestoreFocus) {
        if (!canRestoreFocus) return@LaunchedEffect
        withFrameNanos {}
        openedPersonId = null
        val returnedToCast = returningPersonId != null &&
            runCatching { castRowRequester.requestFocus() }.getOrDefault(false)
        if (!returnedToCast) {
            focusStart()
        }
    }

    BackHandler(enabled = isScrolled) {
        focusStart()
        detailScroll.scrollToTop()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val screenHeight = maxHeight

        DetailBackdrop(state)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.78f * scrolledFraction))
        )

        val rowScrollSpec = LocalBringIntoViewSpec.current
        CompositionLocalProvider(LocalBringIntoViewSpec provides StationaryBringIntoViewSpec) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .onPlaced { detailScroll.content = it }
            ) {
                CompositionLocalProvider(
                    LocalBringIntoViewSpec provides rowScrollSpec,
                    LocalCardFocusStyle provides detailScroll,
                    LocalIndication provides NoIndication
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(screenHeight - firstRowPeek)
                            .graphicsLayer { alpha = 1f - scrolledFraction }
                            .onFocusChanged { if (it.hasFocus) detailScroll.scrollToTop() }
                    ) {
                        DetailHero(
                            state = state,
                            primaryFocusRequester = primaryFocusRequester,
                            onOverviewClick = { showOverview = true },
                            onTrackClick = { openTrack = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                        if (state.isLibrarySeries) {
                            Box(modifier = Modifier.height(UpNextRowHeight)) {
                                seriesProgress?.let { progress ->
                                    val rowFocusStyle = remember { TvCardFocusStyle() }
                                    CompositionLocalProvider(LocalCardFocusStyle provides rowFocusStyle) {
                                        UpNextRow(
                                            progress = progress,
                                            mediaRepository = state.mediaRepository,
                                            onEpisodeClick = state.onEpisodeClick,
                                            modifier = Modifier.padding(start = EdgePadding),
                                            currentCardModifier = Modifier.focusRequester(upNextRequester)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    DetailRows(
                        state = state,
                        seriesProgress = seriesProgress,
                        episodesHeight = screenHeight - RowTopInset - SeasonRowSpacing - 4.dp,
                        castRowRequester = castRowRequester,
                        entryPersonId = returningPersonId,
                        onPersonClick = { personId ->
                            openedPersonId = personId
                            state.onPersonClick(personId)
                        }
                    )
                    Spacer(modifier = Modifier.height(screenHeight - FirstRowPeek))
                }
            }
        }

        CompactHeader(
            state = state,
            modifier = Modifier.graphicsLayer { alpha = scrolledFraction }
        )
    }

    openTrack?.let { track ->
        TrackPanel(
            state = state,
            track = track,
            onDismiss = { openTrack = null }
        )
    }

    if (showOverview) {
        OverviewDialog(state = state, onDismiss = { showOverview = false })
    }

    state.extras.Dialogs(
        backdropImageUrl = state.backdropImageUrl ?: state.item.backdropImageUrl ?: state.item.imageUrl
    )
}

@Composable
private fun DetailBackdrop(state: DetailContentState) {
    JellyfinPosterImage(
        imageUrl = state.backdropImageUrl,
        contentDescription = state.item.name,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop,
        onErrorStateChange = state.onBackdropLoadError
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    0f to Color.Black,
                    0.28f to Color.Black.copy(alpha = 0.93f),
                    0.52f to Color.Black.copy(alpha = 0.60f),
                    0.78f to Color.Transparent
                )
            )
            .background(
                Brush.verticalGradient(
                    0.45f to Color.Transparent,
                    0.76f to Color.Black.copy(alpha = 0.73f),
                    1f to Color.Black
                )
            )
    )
}

@Composable
private fun DetailHero(
    state: DetailContentState,
    primaryFocusRequester: FocusRequester,
    onOverviewClick: () -> Unit,
    onTrackClick: (DetailTrack) -> Unit,
    modifier: Modifier = Modifier
) {
    val tracksRequester = remember { FocusRequester() }

    Column(
        modifier = modifier.padding(
            start = EdgePadding,
            end = EdgePadding,
            bottom = if (state.isLibrarySeries) 0.dp else 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom)
    ) {
        if (!state.logoImageUrl.isNullOrBlank() && !state.logoLoadError) {
            JellyfinPosterImage(
                imageUrl = state.logoImageUrl,
                contentDescription = state.item.name,
                modifier = Modifier
                    .width(340.dp)
                    .height(60.dp),
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart,
                onErrorStateChange = state.onLogoLoadError
            )
        } else if (state.showTitleFallback) {
            Text(
                text = state.logoFallbackTitle,
                fontSize = 34.sp,
                lineHeight = 38.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 520.dp)
            )
        }

        state.episodeHeaderText?.let { header ->
            Text(
                text = header,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 520.dp)
            )
        }

        MetadataRow(state)

        state.descriptionTagline?.let { tagline ->
            Text(
                text = tagline,
                fontSize = 13.sp,
                fontStyle = FontStyle.Italic,
                color = Color.White.copy(alpha = 0.74f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 520.dp)
            )
        }

        state.item.overview?.takeIf { it.isNotBlank() }?.let { overview ->
            OverviewText(
                overview = overview,
                maxLines = if (state.isLibrarySeries) 2 else 3,
                onClick = onOverviewClick
            )
        }

        DirectorCredit(state)

        DetailActions(
            state = state,
            primaryFocusRequester = primaryFocusRequester,
            downFocusRequester = if (state.availableTracks().isEmpty()) {
                FocusRequester.Default
            } else {
                tracksRequester
            },
            modifier = Modifier.padding(top = 4.dp)
        )

        TrackPills(
            state = state,
            upFocusRequester = primaryFocusRequester,
            onTrackClick = onTrackClick,
            modifier = Modifier.focusRequester(tracksRequester)
        )
    }
}

@Composable
private fun MetadataRow(state: DetailContentState) {
    val item = state.item
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item.communityRating?.let { rating ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = "Rating",
                    tint = AppColors.Danger,
                    modifier = Modifier.size(16.dp)
                )
                MetadataText(formatDecimal(rating, 1))
            }
        }
        item.productionYear?.let { MetadataText(it.toString()) }
        item.runTimeTicks?.let { MetadataText(CodecUtils.formatRuntime(it)) }
        CertificationBadge(item.officialRating?.takeIf { it.isNotBlank() } ?: "NR")
        state.genresText?.let { genres ->
            Text(
                text = genres,
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.74f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 340.dp)
            )
        }
        state.extras.VersionRequestBadge()
    }
}

@Composable
private fun MetadataText(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = Color.White,
        maxLines = 1
    )
}

@Composable
internal fun CertificationBadge(rating: String) {
    Text(
        text = rating,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = Color.White,
        modifier = Modifier
            .border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(5.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp)
    )
}

@Composable
private fun OverviewText(overview: String, maxLines: Int, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Text(
        text = overview,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = Color.White.copy(alpha = 0.88f),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .offset(x = (-8).dp)
            .widthIn(max = 536.dp)
            .keepHorizontalFocus()
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (focused) Color.White.copy(alpha = 0.12f) else Color.Transparent)
            .border(2.dp, if (focused) Color.White.copy(alpha = 0.7f) else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

@Composable
private fun DirectorCredit(state: DetailContentState) {
    if (state.directors.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = state.directorCreditLabel,
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.5f)
        )
        Text(
            text = state.directors.mapNotNull { it.name }.joinToString(", "),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 460.dp)
        )
    }
}

@Composable
private fun DetailRows(
    state: DetailContentState,
    seriesProgress: SeriesProgress?,
    episodesHeight: Dp,
    castRowRequester: FocusRequester,
    entryPersonId: String?,
    onPersonClick: (String) -> Unit
) {
    val item = state.item
    val cast = remember(item.type, item.people, state.boxSetCast, state.directors) {
        val people = if (item.type == "BoxSet") {
            state.boxSetCast
        } else {
            item.people.orEmpty().filter { !it.name.isNullOrBlank() }
        }
        state.directors + people
    }

    seriesProgress?.let { progress ->
        SeasonEpisodes(
            progress = progress,
            mediaRepository = state.mediaRepository,
            onEpisodeClick = state.onEpisodeClick,
            modifier = LocalCardFocusStyle.current.section()
                .padding(start = EdgePadding, end = EdgePadding, top = SeasonRowSpacing)
                .height(episodesHeight),
            nextRowRequester = if (cast.isEmpty()) FocusRequester.Default else castRowRequester
        )
    }

    Column(modifier = Modifier.padding(horizontal = EdgePadding)) {
        SimilarItemsSection(
            similarItems = state.boxSetItems,
            mediaRepository = state.mediaRepository,
            onItemClick = state.onSimilarItemClick,
            title = "${state.boxSetItems.size} Movies",
            showPlaybackState = true
        )

        BoxSetCastRow(
            people = cast,
            mediaRepository = state.mediaRepository,
            onPersonClick = onPersonClick,
            modifier = Modifier.focusRequester(castRowRequester),
            title = stringResource(R.string.detail_cast_and_crew),
            entryPersonId = entryPersonId
        )

        if (state.isEpisode) {
            EpisodeRowSection(
                episodes = state.moreFromSeasonEpisodes,
                mediaRepository = state.mediaRepository,
                title = state.moreFromSeasonTitle,
                onEpisodeClick = state.onEpisodeClick
            )
        }

        state.extras.Recommendations(
            item = item,
            directors = state.directors,
            mediaRepository = state.mediaRepository,
            activeServerId = state.activeServerId,
            onItemClick = state.onSimilarItemClick
        )

        TrailersExtrasSection(
            item = item,
            isSeerDetail = state.isSeerDetail,
            mediaRepository = state.mediaRepository,
            onExtraClick = state.onRemoteTrailerClick
        )

        if (state.showReviewsEnabled) {
            ReviewsSection(
                item = item,
                isSeerDetail = state.isSeerDetail,
                mediaRepository = state.mediaRepository
            )
        }
    }
}

@Composable
private fun CompactHeader(state: DetailContentState, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(90.dp)
            .background(
                Brush.verticalGradient(
                    0f to Color.Black,
                    0.7f to Color.Black,
                    1f to Color.Transparent
                )
            )
            .padding(start = EdgePadding, end = EdgePadding, top = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = state.logoFallbackTitle,
            fontSize = 22.sp,
            fontWeight = FontWeight.Black,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = 480.dp)
                .alignByBaseline()
        )
        Text(
            text = state.episodeHeaderText
                ?: listOfNotNull(state.item.productionYear?.toString(), state.genresText).joinToString(" · "),
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.74f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.alignByBaseline()
        )
    }
}

@Composable
private fun OverviewDialog(state: DetailContentState, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .width(560.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(AppColors.Surface)
                .focusable()
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = state.logoFallbackTitle,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            state.descriptionTagline?.let { tagline ->
                Text(
                    text = tagline,
                    fontSize = 14.sp,
                    fontStyle = FontStyle.Italic,
                    color = Color.White.copy(alpha = 0.74f)
                )
            }
            Text(
                text = state.item.overview.orEmpty(),
                fontSize = 14.sp,
                lineHeight = 22.sp,
                color = Color.White.copy(alpha = 0.88f)
            )
        }
    }
}
