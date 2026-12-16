package io.github.nexalloy.activity

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.nexalloy.R
import kotlin.math.roundToInt

internal const val SEARCH_ACTION = 3

internal fun dispatchNavigation(key: Int, select: (Int) -> Unit, search: () -> Unit) {
    when (key) {
        in 0..2 -> select(key)
        SEARCH_ACTION -> search()
    }
}

@Composable
internal fun NavigationDock(
    pager: PagerState, select: (Int) -> Unit, search: () -> Unit, modifier: Modifier = Modifier,
) {
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    val labels = listOf(stringResource(R.string.fa_nav_home), stringResource(R.string.fa_nav_apps),
        stringResource(R.string.fa_nav_settings))
    val icons = listOf("house.fill", "square.3.layers.3d", "gearshape")
    val colors = GlasmioTheme.colors
    val style = LocalStudio.current.style.surfaces["dock"]
    val tint = style?.color?.let { Color(it).readableTint(colors.isDark) } ?: if (colors.isDark) Color(0xFF151824) else Color.White
    val fill = tint.copy(alpha = style?.opacity ?: .32f)
    var drag by remember { mutableStateOf<Float?>(null) }
    val choose by rememberUpdatedState(select)
    val selected by remember(pager) { derivedStateOf { drag?.roundToInt() ?: pager.currentPage } }
    Row(
        modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassSurface(Modifier.weight(1f).height(66.dp), shape = CircleShape,
            navigationSurfaceColor = fill, frostRadius = 18.dp, opticalHighlightBoost = .2f) {
            Box(Modifier.fillMaxSize().padding(5.dp).pointerInput(pager, layoutDirection) {
                fun tab(x: Float): Float {
                    val fraction = x / size.width
                    return ((if (layoutDirection == LayoutDirection.Rtl) 1f - fraction else fraction) * 3f - .5f)
                        .coerceIn(0f, 2f)
                }
                detectHorizontalDragGestures(
                    onDragStart = { drag = tab(it.x) },
                    onDragEnd = { drag?.let { choose(it.roundToInt()) }; drag = null },
                    onDragCancel = { drag = null },
                ) { change, _ -> change.consume(); drag = tab(change.position.x) }
            }) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(1f / 3f).graphicsLayer {
                    val position = drag ?: (pager.currentPage + pager.currentPageOffsetFraction)
                    translationX = position * size.width * if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
                    scaleX = if (drag != null) 1.08f else 1f
                }.background(if (colors.isDark) Color(0x35FFFFFF) else Color(0x17082C56), CircleShape))
                Row(Modifier.fillMaxSize()) {
                    labels.forEachIndexed { index, label ->
                        val active = selected == index
                        val ink = if (active) colors.accent else colors.content
                        Column(Modifier.weight(1f).fillMaxHeight().selectable(active, role = Role.Tab,
                            onClick = { select(index) }), verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            SfIcon(icons[index], null, tint = ink, size = 22.dp)
                            Text(label, color = ink, style = GlasmioTheme.typography.labelSmall,
                                fontSize = 11.sp, lineHeight = 15.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
        GlassSurface(Modifier.size(60.dp), shape = CircleShape, navigationSurfaceColor = fill,
            frostRadius = 18.dp, onClick = search) {
            SfIcon("magnifyingglass", stringResource(R.string.fa_search_apps_hint), tint = colors.content, size = 23.dp)
        }
    }
}
