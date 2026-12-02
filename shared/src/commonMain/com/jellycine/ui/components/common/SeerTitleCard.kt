package com.jellycine.ui.components.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import com.jellycine.data.model.*
import com.jellycine.ui.theme.AppColors

@Composable
fun SeerTitleCard(
    item: SeerrRecommendationTitle,
    modifier: Modifier = Modifier,
    showSourceBadge: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val posterUrl = remember(item.posterUrl) { item.posterUrl?.takeIf { it.isNotBlank() } }

    val cardShape = RoundedCornerShape(10.dp)
    val focus = LocalCardFocusStyle.current.card(cardShape)
    val focusModifier = modifier.then(focus.container)
    val clickableModifier = if (onClick != null) focusModifier.clickable(onClick = onClick) else focusModifier

    Column(
        modifier = clickableModifier.width(116.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(
            modifier = focus.art
                .fillMaxWidth()
                .height(166.dp),
            shape = cardShape,
            colors = CardDefaults.cardColors(
                containerColor = AppColors.SurfaceRaised
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(cardShape)
            ) {
                if (!posterUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = posterUrl,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Movie,
                            contentDescription = item.title,
                            tint = Color.White.copy(alpha = 0.75f),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                when {
                    showSourceBadge && item.jellyfinMediaId.isNullOrBlank() -> {
                        SeerrTopBadges(
                            requestState = item.requestState,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                    }
                    item.requestState == SeerrRequestState.REQUESTED -> {
                        SeerrRequestBadge(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 4.dp, end = 6.dp)
                        )
                    }
                }

                item.roleLabel
                    ?.takeIf { it.isNotBlank() }
                    ?.let { roleLabel ->
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp),
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Black.copy(alpha = 0.72f)
                        ) {
                            Text(
                                text = roleLabel,
                                fontSize = 10.sp,
                                color = Color.White.copy(alpha = 0.92f),
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = item.title,
            fontSize = 12.sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.Medium,
            lineHeight = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        val subtitle = item.productionYear?.toString()
            ?: item.mediaType.replaceFirstChar { char -> char.titlecase() }

        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 1.dp)
            )
        }
    }
}
