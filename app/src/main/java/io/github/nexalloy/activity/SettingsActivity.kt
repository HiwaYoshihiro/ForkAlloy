@file:Suppress("DEPRECATION")

package io.github.nexalloy.activity

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.morphe.extension.shared.Utils
import io.github.libxposed.service.XposedService
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.preference.GlasmioPreferenceEntry
import io.github.neoruaa.glasmio.preference.GlasmioPreferenceGroupTitle
import io.github.neoruaa.glasmio.preference.GlasmioSwitchPreference
import io.github.neoruaa.glasmio.scaffold.GlasmioListPage
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.nexalloy.AppPatchInfo
import io.github.nexalloy.BuildConfig
import io.github.nexalloy.R
import io.github.nexalloy.appPatchConfigurations
import io.github.nexalloy.common.UpdateChecker
import kotlin.system.exitProcess

/**
 * Module settings, rebuilt on Glasmio (iOS 27 Liquid Glass) instead of the old
 * PreferenceFragment stack.
 *
 * The data side is unchanged: the same [appPatchConfigurations] registry feeds the app list,
 * the same remote preference store backs the toggles, and the per-app editor is still
 * [AppPatchSettingsActivity].
 */
class SettingsActivity : ComponentActivity(), SettingApplication.ServiceStateListener {

    private var service by mutableStateOf<XposedService?>(null)

    /**
     * `getComponentEnabledSetting` is an IPC round trip to system_server. Reading it from inside
     * the composition meant one binder call per recomposition, on the frame's UI thread — the
     * single biggest cost in this screen. Cached here and refreshed on start instead.
     */
    private var iconHidden by mutableStateOf(false)

    /**
     * Glass costs about 7 ms of UI thread per scrolling frame: every surface re-samples and
     * re-blurs the backdrop. On a 120 Hz panel the budget is 8.3 ms, so the list cannot hold the
     * top refresh rate. This switch is the escape hatch - Glasmio's GlassAppearance drops the
     * backdrop entirely and the surfaces become flat, for roughly the cost of a normal list.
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
                // Everything below is hoisted so the screen's parameters stay equal across
                // recompositions and Compose can skip the whole body.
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
                    { url: String ->
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }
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
    val context = LocalContext.current

    GlasmioListPage(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 72.dp, bottom = 32.dp),
    ) {
        item {
            Column(Modifier.padding(bottom = 20.dp)) {
                Text(
                    text = "ForkAlloy",
                    color = colors.content,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(text = versionLabel, color = colors.secondaryContent, fontSize = 13.sp)
            }
        }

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
            item { GlasmioPreferenceGroupTitle("Supported apps") }
            item {
                GlasmioGroupedList {
                    GlasmioPreferenceEntry(
                        title = { Text(context.getString(R.string.force_stop_to_apply_summary)) },
                        description = null,
                        isEnabled = false,
                    )
                    appPatchConfigurations.forEachIndexed { index, info ->
                        // Pinned to the app, so scrolling does not hand Glasmio new lambdas and
                        // force every visible row to recompose.
                        // Glasmio's `description` parameter renders through its sheet-text
                        // vibrancy path, which is noticeably more expensive than a plain Text.
                        // The per-app screen uses a plain Text in `content` and measured 6 ms;
                        // this list, using `description`, sat at 10 ms with fewer rows.
                        val name = remember(info) { info.appName }
                        val pkg = remember(info) { info.packageName }
                        val secondary = colors.secondaryContent
                        val title: @Composable () -> Unit = remember(name) { { Text(name) } }
                        val body: @Composable () -> Unit = remember(pkg, secondary) {
                            { Text(pkg, color = secondary, fontSize = 13.sp, maxLines = 1) }
                        }
                        val click = remember(info) { { onOpenApp(info) } }
                        GlasmioPreferenceEntry(
                            title = title,
                            content = body,
                            showTopSeparator = index > 0,
                            onClick = click,
                        )
                    }
                }
            }
        }

        // Module and About share one card. Each GlasmioGroupedList draws its own glass surface,
        // and three of them kept this list at 10 ms/frame against 6 ms for the single-card
        // per-app screen. Two cards is also closer to how iOS Settings groups unrelated settings.
        item { GlasmioPreferenceGroupTitle("Module") }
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
                GlasmioPreferenceEntry(
                    title = { Text(context.getString(R.string.check_for_update_title)) },
                    description = "Build date: " +
                        DateUtils.getRelativeTimeSpanString(BuildConfig.COMMIT_DATE * 1000),
                    showTopSeparator = true,
                    onClick = onCheckUpdate,
                )
                GlasmioPreferenceEntry(
                    title = { Text(context.getString(R.string.faq_title)) },
                    description = "github.com/HiwaYoshihiro/ForkAlloy",
                    showTopSeparator = true,
                    onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy#readme") },
                )
                GlasmioPreferenceEntry(
                    title = { Text("Morphe") },
                    description = "This app uses code from Morphe.",
                    showTopSeparator = true,
                    onClick = { onOpenUrl("https://morphe.software") },
                )
                GlasmioPreferenceEntry(
                    title = { Text(context.getString(R.string.open_source_license)) },
                    description = "GPL-3.0 and third-party notices",
                    showTopSeparator = true,
                    onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy/tree/main/licenses") },
                )
            }
        }

        item {
            Column(Modifier.padding(top = 24.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (service == null) colors.destructive else colors.accent)
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = if (service == null) "Service not connected" else "Service connected",
                        color = colors.tertiaryContent,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}
