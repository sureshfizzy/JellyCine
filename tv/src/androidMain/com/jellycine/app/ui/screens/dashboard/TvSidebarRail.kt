package com.jellycine.app.ui.screens.dashboard

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.jellycine.data.model.PersistedHomeSnapshot
import com.jellycine.data.repository.*
import com.jellycine.shared.R
import com.jellycine.ui.components.common.ProfileImageLoader

internal val TvNavInset = 32.dp

private val ItemShape = RoundedCornerShape(percent = 50)

internal sealed class DashboardDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    data object Profile : DashboardDestination(
        route = "dashboard_profile",
        labelRes = R.string.profile,
        selectedIcon = Icons.Rounded.Person,
        unselectedIcon = Icons.Rounded.Person
    )

    data object Home : DashboardDestination(
        route = "dashboard_home",
        labelRes = R.string.home,
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Rounded.Home
    )

    data object Library : DashboardDestination(
        route = "dashboard_library",
        labelRes = R.string.dashboard_discover,
        selectedIcon = Icons.Rounded.Explore,
        unselectedIcon = Icons.Rounded.Explore
    )

    data object Search : DashboardDestination(
        route = "dashboard_search",
        labelRes = R.string.search,
        selectedIcon = Icons.Rounded.Search,
        unselectedIcon = Icons.Rounded.Search
    )

    data object Favorites : DashboardDestination(
        route = "dashboard_favorites",
        labelRes = R.string.favorites,
        selectedIcon = Icons.Rounded.Favorite,
        unselectedIcon = Icons.Rounded.FavoriteBorder
    )

    data object Memory : DashboardDestination(
        route = "dashboard_memory",
        labelRes = R.string.dashboard_memory,
        selectedIcon = Icons.Rounded.CalendarMonth,
        unselectedIcon = Icons.Rounded.CalendarMonth
    )

    data object Settings : DashboardDestination(
        route = "dashboard_settings",
        labelRes = R.string.settings,
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Rounded.Settings
    )
}

internal fun onlineDestinations(): List<DashboardDestination> = listOf(
    DashboardDestination.Profile,
    DashboardDestination.Search,
    DashboardDestination.Home,
    DashboardDestination.Library,
    DashboardDestination.Favorites,
    DashboardDestination.Memory,
    DashboardDestination.Settings
)

internal fun offlineDestinations(): List<DashboardDestination> = listOf(
    DashboardDestination.Profile,
    DashboardDestination.Home,
    DashboardDestination.Settings
)

@Composable
internal fun TvSidebarRail(
    destinations: List<DashboardDestination>,
    currentRoute: String,
    entryFocusRequester: FocusRequester? = null,
    onMoveRight: () -> Unit,
    onDestinationSelected: (DashboardDestination) -> Unit,
    onRailFocusChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var railHasFocus by remember { mutableStateOf(false) }
    val currentItemRequester = entryFocusRequester ?: remember { FocusRequester() }
    val openFraction by animateFloatAsState(
        targetValue = if (railHasFocus) 1f else 0f,
        label = "tv_sidebar_open"
    )
    val item: @Composable (DashboardDestination) -> Unit = { destination ->
        TvSidebarItem(
            destination = destination,
            isSelected = currentRoute == destination.route,
            focusRequester = currentItemRequester.takeIf { currentRoute == destination.route },
            showLabel = railHasFocus,
            openFraction = openFraction,
            onMoveRight = onMoveRight,
            onClick = { onDestinationSelected(destination) }
        )
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(lerp(56.dp, 340.dp, openFraction))
            .background(
                Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.87f + 0.13f * openFraction),
                    0.4f to Color.Black.copy(alpha = 0.67f + 0.31f * openFraction),
                    0.65f to Color.Black.copy(alpha = 0.4f + 0.36f * openFraction),
                    1f to Color.Transparent
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(start = 6.dp, top = lerp(14.dp, 10.dp, openFraction), bottom = 22.dp)
                .width(lerp(32.dp, 160.dp, openFraction))
                .onFocusChanged {
                    railHasFocus = it.hasFocus
                    onRailFocusChanged(it.hasFocus)
                }
                .focusProperties {
                    onEnter = {
                        if (requestedFocusDirection == FocusDirection.Up ||
                            requestedFocusDirection == FocusDirection.Down
                        ) {
                            cancelFocusChange()
                        } else {
                            runCatching { currentItemRequester.requestFocus() }
                        }
                    }
                }
                .focusGroup()
        ) {
            item(DashboardDestination.Profile)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
            ) {
                destinations
                    .filter { it != DashboardDestination.Profile && it != DashboardDestination.Settings }
                    .forEach { item(it) }
            }
            item(DashboardDestination.Settings)
        }
    }
}

