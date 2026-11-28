package com.jellycine.app.ui.screens.detail

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.jellycine.data.repository.*
import com.jellycine.player.preferences.PlayerPreferences
import com.jellycine.preferences.Preferences
import com.jellycine.ui.components.common.LocalCardFocusStyle
import com.jellycine.ui.screens.detail.DetailScreenContainer as SharedDetailScreenContainer
import com.jellycine.ui.screens.detail.PersonScreenContainer as SharedPersonScreenContainer

private class TvDetailDependencies(
    val mediaRepository: MediaRepository,
    val authRepository: AuthRepository,
    val preferences: Preferences,
    val platform: TvDetailPlatform
)

@Composable
private fun rememberTvDetailDependencies(): TvDetailDependencies {
    val context = LocalContext.current
    return remember(context) {
        val mediaRepository = MediaRepositoryProvider.getInstance(context)
        val authRepository = AuthRepositoryProvider.getInstance(context)
        val preferences = Preferences(context)
        TvDetailDependencies(
            mediaRepository = mediaRepository,
            authRepository = authRepository,
            preferences = preferences,
            platform = TvDetailPlatform(
                context = context,
                mediaRepository = mediaRepository,
                authRepository = authRepository,
                preferences = preferences,
                playerPreferences = PlayerPreferences(context),
                seerrRepository = SeerrRepository(context.applicationContext)
            )
        )
    }
}

@Composable
fun DetailScreenContainer(
    itemId: String,
    forceMergeVersions: Boolean = false,
    onBackPressed: () -> Unit = {},
    onNavigateToDetail: (String) -> Unit = {},
    onNavigateToPerson: (String) -> Unit = {}
) {
    val dependencies = rememberTvDetailDependencies()
    SharedDetailScreenContainer(
        itemId = itemId,
        mediaRepository = dependencies.mediaRepository,
        authRepository = dependencies.authRepository,
        preferences = dependencies.preferences,
        platform = dependencies.platform,
        forceMergeVersions = forceMergeVersions,
        onBackPressed = onBackPressed,
        onNavigateToDetail = onNavigateToDetail,
        onNavigateToPerson = onNavigateToPerson
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PersonScreenContainer(
    personId: String,
    onBackPressed: () -> Unit = {},
    onItemClick: (String) -> Unit = {}
) {
    val dependencies = rememberTvDetailDependencies()
    val focusStyle = remember { TvCardFocusStyle() }
    CompositionLocalProvider(
        LocalCardFocusStyle provides focusStyle,
        LocalIndication provides NoIndication,
        LocalBringIntoViewSpec provides LowPivotBringIntoViewSpec
    ) {
        SharedPersonScreenContainer(
            personId = personId,
            mediaRepository = dependencies.mediaRepository,
            authRepository = dependencies.authRepository,
            platform = dependencies.platform,
            preferences = dependencies.preferences,
            onBackPressed = onBackPressed,
            onItemClick = onItemClick
        )
    }
}
