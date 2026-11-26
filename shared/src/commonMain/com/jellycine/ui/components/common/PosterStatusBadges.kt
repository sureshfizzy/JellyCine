package com.jellycine.ui.components.common

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.unit.dp
import com.jellycine.data.model.BaseItemDto

@Composable
fun BoxScope.PosterStatusBadges(item: BaseItemDto) {
    val itemCount = if (item.type == "Series") {
        item.userData?.unplayedItemCount
            ?: item.episodeCount?.takeIf { it > 0 }
            ?: item.recursiveItemCount?.takeIf { it > 0 }
            ?: item.childCount?.takeIf { it > 0 }
    } else {
        null
    }
    val isFullyWatched = item.type == "Series" && item.userData?.unplayedItemCount == 0

    itemCount?.takeIf { it > 0 }?.let { count ->
        PosterCountBadge(
            count = count,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 8.dp, end = 4.dp)
        )
    }

    if (isFullyWatched || (itemCount == null && item.userData?.played == true)) {
        WatchedIndicatorBadge(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
        )
    }
}