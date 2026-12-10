package com.jellycine.ui.components.common

import androidx.compose.ui.focus.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape

@Composable
fun containerWidthDp(): Dp {
    val density = LocalDensity.current
    val windowInfo = LocalWindowInfo.current
    return with(density) { windowInfo.containerSize.width.toDp() }
}

@Composable
fun containerHeightDp(): Dp {
    val density = LocalDensity.current
    val windowInfo = LocalWindowInfo.current
    return with(density) { windowInfo.containerSize.height.toDp() }
}

fun isTabletLayout(screenWidthDp: Dp): Boolean = screenWidthDp >= 600.dp

fun isTabletScreen(screenWidthDp: Dp, screenHeightDp: Dp): Boolean =
    minOf(screenWidthDp, screenHeightDp) >= 600.dp

fun isTabletDetailLayout(screenWidthDp: Dp, screenHeightDp: Dp): Boolean =
    isTabletLayout(screenWidthDp) && screenWidthDp > screenHeightDp

fun detailContentMaxWidth(
    screenWidthDp: Dp,
    horizontalPadding: Dp,
    useTabletLayout: Boolean = isTabletLayout(screenWidthDp)
): Dp? {
    return if (useTabletLayout) {
        (screenWidthDp - (horizontalPadding * 2)).coerceAtMost(780.dp)
    } else {
        null
    }
}

fun detailActionWidth(
    screenWidthDp: Dp,
    useTabletLayout: Boolean = isTabletLayout(screenWidthDp)
): Float = if (useTabletLayout) 0.40f else 1f

class CardFocusModifiers(
    val container: Modifier = Modifier,
    val art: Modifier = Modifier
)

interface CardFocusStyle {
    val rowInset: Dp get() = 0.dp
    val showsOverlayControls: Boolean get() = true

    @Composable
    fun section(): Modifier = Modifier

    @Composable
    fun row(fallback: FocusRequester = FocusRequester.Default): Modifier = Modifier

    @Composable
    fun card(shape: Shape): CardFocusModifiers = CardFocusModifiers()
}

private object NoCardFocusStyle : CardFocusStyle

val LocalCardFocusStyle = staticCompositionLocalOf<CardFocusStyle> { NoCardFocusStyle }

fun entryCardModifier(
    cardFocusRequester: FocusRequester,
    initialFocusRequester: FocusRequester?,
    returnFocusRequester: FocusRequester?,
    rowEntryFocusRequester: FocusRequester?,
    onReturnTargetChanged: ((FocusRequester) -> Unit)? = null
): Modifier {
    val dpadFocusRequester = initialFocusRequester ?: cardFocusRequester
    return Modifier
        .focusRequester(dpadFocusRequester)
        .then(rowEntryFocusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
        .onFocusChanged { state ->
            if (state.isFocused) {
                onReturnTargetChanged?.invoke(dpadFocusRequester)
            }
        }
        .then(
            if (returnFocusRequester != null) {
                Modifier.focusProperties {
                    up = returnFocusRequester
                }
            } else {
                Modifier
            }
        )
}
