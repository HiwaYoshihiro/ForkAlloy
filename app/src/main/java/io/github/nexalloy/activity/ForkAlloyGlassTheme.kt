package io.github.nexalloy.activity

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import io.github.nexalloy.R
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.TextStyles
import top.yukonga.miuix.kmp.theme.ThemeController

/**
 * Bundled Huawei HarmonyOS Sans (Light / Regular / Medium / Bold) with complete Latin & Vietnamese
 * diacritic coverage (~143 KB/weight) and automatic OS fallback for CJK characters.
 */
internal val HarmonyOsFontFamily: FontFamily = FontFamily(
    Font(R.font.harmonyos_sans_light, FontWeight.Light),
    Font(R.font.harmonyos_sans_regular, FontWeight.Normal),
    Font(R.font.harmonyos_sans_medium, FontWeight.Medium),
    Font(R.font.harmonyos_sans_bold, FontWeight.Bold),
)

internal fun resolveForkAlloyFontFamily(fontStyle: ForkAlloyFontStyle): FontFamily = when (fontStyle) {
    ForkAlloyFontStyle.HarmonyOs -> HarmonyOsFontFamily
    ForkAlloyFontStyle.System -> FontFamily.Default
}

internal fun TextStyles.withFontFamily(family: FontFamily): TextStyles = copy(
    main = main.copy(fontFamily = family),
    paragraph = paragraph.copy(fontFamily = family),
    body1 = body1.copy(fontFamily = family),
    body2 = body2.copy(fontFamily = family),
    button = button.copy(fontFamily = family),
    footnote1 = footnote1.copy(fontFamily = family),
    footnote2 = footnote2.copy(fontFamily = family),
    headline1 = headline1.copy(fontFamily = family),
    headline2 = headline2.copy(fontFamily = family),
    subtitle = subtitle.copy(fontFamily = family),
    title1 = title1.copy(fontFamily = family),
    title2 = title2.copy(fontFamily = family),
    title3 = title3.copy(fontFamily = family),
    title4 = title4.copy(fontFamily = family),
)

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
 * Glasmio Liquid Glass theme with memoized tokens and optional HarmonyOS Sans typography.
 */
@Composable
internal fun ForkAlloyGlassTheme(
    isDark: Boolean = isSystemInDarkTheme(),
    appearance: GlassAppearance = remember { GlassAppearance() },
    customAccent: Color? = null,
    fontStyle: ForkAlloyFontStyle = ForkAlloyFontStyle.HarmonyOs,
    content: @Composable () -> Unit,
) {
    val fontFamily = resolveForkAlloyFontFamily(fontStyle)
    val colorScheme = remember(isDark, customAccent) {
        if (customAccent != null) glasmioColorScheme(isDark, customAccent) else glasmioColorScheme(isDark)
    }
    val typography = remember(fontFamily) { glasmioTypography(fontFamily) }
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

/**
 * HyperOS Miuix theme (Aster & KernelSU engine) with dynamic Monet/custom accent support and
 * optional HarmonyOS Sans typography across every Miuix text role.
 */
@Composable
internal fun ForkAlloyMiuixTheme(
    themeMode: ForkAlloyThemeMode,
    customAccent: Color? = null,
    fontStyle: ForkAlloyFontStyle = ForkAlloyFontStyle.HarmonyOs,
    content: @Composable () -> Unit,
) {
    val colorSchemeMode = when (themeMode) {
        ForkAlloyThemeMode.System -> ColorSchemeMode.MonetSystem
        ForkAlloyThemeMode.Light -> ColorSchemeMode.MonetLight
        ForkAlloyThemeMode.Dark -> ColorSchemeMode.MonetDark
    }
    val controller = remember(colorSchemeMode, customAccent) {
        ThemeController(
            colorSchemeMode = colorSchemeMode,
            keyColor = customAccent,
        )
    }
    val fontFamily = resolveForkAlloyFontFamily(fontStyle)
    val baseStyles = MiuixTheme.textStyles
    val textStyles = remember(fontFamily, baseStyles) {
        if (fontFamily == FontFamily.Default) baseStyles else baseStyles.withFontFamily(fontFamily)
    }
    MiuixTheme(
        controller = controller,
        textStyles = textStyles,
        content = content,
    )
}
