package io.github.nexalloy.activity

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.drawBackdrop
import io.github.neoruaa.glasmio.glass.render.effects.blur
import io.github.neoruaa.glasmio.glass.render.effects.lens
import io.github.neoruaa.glasmio.glass.render.effects.vibrancy
import io.github.neoruaa.glasmio.glass.render.shadow.InnerShadow
import io.github.neoruaa.glasmio.glass.render.shadow.Shadow
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.nexalloy.R
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val SEARCH_ACTION = 3
private const val SLOT_COUNT = SEARCH_ACTION + 1

internal fun dispatchNavigation(key: Int, select: (Int) -> Unit, search: () -> Unit) {
    when (key) {
        in 0..2 -> select(key)
        SEARCH_ACTION -> search()
    }
}

// The last slot opens search on tap. Scrubbing across it must never open the keyboard.
internal fun dockPosition(x: Float, width: Int, rtl: Boolean): Float {
    val fraction = x / width.coerceAtLeast(1)
    return ((if (rtl) 1f - fraction else fraction) * SLOT_COUNT - .5f)
        .coerceIn(0f, SEARCH_ACTION - 1f)
}

@Composable
internal fun NavigationDock(
    pager: PagerState, select: (Int) -> Unit, search: () -> Unit, modifier: Modifier = Modifier,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val labels = listOf(stringResource(R.string.fa_nav_home), stringResource(R.string.fa_nav_apps),
        stringResource(R.string.fa_nav_settings), stringResource(R.string.fa_dock_search))
    val icons = listOf("house.fill", "square.3.layers.3d", "gearshape", "magnifyingglass")
    val colors = GlasmioTheme.colors
    val studio = LocalStudio.current
    val style = studio.style.surfaces["dock"]
    val tint = style?.color?.let { Color(it).readableTint(colors.isDark) }
        ?: if (colors.isDark) Color(0xFF101523) else Color.White
    val fill = tint.copy(alpha = style?.opacity ?: if (colors.isDark) .31f else .43f)
    val drag = remember { mutableStateOf<Float?>(null) }
    val handoff = remember { mutableStateOf<Int?>(null) }
    val choose by rememberUpdatedState(select)
    // Keep the lens at the release point while the page catches up, including
    // jumps across an intermediate tab. Otherwise it springs back to the old tab.
    LaunchedEffect(handoff.value) {
        if (handoff.value != null) {
            withFrameNanos { }
            snapshotFlow { pager.isScrollInProgress }.first { !it }
            handoff.value = null
        }
    }
    val selected by remember(pager) {
        derivedStateOf { drag.value?.roundToInt() ?: handoff.value ?: pager.currentPage }
    }
    val pulling by remember { derivedStateOf { drag.value != null } }
    val lift = animateFloatAsState(if (pulling) 1f else 0f, spring(.72f, 480f), label = "dock lift")
    val plate = rememberLayerBackdrop()
    val rim = remember(colors.isDark) {
        Brush.linearGradient(listOf(Color.White.copy(.68f), Color.White.copy(.09f),
            Color.White.copy(.035f), Color.White.copy(.44f)))
    }
    Box(modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
        .widthIn(max = 440.dp).fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp)
        .height(64.dp)
        .graphicsLayer {
            scaleX = 1f + .018f * lift.value
            scaleY = 1f + .045f * lift.value
        }
        .border(1.dp, rim, CircleShape)
        .dockPlate(studio.glass, LocalGlassBackdrop.current, plate, fill)
        .padding(4.dp)
        .pointerInput(rtl) {
            detectHorizontalDragGestures(
                onDragStart = { drag.value = dockPosition(it.x, size.width, rtl) },
                onDragEnd = {
                    drag.value?.roundToInt()?.let {
                        handoff.value = it
                        choose(it)
                    }
                    drag.value = null
                },
                onDragCancel = { drag.value = null },
            ) { change, _ ->
                change.consume()
                drag.value = dockPosition(change.position.x, size.width, rtl)
            }
        }) {
        DockLens(pager, plate, drag, handoff, lift, rtl)
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            labels.forEachIndexed { index, label ->
                val active = selected == index
                val ink = if (active) colors.accent else colors.content
                val source = remember { MutableInteractionSource() }
                val pressed by source.collectIsPressedAsState()
                val scale = animateFloatAsState(when {
                    pressed -> .88f
                    active && pulling -> 1.12f
                    active -> 1.05f
                    else -> 1f
                }, spring(.68f, 540f), label = "dock icon")
                Column(Modifier.weight(1f).fillMaxHeight()
                    .selectable(active, interactionSource = source, indication = null,
                        role = if (index == SEARCH_ACTION) Role.Button else Role.Tab,
                        onClick = { dispatchNavigation(index, select, search) })
                    .graphicsLayer { scaleX = scale.value; scaleY = scale.value },
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    SfIcon(icons[index], null, tint = ink, size = 23.dp)
                    Spacer(Modifier.height(2.dp))
                    Text(label, color = ink, style = GlasmioTheme.typography.labelSmall,
                        fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// Keep the outer lens independent of the moving tab. The exported surface contains
// the refracted page but no labels, so the second lens cannot sample its own text.
private fun Modifier.dockPlate(live: Boolean, page: Backdrop, plate: LayerBackdrop, fill: Color): Modifier {
    if (!live) return background(fill.copy(alpha = fill.alpha.coerceAtLeast(.72f)), CircleShape)
    return drawBackdrop(
        backdrop = page, shape = { CircleShape }, exportedBackdrop = plate,
        effects = {
            vibrancy()
            blur(4.dp.toPx())
            lens(24.dp.toPx(), 24.dp.toPx(), depthEffect = true, chromaticAberration = true)
        },
        shadow = { Shadow(14.dp, DpOffset(0.dp, 5.dp), Color.Black.copy(.24f)) },
        innerShadow = { InnerShadow(5.dp, DpOffset(0.dp, 2.dp), Color.White.copy(.12f)) },
        onDrawSurface = { drawRect(fill) },
    )
}

@Composable
private fun DockLens(
    pager: PagerState, plate: LayerBackdrop, drag: State<Float?>, handoff: State<Int?>, lift: State<Float>, rtl: Boolean,
) {
    val studio = LocalStudio.current
    val dark = GlasmioTheme.colors.isDark
    val target = drag.value ?: handoff.value?.toFloat() ?: (pager.currentPage + pager.currentPageOffsetFraction)
    val position = animateFloatAsState(target, spring(.88f, 1050f), label = "dock position")
    val tint = if (dark) Color.White.copy(.135f) else Color.White.copy(.54f)
    val edge = remember { Brush.linearGradient(listOf(Color.White.copy(.7f),
        Color.White.copy(.09f), Color.White.copy(.4f))) }
    Box(Modifier.fillMaxHeight().fillMaxWidth(1f / SLOT_COUNT)
        .graphicsLayer {
            translationX = position.value * size.width * if (rtl) -1f else 1f
            val stretch = abs(position.value - target).coerceAtMost(.45f)
            scaleX = 1f + lift.value * .065f + stretch * .24f
            scaleY = 1f + lift.value * .085f - stretch * .12f
        }
        .border(.8.dp, edge, CircleShape)
        .then(if (!studio.glass) Modifier.background(tint, CircleShape) else Modifier.drawBackdrop(
            backdrop = plate, shape = { CircleShape },
            effects = {
                val pressure = .35f + .65f * lift.value
                lens(10.dp.toPx() * pressure, 14.dp.toPx() * pressure,
                    depthEffect = true, chromaticAberration = true)
            },
            shadow = { Shadow(5.dp, DpOffset(0.dp, 2.dp), Color.Black.copy(.15f)) },
            innerShadow = { InnerShadow(4.dp, DpOffset(0.dp, 1.dp), Color.White.copy(.18f)) },
            onDrawSurface = { drawRect(tint) },
        )))
}
