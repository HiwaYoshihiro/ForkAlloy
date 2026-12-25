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
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.render.drawBackdrop
import io.github.neoruaa.glasmio.glass.render.effects.blur
import io.github.neoruaa.glasmio.glass.render.effects.vibrancy
import io.github.neoruaa.glasmio.glass.render.highlight.Highlight
import io.github.neoruaa.glasmio.glass.render.highlight.HighlightStyle
import io.github.neoruaa.glasmio.glass.render.shadow.Shadow

private val FocalGlassIds = setOf("installed", "patches", "system", "widget")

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
                    // Soften static wallpaper slightly on glass mode so lightweight specular cards
                    // read as frosted Liquid Glass at 120Hz without running per-row GPU blurs.
                    val effectiveCrop = if (studio.glass) {
                        if (page == "home") crop else crop.copy(blurDp = maxOf(crop.blurDp, 10f))
                    } else {
                        crop.copy(blurDp = 0f)
                    }
                    ForkAlloyWallpaper(isDark = dark, customSlot = slot,
                        customRevision = prefs.activeWallpaperRevision(dark),
                        crop = effectiveCrop)
                }
                val veil = remember(style?.color, dark) {
                    style?.color?.let { Color(it).readableTint(dark) }
                        ?: if (dark) Color(0xFF080C19) else Color(0xFFF4F6FF)
                }
                val opacity = style?.opacity ?: when {
                    style?.color != null -> 1f
                    image != null || slot != null -> if (dark) .42f else .52f
                    dark -> .46f
                    else -> .40f
                }
                val clampedOpacity = opacity.coerceAtLeast(if (dark) .28f else .46f)
                Box(Modifier.fillMaxSize().background(veil.copy(alpha = clampedOpacity)))
                if (studio.glass) {
                    val edgeShade = remember(veil) {
                        Brush.verticalGradient(listOf(
                            veil.copy(alpha = .28f), Color.Transparent, Color.Transparent, veil.copy(alpha = .22f)
                        ))
                    }
                    Box(Modifier.fillMaxSize().background(edgeShade))
                }
            }
        },
        overlayContent = { wallpaper ->
            if (studio.glass) {
                Box(Modifier.fillMaxWidth().height(112.dp)
                    .progressiveBlurBackdrop(wallpaper, progress = 1f, maxRadius = 10.dp))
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
    val radiusDp = style?.radius ?: defaults?.radius ?: 24f
    val shape = remember(radiusDp) { RoundedCornerShape(radiusDp.dp) }
    val image = studio.prefs.media[style?.image ?: id] ?: defaults?.image?.let(studio.prefs.media::get)
    val darkPanel = dark || id == "hero"
    val rawColor = style?.color ?: defaults?.color
    val tint = remember(rawColor, darkPanel) {
        rawColor?.let { Color(it).readableTint(darkPanel) }
            ?: if (darkPanel) Color(0xFF171B28) else Color.White
    }
    // Use real GPU backdrop blur + vibrancy on focal dashboard cards (few instances per frame),
    // and zero-blur multi-layer specular glass on dense scrolling list cards for locked 120Hz.
    val liveBlur = studio.glass && image == null && id in FocalGlassIds
    val frosted = studio.glass && id != "hero" && image == null
    val alpha = style?.opacity ?: defaults?.opacity ?: when {
        liveBlur && dark -> .36f
        liveBlur -> .52f
        frosted && dark -> .46f
        frosted -> .64f
        dark -> .60f
        else -> .76f
    }
    val rim = remember(dark, frosted) {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = if (dark) (if (frosted) .34f else .24f) else (if (frosted) .92f else .84f)),
                Color.White.copy(alpha = if (frosted) .06f else .035f),
                Color.White.copy(alpha = if (dark) (if (frosted) .24f else .18f) else (if (frosted) .44f else .18f)),
            ),
        )
    }
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    if (liveBlur) {
        val backdrop = LocalGlassBackdrop.current
        val highlightAlpha = if (dark) .44f else .78f
        val shadowColor = remember(dark) { Color.Black.copy(alpha = if (dark) .22f else .08f) }
        val cardFill = remember(tint, alpha) { tint.copy(alpha = alpha) }
        val cardHighlight = remember(highlightAlpha) {
            Highlight(alpha = highlightAlpha, style = HighlightStyle.Default(angle = -45f))
        }
        val cardShadow = remember(shadowColor) { Shadow(12.dp, DpOffset(0.dp, 4.dp), shadowColor) }
        Box(
            modifier
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        vibrancy()
                        blur(10.dp.toPx())
                    },
                    highlight = { cardHighlight },
                    shadow = { cardShadow },
                    onDrawSurface = { drawRect(cardFill) },
                )
                .clip(shape)
                .border(.75.dp, rim, shape)
                .then(clickMod),
        ) {
            content()
        }
    } else if (frosted) {
        val sheen = remember(tint, alpha, dark) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (dark) .10f else .34f),
                    tint.copy(alpha = alpha),
                    tint.copy(alpha = (alpha + .06f).coerceAtMost(.92f)),
                ),
            )
        }
        Box(
            modifier
                .clip(shape)
                .background(sheen)
                .border(.75.dp, rim, shape)
                .then(clickMod),
        ) {
            content()
        }
    } else {
        val cardFill = remember(tint, alpha) { tint.copy(alpha = alpha) }
        Box(
            modifier
                .clip(shape)
                .border(.75.dp, rim, shape)
                .then(clickMod),
        ) {
            if (image != null) Box(Modifier.matchParentSize()) { StudioImage(image, panel = true) }
            Box(Modifier.matchParentSize().background(cardFill))
            content()
        }
    }
}

@Composable
internal fun DetailLayer(page: String, swipe: Boolean, back: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().swipeToReturn(swipe, back)) {
        StudioPage(page, content)
    }
}
