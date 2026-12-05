package com.jellycine.ui.screens.detail

import com.jellycine.ui.components.common.LocalCardFocusStyle
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.foundation.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import com.jellycine.data.model.*
import com.jellycine.data.repository.MediaRepository
import com.jellycine.preferences.Preferences
import androidx.compose.ui.text.intl.Locale
import com.jellycine.resources.*
import com.jellycine.ui.theme.AppColors

@Composable
fun trailerLanguage(preferences: Preferences): String {
    val selected by preferences.trailerLanguage()
        .collectAsState(initial = preferences.getTrailerLanguage())
    val appLanguage = Locale.current.language
    return when {
        selected != Preferences.TRAILER_LANGUAGE_APP -> selected
        appLanguage == "en" -> ""
        else -> appLanguage
    }
}

@Composable
fun TrailersExtrasSection(
    item: BaseItemDto,
    isSeerDetail: Boolean,
    mediaRepository: MediaRepository,
    onExtraClick: (String, String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var extras by remember(item.id) {
        mutableStateOf(if (isSeerDetail) item.extras.orEmpty() else emptyList())
    }

    LaunchedEffect(item.id, isSeerDetail) {
        extras = if (isSeerDetail) {
            item.extras.orEmpty()
        } else {
            mediaRepository.getTmdbExtras(item)
        }
    }

    if (extras.size < 2) return
    val focusStyle = LocalCardFocusStyle.current

    Column(modifier = modifier.then(focusStyle.section())) {
        Text(
            text = stringResource(Res.string.detail_trailers_and_extras),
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
            itemsIndexed(
                items = extras,
                key = { index, extra -> "${extra.url}_$index" }
            ) { _, extra ->
                ExtraCard(
                    extra = extra,
                    onClick = { onExtraClick(extra.url, extra.name) }
                )
            }
        }
    }
}

@Composable
private fun ExtraCard(
    extra: MediaExtra,
    onClick: () -> Unit
) {
    val focus = LocalCardFocusStyle.current.card(RoundedCornerShape(10.dp))
    Column(
        modifier = focus.container
            .width(208.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = focus.art
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(AppColors.SurfaceRaised),
            contentAlignment = Alignment.Center
        ) {
            if (!extra.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = extra.thumbnailUrl,
                    contentDescription = extra.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = extra.name,
            fontSize = 13.sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.Medium,
            lineHeight = 15.sp
        )

        Text(
            text = extra.type,
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.62f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 1.dp)
        )
    }
}