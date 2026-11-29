@file:Suppress("DEPRECATION")

package io.github.nexalloy.activity

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.morphe.extension.shared.Utils
import io.github.libxposed.service.XposedService
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.preference.GlasmioPreferenceEntry
import io.github.neoruaa.glasmio.preference.GlasmioSwitchPreference
import io.github.neoruaa.glasmio.scaffold.GlasmioPinnedListPage
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioSectionTitle
import io.github.nexalloy.AppPatchInfo
import io.github.nexalloy.BuildConfig
import io.github.nexalloy.R
import io.github.nexalloy.appPatchConfigurations
import io.github.nexalloy.common.UpdateChecker
import kotlin.system.exitProcess

/**
 * Module settings.
 *
 * The shell is Glasmio's pinned page - collapsing large title, a toolbar whose material stays
 * continuous while the list scrolls under it, and rows carrying the target app's own icon.
 * Same registry, same remote preference store, same per-app editor.
 */
class SettingsActivity : ComponentActivity(), SettingApplication.ServiceStateListener {

    private var service by mutableStateOf<XposedService?>(null)

    /**
     * `getComponentEnabledSetting` is an IPC round trip to system_server. Reading it from inside
     * the composition meant one binder call per recomposition, on the frame's UI thread - the
     * single biggest cost in this screen. Cached here and refreshed on start instead.
     */
    private var iconHidden by mutableStateOf(false)

    /**
     * Glass costs about 7 ms of UI thread per scrolling frame: every surface re-samples and
     * re-blurs the backdrop. On a 120 Hz panel the budget is 8.3 ms, so the list cannot hold the
     * top refresh rate. This switch is the escape hatch - GlassAppearance drops the backdrop
     * entirely and the surfaces become flat, for roughly the cost of a normal list.
     */
    private var reduceTransparency by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Utils.setContext(this)
        setContent {
            ForkAlloyGlassTheme(
                appearance = remember(reduceTransparency) {
                    GlassAppearance(reduceTransparency = reduceTransparency)
                },
            ) {
                // Grouped cells and switches sample the backdrop behind them; without a host
                // they throw IllegalStateException at measure time.
                val backdrop = rememberLayerBackdrop()
                val versionLabel = remember {
                    "${BuildConfig.VERSION_NAME} (${BuildConfig.COMMIT_HASH})"
                }
                val onReduceTransparency = remember {
                    { v: Boolean ->
                        reduceTransparency = v
                        GlassPrefs.setReduceTransparency(this, v)
                    }
                }
                val onHideIcon = remember {
                    { hidden: Boolean ->
                        applyIconHidden(hidden)
                        iconHidden = hidden
                    }
                }
                val onOpenApp = remember { { info: AppPatchInfo -> openApp(info) } }
                val onCheckUpdate = remember {
                    {
                        UpdateChecker().apply {
                            setActivity(this@SettingsActivity)
                            checkUpdate(silent = false)
                        }
                        Unit
                    }
                }
                val onOpenUrl = remember {
                    { url: String -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                }
                GlasmioBackdropProvider(backdrop) {
                    GlassBackdrop {
                        SettingsScreen(
                            service = service,
                            versionLabel = versionLabel,
                            isIconHidden = iconHidden,
                            onHideIconChange = onHideIcon,
                            reduceTransparency = reduceTransparency,
                            onReduceTransparencyChange = onReduceTransparency,
                            onOpenApp = onOpenApp,
                            onCheckUpdate = onCheckUpdate,
                            onOpenUrl = onOpenUrl,
                        )
                    }
                }
            }
        }
        UpdateChecker().apply {
            setActivity(this@SettingsActivity)
            autoCheckUpdate()
        }
    }

    override fun onStart() {
        super.onStart()
        iconHidden = isIconHidden()
        reduceTransparency = GlassPrefs.reduceTransparency(this)
        SettingApplication.addServiceStateListener(this, true)
    }

    override fun onStop() {
        SettingApplication.removeServiceStateListener(this)
        super.onStop()
    }

    override fun onServiceStateChanged(service: XposedService?) {
        runOnUiThread { this.service = service }
    }

    private fun aliasName() = ComponentName(this, SettingsActivity::class.java.name + "Alias")

    private fun isIconHidden(): Boolean =
        packageManager.getComponentEnabledSetting(aliasName()) ==
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED

