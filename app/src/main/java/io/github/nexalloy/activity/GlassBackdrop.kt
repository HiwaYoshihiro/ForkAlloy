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
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost

/**
 * The wallpaper the glass refracts.
 *
 * A smooth ramp is not enough: glass bends what is behind it, and a colour that changes slowly
 * across the whole screen has nothing local to bend, so every surface - the floating bar, its
 * selection pill, the cards - reads as a flat shape. The demo never looks like that because its
 * wallpaper has detail everywhere.
 *
 * These are soft colour fields instead, drawn where the surfaces actually sit, so refraction has
 * something to displace. No asset, no decode on the frame thread, and they follow the theme.
 */
private data class Field(val x: Float, val y: Float, val radius: Float, val color: Color)

@Composable
private fun rememberFields(): List<Field> {
    val colors = LocalGlassColors.current
    val accent = colors.accent
    val dark = colors.isDark
    return remember(accent, dark) {
        val k = if (dark) 1f else 0.55f
        listOf(
            Field(0.10f, 0.08f, 0.90f, accent.mix(Color(0xFF7C5CFF), 0.6f).copy(alpha = 0.60f * k)),
            Field(0.95f, 0.20f, 0.80f, Color(0xFF3FA9F5).copy(alpha = 0.42f * k)),
            Field(0.78f, 0.46f, 0.75f, Color(0xFFB04CDE).copy(alpha = 0.38f * k)),
            Field(0.15f, 0.66f, 0.85f, Color(0xFF2BD9C4).copy(alpha = 0.26f * k)),
            Field(0.55f, 0.93f, 0.80f, Color(0xFF3FA9F5).copy(alpha = 0.34f * k)),
            Field(0.92f, 0.86f, 0.60f, accent.mix(Color(0xFF7C5CFF), 0.4f).copy(alpha = 0.34f * k)),
        )
    }
}

/** Fills a scope with the base colour plus the fields above. */
@Composable
internal fun WallpaperFill(modifier: Modifier = Modifier.fillMaxSize()) {
    val base = LocalGlassColors.current.groupedBackground
    val fields = rememberFields()
    Box(
        modifier.drawBehind {
            drawRect(base)
            val unit = minOf(size.width, size.height)
            for (field in fields) {
                val center = Offset(field.x * size.width, field.y * size.height)
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(field.color, Color.Transparent),
                        center = center,
                        radius = field.radius * unit,
                    ),
                    size = size,
                )
            }
        }
    )
}

/**
 * Hosts content above the wallpaper, and records that wallpaper for the glass to sample.
 *
 * `GlasmioBackdropHost` draws [content] as the sampled layer and everything above it as the
 * overlay, so sheets, cards and the floating bar refract the gradient instead of an empty
 * backdrop. Without the sample they render opaque black, which is what a plain provider produced.
 */
@Composable
internal fun GlassBackdrop(content: @Composable BoxScope.() -> Unit) {
    GlasmioBackdropHost(
        modifier = Modifier.fillMaxSize(),
        sampledContent = { WallpaperFill() },
        overlayContent = { content() },
    )
}

private fun Color.alpha(value: Float): Color = copy(alpha = value.coerceIn(0f, 1f))

/** Linear blend toward [other]; pulls the accent into the wallpaper range. */
private fun Color.mix(other: Color, amount: Float): Color {
    val t = amount.coerceIn(0f, 1f)
    return Color(
        red = red * (1 - t) + other.red * t,
        green = green * (1 - t) + other.green * t,
        blue = blue * (1 - t) + other.blue * t,
        alpha = 1f,
    )
}

/** Source-over composite of a translucent tint onto an opaque base. */
private fun over(tint: Color, base: Color): Color {
    val a = tint.alpha
    return Color(
        red = tint.red * a + base.red * (1 - a),
        green = tint.green * a + base.green * (1 - a),
        blue = tint.blue * a + base.blue * (1 - a),
        alpha = 1f,
    )
}
