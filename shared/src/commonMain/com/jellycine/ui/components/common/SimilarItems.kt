package com.jellycine.ui.components.common

import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.jellycine.data.model.*
import com.jellycine.data.repository.MediaRepository
import com.jellycine.resources.*
import com.jellycine.util.image.*
import com.jellycine.ui.theme.AppColors

@Composable
fun SimilarItemsSection(
    similarItems: List<BaseItemDto>,
    mediaRepository: MediaRepository,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    seerrItems: List<SeerrRecommendationTitle> = emptyList(),
    showPlaybackState: Boolean = false
) {
    if (similarItems.isEmpty() && seerrItems.isEmpty()) return
    val sectionTitle = title ?: stringResource(Res.string.detail_similar_items_title)
    val focusStyle = LocalCardFocusStyle.current

    Column(
        modifier = modifier.then(focusStyle.section()).padding(top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = sectionTitle,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        LazyRow(
            modifier = focusStyle.row(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = focusStyle.rowInset)
        ) {
            itemsIndexed(
                items = similarItems,
                key = { index, similarItem ->
                    "${similarItem.id ?: "${similarItem.name}-${similarItem.type}"}_$index"
                }
            ) { _, similarItem ->
                SimilarTitleCard(
                    item = similarItem,
                    mediaRepository = mediaRepository,
                    showPlaybackState = showPlaybackState,
                    onClick = {
                        similarItem.id?.let(onItemClick)
                    }
                )
            }

            seerTitleItems(
                items = seerrItems,
                onItemClick = onItemClick
            )
        }
    }
}

@Composable
private fun SimilarTitleCard(
    item: BaseItemDto,
    mediaRepository: MediaRepository,
    showPlaybackState: Boolean,
    onClick: () -> Unit
) {
    val focus = LocalCardFocusStyle.current.card(RoundedCornerShape(10.dp))
    val imageItemId = remember(item.id, item.type, item.seriesId) {
        when {
            item.type == "Episode" && !item.seriesId.isNullOrBlank() -> item.seriesId
            else -> item.id
        }
    }
    val imageUrl = rememberImageUrl(
        itemId = imageItemId,
        imageType = "Primary",
        width = 320,
        height = 480,
        quality = 90,
        imageTag = item.imageTagFor(
            imageType = "Primary",
            targetItemId = imageItemId
        ),
        mediaRepository = mediaRepository
    )

    Column(
        modifier = focus.container
            .width(116.dp)
            .clickable(
                enabled = !item.id.isNullOrBlank(),
                onClick = onClick
            )
    ) {
        Card(
            modifier = focus.art
                .fillMaxWidth()
                .height(166.dp),
            shape = RoundedCornerShape(10.dp),
            colors = CardDefaults.cardColors(
                containerColor = AppColors.SurfaceRaised
            )
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                if (!imageUrl.isNullOrBlank()) {
                    JellyfinPosterImage(
                        imageUrl = imageUrl,
                        contentDescription = item.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Movie,
                        contentDescription = item.name,
                        tint = Color.White.copy(alpha = 0.4f),
                        modifier = Modifier.size(30.dp)
                    )
                }

                if (showPlaybackState) {
                    PlaybackStateOverlay(item = item)
                }
            }
        }

        Column(
            modifier = Modifier.padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = item.name ?: stringResource(Res.string.detail_similar_item_unknown),
                fontSize = 13.sp,
                lineHeight = 15.sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            val subtitle = item.productionYear?.toString()
                ?: item.type?.takeIf { it.isNotBlank() }

            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    lineHeight = 13.sp,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
