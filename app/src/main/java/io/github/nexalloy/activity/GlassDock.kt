// Ported from KernelSU's FloatingBottomBar and DampedDragAnimation at 6f02d301.
// Upstream bar adapted from compose-miuix-ui's IosLiquidGlassNavigationBar (Apache 2.0).
// https://github.com/tiann/KernelSU/tree/6f02d30148555d8bed2ac4a2da8e8063013bfa59/manager/app/src/main/java/me/weishu/kernelsu/ui/component

package io.github.nexalloy.activity

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCombinedBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.drawBackdrop
import io.github.neoruaa.glasmio.glass.render.effects.blur
import io.github.neoruaa.glasmio.glass.render.effects.lens
import io.github.neoruaa.glasmio.glass.render.effects.vibrancy
import io.github.neoruaa.glasmio.glass.render.highlight.Highlight
import io.github.neoruaa.glasmio.glass.render.highlight.HighlightStyle
import io.github.neoruaa.glasmio.glass.render.shadow.InnerShadow
import io.github.neoruaa.glasmio.glass.render.shadow.Shadow
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.nexalloy.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sign
import kotlin.math.roundToInt

internal const val SEARCH_ACTION = 3
private const val SLOT_COUNT = SEARCH_ACTION + 1
private val DockInset = 4.dp

internal fun dispatchNavigation(key: Int, select: (Int) -> Unit, search: () -> Unit) {
    when (key) {
        in 0 until SEARCH_ACTION -> select(key)
        SEARCH_ACTION -> search()
    }
}

internal fun dockPosition(x: Float, width: Int, rtl: Boolean): Float {
    val distance = if (rtl) width - x else x
    return (distance / width.coerceAtLeast(1) * SLOT_COUNT - .5f).coerceIn(0f, SEARCH_ACTION - 1f)
}

private fun dockSlot(x: Float, width: Int, rtl: Boolean): Int {
    val distance = if (rtl) width - x else x
    return (distance / width.coerceAtLeast(1) * SLOT_COUNT).toInt().coerceIn(0, SEARCH_ACTION)
}

@Composable
internal fun NavigationDock(
    pager: PagerState, select: (Int) -> Unit, search: () -> Unit, modifier: Modifier = Modifier,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val direction = if (rtl) -1f else 1f
    val colors = GlasmioTheme.colors
    val studio = LocalStudio.current
    val style = studio.style.surfaces["dock"]
    val live = studio.glass
    val baseColor = style?.color?.let { Color(it).readableTint(colors.isDark) }
        ?: if (colors.isDark) Color(0xFF202331) else Color(0xFFF3F5FC)
    val fill = baseColor.copy(alpha = if (live) style?.opacity ?: .4f else 1f)
    val scope = rememberCoroutineScope()
    val motion = remember(pager) { DockMotion(scope, pager.settledPage) }
    val page = LocalGlassBackdrop.current
    val lightAngle = rememberDockLightAngle(live)
    val dispatch by rememberUpdatedState<(Int) -> Unit> { index ->
        dispatchNavigation(index, { tab ->
            motion.activate(tab)
            select(tab)
        }, search)
    }
    LaunchedEffect(pager, motion) {
        snapshotFlow { pager.settledPage }.collect { motion.syncWithPager(it) }
    }
    val labels = listOf(stringResource(R.string.fa_nav_home), stringResource(R.string.fa_nav_apps),
        stringResource(R.string.fa_nav_settings), stringResource(R.string.fa_dock_search))
    val selected by remember(motion) { derivedStateOf { motion.destination } }

    Box(
        modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .widthIn(max = 440.dp).fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 8.dp)
            .height(64.dp)
            .selectableGroup()
            .graphicsLayer {
                translationX = motion.shift(size.width, 4.dp.toPx())
                val scale = if (live) 1f + 16.dp.toPx() / size.width.coerceAtLeast(1f) * motion.press.value else 1f
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val glass = if (live) {
            val plate = rememberLayerBackdrop()
            val tabs = rememberLayerBackdrop()
            Box(Modifier.matchParentSize().drawBackdrop(
                backdrop = page,
                shape = { CircleShape },
                exportedBackdrop = plate,
                effects = {
                    vibrancy()
                    blur(4.dp.toPx())
                    lens(24.dp.toPx(), 24.dp.toPx())
                },
                highlight = { Highlight(alpha = .62f, style = HighlightStyle.Default(angle = lightAngle.value - 45f)) },
                shadow = { Shadow(10.dp, DpOffset(0.dp, 3.dp),
                    Color.Black.copy(alpha = if (colors.isDark) .2f else .1f)) },
                onDrawSurface = {
                    drawRect(fill)
                    val center = Offset(
                        if (rtl) size.width - DockInset.toPx() - motion.slotCenter(size.width - 2 * DockInset.toPx())
                        else DockInset.toPx() + motion.slotCenter(size.width - 2 * DockInset.toPx()),
                        size.height / 2f,
                    )
                    val brightness = motion.press.value * .14f
                    if (brightness > .001f) drawCircle(
                        Brush.radialGradient(listOf(Color.White.copy(alpha = brightness), Color.Transparent),
                            center, size.height * 1.2f),
                        radius = size.height * 1.2f, center = center,
                    )
                },
            ))
            // The foreground lens needs the accent-colored glyphs and label as
            // well as the already-rendered glass. Only the primary row is interactive.
            DockTabs(
                labels, selected, colors.accent, colors.accent,
                Modifier.matchParentSize().clearAndSetSemantics {}.alpha(0f)
                    .layerBackdrop(tabs).padding(DockInset),
                motion = motion,
            )
            rememberCombinedBackdrop(plate, tabs)
        } else {
            Box(Modifier.matchParentSize().background(fill, CircleShape))
            null
        }
        if (!live) {
            Box(Modifier.matchParentSize().padding(DockInset)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(1f / SLOT_COUNT)
                    .graphicsLayer { translationX = motion.position.value * size.width * direction }
                    .background(colors.accent.copy(alpha = .15f), CircleShape))
            }
        }
        DockTabs(labels, selected, colors.content, if (live) colors.content else colors.accent,
            Modifier.matchParentSize().padding(DockInset).dockInput(motion, rtl) { dispatch(it) },
            onClick = { dispatch(it) },
        )
        if (glass != null) {
            Box(Modifier.matchParentSize().padding(DockInset)) {
                DockSelection(glass, motion, lightAngle, direction, colors.isDark)
            }
        }
    }
}

