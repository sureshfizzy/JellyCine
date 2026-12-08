package com.jellycine.app.ui.screens.dashboard.media

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.jellycine.data.model.*
import com.jellycine.data.repository.*
import com.jellycine.preferences.Preferences
import com.jellycine.util.image.disableEmbyPosterEnhancers
import com.jellycine.ui.screens.dashboard.media.ViewAllScreen as SharedViewAllScreen

/** Android entry point for the shared View All screen. */
@Composable
fun ViewAllScreen(
    contentType: ContentType,
    parentId: String? = null,
    title: String = "",
    genreId: String? = null,
    initialGenre: String? = null,
    onBackPressed: () -> Unit,
    onItemClick: (BaseItemDto) -> Unit,
    onNavigateToViewAll: (String, String?, String) -> Unit
) {
    val context = LocalContext.current
    val preferences = remember { Preferences(context) }
    val mediaRepository = remember { MediaRepositoryProvider.getInstance(context) }
    val authRepository = remember { AuthRepositoryProvider.getInstance(context) }
    val awardsRepository = remember { AwardsRepositoryProvider.getInstance(context) }
    val seerr = remember(context) { SeerrRepository(context) }

    SharedViewAllScreen(
        mediaRepository = mediaRepository,
        authRepository = authRepository,
        contentType = contentType,
        parentId = parentId,
        title = title,
        genreId = genreId,
        initialGenre = initialGenre,
        disablePosterEnhancers = disableEmbyPosterEnhancers(),
        awardsRepository = awardsRepository,
        seerr = seerr,
        onBackPressed = onBackPressed,
        onItemClick = onItemClick,
        hideWatched = remember { preferences.isHideWatchedEnabled() },
        libraryLayout = remember { preferences.getLibraryLayout() },
        carouselHeight = remember { preferences.getLibraryCarousel() },
        onNavigateToViewAll = onNavigateToViewAll
    )
}