@Composable
private fun TvSidebarItem(
    destination: DashboardDestination,
    isSelected: Boolean,
    focusRequester: FocusRequester?,
    showLabel: Boolean,
    openFraction: Float,
    onMoveRight: () -> Unit,
    onClick: () -> Unit
) {
    var isFocused by remember(destination.route) { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1f,
        label = "tv_sidebar_item_scale"
    )
    val contentColor = when {
        isFocused -> Color.Black
        isSelected -> Color.White
        else -> Color.White.copy(alpha = 0.58f)
    }

    Row(
        modifier = Modifier
            .then(
                if (focusRequester != null) {
                    Modifier.focusRequester(focusRequester)
                } else {
                    Modifier
                }
            )
            .fillMaxWidth()
            .height(lerp(32.dp, 40.dp, openFraction))
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(ItemShape)
            .background(
                when {
                    isFocused -> Color.White
                    isSelected -> Color.White.copy(alpha = 0.15f)
                    else -> Color.Transparent
                }
            )
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.DirectionRight) {
                    onMoveRight()
                    true
                } else {
                    false
                }
            }
            .onFocusChanged { state ->
                isFocused = state.isFocused
            }
            .clickable(onClick = onClick)
            .padding(horizontal = lerp(7.dp, 9.dp, openFraction)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (destination == DashboardDestination.Profile) {
            TvSidebarProfile(
                showLabel = showLabel,
                imageSize = lerp(24.dp, 28.dp, openFraction),
                contentColor = contentColor
            )
        } else {
            Icon(
                imageVector = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
                contentDescription = stringResource(destination.labelRes),
                tint = contentColor,
                modifier = Modifier.size(lerp(18.dp, 22.dp, openFraction))
            )
            if (showLabel) {
                Text(
                    text = stringResource(destination.labelRes),
                    color = contentColor,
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
private fun TvSidebarProfile(
    showLabel: Boolean,
    imageSize: Dp,
    contentColor: Color
) {
    val context = LocalContext.current
    val authRepository = remember { AuthRepositoryProvider.getInstance(context) }
    val mediaRepository = remember { MediaRepositoryProvider.getInstance(context) }
    val session by authRepository.observeActiveSession().collectAsState(
        initial = authRepository.getActiveSessionSnapshot()
    )
    val persistedSnapshot = remember(session.activeServerId) {
        mediaRepository.getPersistedHomeSnapshot()
    }

    Box(
        modifier = Modifier
            .requiredSize(imageSize)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.1f))
    ) {
        ProfileImageLoader(
            imageUrl = session.profileImageUrl(persistedSnapshot),
            serverTypeRaw = session.serverType,
            modifier = Modifier.fillMaxSize()
        )
    }
    if (showLabel) {
        Column {
            Text(
                text = session.username?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.profile),
                color = contentColor,
                fontSize = 14.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.settings_change_user),
                color = contentColor.copy(alpha = 0.65f),
                fontSize = 10.5.sp,
                lineHeight = 13.sp,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

internal fun ActiveSessionSnapshot.profileImageUrl(persisted: PersistedHomeSnapshot?): String? =
    savedServers.firstOrNull { it.id == activeServerId }?.profileImageUrl
        ?: persisted?.profileImageUrl
