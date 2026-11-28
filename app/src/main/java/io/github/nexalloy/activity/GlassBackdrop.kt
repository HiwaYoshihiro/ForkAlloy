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

/**
 * Page backdrop for the Liquid Glass surfaces.
 *
 * Glasmio samples whatever is painted behind a control. On one flat colour that sampling has
 * nothing to grab and the glass reads as a plain grey card. A soft wash — accent tinted at the
 * top fading into the theme background — gives the blur and refraction something with
 * structure, which is what makes the material look like glass rather than paint.
 */
@Composable
internal fun GlassBackdrop(content: @Composable BoxScope.() -> Unit) {
    val colors = LocalGlassColors.current
    // A new Brush is a new object every recomposition, which also re-allocates the shader on
    // first draw. The gradient only depends on the two colours, so pin it to those.
    val brush = remember(colors.groupedBackground, colors.accent, colors.isDark) {
        val base = colors.groupedBackground
        val tint = colors.accent.copy(alpha = if (colors.isDark) 0.20f else 0.09f)
        val top = over(tint, base)
        Brush.verticalGradient(0f to top, 0.55f to top, 1f to base)
    }

    Box(
        Modifier.fillMaxSize().background(brush),
        content = content,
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
