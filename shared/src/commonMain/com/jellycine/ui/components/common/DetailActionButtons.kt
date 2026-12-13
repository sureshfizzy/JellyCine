package com.jellycine.ui.components.common

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.jellycine.data.model.SeerrRequestState
import com.jellycine.resources.*
import com.jellycine.ui.theme.AppColors
import org.jetbrains.compose.resources.*

enum class DetailDownloadActionState {
    Idle,
    Downloading,
    Queued,
    Completed,
    Paused,
    Unavailable
}

@Composable
fun DetailPlayActionButton(
    text: String,
    isPartiallyWatched: Boolean,
    resumeProgress: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isPartiallyWatched) AppColors.Surface else Color.White,
            contentColor = Color.Black
        ),
        contentPadding = PaddingValues(0.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val progressFraction = resumeProgress.coerceIn(0f, 1f)

            if (isPartiallyWatched) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction)
                        .background(Color.White)
                )
            }

            DetailPlayActionButtonContent(
                text = text,
                isPartiallyWatched = isPartiallyWatched,
                iconTint = if (isPartiallyWatched) Color.White else Color.Black,
                textColor = if (isPartiallyWatched) Color.White else Color.Black,
                modifier = Modifier.fillMaxSize()
            )

            if (isPartiallyWatched) {
                DetailPlayActionButtonContent(
                    text = text,
                    isPartiallyWatched = true,
                    iconTint = Color.Black,
                    textColor = Color.Black,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            clipRect(right = size.width * progressFraction) {
                                this@drawWithContent.drawContent()
                            }
                        }
                )
            }
        }
    }
}

@Composable
private fun DetailPlayActionButtonContent(
    text: String,
    isPartiallyWatched: Boolean,
    iconTint: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isPartiallyWatched) {
            Icon(
                painter = painterResource(Res.drawable.ic_resume_playback),
                contentDescription = stringResource(Res.string.detail_continue_playback),
                modifier = Modifier.size(22.dp),
                tint = iconTint
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = stringResource(Res.string.play),
                modifier = Modifier.size(22.dp),
                tint = iconTint
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = textColor
        )
    }
}

