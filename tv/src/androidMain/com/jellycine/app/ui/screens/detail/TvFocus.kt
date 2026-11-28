package com.jellycine.app.ui.screens.detail

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.unit.dp
import com.jellycine.ui.components.common.*
import kotlin.math.roundToInt
import kotlinx.coroutines.*

internal object NoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = object : Modifier.Node() {}

    override fun equals(other: Any?) = other === this

    override fun hashCode() = -1
}

@OptIn(ExperimentalFoundationApi::class)
internal object ContainedBringIntoViewSpec : BringIntoViewSpec

@OptIn(ExperimentalFoundationApi::class)
internal object LowPivotBringIntoViewSpec : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) =
        offset - minOf(containerSize * 0.66f, containerSize * 0.95f - size)
}

@OptIn(ExperimentalFoundationApi::class)
internal object StationaryBringIntoViewSpec : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f
}

internal open class TvCardFocusStyle : CardFocusStyle {
    override val rowInset = 4.dp
    override val showsOverlayControls = false
    private var focusedCard = FocusRequester.Default

    @Composable
    override fun row(fallback: FocusRequester): Modifier {
        val lastCard = remember { arrayOf(FocusRequester.Default) }
        return Modifier
            .focusProperties {
                onExit = {
                    lastCard[0] = focusedCard
                    cancelHorizontalExit()
                }
                onEnter = {
                    val target = lastCard[0].takeIf { it != FocusRequester.Default } ?: fallback
                    if (target != FocusRequester.Default) {
                        runCatching { target.requestFocus() }
                    }
                }
            }
            .focusGroup()
    }

    @Composable
    override fun card(shape: Shape): CardFocusModifiers {
        var focused by remember { mutableStateOf(false) }
        val requester = remember { FocusRequester() }
        val lift = focusLift(focused, scale = 1.04f)
        return CardFocusModifiers(
            container = Modifier
                .zIndex(if (focused) 1f else 0f)
                .focusRequester(requester)
                .onFocusChanged {
                    focused = it.hasFocus
                    if (it.hasFocus) focusedCard = requester
                },
            art = lift.border(3.dp, if (focused) Color.White else Color.Transparent, shape)
        )
    }
}

internal class DetailScroll(
    private val scrollState: ScrollState,
    private val scope: CoroutineScope,
    private val insetPx: Int
) : TvCardFocusStyle() {
    var content: LayoutCoordinates? = null

    fun scrollToTop() {
        scope.launch { scrollState.animateScrollTo(0) }
    }

    @Composable
    override fun section(): Modifier {
        val section = remember { arrayOfNulls<LayoutCoordinates>(1) }
        return Modifier
            .onPlaced { section[0] = it }
            .onFocusChanged { if (it.hasFocus) scrollTo(section[0]) }
            .keepHorizontalFocus()
    }

    private fun scrollTo(section: LayoutCoordinates?) {
        val root = content?.takeIf { it.isAttached } ?: return
        val target = section?.takeIf { it.isAttached } ?: return
        val top = root.localPositionOf(target, Offset.Zero).y.roundToInt()
        scope.launch { scrollState.animateScrollTo((top - insetPx).coerceAtLeast(0)) }
    }
}

internal fun Modifier.keepHorizontalFocus() = focusProperties {
    onExit = { cancelHorizontalExit() }
}.focusGroup()

private fun FocusEnterExitScope.cancelHorizontalExit() {
    if (requestedFocusDirection == FocusDirection.Left || requestedFocusDirection == FocusDirection.Right) {
        cancelFocusChange()
    }
}

internal fun Modifier.focusRow(fallback: FocusRequester) =
    keepHorizontalFocus()
        .focusRestorer(fallback)
        .focusGroup()

@Composable
internal fun focusLift(focused: Boolean, scale: Float = 1.06f): Modifier {
    val animatedScale by animateFloatAsState(targetValue = if (focused) scale else 1f)
    return Modifier.graphicsLayer {
        scaleX = animatedScale
        scaleY = animatedScale
    }
}
