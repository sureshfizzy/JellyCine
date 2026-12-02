package com.jellycine.ui.screens.detail

import com.jellycine.ui.components.common.LocalCardFocusStyle
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.foundation.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import com.jellycine.data.model.*
import com.jellycine.data.repository.MediaRepository
import com.jellycine.resources.*
import com.jellycine.ui.theme.AppColors

@Composable
fun ReviewsSection(
    item: BaseItemDto,
    isSeerDetail: Boolean,
    mediaRepository: MediaRepository,
    modifier: Modifier = Modifier
) {
    if (isSeerDetail) return

    var reviews by remember(item.id) { mutableStateOf(emptyList<TmdbReview>()) }
    var selectedReview by remember(item.id) { mutableStateOf<TmdbReview?>(null) }

    LaunchedEffect(item.id) {
        reviews = mediaRepository.getTmdbReviews(item)
    }

    if (reviews.isEmpty()) return
    val focusStyle = LocalCardFocusStyle.current

    Column(modifier = modifier.then(focusStyle.section())) {
        Text(
            text = stringResource(Res.string.detail_reviews),
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(top = 24.dp, bottom = 12.dp)
        )

        LazyRow(
            modifier = focusStyle.row(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = focusStyle.rowInset)
        ) {
            items(
                items = reviews,
                key = { it.id }
            ) { review ->
                ReviewCard(
                    review = review,
                    onClick = { selectedReview = review }
                )
            }
        }
    }

    selectedReview?.let { review ->
        ReviewDetailSheet(
            review = review,
            onDismissRequest = { selectedReview = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewCard(
    review: TmdbReview,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val focus = LocalCardFocusStyle.current.card(shape)
    ElevatedCard(
        onClick = onClick,
        modifier = focus.container
            .then(focus.art)
            .width(300.dp)
            .height(212.dp),
        shape = shape,
        colors = CardDefaults.elevatedCardColors(containerColor = AppColors.Surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            ReviewAuthorRow(review = review, compact = true)

            Spacer(modifier = Modifier.height(12.dp))

            Box(modifier = Modifier.weight(1f)) {
                Text(
                    text = review.content.trim(),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = Color.White.copy(alpha = 0.78f),
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(28.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, AppColors.Surface)
                            )
                        )
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(Res.string.detail_reviews_read_full),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.BlueLight
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = AppColors.BlueLight,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ReviewAuthorRow(
    review: TmdbReview,
    compact: Boolean = false
) {
    val avatarSize = if (compact) 38.dp else 44.dp

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(avatarSize)
                .clip(CircleShape)
                .background(AppColors.SurfaceRaised),
            contentAlignment = Alignment.Center
        ) {
            val avatarUrl = review.avatarUrl
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = review.displayName,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text(
                    text = review.displayName.firstOrNull()?.uppercase() ?: "?",
                    color = Color.White,
                    fontSize = if (compact) 15.sp else 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = review.displayName,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            review.formattedDate()?.let { date ->
                Text(
                    text = date,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.5f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        review.rating?.let { rating ->
            Spacer(modifier = Modifier.width(8.dp))
            RatingChip(rating = rating)
        }
    }
}

@Composable
private fun RatingChip(rating: Double) {
    val accent = ratingColor(rating)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.16f))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Star,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = stringResource(Res.string.detail_reviews_rating, rating.formatRating()),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = accent
        )
    }
}

private fun ratingColor(rating: Double): Color = when {
    rating >= 7.0 -> AppColors.Success
    rating >= 5.0 -> AppColors.Amber
    else -> AppColors.Red
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewDetailSheet(
    review: TmdbReview,
    onDismissRequest: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = AppColors.SurfaceNavyDim,
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    ReviewAuthorRow(review = review)
                }
                IconButton(onClick = onDismissRequest) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = review.content,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                color = Color.White.copy(alpha = 0.9f),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
            )
        }
    }
}

private val REVIEW_MONTHS = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
)

/** Formats an ISO date (yyyy-MM-dd...) as "MMM d, yyyy". */
private fun TmdbReview.formattedDate(): String? {
    val raw = createdAt?.takeIf { it.length >= 10 } ?: return null
    val parts = raw.substring(0, 10).split('-')
    if (parts.size != 3) return null
    val year = parts[0].toIntOrNull() ?: return null
    val month = parts[1].toIntOrNull()?.takeIf { it in 1..12 } ?: return null
    val day = parts[2].toIntOrNull()?.takeIf { it in 1..31 } ?: return null
    return "${REVIEW_MONTHS[month - 1]} $day, $year"
}

private fun Double.formatRating(): String =
    if (this % 1.0 == 0.0) toInt().toString() else toString()
