package com.jellycine.app.ui.screens.dashboard

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*

@Stable
internal class TvDashboardFocusState(
    val sidebar: FocusRequester,
    val homeHeader: FocusRequester,
    val homeHeaderEnd: FocusRequester,
    val homeContent: FocusRequester
) {
    private var homeReturnRequester: FocusRequester? = null

    fun updateHomeReturnFocus(focusRequester: FocusRequester) {
        homeReturnRequester = focusRequester
    }

    fun requestHomeReturnFocus(): Boolean {
        val target = homeReturnRequester ?: homeContent
        return runCatching {
            target.requestFocus()
            true
        }.getOrDefault(false)
    }
}

internal val LocalTvReturnFocus = compositionLocalOf<MutableState<String?>?> { null }

internal class TvReturnTarget(
    val modifier: Modifier,
    val markSelected: () -> Unit
)

@Composable
internal fun rememberTvReturnTarget(key: String): TvReturnTarget {
    val returnKey = LocalTvReturnFocus.current
    val focusRequester = remember { FocusRequester() }
    val isReturning = remember(key) { returnKey?.value == key }
    if (isReturning) {
        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
            withFrameNanos {}
            focusRequester.requestFocus()
            returnKey?.value = null
        }
    }
    return TvReturnTarget(
        modifier = Modifier.focusRequester(focusRequester),
        markSelected = { returnKey?.value = key }
    )
}

@Composable
internal fun rememberTvDashboardFocusState(): TvDashboardFocusState {
    val sidebar = remember { FocusRequester() }
    val homeHeader = remember { FocusRequester() }
    val homeHeaderEnd = remember { FocusRequester() }
    val homeContent = remember { FocusRequester() }
    return remember(sidebar, homeHeader, homeHeaderEnd, homeContent) {
        TvDashboardFocusState(
            sidebar = sidebar,
            homeHeader = homeHeader,
            homeHeaderEnd = homeHeaderEnd,
            homeContent = homeContent
        )
    }
}