@Composable
private fun DockTabs(
    labels: List<String>, selected: Int, ink: Color, accent: Color, modifier: Modifier,
    motion: DockMotion? = null, onClick: ((Int) -> Unit)? = null,
) {
    val icons = listOf("house.fill", "square.3.layers.3d", "gearshape", "magnifyingglass")
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        labels.forEachIndexed { index, label ->
            val active = selected == index
            val tint = if (active) accent else ink
            val input = if (onClick == null) Modifier else Modifier.semantics(mergeDescendants = true) {
                role = if (index == SEARCH_ACTION) Role.Button else Role.Tab
                if (index != SEARCH_ACTION) this.selected = active
                this.onClick { onClick(index); true }
            }.onKeyEvent { event ->
                if (event.key != Key.Enter && event.key != Key.NumPadEnter && event.key != Key.Spacebar) false
                else {
                    if (event.type == KeyEventType.KeyUp) onClick(index)
                    true
                }
            }.focusable()
            Column(
                Modifier.weight(1f).fillMaxHeight().then(input).graphicsLayer {
                    val scale = 1f + (motion?.press?.value ?: 0f) * .2f
                    scaleX = scale
                    scaleY = scale
                },
                verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SfIcon(icons[index], null, tint = tint, size = 23.dp)
                Text(label, color = tint, style = GlasmioTheme.typography.labelSmall,
                    fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun DockSelection(backdrop: Backdrop, motion: DockMotion, light: State<Float>, direction: Float, dark: Boolean) {
    Box(Modifier.fillMaxHeight().fillMaxWidth(1f / SLOT_COUNT)
        .graphicsLayer { translationX = motion.position.value * size.width * direction }
        .drawBackdrop(
            backdrop = backdrop,
            shape = { CircleShape },
            effects = {
                val pressure = motion.press.value
                lens(10.dp.toPx() * pressure, 14.dp.toPx() * pressure,
                    depthEffect = true, chromaticAberration = true)
            },
            layerBlock = {
                val velocity = motion.position.velocity / (SEARCH_ACTION - 1f) / 10f
                scaleX = motion.scaleX.value / (1f - (velocity * .75f).coerceIn(-.2f, .2f))
                scaleY = motion.scaleY.value * (1f - (velocity * .25f).coerceIn(-.2f, .2f))
            },
            highlight = {
                if (motion.press.value < .01f) null
                else Highlight(alpha = motion.press.value, style = HighlightStyle.Default(angle = light.value + 90f))
            },
            shadow = null,
            innerShadow = {
                val pressure = motion.press.value
                if (pressure < .01f) null else InnerShadow(8.dp * pressure, DpOffset(0.dp, 2.dp),
                    Color.Black.copy(alpha = .15f * pressure))
            },
            onDrawSurface = {
                val neutral = if (dark) Color.White else Color.Black
                val pressure = motion.press.value
                drawRect(neutral.copy(alpha = .10f * (1f - pressure)))
                drawRect(Color.Black.copy(alpha = .03f * pressure))
            },
        ))
}

private fun Modifier.dockInput(motion: DockMotion, rtl: Boolean, activate: (Int) -> Unit): Modifier =
    pointerInput(motion, rtl) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val firstSlot = dockSlot(down.position.x, size.width, rtl)
            val pressFromDown = firstSlot != SEARCH_ACTION
            if (pressFromDown) motion.start(firstSlot)
            var dragging = false
            var ended = false
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.find { it.id == down.id } ?: break
                    val delta = change.position - down.position
                    if (!dragging && abs(delta.x) > viewConfiguration.touchSlop && abs(delta.x) >= abs(delta.y)) {
                        dragging = true
                        if (!pressFromDown) motion.start(SEARCH_ACTION - 1)
                    }
                    if (!change.pressed) {
                        val inside = change.position.x in 0f..size.width.toFloat() &&
                            change.position.y in 0f..size.height.toFloat()
                        if (dragging) activate(motion.requested.roundToInt())
                        else if (inside && delta.getDistance() <= viewConfiguration.touchSlop) activate(firstSlot)
                        ended = true
                        change.consume()
                        break
                    }
                    if (dragging) {
                        motion.drag(dockPosition(change.position.x, size.width, rtl), delta.x)
                        change.consume()
                    }
                }
            } finally {
                if (!ended || !dragging && firstSlot == SEARCH_ACTION) motion.cancel()
                else motion.release()
            }
        }
    }

