package io.github.nexalloy.activity

import android.content.ComponentCallbacks2
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import app.morphe.extension.shared.Utils
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import io.github.libxposed.service.XposedService
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.IosPageHorizontalPadding
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.LocalGroupedListBackgroundAlpha
import io.github.neoruaa.glasmio.core.segmentedControlBackground
import io.github.neoruaa.glasmio.core.swipeBackExcluded
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionGroup
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionStyle
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.glassBackdropSource
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.rememberSharedGlassBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.LocalGlassAdaptiveLuminanceRange
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCombinedBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.configureGlassDynamicRange
import io.github.neoruaa.glasmio.glass.render.isRuntimeShaderSupported
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.preference.GlasmioSwitchPreference
import io.github.neoruaa.glasmio.scaffold.GlasmioAdaptiveNavigationScaffold
import io.github.neoruaa.glasmio.scaffold.GlasmioFloatingSearch
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderAction
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderGroup
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderScrollState
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderSpec
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationBarWithTrailingItem
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationLayout
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationOperation
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationScaffold
import io.github.neoruaa.glasmio.scaffold.GlasmioPageBody
import io.github.neoruaa.glasmio.scaffold.GlasmioPageTitle
import io.github.neoruaa.glasmio.scaffold.GlasmioPullToRefreshBox
import io.github.neoruaa.glasmio.scaffold.LocalGlasmioNavigationLayout
import io.github.neoruaa.glasmio.scaffold.glasmioAdaptiveContent
import io.github.neoruaa.glasmio.scaffold.glasmioHorizontalContentPadding
import io.github.neoruaa.glasmio.scaffold.glasmioHorizontalEdgeToEdge
import io.github.neoruaa.glasmio.scaffold.glasmioNavigationLayout
import io.github.neoruaa.glasmio.scaffold.glasmioNavigationScrollHint
import io.github.neoruaa.glasmio.scaffold.navigation.GlasmioDecoratedNavDisplay
import io.github.neoruaa.glasmio.scaffold.navigation.GlasmioNavHeaderMotion
import io.github.neoruaa.glasmio.scaffold.navigation.iosPopTransitionSpec
import io.github.neoruaa.glasmio.scaffold.navigation.iosPredictivePopTransitionSpec
import io.github.neoruaa.glasmio.scaffold.navigation.iosTransitionSpec
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioAdaptiveNavigationState
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderCollapseState
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdgeState
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioNavigationScrollState
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioSearchTransition
import io.github.neoruaa.glasmio.ui.CompactBottomControlSize
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioCard
import io.github.neoruaa.glasmio.ui.GlasmioColorPicker
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioListValuePill
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioPopUpButton
import io.github.neoruaa.glasmio.ui.GlasmioPopover
import io.github.neoruaa.glasmio.ui.GlasmioSectionTitle
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import io.github.neoruaa.glasmio.ui.GlasmioSidebar
import io.github.neoruaa.glasmio.ui.GlasmioSidebarRow
import io.github.neoruaa.glasmio.ui.GlasmioSidebarSearchField
import io.github.neoruaa.glasmio.ui.GlasmioSidebarSectionHeader
import io.github.neoruaa.glasmio.ui.GlasmioSidebarToggleIcon
import io.github.neoruaa.glasmio.ui.GlasmioSidebarToolbar
import io.github.neoruaa.glasmio.ui.GlasmioSlider
import io.github.neoruaa.glasmio.ui.GlasmioStepper
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import io.github.neoruaa.glasmio.ui.GlasmioTabBar
import io.github.neoruaa.glasmio.ui.GlasmioTabBarDefaults
import io.github.neoruaa.glasmio.ui.GlasmioTabItem
import io.github.neoruaa.glasmio.ui.GlasmioVolumeSlider
import io.github.neoruaa.glasmio.ui.NavigationBarSurfaceHeight
import io.github.neoruaa.glasmio.ui.glasmioGroupedListBackground
import io.github.nexalloy.AppPatchInfo
import io.github.nexalloy.BuildConfig
import io.github.nexalloy.R
import io.github.nexalloy.appPatchConfigurations
import io.github.nexalloy.common.UpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val CardShape24 = ContinuousRoundedRectangle(24.dp)
private val CardShape26 = ContinuousRoundedRectangle(26.dp)
private val CardShape28 = ContinuousRoundedRectangle(28.dp)
private val CardShape30 = ContinuousRoundedRectangle(30.dp)
private val PillCapsule = Capsule()
private val SearchTrailingTabItem = GlasmioTabItem(ROUTE_SEARCH, "Search", SfSymbol.Search)
private val AdaptiveGlassLuminanceRange = 0.2f..0.5f
private val SurfaceStyleSegmentItems = listOf(
    ForkAlloySurfaceStyle.Clean to "Standard",
    ForkAlloySurfaceStyle.Regular to "Regular",
    ForkAlloySurfaceStyle.Clear to "Clear",
)
private val GridLayoutPopUpItems = listOf(true, false)

/**
 * ForkAlloy Settings — built with Glasmio's full iOS 27 Liquid Glass navigation architecture:
 * - Single shared `navigationBackdrop` exported by `GlasmioNavigationScaffold`
 * - Pre-rasterized `bottomBackdrop` via `rememberSharedGlassBackdrop` + `GlasmioNavigationBarWithTrailingItem`
 *   so the floating tab bar cleanly refracts scrolling cards and lifts its liquid lens without distortion
 * - Morphing header buttons, collapsing large titles with progressive blur, floating search morph,
 *   iOS push/pop + interactive edge swipe-back (`GlasmioDecoratedNavDisplay`), Liquid Menus, Bottom Sheets,
 *   and live `Standard` / `Regular Glass` / `Clear Glass` materials over sculpted silk wallpaper.
 */
class SettingsActivity : ComponentActivity(), SettingApplication.ServiceStateListener {

    /**
     * Android picks the display mode from what the foreground app asks for. With no request it
     * settles on the 60 Hz mode, so every glass transition reads as a stutter even when the frame
     * time would have fit a faster panel. Ask for the fastest mode this display reports and let the
     * platform step back down on its own if the app cannot keep up.
     */
    private fun applyPreferredRefreshRate(liteMode: Boolean) {
        if (liteMode) {
            window.attributes = window.attributes.apply { preferredRefreshRate = 0f }
            return
        }
        val best = display?.supportedModes?.maxByOrNull { it.refreshRate } ?: return
        if (best.refreshRate <= 0f) return
        window.attributes = window.attributes.apply { preferredRefreshRate = best.refreshRate }
    }

    private var service by mutableStateOf<XposedService?>(null)
    private var iconHidden by mutableStateOf(false)
    private var powerSaveMode by mutableStateOf(false)
    private var appDarkAppearance: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialPrefs = GlassPrefs.load(this)
        val deviceLowEnd = ForkAlloyDeviceTier.isLowEndDevice(this)
        powerSaveMode = ForkAlloyDeviceTier.isPowerSaveMode(this)
        val initialLite = initialPrefs.isLiteActive(deviceLowEnd, powerSaveMode)
        val initialSurface = initialPrefs.effectiveSurfaceStyle(deviceLowEnd, powerSaveMode)
        val systemDarkInitial =
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val initialDark = initialPrefs.resolveDark(systemDarkInitial)
        appDarkAppearance = initialDark
        configureGlassDynamicRange(window, initialPrefs.effectiveHdrOutput(deviceLowEnd, powerSaveMode))
        if (initialSurface.usesWallpaper) {
            val dm = resources.displayMetrics
            ForkAlloyWallpaperCache.warmUpAsync(
                applicationContext,
                initialDark,
                dm.widthPixels,
                dm.heightPixels,
                lowMemory = deviceLowEnd,
            )
        }

        val systemBarStyle = SystemBarStyle.auto(
            android.graphics.Color.TRANSPARENT,
            android.graphics.Color.TRANSPARENT,
        ) { res ->
            appDarkAppearance ?: (
                (res.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            )
        }
        enableEdgeToEdge(statusBarStyle = systemBarStyle, navigationBarStyle = systemBarStyle)
        applyPreferredRefreshRate(initialLite)

        // Registered BEFORE setContent so Compose back handlers (NavDisplay, Search, Sheets, Menus)
        // take precedence while on detail routes/overlays, and root back closes the task cleanly.
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    finishAndRemoveTask()
                }
            },
        )

        Utils.setContext(this)

        setContent {
            var uiPrefs by remember { mutableStateOf(initialPrefs) }
            val currentPowerSave = powerSaveMode
            fun updatePrefs(next: ForkAlloyUiPreferences) {
                if (next == uiPrefs) return
                val hdrChanged = next.effectiveHdrOutput(deviceLowEnd, currentPowerSave) !=
                    uiPrefs.effectiveHdrOutput(deviceLowEnd, currentPowerSave)
                val nextLite = next.isLiteActive(deviceLowEnd, currentPowerSave)
                GlassPrefs.save(applicationContext, next)
                uiPrefs = next
                if (nextLite) {
                    ForkAlloyWallpaperCache.clear()
                }
                applyPreferredRefreshRate(nextLite)
                if (hdrChanged) recreate()
            }

            val systemDark = isSystemInDarkTheme()
            val isDark = uiPrefs.resolveDark(systemDark)
            var appliedSystemBarDark by remember { mutableStateOf<Boolean?>(null) }
            SideEffect {
                if (appliedSystemBarDark != isDark) {
                    appliedSystemBarDark = isDark
                    appDarkAppearance = isDark
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !isDark
                        isAppearanceLightNavigationBars = !isDark
                    }
                }
            }

            val liteActive = uiPrefs.isLiteActive(deviceLowEnd, currentPowerSave)
            val effectiveSurface = uiPrefs.effectiveSurfaceStyle(deviceLowEnd, currentPowerSave)
            val appearance = remember(uiPrefs, deviceLowEnd, currentPowerSave) {
                uiPrefs.toGlassAppearance(deviceLowEnd, currentPowerSave)
            }
            val versionLabel = remember {
                "${BuildConfig.VERSION_NAME} (${BuildConfig.COMMIT_HASH})"
            }
            val buildStamp = remember {
                "Updated " + DateUtils.getRelativeTimeSpanString(BuildConfig.COMMIT_DATE * 1000)
            }
            val onHideIcon = remember {
                { hidden: Boolean ->
                    applyIconHidden(hidden)
                    iconHidden = hidden
                }
            }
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
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    Unit
                }
            }

            ForkAlloyGlassTheme(
                isDark = isDark,
                appearance = appearance,
                customAccent = uiPrefs.resolveAccent(),
            ) {
                ForkAlloyRootNavigation(
                    service = service,
                    uiPrefs = uiPrefs,
                    effectiveSurface = effectiveSurface,
                    liteActive = liteActive,
                    deviceLowEnd = deviceLowEnd,
                    powerSaveMode = currentPowerSave,
                    isDark = isDark,
                    onUpdatePrefs = ::updatePrefs,
                    versionLabel = versionLabel,
                    buildStamp = buildStamp,
                    isIconHidden = iconHidden,
                    onHideIconChange = onHideIcon,
                    onCheckUpdate = onCheckUpdate,
                    onOpenUrl = onOpenUrl,
                    onExitRoot = { finishAndRemoveTask() },
                )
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
        powerSaveMode = ForkAlloyDeviceTier.isPowerSaveMode(this)
        SettingApplication.addServiceStateListener(this, true)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            ForkAlloyWallpaperCache.clear()
            clearAppIconCache()
        }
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
}

private fun routeTitle(context: Context, route: String): String = when {
    route == ROUTE_APPS -> context.getString(R.string.app_name)
    route == ROUTE_MATERIALS -> "Materials Studio"
    route == ROUTE_MODULE -> "Settings"
    route == ROUTE_ABOUT -> "About"
    route == ROUTE_SEARCH -> "Search"
    route == ROUTE_ADAPTIVE_GLASS -> "Adaptive Glass"
    route.isAppDetailRoute() -> route.appDetailName()
    else -> route
}

