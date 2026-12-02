package com.jellycine.ui.components.common

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import com.jellycine.data.model.BaseItemDto
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.*
import com.jellycine.resources.*
import org.jetbrains.compose.resources.stringResource
import com.jellycine.ui.theme.AppColors

@Composable
fun WatchedIndicatorBadge(
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.size(20.dp),
        shape = RoundedCornerShape(10.dp),
        color = AppColors.Success
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = stringResource(Res.string.watched),
                tint = Color.White,
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

@Composable
fun WatchedActionButton(
    isWatched: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp
) {
    val visualSize = if (isWatched) size * 0.82f else size
    val iconSize = if (isWatched) size * 0.46f else size * 0.54f

    Box(
        modifier = modifier
            .size(size)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(visualSize),
            shape = RoundedCornerShape(visualSize / 2f),
            color = if (isWatched) AppColors.Success else Color.Transparent,
            border = BorderStroke(
                1.dp,
                if (isWatched) Color.Transparent else Color.White.copy(alpha = 0.22f)
            )
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = stringResource(
                        if (isWatched) Res.string.watched else Res.string.unwatched
                    ),
                    tint = Color.White,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    }
}

@Composable
fun BoxScope.PlaybackStateOverlay(
    item: BaseItemDto,
    progressColor: Color = AppColors.Red
) {
    val progress = item.playbackFraction()
    if (item.userData?.played == true) {
        WatchedIndicatorBadge(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
        )
    } else if (progress > 0f) {
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(3.dp),
            color = progressColor,
            trackColor = Color.White.copy(alpha = 0.2f)
        )
    }
}

@Composable
fun ResumeRing(
    progress: Float,
    tint: Color,
    modifier: Modifier = Modifier.size(26.dp),
    progressColor: Color = AppColors.Accent
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(1.5.dp)
        ) {
            val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(color = tint.copy(alpha = 0.2f), style = stroke)
            if (progress > 0f) {
                drawArc(
                    color = progressColor,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    style = stroke
                )
            }
        }
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.fillMaxSize(0.58f)
        )
    }
}