    private fun applyIconHidden(hidden: Boolean) {
        packageManager.setComponentEnabledSetting(
            aliasName(),
            if (hidden) PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            else PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
    }

    private fun openApp(info: AppPatchInfo) {
        startActivity(
            Intent(this, AppPatchSettingsActivity::class.java)
                .putExtra(AppPatchSettingsActivity.ARGUMENT_APP_NAME, info.appName)
        )
    }

    override fun onBackPressed() {
        finishAndRemoveTask()
        exitProcess(0)
    }
}

@Composable
private fun SettingsScreen(
    service: XposedService?,
    versionLabel: String,
    isIconHidden: Boolean,
    onHideIconChange: (Boolean) -> Unit,
    reduceTransparency: Boolean,
    onReduceTransparencyChange: (Boolean) -> Unit,
    onOpenApp: (AppPatchInfo) -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val colors = LocalGlassColors.current
    val wallpaper = rememberForkAlloyWallpaper()
    val context = LocalContext.current
    val buildStamp = remember {
        "Build date: " + DateUtils.getRelativeTimeSpanString(BuildConfig.COMMIT_DATE * 1000)
    }

    GlasmioPinnedListPage(
        title = "ForkAlloy",
        subtitle = versionLabel,
        modifier = Modifier.fillMaxSize(),
        backgroundBrush = wallpaper,
    ) {
        item { GlasmioSectionTitle("Supported apps") }

        if (service == null) {
            item {
                GlasmioGroupedList {
                    GlasmioPreferenceEntry(
                        title = { Text(context.getString(R.string.module_not_activated_summary)) },
                        description = "Enable the module in LSPosed, then reopen this screen.",
                    )
                }
            }
        } else {
            item {
                GlasmioGroupedList {
                    appPatchConfigurations.forEachIndexed { index, info ->
                        // Pinned to the app so scrolling does not hand Glasmio new lambdas and
                        // force every visible row to recompose.
                        val name = remember(info) { info.appName }
                        val pkg = remember(info) { info.packageName }
                        val icon = remember(pkg) { loadAppIcon(context, pkg) }
                        val initial = remember(name) { name.take(1).uppercase() }
                        val leading: @Composable () -> Unit = remember(icon, initial) {
                            if (icon != null) ({ AppIcon(icon) }) else ({ AppIconFallback(initial) })
                        }
                        val click = remember(info) { { onOpenApp(info) } }
                        GlasmioListRow(
                            title = name,
                            subtitle = pkg,
                            leading = leading,
                            showTopSeparator = index > 0,
                            onClick = click,
                        )
                    }
                }
            }
        }

        item { GlasmioSectionTitle("Module") }

        item {
            GlasmioGroupedList {
                GlasmioSwitchPreference(
                    title = { Text(context.getString(R.string.hide_icon_title)) },
                    description = context.getString(R.string.hide_icon_summary),
                    checked = isIconHidden,
                    onCheckedChange = onHideIconChange,
                )
                GlasmioSwitchPreference(
                    title = { Text("Reduce transparency") },
                    description = "Drops the glass blur. Turning it on trades the material for a " +
                        "flat surface if the list ever feels heavy.",
                    checked = reduceTransparency,
                    onCheckedChange = onReduceTransparencyChange,
                    showTopSeparator = true,
                )
            }
        }

        item { GlasmioSectionTitle("About") }

        item {
            GlasmioGroupedList {
                GlasmioListRow(
                    title = context.getString(R.string.check_for_update_title),
                    subtitle = buildStamp,
                    systemName = "arrow.down.circle",
                    showTopSeparator = false,
                    onClick = onCheckUpdate,
                )
                GlasmioListRow(
                    title = context.getString(R.string.faq_title),
                    subtitle = "github.com/HiwaYoshihiro/ForkAlloy",
                    systemName = "questionmark.circle",
                    onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy#readme") },
                )
                GlasmioListRow(
                    title = "Morphe",
                    subtitle = "This app uses code from Morphe.",
                    systemName = "puzzlepiece.extension",
                    onClick = { onOpenUrl("https://morphe.software") },
                )
                GlasmioListRow(
                    title = context.getString(R.string.open_source_license),
                    subtitle = "GPL-3.0 and third-party notices",
                    systemName = "doc.text",
                    onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy/tree/main/licenses") },
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (service == null) colors.destructive else colors.accent)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (service == null) "Service not connected" else "Service connected",
                    color = colors.tertiaryContent,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

/** The target app's own icon, which reads as an iOS Settings row better than a generic glyph. */
private fun loadAppIcon(context: Context, pkg: String): ImageBitmap? = runCatching {
    val drawable: Drawable = context.packageManager.getApplicationIcon(pkg)
    when (drawable) {
        is BitmapDrawable -> drawable.bitmap
        else -> {
            val size = 108
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(android.graphics.Canvas(bitmap))
            bitmap
        }
    }.asImageBitmap()
}.getOrNull()

/** Rows keep their left edge lined up even for apps that are not installed here. */
@Composable
private fun AppIconFallback(initial: String) {
    val colors = LocalGlassColors.current
    Box(
        modifier = Modifier
            .size(29.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(colors.accent.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = initial, color = colors.content, fontSize = 14.sp)
    }
}

@Composable
private fun AppIcon(icon: ImageBitmap) {
    Image(
        bitmap = icon,
        contentDescription = null,
        modifier = Modifier
            .size(29.dp)
            .clip(RoundedCornerShape(7.dp)),
    )
}
