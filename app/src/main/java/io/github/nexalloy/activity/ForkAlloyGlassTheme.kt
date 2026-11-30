package io.github.nexalloy.activity

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import io.github.neoruaa.glasmio.core.GlasmioShapes
import io.github.neoruaa.glasmio.core.GlasmioSpacing
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.GlassDimensions
import io.github.neoruaa.glasmio.core.defaultGlassColors
import io.github.neoruaa.glasmio.core.glasmioColorScheme
import io.github.neoruaa.glasmio.core.glasmioTypography
import io.github.neoruaa.glasmio.icons.GlasmioIconProvider
import io.github.neoruaa.glasmio.icons.GlasmioIconResolver
import io.github.neoruaa.glasmio.icons.MaterialGlasmioIconResolver

/**
 * Refines a few Material vector fallbacks when no Apple SF Symbols font is bundled:
 * - `square.3.layers.3d` (`SfSymbol.Layers`) maps to stacked Layers instead of a plain square.
 * - `chevron.forward` / `chevron.backward` map to crisp iOS chevrons (`>` / `<`) instead of arrows.
 */
private val ForkAlloyIconResolver = GlasmioIconResolver { systemName ->
    when {
        systemName.startsWith("square.3.layers") || systemName.startsWith("square.2.layers") ->
            MaterialGlasmioIconResolver.resolve("square.stack.3d.up")
        systemName.startsWith("chevron.forward") ->
            MaterialGlasmioIconResolver.resolve("chevron.right")
        systemName.startsWith("chevron.backward") ->
            MaterialGlasmioIconResolver.resolve("chevron.left")
        else -> MaterialGlasmioIconResolver.resolve(systemName)
    }
}

/**
 * Memoizes every default theme token so Compose can skip unchanged subtrees cleanly while still
 * reacting immediately when light/dark mode, [GlassAppearance], or custom accent changes.
 */
@Composable
internal fun ForkAlloyGlassTheme(
    isDark: Boolean = isSystemInDarkTheme(),
    appearance: GlassAppearance = remember { GlassAppearance() },
    customAccent: Color? = null,
    content: @Composable () -> Unit,
) {
    val colorScheme = remember(isDark, customAccent) {
        if (customAccent != null) glasmioColorScheme(isDark, customAccent) else glasmioColorScheme(isDark)
    }
    val typography = remember { glasmioTypography() }
    val colors = remember(isDark, colorScheme) { defaultGlassColors(isDark, colorScheme.primary) }
    val dimensions = remember { GlassDimensions() }
    val shapes = remember { GlasmioShapes() }
    val spacing = remember { GlasmioSpacing() }

    GlasmioIconProvider(resolver = ForkAlloyIconResolver) {
        GlasmioTheme(
            isDark = isDark,
            colorScheme = colorScheme,
            typography = typography,
            colors = colors,
            appearance = appearance,
            dimensions = dimensions,
            shapes = shapes,
            spacing = spacing,
            content = content,
        )
    }
}
