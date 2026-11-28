package com.jellycine.app.ui.screens.detail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.jellycine.ui.screens.detail.DetailContentState

private val AccentColor = Color(0xFF0080FF)

@Composable
internal fun DetailActions(
    state: DetailContentState,
    primaryFocusRequester: FocusRequester,
    modifier: Modifier = Modifier
) {
    val primary = Modifier.focusRequester(primaryFocusRequester)

    Row(
        modifier = modifier.focusRow(primaryFocusRequester),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when {
            state.isSeerDetail -> SeerrActions(state = state, modifier = primary)

            state.item.type == "BoxSet" -> {
                FavoriteButton(state = state, modifier = primary, expanded = true)
                WatchedButton(state = state)
            }

            state.item.type == "Series" -> {
                WatchedButton(state = state, modifier = primary, expanded = true)
                if (state.hasTrailer) TrailerButton(state = state)
                FavoriteButton(state = state)
            }

            else -> {
                PlayButton(state = state, modifier = primary)
                if (state.hasTrailer) TrailerButton(state = state)
                WatchedButton(state = state)
                FavoriteButton(state = state)
            }
        }
    }
}

@Composable
private fun SeerrActions(state: DetailContentState, modifier: Modifier) {
    if (!state.extras.showSeerrRequestRow) {
        if (state.hasTrailer) TrailerButton(state = state, modifier = modifier, expanded = true)
        return
    }

    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .width(300.dp)
            .onFocusChanged { focused = it.hasFocus }
            .border(2.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(26.dp))
            .focusGroup()
            .padding(4.dp)
    ) {
        state.extras.SeerrRequestRow(
            modifier = Modifier.fillMaxWidth(),
            buttonHeight = 40.dp,
            hasTrailer = state.hasTrailer,
            onTrailerClick = state.playTrailer
        )
    }
}

@Composable
private fun PlayButton(state: DetailContentState, modifier: Modifier) {
    DetailActionButton(
        label = if (state.isPartiallyWatched) "Resume · ${state.playButtonText}" else state.playButtonText,
        onClick = state.play,
        modifier = modifier,
        expanded = true
    ) { tint ->
        if (state.isPartiallyWatched) {
            ResumeRing(progress = state.resumeProgress, tint = tint)
        } else {
            ActionIcon(Icons.Rounded.PlayArrow, tint)
        }
    }
}

@Composable
private fun TrailerButton(
    state: DetailContentState,
    modifier: Modifier = Modifier,
    expanded: Boolean = false
) {
    DetailActionButton(
        label = "Trailer",
        onClick = state.playTrailer,
        modifier = modifier,
        expanded = expanded
    ) { tint ->
        ActionIcon(Icons.Rounded.LocalMovies, tint)
    }
}

@Composable
private fun WatchedButton(
    state: DetailContentState,
    modifier: Modifier = Modifier,
    expanded: Boolean = false
) {
    DetailActionButton(
        label = if (state.isWatched) "Watched" else "Mark Watched",
        onClick = state.toggleWatched,
        modifier = modifier,
        expanded = expanded,
        active = state.isWatched
    ) { tint ->
        ActionIcon(Icons.Rounded.Check, tint)
    }
}

@Composable
private fun FavoriteButton(
    state: DetailContentState,
    modifier: Modifier = Modifier,
    expanded: Boolean = false
) {
    DetailActionButton(
        label = if (state.isFavorite) "Favorited" else "Favorite",
        onClick = state.toggleFavorite,
        modifier = modifier,
        expanded = expanded,
        active = state.isFavorite
    ) { tint ->
        ActionIcon(
            if (state.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            tint
        )
    }
}

@Composable
private fun DetailActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    active: Boolean = false,
    icon: @Composable (Color) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val showLabel = expanded || focused
    val contentColor = if (focused) Color.Black else Color.White

    Row(
        modifier = modifier
            .then(focusLift(focused))
            .onFocusChanged { focused = it.isFocused }
            .clip(CircleShape)
            .background(if (focused) Color.White else Color.White.copy(alpha = 0.14f))
            .clickable(onClickLabel = label, onClick = onClick)
            .height(40.dp)
            .widthIn(min = 40.dp)
            .padding(horizontal = if (showLabel) 14.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon(if (active && !focused) AccentColor else contentColor)
        if (showLabel) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ActionIcon(imageVector: ImageVector, tint: Color) {
    Icon(
        imageVector = imageVector,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(20.dp)
    )
}

@Composable
private fun ResumeRing(progress: Float, tint: Color) {
    Box(
        modifier = Modifier.size(26.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(1.5.dp)
        ) {
            val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(color = tint.copy(alpha = 0.2f), style = stroke)
            drawArc(
                color = AccentColor,
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                style = stroke
            )
        }
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(15.dp)
        )
    }
}
