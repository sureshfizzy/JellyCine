package com.jellycine.ui.components.common

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.jellycine.data.model.*

fun LazyListScope.seerTitleItems(
    items: List<SeerrRecommendationTitle>,
    onItemClick: (String) -> Unit
) {
    itemsIndexed(
        items = items,
        key = { index, item ->
            val itemId = item.jellyfinMediaId?.takeIf { it.isNotBlank() }
                ?: SeerrItemIds.detailId(tmdbId = item.tmdbId, mediaType = item.mediaType)
            "${itemId}_$index"
        }
    ) { _, item ->
        SeerTitleCard(
            item = item,
            onClick = {
                val itemId = item.jellyfinMediaId?.takeIf { it.isNotBlank() }
                    ?: SeerrItemIds.detailId(tmdbId = item.tmdbId, mediaType = item.mediaType)
                onItemClick(itemId)
            }
        )
    }
}

@Composable
fun SeerTitlesRow(
    title: String,
    items: List<SeerrRecommendationTitle>,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    topPadding: Dp = 24.dp,
    verticalSpacing: Dp = 12.dp,
    horizontalPadding: Dp = 0.dp,
    titleFontSize: TextUnit = 21.sp
) {
    if (items.isEmpty()) return
    val focusStyle = LocalCardFocusStyle.current

    Column(
        modifier = modifier.then(focusStyle.section()).padding(top = topPadding),
        verticalArrangement = Arrangement.spacedBy(verticalSpacing)
    ) {
        Text(
            text = title,
            fontSize = titleFontSize,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = horizontalPadding)
        )

        LazyRow(
            modifier = focusStyle.row(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = horizontalPadding + focusStyle.rowInset)
        ) {
            seerTitleItems(
                items = items,
                onItemClick = onItemClick
            )
        }
    }
}
