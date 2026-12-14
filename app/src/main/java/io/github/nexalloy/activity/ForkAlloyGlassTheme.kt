package io.github.nexalloy.activity

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.neoruaa.glasmio.core.*
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.nexalloy.R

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

@Composable
internal fun ManagerTheme(
    dark: Boolean,
    reduced: Boolean,
    customAccent: Color?,
    fontStyle: ForkAlloyFontStyle,
    content: @Composable () -> Unit,
) {
    val scheme = remember(dark, customAccent) {
        if (customAccent == null) glasmioColorScheme(dark) else glasmioColorScheme(dark, customAccent)
    }
    GlasmioTheme(
        isDark = dark,
        appearance = GlassAppearance(reduceTransparency = reduced, glassDiffusion = 0.32f),
        colorScheme = scheme,
        typography = remember(fontStyle) { glasmioTypography(resolveForkAlloyFontFamily(fontStyle)) },
    ) {
        GlasmioBackdropHost(
            sampledColor = GlasmioTheme.colors.groupedBackground,
            modifier = Modifier.fillMaxSize(),
            overlayContent = { content() },
        )
    }
}
