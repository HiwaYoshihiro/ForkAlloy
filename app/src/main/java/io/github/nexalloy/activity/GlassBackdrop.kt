package io.github.nexalloy.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost

/**
 * The wallpaper the glass refracts.
 *
 * Glasmio samples whatever is painted behind a control. On one flat colour that sampling has
 * nothing to grab and the glass reads as a plain grey card — which is exactly what the demo app
 * avoids by putting a wallpaper underneath. The page paints its own background, so painting behind
 * it does nothing; the brush has to be handed to the page itself.
 *
 * A ramp with colour at both ends, not just at the top. The floating navigation bar sits at the
 * bottom of the screen and refracts whatever is under it: a ramp that faded to the flat background
 * gave it one uniform colour to work with, so its glass had nothing to bend and read as a plain
 * rectangle. Keeping a cool field under the bar is what makes its selection pill and its tap
 * animation visible at all.
 *
 * Nothing to ship, nothing decoded on the frame thread, one shader for the whole screen, and it
 * follows the theme's accent when the system palette changes.
 */
@Composable
internal fun rememberForkAlloyWallpaper(): Brush {
    val colors = LocalGlassColors.current
    val base = colors.groupedBackground
    val accent = colors.accent
    val dark = colors.isDark

    return remember(base, accent, dark) {
        val strength = if (dark) 1f else 0.6f
        val far = accent.mix(Color(0xFF7C5CFF), 0.6f).alpha(0.58f * strength)
        val mid = Color(0xFF3FA9F5).alpha(0.40f * strength)
        val warm = Color(0xFFB04CDE).alpha(0.36f * strength)
        val cool = Color(0xFF2BD9C4).alpha(0.30f * strength)
        Brush.linearGradient(
            0f to over(far, base),
            0.30f to over(mid, base),
            0.58f to over(warm, base),
            0.82f to over(accent, base).let { it.mix(over(cool, base), 0.5f) },
            1f to over(cool, base),
        )
    }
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
    val wallpaper = rememberForkAlloyWallpaper()
    GlasmioBackdropHost(
        modifier = Modifier.fillMaxSize(),
        sampledContent = { WallpaperFill(wallpaper) },
        overlayContent = { content() },
    )
}

/** The gradient itself, painted into the sampled layer. */
@Composable
internal fun WallpaperFill(brush: Brush) {
    Box(Modifier.fillMaxSize().background(brush))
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
