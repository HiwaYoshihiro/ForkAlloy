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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.morphe.extension.shared.Utils
import io.github.libxposed.service.XposedService
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.preference.GlasmioPreferenceEntry
import io.github.neoruaa.glasmio.preference.GlasmioSwitchPreference
import io.github.neoruaa.glasmio.scaffold.GlasmioPageBody
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderCollapse
import io.github.neoruaa.glasmio.ui.GlasmioCard
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioNavigationBar
import io.github.neoruaa.glasmio.ui.GlasmioSectionTitle
import io.github.neoruaa.glasmio.ui.GlasmioTabItem
import io.github.nexalloy.AppPatchInfo
import io.github.nexalloy.BuildConfig
import io.github.nexalloy.R
import io.github.nexalloy.appPatchConfigurations
import io.github.nexalloy.common.UpdateChecker
import kotlin.system.exitProcess

private const val TAB_APPS = "apps"
private const val TAB_MODULE = "module"
private const val TAB_ABOUT = "about"

/** Height the floating bar occupies, so page content can scroll clear of it. */
private val BarClearance = 84.dp

/**
 * Module settings.
 *
 * Laid out the way Glasmio's own catalog is: one large title that collapses on scroll, a two
 * column grid of cards, and a floating navigation bar that morphs as the content moves. The card is
 * the unit of the screen - one per target app, carrying that app's real icon - because a list of
 * sixteen apps reads faster as a grid than as rows.
 *
 * Same registry, same remote preference store, same per-app editor as before.
 */
class SettingsActivity : ComponentActivity(), SettingApplication.ServiceStateListener {

    private var service by mutableStateOf<XposedService?>(null)

    /**
     * `getComponentEnabledSetting` is an IPC round trip to system_server. Reading it from inside the
     * composition meant one binder call per recomposition, on the frame's UI thread - the single
     * biggest cost in this screen. Cached here and refreshed on start instead.
     */
    private var iconHidden by mutableStateOf(false)

