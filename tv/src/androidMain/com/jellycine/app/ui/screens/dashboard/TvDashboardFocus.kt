package com.jellycine.app.ui.screens.dashboard

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.first

@Stable
internal class TvDashboardFocusState(
    val sidebar: FocusRequester,
    val homeHeader: FocusRequester,
    val homeContent: FocusRequester
) {
    private var homeReturnRequester: FocusRequester? = null

    fun updateHomeReturnFocus(focusRequester: FocusRequester) {
        homeReturnRequester = focusRequester
    }

    fun requestHomeReturnFocus(): Boolean {
        val target = homeReturnRequester ?: homeContent
        return runCatching { target.requestFocus(FocusDirection.Enter) }.getOrDefault(false)
    }
}

internal val LocalTvReturnFocus = compositionLocalOf<MutableState<String?>?> { null }

internal class TvReturnTarget(
    val modifier: Modifier,
    val markSelected: () -> Unit
)

@Composable
internal fun rememberTvReturnTarget(
    key: String,
    focusRequester: FocusRequester = remember { FocusRequester() },
    returnKey: MutableState<String?>? = LocalTvReturnFocus.current
): TvReturnTarget {
    val isReturning = remember(key) { returnKey?.value == key }
    if (isReturning) {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(Unit) {
            lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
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
    val homeContent = remember { FocusRequester() }
    return remember(sidebar, homeHeader, homeContent) {
        TvDashboardFocusState(
            sidebar = sidebar,
            homeHeader = homeHeader,
            homeContent = homeContent
        )
    }
}