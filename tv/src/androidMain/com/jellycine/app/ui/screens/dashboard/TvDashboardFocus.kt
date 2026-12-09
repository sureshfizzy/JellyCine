package com.jellycine.app.ui.screens.dashboard

import androidx.compose.foundation.relocation.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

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
    val bringIntoView = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val labelSpace = with(LocalDensity.current) { 72.dp.toPx() }
    if (isReturning) {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(Unit) {
            runCatching { focusRequester.requestFocus() }
            lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
            focusRequester.requestFocus()
            withFrameNanos {}
            focusRequester.requestFocus()
            returnKey?.value = null
            delay(300)
            bringIntoView.bringIntoView(Rect(0f, 0f, size.width.toFloat(), size.height + labelSpace))
        }
    }
    return TvReturnTarget(
        modifier = Modifier
            .focusRequester(focusRequester)
            .bringIntoViewRequester(bringIntoView)
            .onSizeChanged { size = it },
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