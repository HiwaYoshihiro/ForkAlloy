package io.github.nexalloy.activity

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.github.neoruaa.glasmio.core.LocalGlassColors

/**
 * Page backdrop for the Liquid Glass surfaces.
 *
 * Glasmio samples whatever is painted behind a control. On one flat colour that sampling has
 * nothing to grab and the glass reads as a plain grey card — which is exactly what the demo app
 * avoids by putting a wallpaper underneath. This paints one: a stack of soft colour fields over
 * the theme background, so every sheet, switch and toolbar has structure to refract.
 *
 * Kept as a handful of radial gradients rather than an image: no asset to ship, no decoding on
 * the frame thread, and it follows the theme's accent when the system palette changes.
 */
@Composable
internal fun GlassBackdrop(content: @Composable BoxScope.() -> Unit) {
    val colors = LocalGlassColors.current
    val base = colors.groupedBackground
    val dark = colors.isDark
    val accent = colors.accent

    // A new Brush is a new object every recomposition, and the shaders would be rebuilt on first
    // draw. Only the palette decides these, so pin them to it.
    val fields = remember(base, dark, accent) {
        val strength = if (dark) 1f else 0.55f
        listOf(
            // Position, radius as a fraction of the shorter side, colour.
            Triple(Offset(0.12f, 0.06f), 0.95f, accent.mix(Color(0xFF7C5CFF), 0.55f).alpha(0.55f * strength)),
            Triple(Offset(0.95f, 0.18f), 0.80f, Color(0xFF3FA9F5).alpha(0.42f * strength)),
            Triple(Offset(0.75f, 0.72f), 0.95f, Color(0xFFB04CDE).alpha(0.34f * strength)),
            Triple(Offset(0.05f, 0.86f), 0.75f, Color(0xFF2BD9C4).alpha(0.26f * strength)),
        )
    }

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(base)
                val unit = minOf(size.width, size.height)
                for ((position, radius, color) in fields) {
                    val center = Offset(position.x * size.width, position.y * size.height)
                    val r = radius * unit
                    drawRect(
                        Brush.radialGradient(
                            colors = listOf(color, Color.Transparent),
                            center = center,
                            radius = r,
                        ),
                        size = size,
                    )
                }
            },
        content = content,
    )
}

private fun Color.alpha(value: Float): Color = copy(alpha = value.coerceIn(0f, 1f))

/** Linear blend toward [other]; used to pull the accent into the wallpaper range. */
private fun Color.mix(other: Color, amount: Float): Color {
    val t = amount.coerceIn(0f, 1f)
    return Color(
        red = red * (1 - t) + other.red * t,
        green = green * (1 - t) + other.green * t,
        blue = blue * (1 - t) + other.blue * t,
        alpha = 1f,
    )
}
