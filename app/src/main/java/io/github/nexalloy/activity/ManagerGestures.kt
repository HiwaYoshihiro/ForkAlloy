package io.github.nexalloy.activity

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import androidx.compose.foundation.MutatePriority
import kotlin.math.abs

internal fun settlePage(position: Float, velocity: Float, count: Int): Int =
    kotlin.math.round(position + (velocity * .16f).coerceIn(-.45f, .45f)).toInt().coerceIn(0, count - 1)

// Let vertical lists and child controls win before claiming a horizontal drag.
private fun Modifier.axisDrag(
    key: Any, back: Boolean, layoutDirection: LayoutDirection,
    move: (Float) -> Unit, end: (Float, Boolean) -> Unit,
) = pointerInput(key, layoutDirection) {
    val direction = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val velocity = VelocityTracker()
        velocity.addPosition(down.uptimeMillis, down.position)
        var claimed = false
        try {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.singleOrNull() ?: break
                if (change.id != down.id || change.isConsumed) break
                velocity.addPosition(change.uptimeMillis, change.position)
                if (!change.pressed) {
                    if (claimed) {
                        change.consume()
                        claimed = false
                        end(direction * velocity.calculateVelocity().x / size.width, false)
                    }
                    break
                }
                if (!claimed) {
                    val distance = change.position - down.position
                    if (distance.getDistance() < viewConfiguration.touchSlop) continue
                    if (abs(distance.x) < 1.25f * abs(distance.y) || (back && direction * distance.x <= 0)) break
                    claimed = true
                }
                move(direction * change.positionChange().x)
                change.consume()
            }
        } finally {
            if (claimed) end(0f, true)
        }
    }
}

@Composable
internal fun Modifier.managerPager(pager: PagerState, mode: Int): Modifier {
    if (mode != 1) return this
    val scope = rememberCoroutineScope()
    val drag = remember(pager) { PagerDrag() }
    return axisDrag(pager, false, androidx.compose.ui.platform.LocalLayoutDirection.current, { dx ->
        if (drag.positions == null) {
            val positions = Channel<Float>(Channel.CONFLATED)
            drag.positions = positions
            drag.distance = 0f
            drag.velocity = 0f
            scope.launch {
                // Accumulated distances allow the UI thread to skip obsolete events without
                // losing motion. A user drag interrupts any spring already running.
                pager.scroll(MutatePriority.UserInput) {
                    var previous = 0f
                    for (distance in positions) {
                        scrollBy(distance - previous)
                        previous = distance
                    }
                }
                val target = settlePage(pager.currentPage + pager.currentPageOffsetFraction,
                    drag.velocity, pager.pageCount)
                pager.animateScrollToPage(target, animationSpec = spring(1f, 420f))
                if (pager.currentPageOffsetFraction != 0f) pager.scrollToPage(target)
            }
        }
        drag.distance -= dx
        drag.positions?.trySend(drag.distance)
    }) { velocity, cancelled ->
        drag.velocity = if (cancelled) 0f else -velocity
        drag.positions?.close()
        drag.positions = null
    }
}

private class PagerDrag {
    var positions: Channel<Float>? = null
    var distance = 0f
    var velocity = 0f
}

@Composable
internal fun Modifier.swipeToReturn(enabled: Boolean, onBack: () -> Unit): Modifier {
    if (!enabled) return this
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    val callback by rememberUpdatedState(onBack)
    var offset by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableFloatStateOf(1f) }
    val animated = animateFloatAsState(offset, spring(1f, 1100f), label = "return")
    return onSizeChanged { width = it.width.coerceAtLeast(1).toFloat() }.graphicsLayer {
        translationX = animated.value * if (layoutDirection == LayoutDirection.Rtl) -1 else 1
    }.axisDrag(Unit, true, layoutDirection, { offset = (offset + it).coerceIn(0f, width) }) { velocity, cancelled ->
        if (!cancelled && offset / width + velocity * .15f > .32f) callback()
        else offset = 0f
    }
}