@Composable
fun DetailDownloadActionButton(
    state: DetailDownloadActionState,
    progress: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconOnly: Boolean = false
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = AppColors.Surface,
            contentColor = Color.White
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
    ) {
        AnimatedContent(
            targetState = state,
            transitionSpec = {
                fadeIn(animationSpec = tween(220)) togetherWith
                    fadeOut(animationSpec = tween(180))
            },
            label = "download_button_state"
        ) { targetState ->
            when (targetState) {
                DetailDownloadActionState.Downloading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(
                            progress = { progress.coerceIn(0f, 0.99f) },
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = AppColors.Sky
                        )
                        if (!iconOnly) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${(progress * 100).toInt()}%",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                DetailDownloadActionState.Queued -> {
                    DetailDownloadLabelContent(
                        icon = Icons.Rounded.Download,
                        label = stringResource(Res.string.downloads_status_queued),
                        iconOnly = iconOnly
                    )
                }

                DetailDownloadActionState.Completed -> {
                    DetailDownloadLabelContent(
                        icon = Icons.Rounded.CheckCircle,
                        label = stringResource(Res.string.downloads_status_downloaded),
                        fontSize = 12.sp,
                        tint = AppColors.Success,
                        textColor = AppColors.Success,
                        iconOnly = iconOnly
                    )
                }

                DetailDownloadActionState.Paused -> {
                    DetailDownloadLabelContent(
                        icon = Icons.Rounded.PauseCircle,
                        label = stringResource(Res.string.downloads_status_paused),
                        tint = AppColors.Amber,
                        iconOnly = iconOnly
                    )
                }

                DetailDownloadActionState.Unavailable -> {
                    DetailDownloadLabelContent(
                        icon = Icons.Rounded.Download,
                        label = stringResource(Res.string.settings_unavailable),
                        iconOnly = iconOnly
                    )
                }

                DetailDownloadActionState.Idle -> {
                    DetailDownloadLabelContent(
                        icon = Icons.Rounded.Download,
                        label = stringResource(Res.string.downloads_action_download),
                        iconOnly = iconOnly
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailDownloadLabelContent(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    iconSize: androidx.compose.ui.unit.Dp = 18.dp,
    fontSize: androidx.compose.ui.unit.TextUnit = 14.sp,
    tint: Color = Color.White,
    textColor: Color = Color.White,
    iconOnly: Boolean = false
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            modifier = Modifier.size(iconSize),
            tint = tint
        )
        if (!iconOnly) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = fontSize,
                fontWeight = FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun Modifier.chipLift(enabled: Boolean, focused: Boolean): Modifier {
    if (!enabled) return this
    val scale by animateFloatAsState(if (focused) 1.06f else 1f)
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun SeerrRequestActionButton(
    requestState: SeerrRequestState,
    isBusy: Boolean,
    busyLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    chipStyle: Boolean = false
) {
    val isRequested = requestState == SeerrRequestState.REQUESTED
    var focused by remember { mutableStateOf(false) }
    val chipFocused = chipStyle && focused
    Button(
        onClick = { if (!isRequested && !isBusy) onClick() },
        enabled = chipStyle || (!isRequested && !isBusy),
        modifier = modifier
            .chipLift(chipStyle, focused)
            .onFocusChanged { focused = it.hasFocus },
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = when {
                isRequested -> AppColors.Surface
                chipStyle && !chipFocused -> Color.White.copy(alpha = 0.14f)
                else -> Color.White
            },
            contentColor = when {
                isRequested -> Color.White
                chipStyle && !chipFocused -> Color.White
                else -> Color.Black
            },
            disabledContainerColor = AppColors.Surface,
            disabledContentColor = Color.White.copy(alpha = 0.86f)
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
    ) {
        when {
            isBusy -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = AppColors.Sky
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = busyLabel,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            isRequested -> {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = stringResource(Res.string.detail_seerr_requested),
                    modifier = Modifier.size(20.dp),
                    tint = AppColors.SkyLight
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.detail_seerr_requested),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            else -> {
                Icon(
                    imageVector = Icons.Rounded.AddCircle,
                    contentDescription = stringResource(Res.string.detail_seerr_request),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.detail_seerr_request),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SeerrRequestButtonRow(
    requestState: SeerrRequestState,
    isBusy: Boolean,
    busyLabel: String,
    onRequestClick: () -> Unit,
    hasTrailer: Boolean,
    onTrailerClick: () -> Unit,
    buttonHeight: Dp,
    modifier: Modifier = Modifier,
    chipStyle: Boolean = false
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SeerrRequestActionButton(
            requestState = requestState,
            isBusy = isBusy,
            busyLabel = busyLabel,
            onClick = onRequestClick,
            modifier = Modifier
                .weight(1f)
                .height(buttonHeight),
            chipStyle = chipStyle
        )
        if (hasTrailer) {
            DetailTrailerButton(
                onClick = onTrailerClick,
                size = buttonHeight,
                chipStyle = chipStyle
            )
        }
    }
}

@Composable
fun FavoriteActionButton(
    isFavorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.size(size),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = AppColors.Surface,
            contentColor = Color.White
        ),
        contentPadding = PaddingValues(0.dp)
    ) {
        Icon(
            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = if (isFavorite) {
                stringResource(Res.string.detail_unfavorite)
            } else {
                stringResource(Res.string.favorite)
            },
            modifier = Modifier.size(20.dp),
            tint = if (isFavorite) AppColors.Danger else Color.White
        )
    }
}

@Composable
fun DetailTrailerButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    chipStyle: Boolean = false
) {
    var focused by remember { mutableStateOf(false) }
    val chipFocused = chipStyle && focused
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .size(size)
            .chipLift(chipStyle, focused)
            .onFocusChanged { focused = it.hasFocus },
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, if (chipStyle) Color.Transparent else Color.White.copy(alpha = 0.18f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = when {
                chipFocused -> Color.White
                chipStyle -> Color.White.copy(alpha = 0.14f)
                else -> AppColors.Surface
            },
            contentColor = if (chipFocused) Color.Black else Color.White
        ),
        contentPadding = PaddingValues(0.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.LocalMovies,
            contentDescription = stringResource(Res.string.detail_play_trailer),
            modifier = Modifier.size(22.dp),
            tint = if (chipFocused) Color.Black else Color.White
        )
    }
}