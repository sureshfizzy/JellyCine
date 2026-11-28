package com.jellycine.ui.screens.detail

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.*
import com.jellycine.ui.components.common.*

@Composable
internal fun ActionSection(
    screenWidthDp: Dp,
    useTabletLayout: Boolean,
    buttonHeight: Dp,
    playButtonText: String?,
    isPartiallyWatched: Boolean,
    resumeProgress: Float,
    isFavorite: Boolean,
    hasTrailer: Boolean,
    extras: DetailExtras,
    onPlayClick: () -> Unit,
    onTrailerClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSeries: Boolean = false
) {
    val iconOnlyDownload = !useTabletLayout

    Row(
        modifier = modifier
            .fillMaxWidth(
                detailActionWidth(
                    screenWidthDp,
                    useTabletLayout = useTabletLayout
                )
            )
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (playButtonText != null) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(buttonHeight)
                    .clip(RoundedCornerShape(24.dp))
            ) {
                DetailPlayActionButton(
                    text = playButtonText,
                    isPartiallyWatched = isPartiallyWatched,
                    resumeProgress = resumeProgress,
                    onClick = onPlayClick,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            ShimmerEffect(
                modifier = Modifier
                    .weight(1f)
                    .height(buttonHeight),
                cornerRadius = 24f
            )
        }

        if (extras.supportsDownload) {
            Box(
                modifier = Modifier
                    .then(
                        if (iconOnlyDownload) {
                            Modifier.size(buttonHeight)
                        } else {
                            Modifier
                                .weight(1f)
                                .height(buttonHeight)
                        }
                    )
            ) {
                if (isSeries) {
                    extras.SeriesDownloadAction(
                        buttonHeight = buttonHeight,
                        iconOnly = iconOnlyDownload
                    )
                } else {
                    extras.ItemDownloadAction(
                        buttonHeight = buttonHeight,
                        iconOnly = iconOnlyDownload
                    )
                }
            }
        }

        if (hasTrailer) {
            DetailTrailerButton(
                onClick = onTrailerClick,
                size = buttonHeight
            )
        }

        if (!isSeries && extras.canSearchSubtitles) {
            extras.SubtitleSearchAction(size = buttonHeight)
        }

        FavoriteActionButton(
            isFavorite = isFavorite,
            onClick = onFavoriteClick,
            size = buttonHeight
        )
    }
}