    /**
     * Glass costs about 7 ms of UI thread per scrolling frame: every surface re-samples and
     * re-blurs the backdrop. On a 120 Hz panel the budget is 8.3 ms. This switch is the escape
     * hatch - GlassAppearance drops the backdrop entirely and the surfaces become flat.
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
                // Cards and switches sample the backdrop behind them; without a host they throw
                // IllegalStateException at measure time.
                val backdrop = rememberLayerBackdrop()
                val versionLabel = remember {
                    "${BuildConfig.VERSION_NAME} (${BuildConfig.COMMIT_HASH})"
                }
                val buildStamp = remember {
                    "Build date: " + DateUtils.getRelativeTimeSpanString(BuildConfig.COMMIT_DATE * 1000)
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
                            buildStamp = buildStamp,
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
    buildStamp: String,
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
    var tab by rememberSaveable { mutableStateOf(TAB_APPS) }

    // The bar never collapses here: three tabs and a short page do not need the compact state, and
    // a constant progress keeps the bar out of the frame budget while the grid scrolls.
    val barProgress = remember { mutableFloatStateOf(0f) }

    val appsState = rememberLazyGridState()
    val moduleState = rememberLazyGridState()
    val aboutState = rememberLazyGridState()
    val state = when (tab) {
        TAB_MODULE -> moduleState
        TAB_ABOUT -> aboutState
        else -> appsState
    }
    val collapse = rememberGlasmioHeaderCollapse(state)
    val titles = mapOf(
        TAB_APPS to context.getString(R.string.app_name),
        TAB_MODULE to "Module",
        TAB_ABOUT to "About",
    )
    val heading = titles[tab] ?: context.getString(R.string.app_name)

    Box(Modifier.fillMaxSize()) {
        GlasmioPageBody(
            contentPadding = PaddingValues(
                start = 16.dp,
                top = 56.dp,
                end = 16.dp,
                bottom = BarClearance + 28.dp,
            ),
            topBarBlurProgress = collapse,
            backgroundColor = androidx.compose.ui.graphics.Color.Transparent,
            background = { WallpaperFill() },
            modifier = Modifier.fillMaxSize(),
        ) { padding ->
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                state = state,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = padding.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
                    top = padding.calculateTopPadding(),
                    end = padding.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
                    bottom = padding.calculateBottomPadding(),
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
                    LargeTitle(heading, collapse)
                }
                item(key = "subtitle", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = when (tab) {
                            TAB_MODULE -> "Behaviour that applies to every patched app"
                            TAB_ABOUT -> versionLabel
                            else -> if (service == null) "Service not connected"
                            else "${appPatchConfigurations.size} apps \u00b7 $versionLabel"
                        },
                        style = IosTypography.subheadline,
                        color = colors.secondaryContent,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

                when (tab) {
                    TAB_APPS -> appCatalog(service, onOpenApp, context)
                    TAB_MODULE -> moduleCatalog(
                        context, buildStamp, isIconHidden, onHideIconChange,
                        reduceTransparency, onReduceTransparencyChange, onCheckUpdate,
                    )
                    else -> aboutCatalog(context, versionLabel, onOpenUrl)
                }

                item(key = "status", span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        Modifier
                            .fillMaxWidth()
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

        GlasmioNavigationBar(
            items = listOf(
                GlasmioTabItem(TAB_APPS, "Apps", SfSymbol.House),
                GlasmioTabItem(TAB_MODULE, "Module", SfSymbol.Gearshape),
                GlasmioTabItem(TAB_ABOUT, "About", SfSymbol.InfoCircle),
            ),
            selectedKey = tab,
            onSelected = { tab = it },
            onExpand = {},
            compactProgress = barProgress,
            compactSize = 48.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 8.dp)
                .navigationBarsPadding(),
        )
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.appCatalog(
    service: XposedService?,
    onOpenApp: (AppPatchInfo) -> Unit,
    context: Context,
) {
    if (service == null) {
        item(key = "inactive", span = { GridItemSpan(maxLineSpan) }) {
            GlasmioGroupedList {
                GlasmioPreferenceEntry(
                    title = { Text(context.getString(R.string.module_not_activated_summary)) },
                    description = "Enable the module in LSPosed, then reopen this screen.",
                )
            }
        }
        return
    }
    items(appPatchConfigurations, key = { it.appName }) { info ->
        AppCard(info, context, onOpenApp)
    }
}

@Composable
private fun AppCard(
    info: AppPatchInfo,
    context: Context,
    onOpenApp: (AppPatchInfo) -> Unit,
) {
    val colors = LocalGlassColors.current
    val icon = remember(info.packageName) { loadAppIcon(context, info.packageName) }
    val initial = remember(info.appName) { info.appName.take(1).uppercase() }
    val enabled = remember(info) { info.patches.count { it.use } }
    val click = remember(info) { { onOpenApp(info) } }

    GlasmioCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 124.dp),
        onClick = click,
    ) {
        Column(
            Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (icon != null) AppIcon(icon) else AppIconFallback(initial)
            Spacer(Modifier.height(7.dp))
            Text(info.appName, style = IosTypography.headline, maxLines = 1)
            Text(
                text = if (enabled > 0) "${info.patches.size} patches" else "Nothing enabled",
                style = IosTypography.caption1,
                color = if (enabled > 0) colors.secondaryContent else colors.tertiaryContent,
                maxLines = 1,
            )
        }
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.moduleCatalog(
    context: Context,
    buildStamp: String,
    isIconHidden: Boolean,
    onHideIconChange: (Boolean) -> Unit,
    reduceTransparency: Boolean,
    onReduceTransparencyChange: (Boolean) -> Unit,
    onCheckUpdate: () -> Unit,
) {
    item(key = "module-switches", span = { GridItemSpan(maxLineSpan) }) {
        GlasmioGroupedList {
            GlasmioSwitchPreference(
                title = { Text(context.getString(R.string.hide_icon_title)) },
                description = context.getString(R.string.hide_icon_summary),
                checked = isIconHidden,
                onCheckedChange = onHideIconChange,
            )
            GlasmioSwitchPreference(
                title = { Text("Reduce transparency") },
                description = "Drops the glass blur. Turning it on trades the material for a flat " +
                    "surface if the grid ever feels heavy.",
                checked = reduceTransparency,
                onCheckedChange = onReduceTransparencyChange,
                showTopSeparator = true,
            )
        }
    }
    item(key = "module-update", span = { GridItemSpan(maxLineSpan) }) {
        GlasmioGroupedList {
            GlasmioListRow(
                "Check for updates",
                subtitle = buildStamp,
                systemName = "arrow.down.circle",
                showTopSeparator = false,
                onClick = onCheckUpdate,
            )
        }
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.aboutCatalog(
    context: Context,
    versionLabel: String,
    onOpenUrl: (String) -> Unit,
) {
    item(key = "about", span = { GridItemSpan(maxLineSpan) }) {
        GlasmioGroupedList {
            GlasmioListRow("ForkAlloy", detail = versionLabel, showTopSeparator = false)
            GlasmioListRow(
                context.getString(R.string.faq_title),
                subtitle = "github.com/HiwaYoshihiro/ForkAlloy",
                systemName = "questionmark.circle",
                onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy#readme") },
            )
            GlasmioListRow(
                "Morphe",
                subtitle = "This app uses code from Morphe.",
                systemName = "puzzlepiece.extension",
                onClick = { onOpenUrl("https://morphe.software") },
            )
            GlasmioListRow(
                context.getString(R.string.open_source_license),
                subtitle = "GPL-3.0 and third-party notices",
                systemName = "doc.text",
                onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy#credits") },
            )
        }
    }

    // The credits are part of the product, not paperwork: almost every layer here is somebody
    // else's work, and the README names them all.
    item(key = "credits-title", span = { GridItemSpan(maxLineSpan) }) {
        GlasmioSectionTitle("Built on")
    }
    item(key = "credits", span = { GridItemSpan(maxLineSpan) }) {
        GlasmioGroupedList {
            GlasmioListRow(
                "Glasmio",
                subtitle = "NEORUAA \u2014 the Liquid Glass UI this screen is drawn with",
                systemName = "sparkles",
                showTopSeparator = false,
                onClick = { onOpenUrl("https://github.com/NEORUAA/Glasmio") },
            )
            GlasmioListRow(
                "NexAlloy / ChsBuffer",
                subtitle = "Module architecture and the original patch set",
                systemName = "square.stack.3d.up",
                onClick = { onOpenUrl("https://github.com/NexAlloy/NexAlloy") },
            )
            GlasmioListRow(
                "gnadgnaoh",
                subtitle = "SexAlloy, and the Zalo patches",
                systemName = "shippingbox",
                onClick = { onOpenUrl("https://github.com/gnadgnaoh/SexAlloy") },
            )
            GlasmioListRow(
                "ReVanced and Morphe",
                subtitle = "Upstream patch ideas and extension code",
                systemName = "wrench.and.screwdriver",
                onClick = { onOpenUrl("https://github.com/ReVanced") },
            )
            GlasmioListRow(
                "LSPosed / libxposed",
                subtitle = "The hooking framework",
                systemName = "puzzlepiece.extension",
                onClick = { onOpenUrl("https://github.com/LSPosed/LSPosed") },
            )
        }
    }
}

@Composable
private fun LargeTitle(title: String, collapse: Float) {
    val current = remember(collapse) { collapse }
    Text(
        title,
        style = IosTypography.largeTitle,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val progress = current.coerceIn(0f, 1f)
                alpha = 1f - progress
                scaleX = 1f - 0.04f * progress
                scaleY = scaleX
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .padding(horizontal = 4.dp, vertical = 6.dp),
    )
}

/** The target app's own icon, which reads as an iOS settings tile better than a generic glyph. */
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
