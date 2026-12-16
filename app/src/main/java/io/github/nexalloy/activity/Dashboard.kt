package io.github.nexalloy.activity

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.*
import io.github.nexalloy.R

@Composable
internal fun GlassHome(
    active: Boolean, api: Int?, installed: Int, supported: Int, total: Int,
    version: String, dark: Boolean, bottom: Dp,
    pending: Set<String>, dismiss: () -> Unit, toggleTheme: () -> Unit, refresh: () -> Unit,
    wallpaper: () -> Unit, about: () -> Unit, diagnostics: () -> Unit, openApps: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val device = remember { deviceDisplayName() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 620.dp).fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
                .padding(top = 12.dp, bottom = bottom + 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("ForkAlloy", Modifier.weight(1f).padding(start = 4.dp),
                    style = GlasmioTheme.typography.headlineLarge, color = colors.content,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                GlasmioIconButton(onClick = refresh) {
                    SfIcon("arrow.clockwise", stringResource(R.string.fa_cd_refresh), size = 20.dp)
                }
                Spacer(Modifier.width(10.dp))
                GlasmioIconButton(onClick = toggleTheme) {
                    SfIcon(if (dark) "sun.max" else "moon", stringResource(R.string.fa_cd_toggle_theme), size = 20.dp)
                }
            }
            val studio = LocalStudio.current
            val heroArt = studio.prefs.media["hero"] == null && studio.style.surfaces["card"]?.image == null && studio.style.surfaces["hero"]?.let {
                it.image != null || it.color != null
            } != true
            StudioCard(Modifier.fillMaxWidth(), "hero", about) {
                Column(Modifier.fillMaxWidth().then(if (heroArt) Modifier.statusArt() else Modifier).padding(22.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ManagerAppCrest(46.dp)
                        Spacer(Modifier.weight(1f))
                        Row(Modifier.background(Color(0x75091535), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.size(8.dp).background(
                                if (active) Color(0xFF50F6AA) else Color(0xFFFFCA66), CircleShape))
                            Text("LSPosed", Modifier.padding(start = 7.dp), color = Color.White,
                                fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.height(28.dp))
                    Text(stringResource(if (active) R.string.fa_status_working else R.string.fa_status_preview),
                        color = Color.White, fontSize = 25.sp, lineHeight = 30.sp,
                        letterSpacing = (-0.6).sp, fontWeight = FontWeight.Bold)
                    Text(if (active && api != null) "LSPosed · API $api" else
                        stringResource(if (active) R.string.fa_status_lsposed_connected else R.string.fa_status_activate_prompt),
                        Modifier.padding(top = 5.dp), color = Color(0xFFE0EAFF), fontSize = 15.sp, lineHeight = 20.sp)
                }
            }
            if (pending.isNotEmpty()) {
                ManagerPendingRestartCard(
                    title = if (pending.size == 1) stringResource(R.string.fa_pending_restart_one)
                        else stringResource(R.string.fa_pending_restart_many, pending.size),
                    subtitle = stringResource(R.string.fa_pending_restart_subtitle),
                    actionLabel = stringResource(R.string.fa_action_app_info),
                    onAction = { openAndroidAppInfo(context, pending.first()) }, onDismiss = dismiss,
                )
            }
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                HomeTile(Modifier.weight(1f).fillMaxHeight(), "square.grid.2x2", "$installed / $supported",
                    stringResource(R.string.fa_stat_installed_apps), colors.accent) { openApps(true) }
                HomeTile(Modifier.weight(1f).fillMaxHeight(), "square.3.layers.3d", if (total == 0) "…" else total.toString(),
                    stringResource(R.string.fa_stat_total_patches), if (dark) Color(0xFFBEA3FF) else Color(0xFF7951D7)) { openApps(false) }
            }
            studio.style.widgets.forEach { widget ->
                val action: (() -> Unit)? = when (widget.action) {
                    "wallpaper" -> wallpaper
                    "diagnostics" -> diagnostics
                    "apps" -> ({ openApps(false) })
                    "refresh" -> refresh
                    "theme" -> toggleTheme
                    "about" -> about
                    else -> null
                }
                StudioCard(Modifier.fillMaxWidth(), "widget") {
                    if (action == null) ValueRow(widget.title, widget.subtitle.ifBlank { null })
                    else DisclosureRow(widget.title, widget.subtitle.ifBlank { null }, onClick = action)
                }
            }
            GlasmioSectionTitle(stringResource(R.string.fa_glass_system))
            StudioCard(Modifier.fillMaxWidth(), "system") {
                GlasmioGroupedList(framed = false) {
                    ValueRow(device, "Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}",
                        startAction = { SystemSymbol("iphone", Color(0xFF656D80)) })
                    DisclosureRow(stringResource(R.string.fa_info_module_version), "v$version",
                        startAction = { SystemSymbol("info.circle", Color(0xFF5856D6)) }, onClick = about)
                    DisclosureRow(stringResource(R.string.fa_wallpaper_title),
                        startAction = { SystemSymbol("photo", Color(0xFF1674D7)) }, onClick = wallpaper)
                    DisclosureRow(stringResource(R.string.fa_diag_title),
                        startAction = { SystemSymbol("waveform.path.ecg", Color(0xFF008775)) }, onClick = diagnostics)
                }
            }
        }
    }
}

@Composable
private fun HomeTile(modifier: Modifier, symbol: String, value: String, label: String, tint: Color, onClick: () -> Unit) {
    StudioCard(modifier, if (symbol == "square.grid.2x2") "installed" else "patches", onClick) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).background(tint.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center) {
                    SfIcon(symbol, null, tint = tint, size = 22.dp)
                }
                Spacer(Modifier.weight(1f))
                SfIcon("chevron.right", null, tint = GlasmioTheme.colors.tertiaryContent, size = 13.dp)
            }
            Spacer(Modifier.height(16.dp))
            Text(value, style = GlasmioTheme.typography.headlineMedium, color = GlasmioTheme.colors.content)
            Text(label, style = GlasmioTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                color = GlasmioTheme.colors.secondaryContent)
        }
    }
}

@Composable
private fun SystemSymbol(name: String, tint: Color) {
    Box(Modifier.size(30.dp).background(tint, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
        SfIcon(name, null, tint = Color.White, size = 19.dp)
    }
}

private fun Modifier.statusArt() = drawWithCache {
    val center = Offset(size.width * 0.94f, -size.height * 0.1f)
    val base = Brush.radialGradient(
        listOf(Color(0xFFA1C9F7), Color(0xFF42649A), Color(0xFF342E5B), Color(0xFF15172B)),
        center, size.width.coerceAtLeast(1f),
    )
    val shade = Brush.verticalGradient(listOf(Color.Transparent, Color(0xC70B153C)))
    val band = Stroke(18.dp.toPx())
    val edge = Stroke(1.dp.toPx())
    onDrawBehind {
        drawRect(base)
        repeat(4) { index ->
            val radius = size.width * (0.22f + index * 0.144f)
            drawCircle(Color(0x28D9FEFF), radius, center, style = band)
            drawCircle(Color(0x77FFFFFF), radius + band.width / 2, center, style = edge)
        }
        drawRect(shade)
    }
}
