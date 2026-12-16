package io.github.nexalloy.activity

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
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
    prefs: ForkAlloyUiPreferences,
    content: @Composable () -> Unit,
) {
    val style = remember(prefs.studioJson) {
        runCatching { StudioStyle.parse(prefs.studioJson) }.getOrDefault(StudioStyle())
    }
    val accent = customAccent ?: style.accent?.let {
        val ink = Color(it)
        when {
            !dark && ink.luminance() > .35f -> lerp(ink, Color(0xFF082666), .8f)
            dark && ink.luminance() < .22f -> lerp(ink, Color.White, .65f)
            else -> ink
        }
    } ?: if (dark) Color(0xFF82B8FF) else Color(0xFF146BE4)
    val scheme = remember(dark, accent) { glasmioColorScheme(dark, accent) }
    val palette = remember(dark, style, accent) {
        val base = defaultGlassColors(dark, accent)
        val ink = style.text?.let { Color(it).readableTint(!dark) } ?: base.content
        base.copy(content = ink, secondaryContent = ink.copy(alpha = .76f),
            groupedBackground = if (dark) Color(0xFF10121D) else Color(0xFFF2F4FA))
    }
    val font = studioFont(prefs.media["font"]) ?: resolveForkAlloyFontFamily(prefs.fontStyle)
    val glass = prefs.blurEnabled && !reduced
    CompositionLocalProvider(LocalStudio provides Studio(prefs, style, glass)) {
        StudioMusic(prefs.media["music"]?.takeIf { prefs.musicEnabled }, style.volume, style.loop)
        GlasmioTheme(
            isDark = dark,
            appearance = GlassAppearance(reduceTransparency = !glass, glassDiffusion = style.diffusion),
            colorScheme = scheme,
            colors = palette,
            typography = remember(font) { glasmioTypography(font) },
        ) {
            GlasmioBackdropHost(
                sampledColor = GlasmioTheme.colors.groupedBackground,
                modifier = Modifier.fillMaxSize(),
                overlayContent = { content() },
            )
        }
    }
}
