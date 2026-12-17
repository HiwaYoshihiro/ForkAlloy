package io.github.nexalloy.activity

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

// Pager spring and settling motion adapted from Miuix's PagerGestureUtils (Apache-2.0).
// Copyright 2026, compose-miuix-ui contributors.
// KernelSU uses the same spring for dock jumps and native pager flings.
internal val ManagerPagerSpring = spring<Float>(
    stiffness = 322.2f,
    dampingRatio = 32.31f / (2f * sqrt(322.2f)),
    visibilityThreshold = .5f,
)

internal object ManagerPagerNestedScroll : NestedScrollConnection {
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        Velocity(available.x, 0f)
}

internal fun settlePage(position: Float, velocity: Float, minimumVelocity: Float, count: Int): Int {
    val target = when {
        velocity > minimumVelocity -> ceil(position).toInt()
        velocity < -minimumVelocity -> floor(position).toInt()
        else -> position.roundToInt()
    }
    return target.coerceIn(0, count - 1)
}

internal suspend fun PagerState.animateManagerPage(target: Int) {
    if (target !in 0 until pageCount) return
    scroll(MutatePriority.UserInput) {
        animateManagerPage(this, target, initialVelocity = 0f)
    }
}

private suspend fun PagerState.animateManagerPage(
    scrollScope: ScrollScope,
    target: Int,
    initialVelocity: Float,
) = with(scrollScope) {
    updateTargetPage(target)
    val pageStride = layoutInfo.pageSize + layoutInfo.pageSpacing
    if (pageStride > 0) {
        val distance = (target - currentPage - currentPageOffsetFraction) * pageStride
        var consumed = 0f
        animate(
            initialValue = 0f,
            targetValue = distance,
            initialVelocity = initialVelocity,
            animationSpec = ManagerPagerSpring,
        ) { value, _ ->
            consumed += scrollBy(value - consumed)
        }
    }
    updateCurrentPage(target)
}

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
                        end(direction * velocity.calculateVelocity().x, false)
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
    val minimumVelocity = with(LocalDensity.current) { 400.dp.toPx() }
    val currentMinimumVelocity by rememberUpdatedState(minimumVelocity)
    val activeDrag = remember(pager) { mutableStateOf<PagerDrag?>(null) }
    return axisDrag(pager, false, LocalLayoutDirection.current, { dx ->
        val drag = activeDrag.value ?: PagerDrag().also { gesture ->
            activeDrag.value = gesture
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    // A single mutation owns the drag and its settle animation.
                    // A new gesture or dock tap can interrupt either phase.
                    pager.scroll(MutatePriority.UserInput) {
                        var previous = 0f
                        for (distance in gesture.positions) {
                            scrollBy(distance - previous)
                            previous = distance
                        }
                        val target = settlePage(
                            pager.currentPage + pager.currentPageOffsetFraction,
                            gesture.velocity,
                            currentMinimumVelocity,
                            pager.pageCount,
                        )
                        pager.animateManagerPage(this, target, gesture.velocity)
                    }
                } finally {
                    gesture.positions.cancel()
                }
            }
        }
        drag.distance -= dx
        drag.positions.trySend(drag.distance)
    }) { velocity, cancelled ->
        val drag = activeDrag.value ?: return@axisDrag
        drag.velocity = if (cancelled) 0f else -velocity
        drag.positions.close()
        activeDrag.value = null
    }
}

private class PagerDrag {
    // Each value is the full distance, so conflating events cannot lose motion.
    val positions = Channel<Float>(Channel.CONFLATED)
    var distance = 0f
    var velocity = 0f
}

@Composable
internal fun Modifier.swipeToReturn(enabled: Boolean, onBack: () -> Unit): Modifier {
    if (!enabled) return this
    val layoutDirection = LocalLayoutDirection.current
    val callback by rememberUpdatedState(onBack)
    var offset by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableFloatStateOf(1f) }
    val animated = animateFloatAsState(offset, spring(1f, 1100f), label = "return")
    return onSizeChanged { width = it.width.coerceAtLeast(1).toFloat() }.graphicsLayer {
        translationX = animated.value * if (layoutDirection == LayoutDirection.Rtl) -1 else 1
    }.axisDrag(Unit, true, layoutDirection, { offset = (offset + it).coerceIn(0f, width) }) { velocity, cancelled ->
        if (!cancelled && (offset + velocity * .15f) / width > .32f) callback()
        else offset = 0f
    }
}