// The upstream springs for position, press and the two scale axes are kept
// separate so the lens can stretch while the selected page settles.
private class DockMotion(private val scope: CoroutineScope, initial: Int) {
    val position = Animatable(initial.toFloat(), .001f)
    val press = Animatable(0f, .001f)
    val scaleX = Animatable(1f, .001f)
    val scaleY = Animatable(1f, .001f)
    private val panel = Animatable(0f, .5f)
    var destination by mutableIntStateOf(initial)
        private set
    var requested = initial.toFloat()
        private set
    private var touching = false
    private var releaseJob: Job? = null

    fun start(index: Int) {
        touching = true
        raise()
        slide(index.toFloat())
    }

    fun drag(target: Float, distance: Float) {
        slide(target)
        scope.launch(start = CoroutineStart.UNDISPATCHED) { panel.snapTo(distance) }
    }

    fun activate(index: Int) {
        destination = index
        if (!touching) raise()
        slide(index.toFloat())
        if (!touching) release()
    }

    fun syncWithPager(index: Int) {
        if (index != destination && !touching) activate(index)
    }

    fun release() {
        touching = false
        if (requested != destination.toFloat()) slide(destination.toFloat())
        releaseJob?.cancel()
        releaseJob = scope.launch {
            scope.launch { panel.animateTo(0f, spring(1f, 300f, .5f)) }
            withFrameNanos { }
            snapshotFlow { abs(position.value - requested) }.first { it < .05f }
            launch { press.animateTo(0f, spring(1f, 1000f, .001f)) }
            launch { scaleX.animateTo(1f, spring(.6f, 250f, .001f)) }
            launch { scaleY.animateTo(1f, spring(.7f, 250f, .001f)) }
        }
    }

    fun cancel() = release()

    fun shift(width: Float, maximum: Float): Float {
        val fraction = (panel.value / width.coerceAtLeast(1f)).coerceIn(-1f, 1f)
        return maximum * fraction.sign * EaseOut.transform(abs(fraction))
    }

    fun slotCenter(width: Float): Float = (position.value + .5f) * width / SLOT_COUNT

    private fun slide(target: Float) {
        requested = target
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            position.animateTo(target, spring(1f, 1000f, .001f))
        }
    }

    private fun raise() {
        releaseJob?.cancel()
        scope.launch { press.animateTo(1f, spring(1f, 1000f, .001f)) }
        scope.launch { scaleX.animateTo(78f / 56f, spring(.6f, 250f, .001f)) }
        scope.launch { scaleY.animateTo(78f / 56f, spring(.7f, 250f, .001f)) }
    }
}

@Composable
private fun rememberDockLightAngle(enabled: Boolean): State<Float> {
    val angle = remember { mutableFloatStateOf(0f) }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    if (enabled) DisposableEffect(context, lifecycle) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                angle.floatValue = if (x * x + y * y < .96f) 0f
                else (Math.toDegrees(atan2(y, x).toDouble()) / 3).roundToInt() * 3f - 90f
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && sensor != null) {
                sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            } else if (event == Lifecycle.Event.ON_PAUSE) sensorManager.unregisterListener(listener)
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            sensorManager.unregisterListener(listener)
        }
    }
    return angle
}
