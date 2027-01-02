package com.jellycine.ui.components.common

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.*
import com.jellycine.data.repository.*
import com.jellycine.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun ProfileBadge(
    mediaRepository: MediaRepository,
    authRepository: AuthRepository,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fallbackImageUrl: String? = null
) {
    val session by authRepository.observeActiveSession()
        .collectAsState(initial = authRepository.getActiveSessionSnapshot())
    var imageUrl by remember(session.activeServerId, session.username) { mutableStateOf<String?>(null) }
    var imageHeaders by remember(session.activeServerId, session.username) { mutableStateOf(emptyMap<String, String>()) }
    LaunchedEffect(session.activeServerId, session.username) {
        imageHeaders = mediaRepository.getImageAuthHeaders()
        imageUrl = mediaRepository.getUserProfileImageUrl()?.takeIf { it.isNotBlank() }
    }
    UserProfileAvatar(
        imageUrl = imageUrl ?: fallbackImageUrl,
        serverTypeRaw = session.serverType,
        onClick = onClick,
        modifier = modifier.size(34.dp),
        imageHeaders = imageHeaders
    )
}

@Composable
fun UserProfileAvatar(
    imageUrl: String?,
    serverTypeRaw: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    imageHeaders: Map<String, String> = emptyMap()
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.1f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        ProfileImageLoader(
            imageUrl = imageUrl,
            serverTypeRaw = serverTypeRaw,
            modifier = Modifier.fillMaxSize(),
            imageHeaders = imageHeaders
        )
    }
}

@Composable
fun ProfileImageLoader(
    imageUrl: String?,
    serverTypeRaw: String? = null,
    modifier: Modifier = Modifier,
    imageHeaders: Map<String, String> = emptyMap(),
    shape: Shape = CircleShape
) {
    val context = LocalPlatformContext.current
    var hasError by remember { mutableStateOf(false) }
    val profileRequest = remember(imageUrl, imageHeaders) {
        imageUrl?.takeIf { it.isNotBlank() }?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .httpHeaders(
                    NetworkHeaders.Builder().apply {
                        imageHeaders.forEach { (name, value) -> set(name, value) }
                    }.build()
                )
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .crossfade(300)
                .build()
        }
    }

    LaunchedEffect(profileRequest) {
        hasError = false
    }
    val avatarImage = profileRequest == null || hasError
    val placeholderRes = remember(serverTypeRaw) {
        when {
            serverTypeRaw.equals("EMBY", ignoreCase = true) -> Res.drawable.ic_emby_placeholder
            else -> Res.drawable.ic_jellyfin_placeholder
        }
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        if (avatarImage) {
            Image(
                painter = painterResource(placeholderRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(0.62f)
            )
        } else {
            AsyncImage(
                model = profileRequest,
                contentDescription = stringResource(Res.string.settings_profile_picture),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape),
                onError = {
                    hasError = true
                }
            )
        }
    }
}