@Composable
private fun ForkAlloyRootNavigation(
    service: XposedService?,
    uiPrefs: ForkAlloyUiPreferences,
    effectiveSurface: ForkAlloySurfaceStyle,
    liteActive: Boolean,
    deviceLowEnd: Boolean,
    powerSaveMode: Boolean,
    isDark: Boolean,
    onUpdatePrefs: (ForkAlloyUiPreferences) -> Unit,
    versionLabel: String,
    buildStamp: String,
    isIconHidden: Boolean,
    onHideIconChange: (Boolean) -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onExitRoot: () -> Unit,
) {
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current
    val navigationDensity = LocalDensity.current.density
    val navLayout = glasmioNavigationLayout()
    val adaptiveNavState = rememberGlasmioAdaptiveNavigationState()
    val isTopTabs = navLayout == GlasmioNavigationLayout.TopTabs

    val tabOrder = remember { listOf(ROUTE_APPS, ROUTE_MODULE, ROUTE_ABOUT, ROUTE_SEARCH) }
    val tabStacks: SnapshotStateMap<String, SnapshotStateList<String>> = rememberSaveable(
        saver = Saver(
            save = { map ->
                tabOrder.map { tab ->
                    val entries = map[tab]?.toList().orEmpty()
                    "$tab\u001E${entries.joinToString("\u001F")}"
                }
            },
            restore = { saved ->
                val map = mutableStateMapOf<String, SnapshotStateList<String>>()
                saved.forEach { encoded ->
                    val parts = encoded.split("\u001E", limit = 2)
                    val tab = parts.getOrNull(0) ?: return@forEach
                    if (tab !in tabOrder) return@forEach
                    val items = parts.getOrNull(1)
                        ?.split("\u001F")
                        ?.filter { it.isNotEmpty() }
                        ?.ifEmpty { null }
                        ?: listOf(entryKey(tab, tab, 0))
                    map[tab] = items.toMutableStateList()
                }
                tabOrder.forEach { tab ->
                    if (tab !in map || map.getValue(tab).isEmpty()) {
                        map[tab] = mutableStateListOf(entryKey(tab, tab, 0))
                    }
                }
                map
            },
        ),
    ) {
        mutableStateMapOf(
            ROUTE_APPS to mutableStateListOf(entryKey(ROUTE_APPS, ROUTE_APPS, 0)),
            ROUTE_MODULE to mutableStateListOf(entryKey(ROUTE_MODULE, ROUTE_MODULE, 0)),
            ROUTE_ABOUT to mutableStateListOf(entryKey(ROUTE_ABOUT, ROUTE_ABOUT, 0)),
            ROUTE_SEARCH to mutableStateListOf(entryKey(ROUTE_SEARCH, ROUTE_SEARCH, 0)),
        )
    }

    val activeTabSaver = remember(tabOrder) {
        Saver<String, String>(
            save = { it },
            restore = { if (it in tabOrder) it else ROUTE_APPS },
        )
    }
    val returnTabSaver = remember {
        Saver<String, String>(
            save = { it },
            restore = { if (it in topLevelRoutes) it else ROUTE_APPS },
        )
    }
    var activeTab by rememberSaveable(stateSaver = activeTabSaver) { mutableStateOf(ROUTE_APPS) }
    var searchReturnTab by rememberSaveable(stateSaver = returnTabSaver) { mutableStateOf(ROUTE_APPS) }
    var catalogSort by rememberSaveable(uiPrefs.installedFirst) {
        mutableStateOf(
            if (uiPrefs.installedFirst) ForkAlloyCatalogSort.InstalledFirst
            else ForkAlloyCatalogSort.Alphabetical,
        )
    }
    val scrollToTopTriggers = remember { mutableStateMapOf<String, Int>() }
    val modifiedPackages = remember { mutableStateMapOf<String, Boolean>() }

    val activeStack = tabStacks.getValue(activeTab)
    val currentKey = activeStack.last()
    val currentEntryKey = rememberUpdatedState(currentKey)
    val currentRoute = rememberUpdatedState(currentKey.routeName())
    val searchActive = activeTab == ROUTE_SEARCH && activeStack.size == 1

    val displayBackStack by remember(tabOrder, tabStacks) {
        derivedStateOf {
            buildList {
                tabOrder.forEach { tab ->
                    if (tab != activeTab) add(tabStacks.getValue(tab).first())
                }
                addAll(tabStacks.getValue(activeTab))
            }
        }
    }
    val retainedTabKeys = remember(tabOrder, tabStacks) {
        tabOrder.map { tabStacks.getValue(it).first() }.toSet()
    }

    val headerEntries = remember { mutableMapOf<String, ForkAlloyHeaderEntry>() }
    fun headerEntry(key: String): ForkAlloyHeaderEntry = headerEntries.getOrPut(key) {
        ForkAlloyHeaderEntry()
    }

    var searchQuery by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var searchSourceBounds by remember { mutableStateOf<Rect?>(null) }
    val searchTransition = rememberGlasmioSearchTransition(searchActive)

    val activeScrollable = headerEntry(currentKey).scrollable
    val navigationScrollState = rememberGlasmioNavigationScrollState(
        scrollState = activeScrollable,
        enabled = !isTopTabs && activeStack.size == 1 && !searchActive,
    )
    val compactProgress = navigationScrollState.compactProgress

    val currentUiPrefs by rememberUpdatedState(uiPrefs)
    val currentEffectiveSurface by rememberUpdatedState(effectiveSurface)
    val currentLiteActive by rememberUpdatedState(liteActive)
    val currentIsDark by rememberUpdatedState(isDark)
    val currentOnUpdatePrefs by rememberUpdatedState(onUpdatePrefs)
    val currentService by rememberUpdatedState(service)
    val serviceApiVersion = remember(service) { runCatching { service?.apiVersion }.getOrNull() }
    val currentServiceApiVersion by rememberUpdatedState(serviceApiVersion)
    val totalPatches = remember { appPatchConfigurations.sumOf { visiblePatches(it).size } }
    val effectiveReduceTransparency = LocalGlassAppearance.current.reduceTransparency

    val navigate: (String) -> Unit = { route ->
        val stack = tabStacks.getValue(activeTab)
        if (stack.lastOrNull()?.routeName() != route) {
            stack.add(entryKey(route, tab = activeTab, level = stack.size))
        }
    }

    val openAppInTab: (String, String?, String) -> Unit = { appName, patchName, targetTab ->
        val route = appRoute(appName, patchName)
        activeTab = targetTab
        val stack = tabStacks.getValue(targetTab)
        if (stack.lastOrNull()?.routeName() != route) {
            stack.add(entryKey(route, tab = targetTab, level = stack.size))
        }
    }

    val openAppFromSearch: (String, String?) -> Unit = { appName, patchName ->
        val targetTab = if (searchReturnTab in topLevelRoutes) searchReturnTab else ROUTE_APPS
        openAppInTab(appName, patchName, targetTab)
    }

    val navigateBack: () -> Unit = {
        val stack = tabStacks.getValue(activeTab)
        when {
            stack.size > 1 -> stack.removeAt(stack.lastIndex)
            activeTab == ROUTE_SEARCH -> activeTab = searchReturnTab
            activeTab != ROUTE_APPS -> activeTab = ROUTE_APPS
            else -> onExitRoot()
        }
    }

    val reselectTab: (String) -> Unit = { tab ->
        val stack = tabStacks.getValue(tab)
        if (stack.size > 1) {
            while (stack.size > 1) {
                stack.removeAt(stack.lastIndex)
            }
        } else {
            scrollToTopTriggers[tab] = (scrollToTopTriggers[tab] ?: 0) + 1
        }
    }

    val selectTab: (String) -> Unit = { route ->
        when {
            route == ROUTE_SEARCH -> {
                if (activeTab != ROUTE_SEARCH) {
                    searchReturnTab = activeTab
                    activeTab = ROUTE_SEARCH
                }
            }
            route in topLevelRoutes -> {
                if (route == activeTab) reselectTab(route)
                else activeTab = route
            }
        }
    }

    // Shared backdrop architecture from Glasmio sample:
    // GlasmioNavigationScaffold records the entire rendered page into `navigationBackdrop`.
    // `bottomBackdrop` pre-rasterizes the navigation bar / top tab bar cleanly so liquid lens
    // refracts scrolling cards with zero nested RenderEffect feedback.
    val navigationBackdrop = rememberLayerBackdrop()
    val groupedBg = LocalGlassColors.current.groupedBackground
    val solidBottomBackdrop = remember(groupedBg) { SolidColorBackdrop(groupedBg) }
    val sharedBottomBackdrop = rememberSharedGlassBackdrop(navigationBackdrop, navigationBackdrop)
    val bottomBackdrop = if (effectiveReduceTransparency) solidBottomBackdrop else sharedBottomBackdrop
    val headerMotion = remember {
        GlasmioNavHeaderMotion(currentKey) { from, to, pop ->
            val fromStr = from as? String
            val toStr = to as? String
            when {
                usesTabTransition(fromStr, toStr) -> GlasmioNavigationOperation.Tab
                pop -> GlasmioNavigationOperation.Pop
                else -> GlasmioNavigationOperation.Push
            }
        }
    }
    SideEffect {
        if (headerEntries.size > displayBackStack.size) {
            val frame = headerMotion.frame.value
            val keep = buildSet(displayBackStack.size + 2) {
                addAll(displayBackStack)
                add(frame.fromEntryKey)
                add(frame.toEntryKey)
            }
            headerEntries.keys.retainAll(keep)
        }
    }

    var installedRefreshTick by remember { mutableIntStateOf(0) }
    val installedVersions by produceState<Map<String, String?>>(
        initialValue = emptyMap(),
        installedRefreshTick,
    ) {
        val appContext = context.applicationContext ?: context
        val versions = withContext(Dispatchers.IO) {
            appPatchConfigurations.associate { info ->
                info.packageName to installedVersionName(appContext, info.packageName)
            }
        }
        value = versions
        val installedPackages = versions.mapNotNull { (pkg, ver) -> pkg.takeIf { ver != null } }
        if (installedPackages.isNotEmpty()) {
            prefetchAppIcons(appContext, installedPackages)
        }
    }
    val nonNullInstalled = remember(installedVersions) {
        buildMap(installedVersions.size) {
            installedVersions.forEach { (pkg, ver) -> if (ver != null) put(pkg, ver) }
        }
    }
    val refreshInstalled: () -> Unit = {
        clearAppIconCache()
        clearInstalledVersionCache()
        installedRefreshTick++
    }

    val toggleQuickDark: () -> Unit = {
        val nextTheme = if (currentIsDark) ForkAlloyThemeMode.Light else ForkAlloyThemeMode.Dark
        currentOnUpdatePrefs(currentUiPrefs.copy(themeMode = nextTheme))
    }

    val isAppsSelected = activeTab == ROUTE_APPS
    val tabBarItems = remember(isAppsSelected) {
        listOf(
            GlasmioTabItem(ROUTE_APPS, "Apps", if (isAppsSelected) SfSymbol.HouseFilled else SfSymbol.House),
            GlasmioTabItem(ROUTE_MODULE, "Settings", SfSymbol.Gearshape),
            GlasmioTabItem(ROUTE_ABOUT, "About", SfSymbol.InfoCircle),
        )
    }
    val preferredTopBarWidth = GlasmioTabBarDefaults.preferredWidth(tabBarItems, showsSidebar = true)

    val saveableDecorator = rememberSaveableStateHolderNavEntryDecorator<String>()
    val decoratedEntries = rememberDecoratedNavEntries(
        backStack = displayBackStack,
        entryDecorators = listOf(saveableDecorator),
        entryProvider = { entryKey ->
            NavEntry(key = entryKey, contentKey = entryKey) {
                val route = entryKey.routeName()
                val tabKey = entryKey.entryTabKey(ROUTE_APPS)
                val entry = headerEntry(entryKey)
                val tabScrollTrigger = scrollToTopTriggers[tabKey] ?: 0
                CompositionLocalProvider(LocalForkAlloyHeaderEntry provides entry) {
                    val usesSplitAdaptiveBackdrop = route == ROUTE_ADAPTIVE_GLASS
                    val usesSilkWallpaper = !usesSplitAdaptiveBackdrop &&
                        !effectiveReduceTransparency &&
                        (route == ROUTE_MATERIALS || currentEffectiveSurface.usesWallpaper)

                    val overlay: @Composable BoxScope.(LayerBackdrop?) -> Unit = { source ->
                        val isTopLevel = route in topLevelRoutes || route.isSearchRoute()
                        val navigationInset = WindowInsets.navigationBars
                            .asPaddingValues()
                            .calculateBottomPadding()
                        val bottomPadding = navigationInset +
                            if (!isTopTabs && isTopLevel) NavigationBarSurfaceHeight + 10.dp else 0.dp

                        CompositionLocalProvider(LocalBlurBackdrop provides navigationBackdrop) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .glasmioAdaptiveContent()
                                    .then(
                                        if (currentEntryKey.value == entryKey && !isTopTabs) {
                                            Modifier.nestedScroll(navigationScrollState.nestedScrollConnection)
                                        } else Modifier,
                                    ),
                            ) {
                                Box(Modifier.fillMaxSize()) {
                                    when {
                                        route == ROUTE_ADAPTIVE_GLASS -> {
                                            AdaptiveGlassPlaygroundPage(
                                                bottomPadding = bottomPadding,
                                                isDark = currentIsDark,
                                                onToggleDark = toggleQuickDark,
                                            )
                                        }

                                        route.isAppDetailRoute() -> {
                                            val targetApp = remember(route) {
                                                appPatchConfigurations.find {
                                                    it.appName == route.appDetailName()
                                                }
                                            }
                                            if (targetApp != null) {
                                                AppPatchDetailPage(
                                                    info = targetApp,
                                                    highlightPatch = route.appDetailPatch(),
                                                    service = currentService,
                                                    surfaceStyle = currentEffectiveSurface,
                                                    bottomPadding = bottomPadding,
                                                    wallpaper = source.takeIf { usesSilkWallpaper },
                                                    scrollToTopTrigger = tabScrollTrigger,
                                                    isModifiedInSession = targetApp.packageName in modifiedPackages,
                                                    onPackageModified = { pkg -> modifiedPackages[pkg] = true },
                                                )
                                            }
                                        }

                                        else -> {
                                            val pageTitle = routeTitle(context, route)
                                            ForkAlloyPage(
                                                title = pageTitle,
                                                bottomPadding = bottomPadding,
                                                wallpaper = source.takeIf { usesSilkWallpaper },
                                                scrollToTopTrigger = tabScrollTrigger,
                                            ) { layout ->
                                                when (route) {
                                                    ROUTE_APPS -> AppsCatalogPage(
                                                        layout = layout,
                                                        service = currentService,
                                                        serviceApiVersion = currentServiceApiVersion,
                                                        totalPatches = totalPatches,
                                                        uiPrefs = currentUiPrefs,
                                                        effectiveSurface = currentEffectiveSurface,
                                                        liteActive = currentLiteActive,
                                                        isDark = currentIsDark,
                                                        nonNullInstalled = nonNullInstalled,
                                                        modifiedPackages = modifiedPackages.keys.toSet(),
                                                        sortMode = catalogSort,
                                                        onSortModeChange = { nextSort ->
                                                            catalogSort = nextSort
                                                            val nextPref = nextSort == ForkAlloyCatalogSort.InstalledFirst
                                                            if (nextPref != currentUiPrefs.installedFirst) {
                                                                currentOnUpdatePrefs(
                                                                    currentUiPrefs.copy(installedFirst = nextPref),
                                                                )
                                                            }
                                                        },
                                                        onClearModified = { modifiedPackages.clear() },
                                                        onRefreshInstalled = refreshInstalled,
                                                        onToggleLayout = {
                                                            currentOnUpdatePrefs(
                                                                currentUiPrefs.copy(gridLayout = !currentUiPrefs.gridLayout),
                                                            )
                                                        },
                                                        onToggleDark = toggleQuickDark,
                                                        onOpenApp = { info -> navigate(appRoute(info.appName)) },
                                                        onOpenSettings = { selectTab(ROUTE_MODULE) },
                                                    )

                                                    ROUTE_MATERIALS -> MaterialsStudioPage(
                                                        layout = layout,
                                                        uiPrefs = currentUiPrefs,
                                                        effectiveSurface = currentEffectiveSurface,
                                                        liteActive = currentLiteActive,
                                                        onUpdatePrefs = currentOnUpdatePrefs,
                                                        onOpenAdaptivePlayground = { navigate(ROUTE_ADAPTIVE_GLASS) },
                                                    )

                                                    ROUTE_MODULE -> ModuleSettingsPage(
                                                        layout = layout,
                                                        service = currentService,
                                                        serviceApiVersion = currentServiceApiVersion,
                                                        uiPrefs = currentUiPrefs,
                                                        effectiveSurface = currentEffectiveSurface,
                                                        liteActive = currentLiteActive,
                                                        deviceLowEnd = deviceLowEnd,
                                                        powerSaveMode = powerSaveMode,
                                                        onUpdatePrefs = currentOnUpdatePrefs,
                                                        installedCount = nonNullInstalled.size,
                                                        buildStamp = buildStamp,
                                                        isIconHidden = isIconHidden,
                                                        onHideIconChange = onHideIconChange,
                                                        onCheckUpdate = onCheckUpdate,
                                                        onRefreshInstalled = refreshInstalled,
                                                        onOpenMaterials = { navigate(ROUTE_MATERIALS) },
                                                    )

                                                    ROUTE_ABOUT -> AboutPage(
                                                        layout = layout,
                                                        service = currentService,
                                                        totalPatches = totalPatches,
                                                        versionLabel = versionLabel,
                                                        buildStamp = buildStamp,
                                                        surfaceStyle = currentEffectiveSurface,
                                                        onOpenUrl = onOpenUrl,
                                                    )

                                                    ROUTE_SEARCH -> SearchLandingPage(
                                                        layout = layout,
                                                        nonNullInstalled = nonNullInstalled,
                                                        onQuickQuery = { chip ->
                                                            searchQuery = TextFieldValue(chip, TextRange(chip.length))
                                                        },
                                                        onOpenApp = { appName -> openAppFromSearch(appName, null) },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                GlasmioPageTitle(entryKey)
                            }
                        }
                    }

                    when {
                        usesSplitAdaptiveBackdrop -> {
                            GlasmioBackdropHost(
                                modifier = Modifier.fillMaxSize(),
                                sampledContent = { SplitAdaptiveWallpaper() },
                                overlayContent = { source -> overlay(source) },
                            )
                        }

                        usesSilkWallpaper -> {
                            GlasmioBackdropHost(
                                modifier = Modifier.fillMaxSize(),
                                sampledContentClipped = true,
                                sampledContent = { source ->
                                    ForkAlloyWallpaper(
                                        Modifier
                                            .drawWithContent {
                                                if (drawContext.graphicsLayer === source.graphicsLayer) {
                                                    drawContent()
                                                }
                                            }
                                            .graphicsLayer(),
                                    )
                                },
                                overlayContent = { source -> overlay(source) },
                            )
                        }

                        else -> {
                            val pageBg = LocalGlassColors.current.groupedBackground
                            val solidBackdrop = remember(pageBg) { SolidColorBackdrop(pageBg) }
                            CompositionLocalProvider(LocalGlassBackdrop provides solidBackdrop) {
                                Box(Modifier.fillMaxSize()) { overlay(null) }
                            }
                        }
                    }
                }
            }
        },
    )

    GlasmioAdaptiveNavigationScaffold(
        state = adaptiveNavState,
        layout = navLayout,
        contentBackdrop = navigationBackdrop,
        sidebar = {
            ForkAlloySidebar(
                activeTab = activeTab,
                activeRoute = currentRoute.value,
                installedVersions = installedVersions,
                onSelectTab = { tab -> selectTab(tab) },
                onOpenApp = { info -> openAppInTab(info.appName, null, ROUTE_APPS) },
                onCloseSidebar = { adaptiveNavState.sidebarExpanded = false },
            )
        },
    ) {
        GlasmioFloatingSearch(
            active = searchActive,
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            onSearch = {},
            onDismiss = navigateBack,
            placeholder = "Search apps & $totalPatches patches",
            cancelLabel = "Cancel",
            backdrop = navigationBackdrop,
            transition = searchTransition,
            sourceBoundsInWindow = searchSourceBounds,
            results = { padding ->
                ForkAlloySearchResults(
                    query = searchQuery.text,
                    padding = padding,
                    nonNullInstalled = nonNullInstalled,
                    onQuickQuery = { chip ->
                        searchQuery = TextFieldValue(chip, TextRange(chip.length))
                    },
                    onOpenApp = { appName, patchName -> openAppFromSearch(appName, patchName) },
                )
            },
        ) {
            Box(Modifier.fillMaxSize()) {
                val searchMorphActive by remember(searchTransition) {
                    derivedStateOf { searchTransition.progressState.value > 0f }
                }
                val showNavigationChrome = (activeTab in topLevelRoutes && activeStack.size == 1) || searchMorphActive

                GlasmioNavigationScaffold(
                    contentBackdrop = navigationBackdrop,
                    motion = headerMotion,
                    topBarPreferredWidth = if (isTopTabs && showNavigationChrome) preferredTopBarWidth else null,
                    topBar = if (isTopTabs && showNavigationChrome) {
                        { _ ->
                            GlasmioBackdropProvider(bottomBackdrop) {
                                GlasmioTabBar(
                                    items = tabBarItems,
                                    selectedKey = if (activeTab == ROUTE_SEARCH) ROUTE_SEARCH else activeTab,
                                    onSelected = selectTab,
                                    onReselect = reselectTab,
                                    onSearchClick = { selectTab(ROUTE_SEARCH) },
                                    searchKey = ROUTE_SEARCH,
                                    onSidebarToggle = adaptiveNavState::toggleSidebar,
                                    backdrop = bottomBackdrop,
                                    onSearchBoundsChanged = { bounds -> searchSourceBounds = bounds },
                                    modifier = Modifier.graphicsLayer {
                                        alpha = 1f - searchTransition.progressState.value.coerceIn(0f, 1f)
                                    },
                                )
                            }
                        }
                    } else null,
                    header = { entryKey ->
                        val key = entryKey as String
                        val route = key.routeName()
                        val entry = headerEntry(key)
                        val appearanceAction = GlasmioHeaderAction(
                            key = "appearance.toggle",
                            visualKey = if (isDark) "sun.max" else "moon",
                            contentDescription = if (isDark) "Switch to Light" else "Switch to Dark",
                            onClick = toggleQuickDark,
                        ) { SfIcon(if (isDark) "sun.max" else "moon", null) }
                        val title = routeTitle(context, route)
                        GlasmioHeaderSpec(
                            title = title,
                            leading = if (route in topLevelRoutes || route.isSearchRoute()) {
                                if (isTopTabs && route in topLevelRoutes) listOf(
                                    GlasmioHeaderGroup(
                                        key = "sidebar",
                                        actions = listOf(
                                            GlasmioHeaderAction(
                                                key = "sidebar.toggle",
                                                visualKey = "sidebar.leading",
                                                contentDescription = "Sidebar",
                                                onClick = adaptiveNavState::toggleSidebar,
                                            ) { GlasmioSidebarToggleIcon() },
                                        ),
                                    ),
                                ) else emptyList()
                            } else {
                                listOf(
                                    GlasmioHeaderGroup(
                                        key = "navigation",
                                        actions = listOf(
                                            GlasmioHeaderAction(
                                                key = "navigation.back",
                                                visualKey = "chevron.backward",
                                                contentDescription = "Back",
                                                onClick = navigateBack,
                                            ) { SfIcon(SfSymbol.ChevronBack, null, mirrored = true) },
                                        ),
                                    ),
                                )
                            },
                            trailing = entry.trailingGroups ?: listOf(
                                GlasmioHeaderGroup(
                                    key = "primary",
                                    actions = entry.actions ?: listOf(appearanceAction),
                                ),
                            ),
                            scrollState = entry.scroll,
                        )
                    },
                ) { headerPadding ->
                    CompositionLocalProvider(LocalForkAlloyHeaderPadding provides headerPadding) {
                        Box(Modifier.fillMaxSize()) {
                            GlasmioDecoratedNavDisplay(
                                entries = decoratedEntries,
                                motion = headerMotion,
                                modifier = Modifier.fillMaxSize(),
                                swipeBackEnabled = activeStack.size > 1,
                                onBack = navigateBack,
                                retainedTabKeys = retainedTabKeys,
                                transitionSpec = {
                                    if (usesNavTabTransition()) rootTabTransition()
                                    else iosTransitionSpec<String>(layoutDirection, navigationDensity).invoke(this)
                                },
                                popTransitionSpec = {
                                    if (usesNavTabTransition()) rootTabTransition()
                                    else iosPopTransitionSpec<String>(layoutDirection, navigationDensity).invoke(this)
                                },
                                predictivePopTransitionSpec = { swipeEdge ->
                                    if (usesNavTabTransition()) rootTabTransition()
                                    else iosPredictivePopTransitionSpec<String>(layoutDirection, navigationDensity).invoke(this, swipeEdge)
                                },
                            )
                        }
                    }
                }

                if (!isTopTabs && showNavigationChrome) {
                    GlasmioBackdropProvider(bottomBackdrop) {
                        ForkAlloyBottomBar(
                            selected = if (activeTab == ROUTE_SEARCH) ROUTE_SEARCH else activeTab,
                            onSelected = selectTab,
                            onReselect = reselectTab,
                            onSearch = { selectTab(ROUTE_SEARCH) },
                            detachTrailingItem = uiPrefs.separateSearchItem,
                            onItemBoundsChanged = { key, bounds ->
                                if (key == ROUTE_SEARCH) searchSourceBounds = bounds
                            },
                            backdrop = bottomBackdrop,
                            compactProgress = compactProgress,
                            scrollHintProgress = navigationScrollState.scrollHintProgress,
                            onExpand = navigationScrollState::expand,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .graphicsLayer {
                                    val searchMorph = searchTransition.progressState.value.coerceIn(0f, 1f)
                                    alpha = 1f - searchMorph
                                    val scale = 1f - 0.08f * searchMorph
                                    scaleX = scale
                                    scaleY = scale
                                    transformOrigin = TransformOrigin(
                                        if (layoutDirection == LayoutDirection.Rtl) 0f else 1f,
                                        1f,
                                    )
                                },
                        )
                    }
                }
            }
        }
    }
}

private fun Scene<String>.forkAlloyEntryKey(): String? =
    entries.lastOrNull()?.contentKey as? String

private fun AnimatedContentTransitionScope<Scene<String>>.usesNavTabTransition(): Boolean =
    usesTabTransition(initialState.forkAlloyEntryKey(), targetState.forkAlloyEntryKey())

private fun AnimatedContentTransitionScope<Scene<String>>.rootTabTransition(): ContentTransform =
    fadeIn() togetherWith fadeOut()

@Composable
private fun ForkAlloySidebar(
    activeTab: String,
    activeRoute: String,
    installedVersions: Map<String, String?>,
    onSelectTab: (String) -> Unit,
    onOpenApp: (AppPatchInfo) -> Unit,
    onCloseSidebar: () -> Unit,
) {
    val colors = LocalGlassColors.current
    var sidebarQuery by rememberSaveable { mutableStateOf("") }
    var installedExpanded by rememberSaveable { mutableStateOf(true) }
    var catalogExpanded by rememberSaveable { mutableStateOf(true) }
    val trimmed = sidebarQuery.trim()

    val filteredApps = remember(trimmed) {
        if (trimmed.isEmpty()) appPatchConfigurations
        else appPatchConfigurations.filter {
            it.appName.contains(trimmed, ignoreCase = true) ||
                it.packageName.contains(trimmed, ignoreCase = true)
        }
    }
    val installedApps = remember(filteredApps, installedVersions) {
        filteredApps.filter { installedVersions[it.packageName] != null }
    }

    GlasmioSidebar(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom))
                .padding(horizontal = 14.dp),
        ) {
            GlasmioSidebarToolbar(
                leading = {
                    Row(
                        modifier = Modifier.padding(start = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SquircleIconTile(
                            systemName = "square.3.layers.3d",
                            tint = colors.accent,
                            size = 26.dp,
                            iconSize = 14.dp,
                            cornerRadius = 7.dp,
                        )
                        Text(
                            text = "ForkAlloy",
                            style = IosTypography.headline,
                            color = colors.content,
                        )
                    }
                },
                trailing = {
                    GlasmioIconButton(onClick = onCloseSidebar) {
                        GlasmioSidebarToggleIcon()
                    }
                },
            )
            GlasmioSidebarSearchField(
                query = sidebarQuery,
                onQueryChange = { sidebarQuery = it },
                placeholder = "Filter apps",
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                if (trimmed.isEmpty()) {
                    item(key = "sb-header-overview", contentType = "sidebar-section-header") {
                        GlasmioSidebarSectionHeader(title = "Workspace")
                    }
                    item(key = "sb-apps", contentType = "sidebar-nav-row") {
                        GlasmioSidebarRow(
                            title = "Apps",
                            symbol = if (activeTab == ROUTE_APPS) SfSymbol.HouseFilled else SfSymbol.House,
                            selected = activeTab == ROUTE_APPS && activeRoute == ROUTE_APPS,
                            detail = "${appPatchConfigurations.size}",
                            onClick = { onSelectTab(ROUTE_APPS) },
                        )
                    }
                    item(key = "sb-module", contentType = "sidebar-nav-row") {
                        GlasmioSidebarRow(
                            title = "Settings",
                            symbol = SfSymbol.Gearshape,
                            selected = activeTab == ROUTE_MODULE && activeRoute == ROUTE_MODULE,
                            onClick = { onSelectTab(ROUTE_MODULE) },
                        )
                    }
                    item(key = "sb-about", contentType = "sidebar-nav-row") {
                        GlasmioSidebarRow(
                            title = "About",
                            symbol = SfSymbol.InfoCircle,
                            selected = activeTab == ROUTE_ABOUT && activeRoute == ROUTE_ABOUT,
                            onClick = { onSelectTab(ROUTE_ABOUT) },
                        )
                    }
                    item(key = "sb-search", contentType = "sidebar-nav-row") {
                        GlasmioSidebarRow(
                            title = "Search",
                            symbol = SfSymbol.Search,
                            selected = activeTab == ROUTE_SEARCH,
                            onClick = { onSelectTab(ROUTE_SEARCH) },
                        )
                    }
                }

                if (installedApps.isNotEmpty()) {
                    item(key = "sb-header-installed", contentType = "sidebar-section-header") {
                        GlasmioSidebarSectionHeader(
                            title = "Installed",
                            expanded = installedExpanded,
                            onExpandedChange = { installedExpanded = it },
                            detail = "${installedApps.size}",
                        )
                    }
                    if (installedExpanded) {
                        items(
                            items = installedApps,
                            key = { "sb-inst-${it.packageName}" },
                            contentType = { "sidebar-app-row" },
                        ) { info ->
                            val selected = activeRoute.isAppDetailRoute() && activeRoute.appDetailName() == info.appName
                            GlasmioSidebarRow(
                                title = info.appName,
                                symbol = SfSymbol.Layers,
                                selected = selected,
                                detail = "${visiblePatches(info).size}",
                                onClick = { onOpenApp(info) },
                            )
                        }
                    }
                }

                item(key = "sb-header-catalog", contentType = "sidebar-section-header") {
                    GlasmioSidebarSectionHeader(
                        title = if (trimmed.isEmpty()) "All Apps" else "Matches",
                        expanded = catalogExpanded,
                        onExpandedChange = { catalogExpanded = it },
                        detail = "${filteredApps.size}",
                    )
                }
                if (catalogExpanded) {
                    items(
                        items = filteredApps,
                        key = { "sb-all-${it.packageName}" },
                        contentType = { "sidebar-app-row" },
                    ) { info ->
                        val selected = activeRoute.isAppDetailRoute() && activeRoute.appDetailName() == info.appName
                        GlasmioSidebarRow(
                            title = info.appName,
                            symbol = SfSymbol.Layers,
                            selected = selected,
                            detail = "${visiblePatches(info).size}",
                            onClick = { onOpenApp(info) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ForkAlloyBottomBar(
    selected: String,
    onSelected: (String) -> Unit,
    onReselect: (String) -> Unit,
    onSearch: () -> Unit,
    backdrop: Backdrop,
    compactProgress: State<Float>,
    scrollHintProgress: State<Float>,
    onExpand: () -> Unit,
    detachTrailingItem: Boolean,
    modifier: Modifier = Modifier,
    onItemBoundsChanged: ((String, Rect) -> Unit)? = null,
) {
    val isAppsSelected = selected == ROUTE_APPS
    val items = remember(isAppsSelected) {
        listOf(
            GlasmioTabItem(ROUTE_APPS, "Apps", if (isAppsSelected) SfSymbol.HouseFilled else SfSymbol.House),
            GlasmioTabItem(ROUTE_MODULE, "Settings", SfSymbol.Gearshape),
            GlasmioTabItem(ROUTE_ABOUT, "About", SfSymbol.InfoCircle),
        )
    }
    GlasmioNavigationBarWithTrailingItem(
        items = items,
        trailingItem = SearchTrailingTabItem,
        selectedKey = selected,
        onSelected = { key -> if (key == ROUTE_SEARCH) onSearch() else onSelected(key) },
        onReselect = { key -> if (key in topLevelRoutes) onReselect(key) },
        onExpand = onExpand,
        compactProgress = compactProgress,
        compactSize = CompactBottomControlSize,
        detachTrailingItem = detachTrailingItem,
        backdrop = backdrop,
        onItemBoundsChanged = onItemBoundsChanged,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 8.dp)
            .glasmioNavigationScrollHint(scrollHintProgress)
            .navigationBarsPadding(),
    )
}

private data class ForkAlloyPageLayout(
    val title: String,
    val padding: PaddingValues,
    val listState: LazyListState,
    val collapseProgress: State<Float>,
)

@Composable
private fun ForkAlloyPage(
    title: String,
    bottomPadding: Dp,
    wallpaper: LayerBackdrop?,
    listState: LazyListState? = null,
    alwaysCompact: Boolean = false,
    scrollToTopTrigger: Int = 0,
    content: @Composable (ForkAlloyPageLayout) -> Unit,
) {
    val state = listState ?: rememberLazyListState()
    val collapseProgress = if (alwaysCompact) {
        remember { mutableFloatStateOf(1f) }
    } else {
        rememberGlasmioHeaderCollapseState(state)
    }
    val entry = LocalForkAlloyHeaderEntry.current
    if (!alwaysCompact) {
        BindForkAlloyScroll(
            listState = state,
            entry = entry,
            scrollToTopTrigger = scrollToTopTrigger,
        )
    } else {
        val compactScroll = remember(collapseProgress) { GlasmioHeaderScrollState({ 1f }) }
        DisposableEffect(entry, state) {
            entry.scroll = compactScroll
            entry.scrollable = state
            onDispose {
                if (entry.scroll === compactScroll) entry.scroll = null
                if (entry.scrollable === state) entry.scrollable = null
            }
        }
    }

    val hostPadding = LocalForkAlloyHeaderPadding.current
    val bodyPadding = PaddingValues(
        start = IosPageHorizontalPadding,
        top = hostPadding.calculateTopPadding(),
        end = IosPageHorizontalPadding,
        bottom = bottomPadding + 24.dp,
    )
    val scrollEdge = rememberGlasmioHeaderScrollEdgeState(state)
    val scrollEdgeProvider = remember(scrollEdge) { { scrollEdge.value } }
    GlasmioPageBody(
        contentPadding = bodyPadding,
        // The page already sits on top of the backdrop host that drew the wallpaper, so it must
        // stay transparent instead of painting that same wallpaper a second time.
        backgroundColor = if (wallpaper != null) Color.Transparent else LocalGlassColors.current.groupedBackground,
        topBarBlurProgress = scrollEdgeProvider,
    ) { padding ->
        content(ForkAlloyPageLayout(title, padding, state, collapseProgress))
    }
}

@Composable
private fun ForkAlloyList(
    layout: ForkAlloyPageLayout,
    subtitle: String? = null,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(18.dp),
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        state = layout.listState,
        modifier = Modifier
            .fillMaxSize()
            .glasmioHorizontalEdgeToEdge()
            .consumeWindowInsets(layout.padding),
        contentPadding = glasmioHorizontalContentPadding(layout.padding),
        verticalArrangement = verticalArrangement,
    ) {
        item(key = "forkalloy-large-title", contentType = "large-title") {
            ForkAlloyLargeTitle(layout.title, layout.collapseProgress, subtitle = subtitle)
        }
        content()
    }
}

@Composable
private fun AppsCatalogPage(
    layout: ForkAlloyPageLayout,
    service: XposedService?,
    serviceApiVersion: Int?,
    totalPatches: Int,
    uiPrefs: ForkAlloyUiPreferences,
    effectiveSurface: ForkAlloySurfaceStyle,
    liteActive: Boolean,
    isDark: Boolean,
    nonNullInstalled: Map<String, String>,
    modifiedPackages: Set<String>,
    sortMode: ForkAlloyCatalogSort,
    onSortModeChange: (ForkAlloyCatalogSort) -> Unit,
    onClearModified: () -> Unit,
    onRefreshInstalled: () -> Unit,
    onToggleLayout: () -> Unit,
    onToggleDark: () -> Unit,
    onOpenApp: (AppPatchInfo) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val headerEntry = LocalForkAlloyHeaderEntry.current

    var menuExpanded by remember { mutableStateOf(false) }
    val menuAnchor = rememberGlasmioMenuAnchorState()

    val currentToggleLayout by rememberUpdatedState(onToggleLayout)
    val currentToggleDark by rememberUpdatedState(onToggleDark)
    val headerActions = remember(uiPrefs.gridLayout, isDark, menuAnchor) {
        listOf(
            GlasmioHeaderAction(
                key = "apps.layout",
                visualKey = if (uiPrefs.gridLayout) "list.bullet" else "rectangle.3.group",
                contentDescription = if (uiPrefs.gridLayout) "List view" else "Grid view",
                onClick = { currentToggleLayout() },
            ) { SfIcon(if (uiPrefs.gridLayout) "list.bullet" else "rectangle.3.group", null) },
            GlasmioHeaderAction(
                key = "appearance.toggle",
                visualKey = if (isDark) "sun.max" else "moon",
                contentDescription = if (isDark) "Switch to Light" else "Switch to Dark",
                onClick = { currentToggleDark() },
            ) { SfIcon(if (isDark) "sun.max" else "moon", null) },
            GlasmioHeaderAction(
                key = "apps.more",
                visualKey = "ellipsis",
                contentDescription = "Catalog options",
                onClick = { menuExpanded = true },
                menuAnchor = menuAnchor,
            ) { SfIcon("ellipsis", null) },
        )
    }
    SideEffect {
        if (headerEntry.actions !== headerActions) headerEntry.actions = headerActions
    }

    var filterIndex by rememberSaveable { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }

    val selectedFilter = ForkAlloyCatalogFilter.entries[filterIndex.coerceIn(0, ForkAlloyCatalogFilter.entries.lastIndex)]
    val displayedApps = remember(nonNullInstalled, sortMode, selectedFilter) {
        sortAndFilterApps(
            apps = appPatchConfigurations,
            installedVersions = nonNullInstalled,
            sort = sortMode,
            filter = selectedFilter,
        )
    }
    val installedSection = remember(displayedApps, nonNullInstalled) {
        displayedApps.filter { it.packageName in nonNullInstalled }
    }
    val availableSection = remember(displayedApps, nonNullInstalled) {
        displayedApps.filterNot { it.packageName in nonNullInstalled }
    }
    val splitInstalledAndAvailable = sortMode == ForkAlloyCatalogSort.InstalledFirst &&
        selectedFilter == ForkAlloyCatalogFilter.All &&
        installedSection.isNotEmpty() &&
        availableSection.isNotEmpty()

    val groupedAlpha = groupedListAlphaFor(effectiveSurface, colors.isDark)
    val headerSubtitle = remember(service, nonNullInstalled.size, totalPatches) {
        if (service != null) {
            "LSPosed Active · ${nonNullInstalled.size} of ${appPatchConfigurations.size} installed"
        } else {
            "Preview Mode · ${appPatchConfigurations.size} apps · $totalPatches patches"
        }
    }

    GlasmioPullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            if (!refreshing) {
                refreshing = true
                scope.launch {
                    try {
                        delay(550)
                        onRefreshInstalled()
                    } finally {
                        refreshing = false
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
        indicatorPadding = PaddingValues(top = layout.padding.calculateTopPadding()),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val fontScale = LocalDensity.current.fontScale
            val columns = when {
                maxWidth < 350.dp || fontScale > 1.35f -> 1
                maxWidth >= 660.dp -> 3
                else -> 2
            }
            val filterItems = remember(nonNullInstalled.size) {
                val uninstalledCount = (appPatchConfigurations.size - nonNullInstalled.size).coerceAtLeast(0)
                listOf(
                    0 to "All (${appPatchConfigurations.size})",
                    1 to "Installed (${nonNullInstalled.size})",
                    2 to "Available ($uninstalledCount)",
                )
            }
            val gridSections = remember(
                splitInstalledAndAvailable,
                installedSection,
                availableSection,
                displayedApps,
                selectedFilter,
                sortMode,
                columns,
            ) {
                val raw = if (splitInstalledAndAvailable) {
                    listOf(
                        "Installed (${installedSection.size})" to installedSection,
                        "Catalog (${availableSection.size})" to availableSection,
                    )
                } else {
                    val heading = when (selectedFilter) {
                        ForkAlloyCatalogFilter.Installed -> "Installed (${displayedApps.size})"
                        ForkAlloyCatalogFilter.Uninstalled -> "Available (${displayedApps.size})"
                        ForkAlloyCatalogFilter.All -> "${sortMode.label} (${displayedApps.size})"
                    }
                    listOf(heading to displayedApps)
                }
                raw.map { (heading, apps) -> heading to apps.chunked(columns) }
            }
            val listSections = remember(
                splitInstalledAndAvailable,
                installedSection,
                availableSection,
                displayedApps,
                selectedFilter,
                sortMode,
            ) {
                if (splitInstalledAndAvailable) {
                    listOf(
                        "Installed (${installedSection.size})" to installedSection,
                        "Catalog (${availableSection.size})" to availableSection,
                    )
                } else {
                    val heading = when (selectedFilter) {
                        ForkAlloyCatalogFilter.Installed -> "Installed Apps"
                        ForkAlloyCatalogFilter.Uninstalled -> "Available Apps"
                        ForkAlloyCatalogFilter.All -> "Supported Apps · ${sortMode.label}"
                    }
                    listOf(heading to displayedApps)
                }
            }

            CompositionLocalProvider(LocalGroupedListBackgroundAlpha provides groupedAlpha) {
                ForkAlloyList(
                    layout = layout,
                    subtitle = headerSubtitle,
                    verticalArrangement = Arrangement.Top,
                ) {
                    item(key = "hero-glass-banner", contentType = "hero-card") {
                        Box(Modifier.padding(top = 10.dp, bottom = 14.dp)) {
                            ForkAlloyHeroCard(
                                service = service,
                                serviceApiVersion = serviceApiVersion,
                                installedCount = nonNullInstalled.size,
                                totalApps = appPatchConfigurations.size,
                                totalPatches = totalPatches,
                                surfaceStyle = effectiveSurface,
                                liteActive = liteActive,
                                onOpenSettings = onOpenSettings,
                            )
                        }
                    }

                    if (modifiedPackages.isNotEmpty()) {
                        item(key = "apps-pending-restart", contentType = "pending-banner") {
                            val firstPkg = modifiedPackages.first()
                            val firstAppName = remember(firstPkg) {
                                appPatchConfigurations.find { it.packageName == firstPkg }?.appName ?: firstPkg
                            }
                            PendingRestartBanner(
                                title = if (modifiedPackages.size == 1) {
                                    "Restart $firstAppName"
                                } else {
                                    "${modifiedPackages.size} Apps Modified"
                                },
                                subtitle = "Force stop target app(s) so updated Xposed patches load.",
                                actionLabel = "App Info",
                                onAction = { openAndroidAppInfo(context, firstPkg) },
                                onDismiss = onClearModified,
                                modifier = Modifier.padding(bottom = 16.dp),
                            )
                        }
                    }

                    item(key = "apps-filter-segment", contentType = "filter-segment") {
                        Box(Modifier.padding(bottom = 16.dp)) {
                            GlasmioSegmentedControl(
                                items = filterItems,
                                selected = filterIndex,
                                onSelected = { filterIndex = it },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    if (displayedApps.isEmpty()) {
                        item(key = "no-matching-apps", contentType = "empty-state") {
                            GlasmioGroupedList {
                                GlasmioListRow(
                                    title = if (selectedFilter == ForkAlloyCatalogFilter.Installed) {
                                        "No supported apps installed"
                                    } else {
                                        "All supported apps are installed"
                                    },
                                    subtitle = "Switch filter above to view all ${appPatchConfigurations.size} supported apps.",
                                    systemName = "info.circle",
                                    showTopSeparator = false,
                                    onClick = { filterIndex = 0 },
                                )
                            }
                        }
                    } else if (uiPrefs.gridLayout) {
                        gridSections.forEachIndexed { secIdx, (heading, rows) ->
                            item(key = "grid-head-$secIdx", contentType = "grid-section-header") {
                                Text(
                                    text = heading,
                                    style = IosTypography.headline,
                                    color = colors.content,
                                    modifier = Modifier.padding(
                                        start = 4.dp,
                                        top = if (secIdx == 0) 2.dp else 18.dp,
                                        bottom = 12.dp,
                                    ),
                                )
                            }
                            itemsIndexed(
                                items = rows,
                                key = { _, row -> "grid-$secIdx-${row.first().packageName}" },
                                contentType = { _, _ -> "app-grid-row" },
                            ) { rowIndex, row ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = if (rowIndex < rows.lastIndex) 12.dp else 0.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    row.forEach { info ->
                                        AppCatalogCard(
                                            info = info,
                                            context = context,
                                            installedVersion = nonNullInstalled[info.packageName],
                                            modifiedInSession = info.packageName in modifiedPackages,
                                            surfaceStyle = effectiveSurface,
                                            onClick = { onOpenApp(info) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    } else {
                        listSections.forEachIndexed { secIdx, (heading, apps) ->
                            item(key = "list-head-$secIdx", contentType = "list-section-header") {
                                Box(Modifier.padding(top = if (secIdx == 0) 0.dp else 14.dp)) {
                                    GlasmioSectionTitle(heading)
                                }
                            }
                            itemsIndexed(
                                items = apps,
                                key = { _, info -> "list-$secIdx-${info.packageName}" },
                                contentType = { _, _ -> "app-list-row" },
                            ) { index, info ->
                                val icon = rememberAppIcon(context, info.packageName)
                                val count = remember(info.packageName) { visiblePatches(info).size }
                                val countLabel = if (count == 1) "1 patch" else "$count patches"
                                val installedVer = nonNullInstalled[info.packageName]
                                val edited = info.packageName in modifiedPackages
                                GlasmioListRow(
                                    title = info.appName,
                                    subtitle = "$countLabel · ${info.packageName}",
                                    leading = { AppIconBadge(info.appName, icon, size = 34.dp) },
                                    trailing = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            if (edited) {
                                                val amber = if (colors.isDark) Color(0xFFFFB340) else Color(0xFFD97706)
                                                StatusBadgePill(
                                                    text = "Edited",
                                                    containerColor = amber.copy(alpha = 0.14f),
                                                    contentColor = amber,
                                                    dotColor = amber,
                                                )
                                            } else if (installedVer != null) {
                                                val green = if (colors.isDark) Color(0xFF32D74B) else Color(0xFF28A745)
                                                StatusBadgePill(
                                                    text = "v$installedVer",
                                                    containerColor = green.copy(alpha = 0.14f),
                                                    contentColor = green,
                                                    dotColor = green,
                                                )
                                            }
                                            SfIcon("chevron.right", null, size = 14.dp, tint = colors.tertiaryContent)
                                        }
                                    },
                                    modifier = Modifier.glasmioGroupedListBackground(
                                        groupedListRowShape(index, apps.size),
                                    ),
                                    showTopSeparator = index > 0,
                                    onClick = { onOpenApp(info) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    GlasmioMenu(
        expanded = menuExpanded,
        onExpandedChange = { menuExpanded = it },
        itemCount = 4,
        menuAnchorState = menuAnchor,
        externalAnchorBounds = menuAnchor.bounds,
        anchor = {},
    ) { backdrop, close ->
        ForkAlloyCatalogSort.entries.forEach { mode ->
            GlasmioMenuItem(
                title = "Sort: ${mode.label}",
                onClick = { onSortModeChange(mode); close() },
                systemName = if (sortMode == mode) "checkmark" else null,
                backdrop = backdrop,
            )
        }
        GlasmioMenuItem(
            title = "Refresh Installed Apps",
            onClick = { onRefreshInstalled(); close() },
            systemName = "arrow.clockwise",
            backdrop = backdrop,
        )
    }
}

@Composable
private fun ForkAlloyHeroCard(
    service: XposedService?,
    serviceApiVersion: Int?,
    installedCount: Int,
    totalApps: Int,
    totalPatches: Int,
    surfaceStyle: ForkAlloySurfaceStyle,
    liteActive: Boolean,
    onOpenSettings: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val reduceTransparency = LocalGlassAppearance.current.reduceTransparency
    val activeColor = if (service != null) {
        if (colors.isDark) Color(0xFF30D158) else Color(0xFF28A745)
    } else {
        if (colors.isDark) Color(0xFFFF9F0A) else Color(0xFFD97706)
    }
    val glassMaterial = if (surfaceStyle == ForkAlloySurfaceStyle.Clear) {
        NavigationGlassMaterial.Clear
    } else {
        NavigationGlassMaterial.RegularMedium
    }

    val cardContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppCrestLogo(size = 44.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StatusBadgePill(
                        text = if (serviceApiVersion != null) "LSPosed · API v$serviceApiVersion"
                        else if (service != null) "LSPosed Active"
                        else "Preview Mode",
                        containerColor = activeColor.copy(alpha = 0.14f),
                        contentColor = activeColor,
                        dotColor = activeColor,
                    )
                    if (liteActive) {
                        StatusBadgePill(
                            text = "Lite",
                            containerColor = colors.accent.copy(alpha = 0.14f),
                            contentColor = colors.accent,
                        )
                    }
                }
                Text(
                    text = if (installedCount > 0) {
                        "$installedCount of $totalApps installed · $totalPatches patches"
                    } else {
                        "$totalApps supported apps · $totalPatches patches"
                    },
                    style = IosTypography.subheadline,
                    fontWeight = FontWeight.Medium,
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            SfIcon("chevron.right", null, size = 16.dp, tint = colors.tertiaryContent, mirrored = true)
        }
    }

    if (surfaceStyle.usesWallpaper && !reduceTransparency) {
        GlassSurface(
            modifier = Modifier.fillMaxWidth(),
            material = glassMaterial,
            shape = CardShape24,
            onClick = onOpenSettings,
        ) {
            cardContent()
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CardShape24)
                .glasmioGroupedListBackground(CardShape24)
                .border(0.6.dp, colors.separator.copy(alpha = 0.55f), CardShape24)
                .clickable(role = Role.Button, onClick = onOpenSettings),
        ) {
            cardContent()
        }
    }
}

@Composable
private fun AppCatalogCard(
    info: AppPatchInfo,
    context: Context,
    installedVersion: String?,
    modifiedInSession: Boolean,
    surfaceStyle: ForkAlloySurfaceStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val reduceTransparency = LocalGlassAppearance.current.reduceTransparency
    val icon = rememberAppIcon(context, info.packageName)
    val patchCount = remember(info.packageName) { visiblePatches(info).size }
    val isInstalled = installedVersion != null
    val green = if (colors.isDark) Color(0xFF32D74B) else Color(0xFF28A745)
    val amber = if (colors.isDark) Color(0xFFFFB340) else Color(0xFFD97706)

    val cardContent: @Composable BoxScope.() -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Box(Modifier.alpha(if (isInstalled) 1f else 0.72f)) {
                    AppIconBadge(info.appName, icon, size = 40.dp)
                }
                when {
                    modifiedInSession -> StatusBadgePill(
                        text = "Edited",
                        containerColor = amber.copy(alpha = 0.16f),
                        contentColor = amber,
                        dotColor = amber,
                    )
                    isInstalled -> {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(PillCapsule)
                                .background(green.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .clip(PillCapsule)
                                    .background(green),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = info.appName,
                style = IosTypography.headline,
                color = if (isInstalled) colors.content else colors.content.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    if (installedVersion != null) {
                        append("v$installedVersion · ")
                    }
                    append(if (patchCount == 1) "1 patch" else "$patchCount patches")
                },
                style = IosTypography.caption1,
                color = colors.secondaryContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    if (surfaceStyle.usesWallpaper && !reduceTransparency) {
        GlassSurface(
            modifier = modifier.heightIn(min = 122.dp),
            shape = CardShape24,
            material = if (surfaceStyle == ForkAlloySurfaceStyle.Clear) {
                NavigationGlassMaterial.Clear
            } else {
                NavigationGlassMaterial.RegularSmall
            },
            contentAlignment = Alignment.TopStart,
            onClick = onClick,
            content = cardContent,
        )
    } else {
        GlasmioCard(
            modifier = modifier.heightIn(min = 122.dp),
            onClick = onClick,
            content = cardContent,
        )
    }
}

@Composable
private fun MaterialsStudioPage(
    layout: ForkAlloyPageLayout,
    uiPrefs: ForkAlloyUiPreferences,
    effectiveSurface: ForkAlloySurfaceStyle,
    liteActive: Boolean,
    onUpdatePrefs: (ForkAlloyUiPreferences) -> Unit,
    onOpenAdaptivePlayground: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val shaderSupported = isRuntimeShaderSupported()
    var separatedActions by rememberSaveable { mutableStateOf(false) }
    var favoriteDemo by rememberSaveable { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var previewEnabled by rememberSaveable { mutableStateOf(true) }
    var previewIntensity by rememberSaveable { mutableFloatStateOf(0.68f) }
    var previewVolume by rememberSaveable { mutableFloatStateOf(0.55f) }
    var previewStep by rememberSaveable { mutableIntStateOf(4) }
    var popoverVisible by remember { mutableStateOf(false) }

    val purple = if (colors.isDark) Color(0xFFBF5AF2) else Color(0xFFAF52DE)
    val teal = if (colors.isDark) Color(0xFF64D2FF) else Color(0xFF007AFF)
    val orange = if (colors.isDark) Color(0xFFFF9F0A) else Color(0xFFFF9500)
    val gray = if (colors.isDark) Color(0xFF8E8E93) else Color(0xFF636366)
    val groupedAlpha = groupedListAlphaFor(effectiveSurface, colors.isDark)
    val isCustomAccent = uiPrefs.accentArgb != 0L

    CompositionLocalProvider(LocalGroupedListBackgroundAlpha provides groupedAlpha) {
        ForkAlloyList(
            layout = layout,
            subtitle = if (liteActive) "Lite Mode active — shaders paused for performance" else "Tune Liquid Glass surfaces & shaders",
        ) {
            if (liteActive) {
                item(key = "lite-mode-banner", contentType = "grouped-list") {
                    GlasmioGroupedList {
                        GlasmioListRow(
                            title = "Lite Rendering Active",
                            subtitle = "Live shaders & wallpaper are disabled to keep frame rate smooth.",
                            leading = { SquircleIconTile("bolt", orange) },
                            trailing = {
                                GlasmioListValuePill(
                                    text = "Full Glass",
                                    onClick = { onUpdatePrefs(uiPrefs.copy(performanceMode = ForkAlloyPerformanceMode.Quality)) },
                                )
                            },
                            showTopSeparator = false,
                            onClick = { onUpdatePrefs(uiPrefs.copy(performanceMode = ForkAlloyPerformanceMode.Quality)) },
                        )
                    }
                }
            }

            item(key = "surface-style-picker", contentType = "segmented-control") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlasmioSectionTitle("Surface Material")
                    GlasmioSegmentedControl(
                        items = SurfaceStyleSegmentItems,
                        selected = uiPrefs.surfaceStyle,
                        onSelected = { style -> onUpdatePrefs(uiPrefs.copy(surfaceStyle = style)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item(key = "glass-engine-controls", contentType = "grouped-list") {
                Column {
                    GlasmioSectionTitle("Glass Engine")
                    GlasmioGroupedList {
                        GlasmioListRow(
                            title = "Adaptive Glass Playground",
                            subtitle = "Drag a surface through light and shade",
                            leading = { SquircleIconTile("sparkles", purple) },
                            showTopSeparator = false,
                            onClick = onOpenAdaptivePlayground,
                        )
                        GlasmioSwitchPreference(
                            title = { Text("Adaptive Glass") },
                            description = "Automatically adapts glass contrast to bright or dark areas behind it.",
                            icon = { SquircleIconTile("sparkles", purple) },
                            checked = uiPrefs.adaptiveGlass && !liteActive,
                            onCheckedChange = { onUpdatePrefs(uiPrefs.copy(adaptiveGlass = it)) },
                            isEnabled = !liteActive && !uiPrefs.reduceTransparency,
                            showTopSeparator = true,
                        )
                        GlasmioSwitchPreference(
                            title = { Text("HDR Effects") },
                            description = "Enables extended dynamic range specular highlights on supported displays.",
                            icon = { SquircleIconTile("sun.max", orange) },
                            checked = shaderSupported && uiPrefs.hdrEffects && !liteActive,
                            onCheckedChange = { onUpdatePrefs(uiPrefs.copy(hdrEffects = it)) },
                            isEnabled = shaderSupported && !liteActive && !uiPrefs.reduceTransparency,
                            showTopSeparator = true,
                        )
                        GlasmioSwitchPreference(
                            title = { Text("Reduce Transparency") },
                            description = "Replaces live glass blur and refraction with flat opaque surfaces.",
                            icon = { SquircleIconTile("eye", gray) },
                            checked = uiPrefs.reduceTransparency || liteActive,
                            onCheckedChange = { onUpdatePrefs(uiPrefs.copy(reduceTransparency = it)) },
                            isEnabled = !liteActive,
                            showTopSeparator = true,
                        )
                    }
                }
            }

            item(key = "live-glass-playground-card", contentType = "playground-card") {
                val previewMaterial = if (uiPrefs.surfaceStyle == ForkAlloySurfaceStyle.Clear) {
                    NavigationGlassMaterial.Clear
                } else {
                    NavigationGlassMaterial.RegularMedium
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlasmioSectionTitle("Live Interactive Controls")
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = CardShape26,
                        material = previewMaterial,
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    SquircleIconTile("slider.horizontal.3", teal, size = 32.dp)
                                    Column {
                                        Text(
                                            text = "Liquid Glass Studio",
                                            style = IosTypography.headline,
                                            color = colors.content,
                                        )
                                        Text(
                                            text = "Refraction ${(previewIntensity * 100).roundToInt()}% · Depth ${(previewVolume * 100).roundToInt()}% · ${uiPrefs.surfaceStyle.label}",
                                            style = IosTypography.caption1,
                                            color = colors.secondaryContent,
                                        )
                                    }
                                }
                                GlasmioSwitch(
                                    checked = previewEnabled,
                                    onCheckedChange = { previewEnabled = it },
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Refraction Gain",
                                        style = IosTypography.caption1,
                                        color = colors.secondaryContent,
                                    )
                                    Text(
                                        text = "${(previewIntensity * 100).roundToInt()}%",
                                        style = IosTypography.caption1,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.content,
                                    )
                                }
                                GlasmioSlider(
                                    value = previewIntensity,
                                    onValueChange = { previewIntensity = it },
                                    enabled = previewEnabled,
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Specular Amplitude",
                                        style = IosTypography.caption1,
                                        color = colors.secondaryContent,
                                    )
                                    Text(
                                        text = "${(previewVolume * 100).roundToInt()}%",
                                        style = IosTypography.caption1,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.content,
                                    )
                                }
                                GlasmioVolumeSlider(
                                    value = previewVolume,
                                    onValueChange = { previewVolume = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = previewEnabled,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(
                                        text = "Sampling Passes",
                                        style = IosTypography.subheadline,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.content,
                                    )
                                    Text(
                                        text = "$previewStep / 10 blur passes",
                                        style = IosTypography.caption1,
                                        color = colors.secondaryContent,
                                    )
                                }
                                GlasmioStepper(
                                    value = previewStep,
                                    onValueChange = { previewStep = it },
                                    range = 0..10,
                                    enabled = previewEnabled,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                GlasmioPopover(
                                    visible = popoverVisible,
                                    onDismissRequest = { popoverVisible = false },
                                    title = "Material Inspector",
                                    anchor = {
                                        GlasmioButton(
                                            onClick = { popoverVisible = true },
                                            size = GlasmioButtonSize.Small,
                                        ) {
                                            Text("Inspector")
                                        }
                                    },
                                ) {
                                    Column(
                                        Modifier.fillMaxWidth().padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text("Active Surface: ${uiPrefs.surfaceStyle.label}", style = IosTypography.headline)
                                        Text(
                                            "Adaptive Contrast: ${if (uiPrefs.adaptiveGlass) "Enabled" else "Off"}",
                                            style = IosTypography.subheadline,
                                            color = colors.secondaryContent,
                                        )
                                        Text(
                                            "Spec Intensity: ${(previewIntensity * 100).roundToInt()}% · Passes: $previewStep",
                                            style = IosTypography.subheadline,
                                            color = colors.secondaryContent,
                                        )
                                        Text(
                                            "Accent Mode: ${if (isCustomAccent) "Custom Tint" else "System Dynamic"}",
                                            style = IosTypography.subheadline,
                                            color = colors.secondaryContent,
                                        )
                                    }
                                }
                                StatusBadgePill(
                                    text = if (previewEnabled) "Interactive" else "Locked",
                                    containerColor = colors.accent.copy(alpha = 0.14f),
                                    contentColor = colors.accent,
                                    dotColor = if (previewEnabled) colors.accent else null,
                                )
                            }
                        }
                    }
                }
            }

        items(
            items = NavigationGlassMaterial.entries,
            key = { it.name },
            contentType = { "material-card" },
        ) { material ->
            val targetStyle = when (material) {
                NavigationGlassMaterial.Clear -> ForkAlloySurfaceStyle.Clear
                else -> ForkAlloySurfaceStyle.Regular
            }
            val selectedForApp = (material == NavigationGlassMaterial.Clear && uiPrefs.surfaceStyle == ForkAlloySurfaceStyle.Clear) ||
                (material == NavigationGlassMaterial.RegularLarge && uiPrefs.surfaceStyle == ForkAlloySurfaceStyle.Regular)

            GlassSurface(
                modifier = Modifier.fillMaxWidth().heightIn(min = 132.dp),
                shape = CardShape30,
                material = material,
                onClick = { onUpdatePrefs(uiPrefs.copy(surfaceStyle = targetStyle)) },
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = when (material) {
                                NavigationGlassMaterial.RegularSmall -> "Regular Small"
                                NavigationGlassMaterial.RegularMedium -> "Regular Medium"
                                NavigationGlassMaterial.RegularLarge -> "Regular Large"
                                NavigationGlassMaterial.Clear -> "Clear"
                            },
                            style = IosTypography.title2,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = when (material) {
                                NavigationGlassMaterial.RegularSmall -> "Compact surfaces & controls"
                                NavigationGlassMaterial.RegularMedium -> "Floating cards & navigation bars"
                                NavigationGlassMaterial.RegularLarge -> "Large sheets & backdrops"
                                NavigationGlassMaterial.Clear -> "Minimal diffusion, maximum refraction"
                            },
                            style = IosTypography.subheadline,
                            color = colors.secondaryContent,
                        )
                    }
                    if (selectedForApp) {
                        SfIcon("checkmark.circle", "Active", size = 24.dp, tint = colors.accent)
                    }
                }
            }
        }

        item(key = "glass-buttons-preview", contentType = "button-stack") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlasmioButton(
                    onClick = { onUpdatePrefs(uiPrefs.copy(surfaceStyle = ForkAlloySurfaceStyle.Regular)) },
                    modifier = Modifier.fillMaxWidth(),
                    size = GlasmioButtonSize.Large,
                ) { Text("Use Regular Glass") }
                GlasmioButton(
                    onClick = { onUpdatePrefs(uiPrefs.copy(surfaceStyle = ForkAlloySurfaceStyle.Clear)) },
                    modifier = Modifier.fillMaxWidth(),
                    emphasis = GlassEmphasis.Prominent,
                    size = GlasmioButtonSize.Large,
                ) { Text("Use Clear Glass") }
            }
        }

        item(key = "toolbar-actions-preview", contentType = "toolbar-preview") {
            val switchBackdrop = rememberLayerBackdrop()
            val switchMaterialBackdrop = rememberCombinedBackdrop(LocalGlassBackdrop.current, switchBackdrop)
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.fillMaxWidth()) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .glassBackdropSource(switchBackdrop)
                            .glasmioGroupedListBackground(),
                    )
                    GlasmioGroupedList(framed = false) {
                        GlasmioListRow(
                            title = "Separate Actions",
                            showTopSeparator = false,
                            trailing = {
                                GlasmioSwitch(
                                    checked = separatedActions,
                                    onCheckedChange = { separatedActions = it },
                                    backdrop = switchMaterialBackdrop,
                                )
                            },
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlasmioToolbarActionGroup(
                        style = if (separatedActions) GlasmioToolbarActionStyle.Separated
                        else GlasmioToolbarActionStyle.Merged,
                    ) {
                        GlasmioIconButton(onClick = { onUpdatePrefs(uiPrefs.copy(surfaceStyle = ForkAlloySurfaceStyle.Clean)) }) {
                            SfIcon("arrow.counterclockwise", "Reset to Standard")
                        }
                        GlasmioIconButton(onClick = { favoriteDemo = !favoriteDemo }) {
                            SfIcon(if (favoriteDemo) "heart.fill" else "heart", "Favorite")
                        }
                        GlasmioIconButton(onClick = onOpenAdaptivePlayground) {
                            SfIcon("sparkles", "Adaptive Glass")
                        }
                    }
                    GlasmioMenu(
                        expanded = menuExpanded,
                        onExpandedChange = { menuExpanded = it },
                        itemCount = 3,
                        anchor = { open -> GlasmioIconButton(open) { SfIcon("ellipsis", "Material Presets") } },
                    ) { backdrop, close ->
                        GlasmioMenuItem(
                            title = "Standard Canvas",
                            onClick = { onUpdatePrefs(uiPrefs.copy(surfaceStyle = ForkAlloySurfaceStyle.Clean)); close() },
                            systemName = if (uiPrefs.surfaceStyle == ForkAlloySurfaceStyle.Clean) "checkmark" else null,
                            backdrop = backdrop,
                        )
                        GlasmioMenuItem(
                            title = "Regular Glass",
                            onClick = { onUpdatePrefs(uiPrefs.copy(surfaceStyle = ForkAlloySurfaceStyle.Regular)); close() },
                            systemName = if (uiPrefs.surfaceStyle == ForkAlloySurfaceStyle.Regular) "checkmark" else null,
                            backdrop = backdrop,
                        )
                        GlasmioMenuItem(
                            title = "Clear Glass",
                            onClick = { onUpdatePrefs(uiPrefs.copy(surfaceStyle = ForkAlloySurfaceStyle.Clear)); close() },
                            systemName = if (uiPrefs.surfaceStyle == ForkAlloySurfaceStyle.Clear) "checkmark" else null,
                            backdrop = backdrop,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        }
    }
}

@Composable
private fun SplitAdaptiveWallpaper() {
    Box(Modifier.fillMaxSize()) {
        listOf(false, true).forEachIndexed { index, darkHalf ->
            ForkAlloyWallpaper(
                isDark = darkHalf,
                modifier = Modifier.drawWithContent {
                    val middle = (size.height * 0.5f).roundToInt().toFloat()
                    clipRect(
                        top = if (index == 0) 0f else middle,
                        bottom = if (index == 0) middle else size.height,
                    ) { this@drawWithContent.drawContent() }
                },
            )
        }
    }
}

@Composable
private fun AdaptiveGlassPlaygroundPage(
    bottomPadding: Dp,
    isDark: Boolean,
    onToggleDark: () -> Unit,
) {
    val headerEntry = LocalForkAlloyHeaderEntry.current
    val currentToggleDark by rememberUpdatedState(onToggleDark)
    val actions = remember(isDark) {
        listOf(
            GlasmioHeaderAction(
                key = "appearance.toggle",
                visualKey = if (isDark) "sun.max" else "moon",
                contentDescription = if (isDark) "Light appearance" else "Dark appearance",
                onClick = { currentToggleDark() },
            ) { SfIcon(if (isDark) "sun.max" else "moon", null) },
        )
    }
    val compactScroll = remember { GlasmioHeaderScrollState({ 1f }) }
    SideEffect {
        if (headerEntry.scroll !== compactScroll) headerEntry.scroll = compactScroll
        if (headerEntry.actions !== actions) headerEntry.actions = actions
    }

    var horizontalPosition by rememberSaveable { mutableFloatStateOf(0.5f) }
    var verticalPosition by rememberSaveable { mutableFloatStateOf(0.5f) }
    val headerPadding = LocalForkAlloyHeaderPadding.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(
                start = IosPageHorizontalPadding,
                top = headerPadding.calculateTopPadding(),
                end = IosPageHorizontalPadding,
                bottom = bottomPadding + 20.dp,
            ),
        contentAlignment = AbsoluteAlignment.TopLeft,
    ) {
        val width = minOf(200.dp, maxWidth)
        val height = minOf(136.dp, maxHeight)
        val density = LocalDensity.current
        val horizontalTravel = with(density) { (maxWidth - width).toPx().coerceAtLeast(0f) }
        val verticalTravel = with(density) { (maxHeight - height).toPx().coerceAtLeast(0f) }

        val currentAppearance = LocalGlassAppearance.current
        val adaptiveAppearance = remember(currentAppearance) { currentAppearance.copy(adaptiveColorScheme = true) }
        CompositionLocalProvider(
            LocalGlassAppearance provides adaptiveAppearance,
            LocalGlassAdaptiveLuminanceRange provides AdaptiveGlassLuminanceRange,
        ) {
            GlassSurface(
                modifier = Modifier
                    .absoluteOffset {
                        IntOffset(
                            (horizontalPosition * horizontalTravel).roundToInt(),
                            (verticalPosition * verticalTravel).roundToInt(),
                        )
                    }
                    .size(width, height)
                    .swipeBackExcluded()
                    .pointerInput(horizontalTravel, verticalTravel) {
                        detectDragGestures { change, amount ->
                            change.consume()
                            if (horizontalTravel > 0f) {
                                horizontalPosition = (horizontalPosition + amount.x / horizontalTravel).coerceIn(0f, 1f)
                            }
                            if (verticalTravel > 0f) {
                                verticalPosition = (verticalPosition + amount.y / verticalTravel).coerceIn(0f, 1f)
                            }
                        }
                    },
                shape = CardShape30,
                material = NavigationGlassMaterial.RegularMedium,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(16.dp),
                ) {
                    SfIcon("sparkles", null, size = 22.dp)
                    Text("Drag Me", style = IosTypography.headline)
                    Text(
                        "Adapts to light & dark",
                        style = IosTypography.caption1,
                        color = LocalGlassColors.current.secondaryContent,
                    )
                }
            }
        }
    }
}

@Composable
private fun AppPatchDetailPage(
    info: AppPatchInfo,
    highlightPatch: String?,
    service: XposedService?,
    surfaceStyle: ForkAlloySurfaceStyle,
    bottomPadding: Dp,
    wallpaper: LayerBackdrop?,
    scrollToTopTrigger: Int = 0,
    isModifiedInSession: Boolean = false,
    onPackageModified: ((String) -> Unit)? = null,
) {
    val listState = rememberLazyListState()
    val headerEntry = LocalForkAlloyHeaderEntry.current

    val collapseProgress = rememberGlasmioHeaderCollapseState(listState)
    val edgeProgress = rememberGlasmioHeaderScrollEdgeState(listState)
    val edgeProgressProvider = remember(edgeProgress) { { edgeProgress.value } }
    BindForkAlloyScroll(
        listState = listState,
        entry = headerEntry,
        scrollToTopTrigger = scrollToTopTrigger,
    )

    var showDetailsSheet by rememberSaveable(info.packageName) { mutableStateOf(false) }
    var menuExpanded by remember(info.packageName) { mutableStateOf(false) }
    val toolbarMenuAnchor = rememberGlasmioMenuAnchorState()

    val headerActions = remember(info.packageName, toolbarMenuAnchor) {
        listOf(
            GlasmioHeaderAction(
                key = "app.info",
                visualKey = "info.circle",
                contentDescription = "App Details",
                onClick = { showDetailsSheet = true },
            ) { SfIcon("info.circle", null) },
            GlasmioHeaderAction(
                key = "app.menu",
                visualKey = "ellipsis",
                contentDescription = "Patch Actions",
                onClick = { menuExpanded = true },
                menuAnchor = toolbarMenuAnchor,
            ) { SfIcon("ellipsis", null) },
        )
    }

    SideEffect {
        if (headerEntry.actions !== headerActions) headerEntry.actions = headerActions
    }

    val hostPadding = LocalForkAlloyHeaderPadding.current
    val bodyPadding = PaddingValues(
        start = IosPageHorizontalPadding,
        top = hostPadding.calculateTopPadding(),
        end = IosPageHorizontalPadding,
        bottom = bottomPadding + 24.dp,
    )

    GlasmioPageBody(
        contentPadding = bodyPadding,
        backgroundColor = if (wallpaper != null) Color.Transparent else LocalGlassColors.current.groupedBackground,
        topBarBlurProgress = edgeProgressProvider,
    ) { padding ->
        PatchEditorContent(
            info = info,
            service = service,
            surfaceStyle = surfaceStyle,
            listState = listState,
            contentPadding = padding,
            collapseProgress = collapseProgress,
            showDetailsSheet = showDetailsSheet,
            onShowDetailsSheetChange = { showDetailsSheet = it },
            menuExpanded = menuExpanded,
            onMenuExpandedChange = { menuExpanded = it },
            menuAnchor = toolbarMenuAnchor,
            initialHighlightPatch = highlightPatch,
            scrollToTopTrigger = scrollToTopTrigger,
            isModifiedInSession = isModifiedInSession,
            onPackageModified = onPackageModified,
        )
    }
}

@Composable
private fun ModuleSettingsPage(
    layout: ForkAlloyPageLayout,
    service: XposedService?,
    serviceApiVersion: Int?,
    uiPrefs: ForkAlloyUiPreferences,
    effectiveSurface: ForkAlloySurfaceStyle,
    liteActive: Boolean,
    deviceLowEnd: Boolean,
    powerSaveMode: Boolean,
    onUpdatePrefs: (ForkAlloyUiPreferences) -> Unit,
    installedCount: Int,
    buildStamp: String,
    isIconHidden: Boolean,
    onHideIconChange: (Boolean) -> Unit,
    onCheckUpdate: () -> Unit,
    onRefreshInstalled: () -> Unit,
    onOpenMaterials: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val groupedAlpha = groupedListAlphaFor(effectiveSurface, colors.isDark)
    var showAccentPicker by remember { mutableStateOf(false) }
    val isCustomAccent = uiPrefs.accentArgb != 0L

    val blue = if (colors.isDark) Color(0xFF0A84FF) else Color(0xFF007AFF)
    val indigo = if (colors.isDark) Color(0xFF5E5CE6) else Color(0xFF5856D6)
    val purple = if (colors.isDark) Color(0xFFBF5AF2) else Color(0xFFAF52DE)
    val teal = if (colors.isDark) Color(0xFF64D2FF) else Color(0xFF32ADE6)
    val orange = if (colors.isDark) Color(0xFFFF9F0A) else Color(0xFFFF9500)
    val green = if (colors.isDark) Color(0xFF30D158) else Color(0xFF34C759)
    val red = if (colors.isDark) Color(0xFFFF453A) else Color(0xFFFF3B30)

    val performanceSubtitle = when (uiPrefs.performanceMode) {
        ForkAlloyPerformanceMode.Auto -> when {
            powerSaveMode -> "Auto · Lite active (Battery Saver)"
            deviceLowEnd -> "Auto · Lite active (low-end device)"
            else -> "Auto · Full Glass active"
        }
        ForkAlloyPerformanceMode.Lite -> "Lite · Disables live blur & wallpaper"
        ForkAlloyPerformanceMode.Quality -> "Full Glass · Always renders shaders"
    }

    CompositionLocalProvider(LocalGroupedListBackgroundAlpha provides groupedAlpha) {
        ForkAlloyList(
            layout = layout,
            subtitle = "Module status, catalog & performance",
        ) {
            item(key = "section-module", contentType = "settings-section") {
                Column {
                    GlasmioSectionTitle("Module & Status")
                    GlasmioGroupedList {
                        GlasmioListRow(
                            title = "LSPosed Service",
                            subtitle = if (service != null) {
                                "Remote Xposed Preferences active"
                            } else {
                                context.getString(R.string.module_not_activated_summary)
                            },
                            leading = {
                                SquircleIconTile(
                                    systemName = if (service != null) "checkmark.circle" else "exclamationmark.triangle",
                                    tint = if (service != null) green else orange,
                                )
                            },
                            trailing = {
                                StatusBadgePill(
                                    text = if (serviceApiVersion != null) "API v$serviceApiVersion" else if (service != null) "Connected" else "Preview",
                                    containerColor = (if (service != null) green else orange).copy(alpha = 0.14f),
                                    contentColor = if (service != null) green else orange,
                                    dotColor = if (service != null) green else orange,
                                )
                            },
                            showTopSeparator = false,
                        )
                        GlasmioSwitchPreference(
                            title = { Text(context.getString(R.string.hide_icon_title)) },
                            description = context.getString(R.string.hide_icon_summary),
                            icon = { SquircleIconTile("eye.slash", red) },
                            checked = isIconHidden,
                            onCheckedChange = onHideIconChange,
                            showTopSeparator = true,
                        )
                        GlasmioListRow(
                            title = "Check for Updates",
                            subtitle = buildStamp,
                            leading = { SquircleIconTile("arrow.down.circle", blue) },
                            trailing = {
                                GlasmioListValuePill(
                                    text = "v${BuildConfig.VERSION_NAME}",
                                    onClick = onCheckUpdate,
                                )
                            },
                            onClick = onCheckUpdate,
                        )
                    }
                }
            }

            item(key = "section-catalog", contentType = "settings-section") {
                Column {
                    GlasmioSectionTitle("Apps Catalog")
                    GlasmioGroupedList {
                        GlasmioListRow(
                            title = "Catalog Layout",
                            leading = { SquircleIconTile("rectangle.3.group", orange) },
                            showTopSeparator = false,
                            trailing = {
                                GlasmioPopUpButton(
                                    selected = uiPrefs.gridLayout,
                                    items = GridLayoutPopUpItems,
                                    onSelected = { onUpdatePrefs(uiPrefs.copy(gridLayout = it)) },
                                    label = { if (it) "Grid" else "List" },
                                )
                            },
                        )
                        GlasmioSwitchPreference(
                            title = { Text("Installed Apps First") },
                            description = "Sort detected device packages ahead of uninstalled catalog apps.",
                            icon = { SquircleIconTile("arrow.up.arrow.down", blue) },
                            checked = uiPrefs.installedFirst,
                            onCheckedChange = { onUpdatePrefs(uiPrefs.copy(installedFirst = it)) },
                            showTopSeparator = true,
                        )
                        GlasmioListRow(
                            title = "Scan Installed Packages",
                            subtitle = "$installedCount of ${appPatchConfigurations.size} detected",
                            leading = { SquircleIconTile("arrow.clockwise", teal) },
                            trailing = {
                                GlasmioListValuePill(
                                    text = "Refresh",
                                    onClick = onRefreshInstalled,
                                )
                            },
                            onClick = onRefreshInstalled,
                        )
                    }
                }
            }

            item(key = "section-appearance", contentType = "settings-section") {
                Column {
                    GlasmioSectionTitle("Appearance & Performance")
                    GlasmioGroupedList {
                        GlasmioListRow(
                            title = "Rendering Mode",
                            subtitle = performanceSubtitle,
                            leading = { SquircleIconTile("bolt", if (liteActive) green else orange) },
                            showTopSeparator = false,
                            trailing = {
                                GlasmioPopUpButton(
                                    selected = uiPrefs.performanceMode,
                                    items = ForkAlloyPerformanceMode.entries,
                                    onSelected = { onUpdatePrefs(uiPrefs.copy(performanceMode = it)) },
                                    label = { it.label },
                                )
                            },
                        )
                        GlasmioListRow(
                            title = "Theme",
                            leading = { SquircleIconTile("moon", indigo) },
                            trailing = {
                                GlasmioPopUpButton(
                                    selected = uiPrefs.themeMode,
                                    items = ForkAlloyThemeMode.entries,
                                    onSelected = { onUpdatePrefs(uiPrefs.copy(themeMode = it)) },
                                    label = { it.label },
                                )
                            },
                        )
                        GlasmioListRow(
                            title = "Accent Tint",
                            subtitle = if (isCustomAccent) "Custom accent color" else "System dynamic tint",
                            leading = { SquircleIconTile("paintpalette", colors.accent) },
                            trailing = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(PillCapsule)
                                            .background(colors.accent)
                                            .border(1.dp, Color.White.copy(alpha = 0.45f), PillCapsule),
                                    )
                                    if (isCustomAccent) {
                                        GlasmioListValuePill(
                                            text = "Reset",
                                            onClick = { onUpdatePrefs(uiPrefs.copy(accentArgb = 0L)) },
                                        )
                                    } else {
                                        Text(
                                            text = "Customize",
                                            style = IosTypography.subheadline,
                                            color = colors.secondaryContent,
                                        )
                                    }
                                }
                            },
                            onClick = { showAccentPicker = true },
                        )
                        GlasmioSwitchPreference(
                            title = { Text("Separate Search Orb") },
                            description = "Detaches the Search button into its own floating pill.",
                            icon = { SquircleIconTile("magnifyingglass", blue) },
                            checked = uiPrefs.separateSearchItem,
                            onCheckedChange = { onUpdatePrefs(uiPrefs.copy(separateSearchItem = it)) },
                            showTopSeparator = true,
                        )
                        GlasmioListRow(
                            title = "Materials & Glass Studio",
                            subtitle = if (liteActive) "Lite mode active — tap to configure" else uiPrefs.surfaceStyle.summary,
                            detail = if (liteActive) "Lite" else uiPrefs.surfaceStyle.label,
                            leading = { SquircleIconTile("sparkles", purple) },
                            onClick = onOpenMaterials,
                        )
                    }
                    GlasmioGroupedTableFooter(context.getString(R.string.force_stop_to_apply_summary))
                }
            }
        }

        GlasmioColorPicker(
            visible = showAccentPicker,
            selectedColor = colors.accent,
            onColorSelected = { color ->
                onUpdatePrefs(uiPrefs.copy(accentArgb = color.toArgb().toLong() and 0xFFFFFFFFL))
            },
            onDismiss = { showAccentPicker = false },
            title = "Accent Color",
        )
    }
}

@Composable
private fun AboutPage(
    layout: ForkAlloyPageLayout,
    service: XposedService?,
    totalPatches: Int,
    versionLabel: String,
    buildStamp: String,
    surfaceStyle: ForkAlloySurfaceStyle,
    onOpenUrl: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val groupedAlpha = groupedListAlphaFor(surfaceStyle, colors.isDark)

    val blue = if (colors.isDark) Color(0xFF0A84FF) else Color(0xFF007AFF)
    val purple = if (colors.isDark) Color(0xFFBF5AF2) else Color(0xFFAF52DE)
    val teal = if (colors.isDark) Color(0xFF64D2FF) else Color(0xFF32ADE6)
    val orange = if (colors.isDark) Color(0xFFFF9F0A) else Color(0xFFFF9500)
    val indigo = if (colors.isDark) Color(0xFF5E5CE6) else Color(0xFF5856D6)
    val green = if (colors.isDark) Color(0xFF30D158) else Color(0xFF34C759)

    CompositionLocalProvider(LocalGroupedListBackgroundAlpha provides groupedAlpha) {
        ForkAlloyList(
            layout = layout,
            subtitle = versionLabel,
        ) {
            item(key = "about-crest-hero", contentType = "about-hero") {
                val reduceTransparency = LocalGlassAppearance.current.reduceTransparency
                val activeColor = if (service != null) green else orange
                val crestColumn: @Composable () -> Unit = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AppCrestLogo(size = 76.dp)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = "ForkAlloy",
                                style = IosTypography.title1,
                                fontWeight = FontWeight.Bold,
                                color = colors.content,
                            )
                            Text(
                                text = "Xposed Patch Suite · $buildStamp",
                                style = IosTypography.subheadline,
                                color = colors.secondaryContent,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StatusBadgePill(
                                text = "v$versionLabel",
                                containerColor = colors.accent.copy(alpha = 0.14f),
                                contentColor = colors.accent,
                            )
                            StatusBadgePill(
                                text = "${appPatchConfigurations.size} Apps · $totalPatches Patches",
                                containerColor = colors.segmentedControlBackground,
                                contentColor = colors.content,
                            )
                            StatusBadgePill(
                                text = if (service != null) "LSPosed Connected" else "Preview",
                                containerColor = activeColor.copy(alpha = 0.14f),
                                contentColor = activeColor,
                                dotColor = activeColor,
                            )
                        }
                    }
                }
                if (surfaceStyle.usesWallpaper && !reduceTransparency) {
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        material = if (surfaceStyle == ForkAlloySurfaceStyle.Clear) {
                            NavigationGlassMaterial.Clear
                        } else {
                            NavigationGlassMaterial.RegularMedium
                        },
                        shape = CardShape24,
                    ) {
                        crestColumn()
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CardShape24)
                            .glasmioGroupedListBackground(CardShape24)
                            .border(0.6.dp, colors.separator.copy(alpha = 0.55f), CardShape24),
                    ) {
                        crestColumn()
                    }
                }
            }

            item(key = "about-links", contentType = "about-section") {
                Column {
                    GlasmioSectionTitle("Resources")
                    GlasmioGroupedList {
                        GlasmioListRow(
                            title = context.getString(R.string.faq_title),
                            subtitle = "github.com/HiwaYoshihiro/ForkAlloy",
                            leading = { SquircleIconTile("questionmark.circle", blue) },
                            showTopSeparator = false,
                            onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy#readme") },
                        )
                        GlasmioListRow(
                            title = "Morphe",
                            subtitle = "Upstream patches and extension code",
                            leading = { SquircleIconTile("sparkles", purple) },
                            onClick = { onOpenUrl("https://morphe.software") },
                        )
                        GlasmioListRow(
                            title = context.getString(R.string.open_source_license),
                            subtitle = "GPL-3.0 and third-party notices",
                            leading = { SquircleIconTile("book", indigo) },
                            onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy#credits") },
                        )
                    }
                }
            }

            item(key = "credits-group", contentType = "about-section") {
                Column {
                    GlasmioSectionTitle("Built On")
                    GlasmioGroupedList {
                        GlasmioListRow(
                            title = "Glasmio",
                            subtitle = "NEORUAA — iOS 27 Liquid Glass UI for Compose",
                            leading = { SquircleIconTile("sparkles", teal) },
                            showTopSeparator = false,
                            onClick = { onOpenUrl("https://github.com/NEORUAA/Glasmio") },
                        )
                        GlasmioListRow(
                            title = "Miuix",
                            subtitle = "compose-miuix-ui — Compose UI craft & Navigation3",
                            leading = { SquircleIconTile("square.3.layers.3d", blue) },
                            onClick = { onOpenUrl("https://github.com/compose-miuix-ui/miuix") },
                        )
                        GlasmioListRow(
                            title = "NexAlloy / ChsBuffer",
                            subtitle = "Module architecture and original patch set",
                            leading = { SquircleIconTile("folder", indigo) },
                            onClick = { onOpenUrl("https://github.com/NexAlloy/NexAlloy") },
                        )
                        GlasmioListRow(
                            title = "gnadgnaoh",
                            subtitle = "SexAlloy and Zalo patches",
                            leading = { SquircleIconTile("star", orange) },
                            onClick = { onOpenUrl("https://github.com/gnadgnaoh/SexAlloy") },
                        )
                        GlasmioListRow(
                            title = "ReVanced & Morphe",
                            subtitle = "Upstream patch concepts and extensions",
                            leading = { SquircleIconTile("slider.horizontal.3", purple) },
                            onClick = { onOpenUrl("https://github.com/ReVanced") },
                        )
                        GlasmioListRow(
                            title = "LSPosed / libxposed",
                            subtitle = "The Android hooking framework",
                            leading = { SquircleIconTile("lock", green) },
                            onClick = { onOpenUrl("https://github.com/LSPosed/LSPosed") },
                        )
                    }
                    GlasmioGroupedTableFooter(context.getString(R.string.slogan_summary))
                }
            }
        }
    }
}

private val QuickSearchSuggestions = listOf(
    "YouTube",
    "TikTok",
    "Instagram",
    "Zalo",
    "Ad",
    "SponsorBlock",
    "Download",
    "Ghost",
)

@Composable
private fun SearchLandingPage(
    layout: ForkAlloyPageLayout,
    nonNullInstalled: Map<String, String>,
    onQuickQuery: (String) -> Unit,
    onOpenApp: (String) -> Unit,
) {
    val context = LocalContext.current
    val orderedApps = remember(nonNullInstalled) {
        sortAndFilterApps(
            apps = appPatchConfigurations,
            installedVersions = nonNullInstalled,
            sort = ForkAlloyCatalogSort.InstalledFirst,
            filter = ForkAlloyCatalogFilter.All,
        )
    }

    ForkAlloyList(layout = layout, verticalArrangement = Arrangement.Top) {
        item(key = "search-landing-spacer", contentType = "spacer") {
            Spacer(Modifier.height(14.dp))
        }
        item(key = "search-landing-chips", contentType = "quick-chips") {
            Column(Modifier.padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GlasmioSectionTitle("Quick Filters")
                QuickFilterChipsRow(
                    chips = QuickSearchSuggestions,
                    selectedChip = null,
                    onChipClick = onQuickQuery,
                )
            }
        }
        item(key = "search-landing-apps-title", contentType = "section-title") {
            GlasmioSectionTitle("All Apps (${orderedApps.size})")
        }
        itemsIndexed(
            items = orderedApps,
            key = { _, info -> info.packageName },
            contentType = { _, _ -> "search-landing-app" },
        ) { index, info ->
            val icon = rememberAppIcon(context, info.packageName)
            val count = remember(info.packageName) { visiblePatches(info).size }
            val installedVer = nonNullInstalled[info.packageName]
            GlasmioListRow(
                title = info.appName,
                subtitle = if (installedVer != null) "v$installedVer · ${if (count == 1) "1 patch" else "$count patches"}"
                else if (count == 1) "1 patch" else "$count patches",
                detail = if (installedVer != null) "Installed" else null,
                leading = { AppIconBadge(info.appName, icon, size = 32.dp) },
                modifier = Modifier.glasmioGroupedListBackground(
                    groupedListRowShape(index, orderedApps.size),
                ),
                showTopSeparator = index > 0,
                onClick = { onOpenApp(info.appName) },
            )
        }
    }
}

private data class PatchSearchMatch(
    val app: AppPatchInfo,
    val patchName: String,
    val description: String,
)

@Composable
private fun ForkAlloySearchResults(
    query: String,
    padding: PaddingValues,
    nonNullInstalled: Map<String, String>,
    onQuickQuery: (String) -> Unit,
    onOpenApp: (appName: String, patchName: String?) -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val term = query.trim()

    val appMatches = remember(term, nonNullInstalled) {
        val base = if (term.isEmpty()) appPatchConfigurations
        else appPatchConfigurations.filter {
            it.appName.contains(term, ignoreCase = true) || it.packageName.contains(term, ignoreCase = true)
        }
        sortAndFilterApps(base, nonNullInstalled, ForkAlloyCatalogSort.InstalledFirst, ForkAlloyCatalogFilter.All)
    }

    val patchMatches = remember(term) {
        if (term.length < 2) emptyList()
        else buildList {
            for (app in appPatchConfigurations) {
                for (patch in visiblePatches(app)) {
                    if (patch.name.contains(term, ignoreCase = true) ||
                        patch.description.contains(term, ignoreCase = true)
                    ) {
                        add(PatchSearchMatch(app, patch.name, patch.description))
                        if (size >= 40) return@buildList
                    }
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .glasmioHorizontalEdgeToEdge()
            .consumeWindowInsets(padding),
        contentPadding = glasmioHorizontalContentPadding(padding),
        verticalArrangement = Arrangement.Top,
    ) {
        if (term.isNotEmpty() && appMatches.isEmpty() && patchMatches.isEmpty()) {
            item(key = "no-results", contentType = "empty-state") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SfIcon(SfSymbol.Search, null, size = 32.dp, tint = colors.tertiaryContent)
                    Text("No Results", style = IosTypography.title2, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Try tapping a suggested topic below or searching another keyword.",
                        style = IosTypography.subheadline,
                        color = colors.secondaryContent,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    QuickFilterChipsRow(
                        chips = QuickSearchSuggestions,
                        selectedChip = null,
                        onChipClick = onQuickQuery,
                    )
                }
            }
        } else {
            if (term.isEmpty()) {
                item(key = "search-quick-chips", contentType = "quick-chips") {
                    Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlasmioSectionTitle("Quick Filters")
                        QuickFilterChipsRow(
                            chips = QuickSearchSuggestions,
                            selectedChip = null,
                            onChipClick = onQuickQuery,
                        )
                    }
                }
            }

            if (appMatches.isNotEmpty()) {
                item(key = "matched-apps-title", contentType = "section-title") {
                    GlasmioSectionTitle("Apps (${appMatches.size})")
                }
                itemsIndexed(
                    items = appMatches,
                    key = { _, info -> "app:${info.packageName}" },
                    contentType = { _, _ -> "search-app-result" },
                ) { index, info ->
                    val icon = rememberAppIcon(context, info.packageName)
                    val count = remember(info.packageName) { visiblePatches(info).size }
                    val installedVer = nonNullInstalled[info.packageName]
                    GlasmioListRow(
                        title = info.appName,
                        subtitle = "${info.packageName} · ${if (count == 1) "1 patch" else "$count patches"}",
                        detail = if (installedVer != null) "v$installedVer" else null,
                        leading = { AppIconBadge(info.appName, icon, size = 32.dp) },
                        modifier = Modifier
                            .padding(
                                bottom = if (index == appMatches.lastIndex && patchMatches.isNotEmpty()) 18.dp else 0.dp,
                            )
                            .glasmioGroupedListBackground(
                                groupedListRowShape(index, appMatches.size),
                            ),
                        showTopSeparator = index > 0,
                        onClick = { onOpenApp(info.appName, null) },
                    )
                }
            }

            if (patchMatches.isNotEmpty()) {
                item(key = "matched-patches-title", contentType = "section-title") {
                    GlasmioSectionTitle("Patches (${patchMatches.size})")
                }
                itemsIndexed(
                    items = patchMatches,
                    key = { _, match -> "patch:${match.app.packageName}:${match.patchName}" },
                    contentType = { _, _ -> "search-patch-result" },
                ) { index, match ->
                    GlasmioListRow(
                        title = match.patchName,
                        subtitle = if (match.description.isNotBlank()) {
                            "${match.app.appName} — ${match.description}"
                        } else match.app.appName,
                        leading = {
                            SquircleIconTile(
                                systemName = "slider.horizontal.3",
                                tint = colors.accent,
                                size = 28.dp,
                                iconSize = 14.dp,
                                cornerRadius = 7.dp,
                            )
                        },
                        modifier = Modifier.glasmioGroupedListBackground(
                            groupedListRowShape(index, patchMatches.size),
                        ),
                        showTopSeparator = index > 0,
                        onClick = { onOpenApp(match.app.appName, match.patchName) },
                    )
                }
            }
        }
    }
}
