package io.github.nexalloy.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop

// Preserve the chosen hue while switching between light and dark foregrounds.
internal fun Color.readableTint(dark: Boolean): Color = when {
    dark && luminance() > .21f -> lerp(this, Color(0xFF101425), .84f)
    !dark && luminance() < .55f -> lerp(this, Color(0xFFF9FAFF), .82f)
    else -> this
}

@Composable
internal fun StudioPage(page: String, content: @Composable () -> Unit) {
    val studio = LocalStudio.current
    val prefs = studio.prefs
    val dark = GlasmioTheme.colors.isDark
    val style = studio.style.surfaces[page]
    val image = prefs.media[style?.image ?: page] ?: prefs.media["background"]
    val slot = prefs.activeCustomSlot(dark)
    GlasmioBackdropHost(
        modifier = Modifier.fillMaxSize(),
        sampledContent = {
            Box(Modifier.fillMaxSize().background(GlasmioTheme.colors.groupedBackground)) {
                if (image != null) StudioImage(image)
                else if (slot != null || style?.color == null || (style.opacity ?: 1f) < 1f) {
                    val crop = prefs.activeWallpaperCrop(dark)
                    ForkAlloyWallpaper(isDark = dark, customSlot = slot,
                        customRevision = prefs.activeWallpaperRevision(dark),
                        crop = if (studio.glass) crop else crop.copy(blurDp = 0f))
                }
                val veil = style?.color?.let { Color(it).readableTint(dark) } ?: if (dark) Color(0xFF080C19) else Color(0xFFF4F6FF)
                val opacity = style?.opacity ?: when {
                    style?.color != null -> 1f
                    image != null || slot != null -> if (dark) .47f else .63f
                    dark -> .56f
                    else -> .45f
                }
                Box(Modifier.fillMaxSize().background(veil.copy(alpha = opacity.coerceAtLeast(if (dark) .32f else .58f))))
                if (studio.glass) {
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
                        veil.copy(alpha = .38f), Color.Transparent, Color.Transparent, veil.copy(alpha = .28f)
                    ))))
                }
            }
        },
        overlayContent = { wallpaper ->
            if (studio.glass) {
                Box(Modifier.fillMaxWidth().height(164.dp)
                    .progressiveBlurBackdrop(wallpaper, progress = 1f, maxRadius = 18.dp))
            }
            content()
        },
    )
}

@Composable
internal fun StudioCard(
    modifier: Modifier = Modifier,
    id: String = "card",
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val studio = LocalStudio.current
    val dark = GlasmioTheme.colors.isDark
    val defaults = studio.style.surfaces["card"]
    val style = studio.style.surfaces[id]
    val shape = RoundedCornerShape((style?.radius ?: defaults?.radius ?: 24f).dp)
    val image = studio.prefs.media[style?.image ?: id] ?: defaults?.image?.let(studio.prefs.media::get)
    val darkPanel = dark || id == "hero"
    val tint = (style?.color ?: defaults?.color)?.let { Color(it).readableTint(darkPanel) }
        ?: if (darkPanel) Color(0xFF171B28) else Color.White
    val alpha = style?.opacity ?: defaults?.opacity ?: if (dark) .58f else .74f
    val rim = Brush.linearGradient(listOf(Color.White.copy(alpha = if (dark) .24f else .84f),
        Color.White.copy(alpha = .035f), Color.White.copy(alpha = .18f)))
    Box(modifier.clip(shape).border(.75.dp, rim, shape)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
        if (image != null) Box(Modifier.matchParentSize()) { StudioImage(image, panel = true) }
        Box(Modifier.matchParentSize().background(tint.copy(alpha = alpha)))
        content()
    }
}

@Composable
internal fun DetailLayer(page: String, swipe: Boolean, back: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().swipeToReturn(swipe, back)) {
        StudioPage(page, content)
    }
}
