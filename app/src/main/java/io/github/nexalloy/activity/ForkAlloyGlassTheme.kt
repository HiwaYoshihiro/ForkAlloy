package io.github.nexalloy.activity

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.github.neoruaa.glasmio.core.GlasmioShapes
import io.github.neoruaa.glasmio.core.GlasmioSpacing
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.GlassDimensions
import io.github.neoruaa.glasmio.core.defaultGlassColors
import io.github.neoruaa.glasmio.core.glasmioColorScheme
import io.github.neoruaa.glasmio.core.glasmioTypography

/**
 * [GlasmioTheme]'s parameters all have defaults that are **evaluated on every call**, and none
 * of them are remembered:
 *
 * ```
 * colorScheme = remember(isDark) { glasmioColorScheme(isDark) },   // this one is
 * typography  = glasmioTypography(),                               // this one is not
 * colors      = defaultGlassColors(isDark, colorScheme.primary),   // nor this
 * appearance  = GlassAppearance(), dimensions = GlassDimensions(), // nor these
 * shapes      = GlasmioShapes(), spacing  = GlasmioSpacing(),
 * ```
 *
 * Because those defaults allocate new instances each time, the theme's own parameters are never
 * equal across recompositions and Compose cannot skip the subtree. On a 120 Hz panel that showed
 * up as ~10 ms of UI-thread work per frame against an 8.3 ms budget.
 *
 * Building the values once here and passing them in explicitly fixes the skipping. Everything is
 * keyed on `isDark` only, so a theme change still rebuilds and nothing else does.
 */
@Composable
internal fun ForkAlloyGlassTheme(
    appearance: GlassAppearance = remember { GlassAppearance() },
    content: @Composable () -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val colorScheme = remember(isDark) { glasmioColorScheme(isDark) }
    val typography = remember { glasmioTypography() }
    val colors = remember(isDark, colorScheme) { defaultGlassColors(isDark, colorScheme.primary) }
    val dimensions = remember { GlassDimensions() }
    val shapes = remember { GlasmioShapes() }
    val spacing = remember { GlasmioSpacing() }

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
