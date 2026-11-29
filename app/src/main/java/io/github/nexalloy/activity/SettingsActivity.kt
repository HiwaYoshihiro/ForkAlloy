package io.github.nexalloy.activity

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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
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
import io.github.neoruaa.glasmio.scaffold.GlasmioFloatingSearch
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderAction
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderGroup
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderScrollState
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderSpec
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationBarWithTrailingItem
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationOperation
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationScaffold
import io.github.neoruaa.glasmio.scaffold.GlasmioPageBody
import io.github.neoruaa.glasmio.scaffold.GlasmioPageTitle
import io.github.neoruaa.glasmio.scaffold.GlasmioPullToRefreshBox
import io.github.neoruaa.glasmio.scaffold.glasmioHorizontalContentPadding
import io.github.neoruaa.glasmio.scaffold.glasmioHorizontalEdgeToEdge
import io.github.neoruaa.glasmio.scaffold.glasmioNavigationScrollHint
import io.github.neoruaa.glasmio.scaffold.navigation.GlasmioNavDisplay
import io.github.neoruaa.glasmio.scaffold.navigation.GlasmioNavHeaderMotion
import io.github.neoruaa.glasmio.scaffold.navigation.iosPopTransitionSpec
import io.github.neoruaa.glasmio.scaffold.navigation.iosPredictivePopTransitionSpec
import io.github.neoruaa.glasmio.scaffold.navigation.iosTransitionSpec
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderCollapseState
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdge
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioNavigationScrollState
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioSearchTransition
import io.github.neoruaa.glasmio.ui.CompactBottomControlSize
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioCard
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioPopUpButton
import io.github.neoruaa.glasmio.ui.GlasmioSectionTitle
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import io.github.neoruaa.glasmio.ui.GlasmioTabItem
import io.github.neoruaa.glasmio.ui.NavigationBarSurfaceHeight
import io.github.neoruaa.glasmio.ui.glasmioGroupedListBackground
import io.github.nexalloy.AppPatchInfo
import io.github.nexalloy.BuildConfig
import io.github.nexalloy.R
import io.github.nexalloy.appPatchConfigurations
import io.github.nexalloy.common.UpdateChecker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

private const val ROUTE_APPS = "Apps"
private const val ROUTE_MATERIALS = "Materials"
private const val ROUTE_MODULE = "Module"
private const val ROUTE_ABOUT = "About"
private const val ROUTE_SEARCH = "SearchTab"
private const val ROUTE_ADAPTIVE_GLASS = "AdaptiveGlass"
private const val ROUTE_APP_PREFIX = "App:"

private val topLevelRoutes = listOf(ROUTE_APPS, ROUTE_MATERIALS, ROUTE_MODULE, ROUTE_ABOUT)

private fun appRoute(appName: String, highlightPatch: String? = null): String =
    if (highlightPatch.isNullOrBlank()) "$ROUTE_APP_PREFIX$appName"
    else "$ROUTE_APP_PREFIX$appName|$highlightPatch"

private fun String.isSearchRoute(): Boolean = this == ROUTE_SEARCH
private fun String.isAppDetailRoute(): Boolean = startsWith(ROUTE_APP_PREFIX)
private fun String.appDetailName(): String = removePrefix(ROUTE_APP_PREFIX).substringBefore('|')
private fun String.appDetailPatch(): String? = removePrefix(ROUTE_APP_PREFIX)
    .substringAfter('|', missingDelimiterValue = "")
    .takeIf { it.isNotBlank() }

/** Header & scroll state owned by each back-stack entry instance. */
private class ForkAlloyHeaderEntry {
    var scroll by mutableStateOf<GlasmioHeaderScrollState?>(null)
    var actions by mutableStateOf<List<GlasmioHeaderAction>?>(null)
}

private val LocalForkAlloyHeaderEntry = staticCompositionLocalOf<ForkAlloyHeaderEntry> {
    error("Missing ForkAlloyHeaderEntry")
}
private val LocalForkAlloyHeaderPadding = staticCompositionLocalOf { PaddingValues() }

private fun entryKey(route: String): String = "$route#${UUID.randomUUID()}"
private fun String.routeName(): String = substringBefore('#')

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
    private fun requestFastestRefreshRate() {
        val best = display?.supportedModes?.maxByOrNull { it.refreshRate } ?: return
        if (best.refreshRate <= 0f) return
        window.attributes = window.attributes.apply { preferredRefreshRate = best.refreshRate }
    }

    private var service by mutableStateOf<XposedService?>(null)
    private var iconHidden by mutableStateOf(false)
    private var appDarkAppearance: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialPrefs = GlassPrefs.load(this)
        val systemDarkInitial =
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        appDarkAppearance = initialPrefs.resolveDark(systemDarkInitial)
        configureGlassDynamicRange(window, initialPrefs.hdrOutput)

        val systemBarStyle = SystemBarStyle.auto(
            android.graphics.Color.TRANSPARENT,
            android.graphics.Color.TRANSPARENT,
        ) { res ->
            appDarkAppearance ?: (
                (res.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            )
        }
        enableEdgeToEdge(statusBarStyle = systemBarStyle, navigationBarStyle = systemBarStyle)
        requestFastestRefreshRate()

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
            fun updatePrefs(next: ForkAlloyUiPreferences) {
                if (next == uiPrefs) return
                val hdrChanged = next.hdrOutput != uiPrefs.hdrOutput
                GlassPrefs.save(applicationContext, next)
                uiPrefs = next
                if (hdrChanged) recreate()
            }

            val systemDark = isSystemInDarkTheme()
            val isDark = uiPrefs.resolveDark(systemDark)
            SideEffect {
                appDarkAppearance = isDark
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            }

            val appearance = remember(uiPrefs.reduceTransparency, uiPrefs.adaptiveGlass) {
                GlassAppearance(
                    reduceTransparency = uiPrefs.reduceTransparency,
                    adaptiveColorScheme = uiPrefs.adaptiveGlass,
                )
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
            ) {
                ForkAlloyRootNavigation(
                    service = service,
                    uiPrefs = uiPrefs,
                    isDark = isDark,
                    onUpdatePrefs = ::updatePrefs,
                    versionLabel = versionLabel,
                    buildStamp = buildStamp,
                    isIconHidden = iconHidden,
                    onHideIconChange = onHideIcon,
                    onCheckUpdate = onCheckUpdate,
                    onOpenUrl = onOpenUrl,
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
}

@Composable
private fun ForkAlloyRootNavigation(
    service: XposedService?,
    uiPrefs: ForkAlloyUiPreferences,
    isDark: Boolean,
    onUpdatePrefs: (ForkAlloyUiPreferences) -> Unit,
    versionLabel: String,
    buildStamp: String,
    isIconHidden: Boolean,
    onHideIconChange: (Boolean) -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current
    val navigationDensity = LocalDensity.current.density

    val retainedTopLevelKeys = remember { topLevelRoutes.toSet() }
    val backStack = rememberSaveable(
        saver = listSaver<SnapshotStateList<String>, String>(
            save = { it.toList() },
            restore = { saved ->
                val restored = saved
                    .map { savedKey ->
                        val route = savedKey.routeName()
                        if (route in topLevelRoutes) route else savedKey
                    }
                    .ifEmpty { listOf(ROUTE_APPS) }
                restored.toMutableStateList()
            },
        ),
    ) { mutableStateListOf(ROUTE_APPS) }

    val currentKey = backStack.last()
    val currentEntryKey = rememberUpdatedState(currentKey)
    val currentRoute = rememberUpdatedState(currentKey.routeName())

    val rootListStates = remember {
        (topLevelRoutes + ROUTE_SEARCH).associateWith { LazyListState() }
    }
    val headerEntries = remember { mutableMapOf<String, ForkAlloyHeaderEntry>() }
    fun headerEntry(key: String): ForkAlloyHeaderEntry = headerEntries.getOrPut(key) {
        ForkAlloyHeaderEntry()
    }

    var searchQuery by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var searchSourceBounds by remember { mutableStateOf<Rect?>(null) }
    val searchTransition = rememberGlasmioSearchTransition(currentRoute.value.isSearchRoute())

    val navigationScrollState = rememberGlasmioNavigationScrollState(
        listState = rootListStates[currentRoute.value] ?: rootListStates.getValue(ROUTE_APPS),
        enabled = currentRoute.value in topLevelRoutes,
    )
    val compactProgress = navigationScrollState.compactProgress

    val currentUiPrefs by rememberUpdatedState(uiPrefs)
    val currentIsDark by rememberUpdatedState(isDark)
    val currentOnUpdatePrefs by rememberUpdatedState(onUpdatePrefs)
    val currentService by rememberUpdatedState(service)

    val navigate: (String) -> Unit = { route ->
        if (backStack.lastOrNull()?.routeName() != route) {
            backStack.add(entryKey(route))
        }
    }

    val openAppFromAnyTab: (String, String?) -> Unit = { appName, patchName ->
        val route = appRoute(appName, patchName)
        if (backStack.lastOrNull()?.routeName()?.isSearchRoute() == true && backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
        if (backStack.lastOrNull()?.routeName() != route) {
            backStack.add(entryKey(route))
        }
    }

    val navigateBack: () -> Unit = {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
    }

    val selectTab: (String) -> Unit = { route ->
        if (route in topLevelRoutes && backStack.lastOrNull()?.routeName() != route) {
            backStack.clear()
            backStack.add(ROUTE_APPS)
            if (route != ROUTE_APPS) backStack.add(route)
        }
    }

    // Shared backdrop architecture from Glasmio sample:
    // GlasmioNavigationScaffold records the entire rendered page into `navigationBackdrop`.
    // `bottomBackdrop` pre-rasterizes the bottom band cleanly so the floating bar & lifted lens
    // refract scrolling cards with zero nested RenderEffect feedback.
    val navigationBackdrop = rememberLayerBackdrop()
    val bottomBackdrop = rememberSharedGlassBackdrop(navigationBackdrop, navigationBackdrop)
    val headerMotion = remember {
        GlasmioNavHeaderMotion(backStack.last()) { from, to, pop ->
            val fromRoute = (from as? String)?.routeName()
            val toRoute = (to as? String)?.routeName()
            if (fromRoute in topLevelRoutes && toRoute in topLevelRoutes) GlasmioNavigationOperation.Tab
            else if (pop) GlasmioNavigationOperation.Pop else GlasmioNavigationOperation.Push
        }
    }
    SideEffect {
        val frame = headerMotion.frame.value
        headerEntries.keys.retainAll(
            backStack.toSet() + retainedTopLevelKeys + setOf(frame.fromEntryKey, frame.toEntryKey),
        )
    }

    var installedRefreshTick by remember { mutableIntStateOf(0) }
    val installedVersions = remember(installedRefreshTick) {
        appPatchConfigurations.associate { info ->
            info.packageName to installedVersionName(context, info.packageName)
        }
    }

    val toggleQuickDark: () -> Unit = {
        val nextTheme = if (currentIsDark) ForkAlloyThemeMode.Light else ForkAlloyThemeMode.Dark
        currentOnUpdatePrefs(currentUiPrefs.copy(themeMode = nextTheme))
    }

    GlasmioFloatingSearch(
        active = currentRoute.value.isSearchRoute(),
        query = searchQuery,
        onQueryChange = { searchQuery = it },
        onSearch = {},
        onDismiss = navigateBack,
        placeholder = "Search apps & 208 patches",
        cancelLabel = "Cancel",
        backdrop = navigationBackdrop,
        transition = searchTransition,
        sourceBoundsInWindow = searchSourceBounds,
        results = { padding ->
            ForkAlloySearchResults(
                query = searchQuery.text,
                padding = padding,
                installedVersions = installedVersions,
                onOpenApp = { appName, patchName -> openAppFromAnyTab(appName, patchName) },
                onOpenMaterials = { selectTab(ROUTE_MATERIALS) },
            )
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            GlasmioNavigationScaffold(
                contentBackdrop = navigationBackdrop,
                motion = headerMotion,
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
                    val title = when {
                        route == ROUTE_APPS -> context.getString(R.string.app_name)
                        route == ROUTE_MATERIALS -> "Materials"
                        route == ROUTE_MODULE -> "Module"
                        route == ROUTE_ABOUT -> "About"
                        route == ROUTE_SEARCH -> "Search"
                        route == ROUTE_ADAPTIVE_GLASS -> "Adaptive Glass"
                        route.isAppDetailRoute() -> route.appDetailName()
                        else -> route
                    }
                    GlasmioHeaderSpec(
                        title = title,
                        leading = if (route in topLevelRoutes) emptyList() else listOf(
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
                        ),
                        trailing = listOf(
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
                        GlasmioNavDisplay(
                            motion = headerMotion,
                            backStack = backStack,
                            modifier = Modifier.fillMaxSize(),
                            onBack = navigateBack,
                            retainedTabKeys = retainedTopLevelKeys,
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
                            entryProvider = { entryKey ->
                                NavEntry(key = entryKey, contentKey = entryKey) {
                                    val route = entryKey.routeName()
                                    val entry = headerEntry(entryKey)
                                    val entryListState = rootListStates[route] ?: rememberLazyListState()
                                    CompositionLocalProvider(LocalForkAlloyHeaderEntry provides entry) {
                                        val usesSplitAdaptiveBackdrop = route == ROUTE_ADAPTIVE_GLASS
                                        val usesSilkWallpaper = !usesSplitAdaptiveBackdrop &&
                                            (route == ROUTE_MATERIALS || currentUiPrefs.surfaceStyle.usesWallpaper)

                                        val overlay: @Composable BoxScope.(LayerBackdrop) -> Unit = { source ->
                                            val isTopLevel = route in topLevelRoutes || route.isSearchRoute()
                                            val navigationInset = WindowInsets.navigationBars
                                                .asPaddingValues()
                                                .calculateBottomPadding()
                                            val bottomPadding = navigationInset +
                                                if (isTopLevel) NavigationBarSurfaceHeight + 10.dp else 0.dp

                                            // Reuse GlasmioNavigationScaffold's navigationBackdrop directly for
                                            // modal blur consumers instead of nesting a redundant full-screen LayerBackdrop.
                                            CompositionLocalProvider(LocalBlurBackdrop provides navigationBackdrop) {
                                                Box(
                                                    Modifier
                                                        .fillMaxSize()
                                                        .then(
                                                            if (currentEntryKey.value == entryKey) {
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
                                                                        surfaceStyle = currentUiPrefs.surfaceStyle,
                                                                        bottomPadding = bottomPadding,
                                                                        wallpaper = source.takeIf { usesSilkWallpaper },
                                                                    )
                                                                }
                                                            }

                                                            else -> {
                                                                val pageTitle = when (route) {
                                                                    ROUTE_APPS -> context.getString(R.string.app_name)
                                                                    ROUTE_MATERIALS -> "Materials"
                                                                    ROUTE_MODULE -> "Module"
                                                                    ROUTE_ABOUT -> "About"
                                                                    ROUTE_SEARCH -> "Search"
                                                                    else -> route
                                                                }
                                                                ForkAlloyPage(
                                                                    title = pageTitle,
                                                                    bottomPadding = bottomPadding,
                                                                    wallpaper = source.takeIf { usesSilkWallpaper },
                                                                    listState = entryListState,
                                                                ) { layout ->
                                                                    when (route) {
                                                                        ROUTE_APPS -> AppsCatalogPage(
                                                                            layout = layout,
                                                                            service = currentService,
                                                                            uiPrefs = currentUiPrefs,
                                                                            isDark = currentIsDark,
                                                                            versionLabel = versionLabel,
                                                                            installedVersions = installedVersions,
                                                                            onRefreshInstalled = {
                                                                                clearAppIconCache()
                                                                                installedRefreshTick++
                                                                            },
                                                                            onToggleLayout = {
                                                                                currentOnUpdatePrefs(
                                                                                    currentUiPrefs.copy(gridLayout = !currentUiPrefs.gridLayout),
                                                                                )
                                                                            },
                                                                            onToggleDark = toggleQuickDark,
                                                                            onOpenApp = { info -> navigate(appRoute(info.appName)) },
                                                                            onOpenMaterials = { selectTab(ROUTE_MATERIALS) },
                                                                        )

                                                                        ROUTE_MATERIALS -> MaterialsStudioPage(
                                                                            layout = layout,
                                                                            uiPrefs = currentUiPrefs,
                                                                            onUpdatePrefs = currentOnUpdatePrefs,
                                                                            onOpenAdaptivePlayground = { navigate(ROUTE_ADAPTIVE_GLASS) },
                                                                        )

                                                                        ROUTE_MODULE -> ModuleSettingsPage(
                                                                            layout = layout,
                                                                            uiPrefs = currentUiPrefs,
                                                                            onUpdatePrefs = currentOnUpdatePrefs,
                                                                            buildStamp = buildStamp,
                                                                            isIconHidden = isIconHidden,
                                                                            onHideIconChange = onHideIconChange,
                                                                            onCheckUpdate = onCheckUpdate,
                                                                            onOpenMaterials = { selectTab(ROUTE_MATERIALS) },
                                                                        )

                                                                        ROUTE_ABOUT -> AboutPage(
                                                                            layout = layout,
                                                                            service = currentService,
                                                                            versionLabel = versionLabel,
                                                                            buildStamp = buildStamp,
                                                                            surfaceStyle = currentUiPrefs.surfaceStyle,
                                                                            onOpenUrl = onOpenUrl,
                                                                        )

                                                                        ROUTE_SEARCH -> SearchLandingPage(
                                                                            layout = layout,
                                                                            installedVersions = installedVersions,
                                                                            onOpenApp = { appName -> openAppFromAnyTab(appName, null) },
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
                                                    overlayContent = overlay,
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
                                                    overlayContent = overlay,
                                                )
                                            }

                                            else -> {
                                                GlasmioBackdropHost(
                                                    sampledColor = LocalGlassColors.current.groupedBackground,
                                                    modifier = Modifier.fillMaxSize(),
                                                    overlayContent = overlay,
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }

            val activeRoute = currentRoute.value
            val searchMorph = searchTransition.progressState.value.coerceIn(0f, 1f)
            if (activeRoute in topLevelRoutes || searchMorph > 0f) {
                GlasmioBackdropProvider(bottomBackdrop) {
                    ForkAlloyBottomBar(
                        selected = activeRoute,
                        onSelected = selectTab,
                        onSearch = { navigate(ROUTE_SEARCH) },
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

private fun Scene<String>.forkAlloyRoute(): String? =
    entries.lastOrNull()?.contentKey?.let { (it as? String)?.routeName() }

private fun AnimatedContentTransitionScope<Scene<String>>.usesNavTabTransition(): Boolean =
    initialState.forkAlloyRoute() in topLevelRoutes && targetState.forkAlloyRoute() in topLevelRoutes

private fun AnimatedContentTransitionScope<Scene<String>>.rootTabTransition(): ContentTransform =
    fadeIn() togetherWith fadeOut()

@Composable
private fun ForkAlloyBottomBar(
    selected: String,
    onSelected: (String) -> Unit,
    onSearch: () -> Unit,
    backdrop: Backdrop,
    compactProgress: State<Float>,
    scrollHintProgress: State<Float>,
    onExpand: () -> Unit,
    detachTrailingItem: Boolean,
    modifier: Modifier = Modifier,
    onItemBoundsChanged: ((String, Rect) -> Unit)? = null,
) {
    val items = listOf(
        GlasmioTabItem(ROUTE_APPS, "Apps", if (selected == ROUTE_APPS) SfSymbol.HouseFilled else SfSymbol.House),
        GlasmioTabItem(ROUTE_MATERIALS, "Materials", SfSymbol.Layers),
        GlasmioTabItem(ROUTE_MODULE, "Module", SfSymbol.Gearshape),
        GlasmioTabItem(ROUTE_ABOUT, "About", SfSymbol.InfoCircle),
    )
    GlasmioNavigationBarWithTrailingItem(
        items = items,
        trailingItem = GlasmioTabItem(ROUTE_SEARCH, "Search", SfSymbol.Search),
        selectedKey = selected,
        onSelected = { key -> if (key == ROUTE_SEARCH) onSearch() else onSelected(key) },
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
    content: @Composable (ForkAlloyPageLayout) -> Unit,
) {
    val state = listState ?: rememberLazyListState()
    val collapseProgress = if (alwaysCompact) {
        remember { mutableFloatStateOf(1f) }
    } else {
        rememberGlasmioHeaderCollapseState(state)
    }
    val entry = LocalForkAlloyHeaderEntry.current
    val scroll = remember(collapseProgress) {
        GlasmioHeaderScrollState({ collapseProgress.value })
    }
    SideEffect { entry.scroll = scroll }

    val hostPadding = LocalForkAlloyHeaderPadding.current
    val bodyPadding = PaddingValues(
        start = IosPageHorizontalPadding,
        top = hostPadding.calculateTopPadding(),
        end = IosPageHorizontalPadding,
        bottom = bottomPadding + 24.dp,
    )
    GlasmioPageBody(
        contentPadding = bodyPadding,
        // The page already sits on top of the backdrop host that drew the wallpaper, so it must
        // stay transparent instead of painting that same wallpaper a second time. Passing a
        // `background` here would also ask GlasmioPageBody to re-record the whole page every
        // frame, which is exactly the full-screen capture this screen cannot afford.
        backgroundColor = if (wallpaper != null) Color.Transparent else LocalGlassColors.current.groupedBackground,
        topBarBlurProgress = rememberGlasmioHeaderScrollEdge(state),
    ) { padding ->
        content(ForkAlloyPageLayout(title, padding, state, collapseProgress))
    }
}

@Composable
private fun ForkAlloyList(
    layout: ForkAlloyPageLayout,
    subtitle: String? = null,
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        state = layout.listState,
        modifier = Modifier
            .fillMaxSize()
            .glasmioHorizontalEdgeToEdge()
            .consumeWindowInsets(layout.padding),
        contentPadding = glasmioHorizontalContentPadding(layout.padding),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "forkalloy-large-title") {
            ForkAlloyLargeTitle(layout.title, layout.collapseProgress, subtitle = subtitle)
        }
        content()
    }
}

@Composable
private fun AppsCatalogPage(
    layout: ForkAlloyPageLayout,
    service: XposedService?,
    uiPrefs: ForkAlloyUiPreferences,
    isDark: Boolean,
    versionLabel: String,
    installedVersions: Map<String, String?>,
    onRefreshInstalled: () -> Unit,
    onToggleLayout: () -> Unit,
    onToggleDark: () -> Unit,
    onOpenApp: (AppPatchInfo) -> Unit,
    onOpenMaterials: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val headerEntry = LocalForkAlloyHeaderEntry.current

    val currentToggleLayout by rememberUpdatedState(onToggleLayout)
    val currentToggleDark by rememberUpdatedState(onToggleDark)
    val headerActions = remember(uiPrefs.gridLayout, isDark) {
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
        )
    }
    SideEffect { headerEntry.actions = headerActions }

    var filterIndex by rememberSaveable { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }

    val totalPatches = remember {
        appPatchConfigurations.sumOf { visiblePatches(it).size }
    }
    val installedApps = remember(installedVersions) {
        appPatchConfigurations.filter { installedVersions[it.packageName] != null }
    }
    val displayedApps = remember(filterIndex, installedApps) {
        if (filterIndex == 1) installedApps else appPatchConfigurations
    }

    val groupedAlpha = when (uiPrefs.surfaceStyle) {
        ForkAlloySurfaceStyle.Clean -> 1f
        ForkAlloySurfaceStyle.Regular -> 0.84f
        ForkAlloySurfaceStyle.Clear -> 0.72f
    }

    GlasmioPullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            if (!refreshing) {
                refreshing = true
                scope.launch {
                    try {
                        delay(650)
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
                maxWidth >= 720.dp -> 3
                else -> 2
            }
            val rows = remember(displayedApps, columns) { displayedApps.chunked(columns) }

            CompositionLocalProvider(LocalGroupedListBackgroundAlpha provides groupedAlpha) {
                ForkAlloyList(
                    layout = layout,
                    subtitle = "${appPatchConfigurations.size} apps \u00b7 $totalPatches patches \u00b7 $versionLabel",
                ) {
                    item(key = "hero-glass-banner") {
                        ForkAlloyHeroCard(
                            service = service,
                            installedCount = installedApps.size,
                            totalApps = appPatchConfigurations.size,
                            totalPatches = totalPatches,
                            surfaceStyle = uiPrefs.surfaceStyle,
                            onOpenMaterials = onOpenMaterials,
                        )
                    }

                    item(key = "apps-filter-segment") {
                        GlasmioSegmentedControl(
                            items = listOf(
                                0 to "All (${appPatchConfigurations.size})",
                                1 to "Installed (${installedApps.size})",
                            ),
                            selected = filterIndex,
                            onSelected = { filterIndex = it },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (displayedApps.isEmpty()) {
                        item(key = "no-installed-apps") {
                            GlasmioGroupedList {
                                GlasmioListRow(
                                    title = "No supported apps installed",
                                    subtitle = "Switch to All to browse all ${appPatchConfigurations.size} supported apps.",
                                    systemName = "info.circle",
                                    showTopSeparator = false,
                                    onClick = { filterIndex = 0 },
                                )
                            }
                        }
                    } else if (uiPrefs.gridLayout) {
                        item(key = "apps-grid-heading") {
                            Text(
                                text = if (filterIndex == 1) "Installed Apps" else "Supported Apps",
                                style = IosTypography.headline,
                                color = colors.content,
                                modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                            )
                        }
                        items(rows, key = { it.first().packageName }, contentType = { "app-grid-row" }) { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                row.forEach { info ->
                                    AppCatalogCard(
                                        info = info,
                                        context = context,
                                        isInstalled = installedVersions[info.packageName] != null,
                                        surfaceStyle = uiPrefs.surfaceStyle,
                                        onClick = { onOpenApp(info) },
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                    )
                                }
                                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    } else {
                        item(key = "apps-list-group") {
                            Column {
                                GlasmioSectionTitle(
                                    if (filterIndex == 1) "Installed Apps" else "Supported Apps",
                                )
                                GlasmioGroupedList {
                                    displayedApps.forEachIndexed { index, info ->
                                        val icon = remember(info.packageName) { loadAppIcon(context, info.packageName) }
                                        val count = remember(info.packageName) { visiblePatches(info).size }
                                        val countLabel = if (count == 1) "1 patch" else "$count patches"
                                        val installedVer = installedVersions[info.packageName]
                                        GlasmioListRow(
                                            title = info.appName,
                                            subtitle = if (installedVer != null) "v$installedVer \u00b7 $countLabel" else countLabel,
                                            detail = if (installedVer != null) "Installed" else null,
                                            leading = { AppIconBadge(info.appName, icon, size = 32.dp) },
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
        }
    }
}

@Composable
private fun ForkAlloyHeroCard(
    service: XposedService?,
    installedCount: Int,
    totalApps: Int,
    totalPatches: Int,
    surfaceStyle: ForkAlloySurfaceStyle,
    onOpenMaterials: () -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val glassMaterial = if (surfaceStyle == ForkAlloySurfaceStyle.Clear) {
        NavigationGlassMaterial.Clear
    } else {
        NavigationGlassMaterial.RegularMedium
    }

    val cardInner: @Composable () -> Unit = {
        val colors = LocalGlassColors.current
        val activeDot = if (service != null) {
            if (colors.isDark) Color(0xFF30D158) else Color(0xFF34C759)
        } else {
            if (colors.isDark) Color(0xFFFF9F0A) else Color(0xFFFF9500)
        }
        GlassSurface(
            modifier = Modifier
                .padding(if (surfaceStyle.usesWallpaper) 0.dp else 16.dp)
                .fillMaxWidth(),
            material = glassMaterial,
            shape = ContinuousRoundedRectangle(24.dp),
            onClick = onOpenMaterials,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Box(
                            Modifier
                                .size(8.dp)
                                .clip(Capsule())
                                .background(activeDot),
                        )
                        Text(
                            text = if (service != null) "LSPosed Active" else "Preview Mode",
                            style = IosTypography.caption1,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.content,
                        )
                    }
                    Text(
                        text = if (installedCount > 0) "$installedCount of $totalApps Installed" else "$totalApps Apps \u00b7 $totalPatches Patches",
                        style = IosTypography.title2,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Liquid Glass \u00b7 ${surfaceStyle.label}",
                        style = IosTypography.subheadline,
                        color = colors.secondaryContent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                SfIcon("chevron.right", null, size = 18.dp, mirrored = true)
            }
        }
    }

    if (surfaceStyle.usesWallpaper) {
        // Wallpaper already fills the page backdrop; float the refractive card directly on it.
        cardInner()
    } else {
        // In Standard iOS grouped mode, showcase Liquid Glass refraction inside a sculpted silk frame
        // (matching Glasmio's CatalogMaterialPreview hero).
        GlasmioBackdropHost(
            modifier = Modifier
                .fillMaxWidth()
                .height((156.dp * fontScale).coerceAtLeast(156.dp))
                .clip(ContinuousRoundedRectangle(28.dp)),
            sampledContent = { ForkAlloyWallpaper(contentScale = ContentScale.Crop) },
            overlayContent = {
                Box(Modifier.align(Alignment.Center).fillMaxWidth()) {
                    cardInner()
                }
            },
        )
    }
}

@Composable
private fun AppCatalogCard(
    info: AppPatchInfo,
    context: Context,
    isInstalled: Boolean,
    surfaceStyle: ForkAlloySurfaceStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val icon = remember(info.packageName) { loadAppIcon(context, info.packageName) }
    val patchCount = remember(info.packageName) { visiblePatches(info).size }

    val cardContent: @Composable BoxScope.() -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                AppIconBadge(info.appName, icon, size = 34.dp)
                if (isInstalled) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(Capsule())
                            .background(if (colors.isDark) Color(0xFF30D158) else Color(0xFF34C759)),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = info.appName,
                style = IosTypography.headline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (patchCount == 1) "1 patch" else "$patchCount patches",
                style = IosTypography.caption1,
                color = colors.secondaryContent,
                maxLines = 1,
            )
        }
    }

    if (surfaceStyle.usesWallpaper) {
        val cardShape = ContinuousRoundedRectangle(24.dp)
        val isClear = surfaceStyle == ForkAlloySurfaceStyle.Clear
        val fillColor = colors.elevatedBackground.copy(
            alpha = when {
                isClear && colors.isDark -> 0.44f
                isClear -> 0.52f
                colors.isDark -> 0.70f
                else -> 0.78f
            },
        )
        val borderColor = if (colors.isDark) {
            Color.White.copy(alpha = if (isClear) 0.22f else 0.14f)
        } else {
            Color.White.copy(alpha = if (isClear) 0.62f else 0.55f)
        }
        Box(
            modifier = modifier
                .heightIn(min = 128.dp)
                .clip(cardShape)
                .background(fillColor)
                .border(0.75.dp, borderColor, cardShape)
                .clickable(
                    interactionSource = null,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.TopStart,
            content = cardContent,
        )
    } else {
        GlasmioCard(
            modifier = modifier.heightIn(min = 128.dp),
            onClick = onClick,
            content = cardContent,
        )
    }
}

@Composable
private fun MaterialsStudioPage(
    layout: ForkAlloyPageLayout,
    uiPrefs: ForkAlloyUiPreferences,
    onUpdatePrefs: (ForkAlloyUiPreferences) -> Unit,
    onOpenAdaptivePlayground: () -> Unit,
) {
    var separatedActions by rememberSaveable { mutableStateOf(false) }
    var favoriteDemo by rememberSaveable { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    ForkAlloyList(
        layout = layout,
        subtitle = "Tap Regular or Clear to apply across ForkAlloy",
    ) {
        item(key = "adaptive-glass-entry") {
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "Adaptive Glass",
                    subtitle = "Drag a surface through light and shade",
                    systemName = "sparkles",
                    showTopSeparator = false,
                    onClick = onOpenAdaptivePlayground,
                )
            }
        }

        item(key = "surface-style-picker") {
            GlasmioSegmentedControl(
                items = listOf(
                    ForkAlloySurfaceStyle.Clean to "Standard",
                    ForkAlloySurfaceStyle.Regular to "Regular",
                    ForkAlloySurfaceStyle.Clear to "Clear",
                ),
                selected = uiPrefs.surfaceStyle,
                onSelected = { style -> onUpdatePrefs(uiPrefs.copy(surfaceStyle = style)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        items(NavigationGlassMaterial.entries, key = { it.name }) { material ->
            val targetStyle = when (material) {
                NavigationGlassMaterial.Clear -> ForkAlloySurfaceStyle.Clear
                else -> ForkAlloySurfaceStyle.Regular
            }
            val selectedForApp = (material == NavigationGlassMaterial.Clear && uiPrefs.surfaceStyle == ForkAlloySurfaceStyle.Clear) ||
                (material == NavigationGlassMaterial.RegularLarge && uiPrefs.surfaceStyle == ForkAlloySurfaceStyle.Regular)

            GlassSurface(
                modifier = Modifier.fillMaxWidth().heightIn(min = 136.dp),
                shape = ContinuousRoundedRectangle(30.dp),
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
                            color = LocalGlassColors.current.secondaryContent,
                        )
                    }
                    if (selectedForApp) {
                        SfIcon("checkmark.circle", "Active", size = 24.dp, tint = LocalGlassColors.current.accent)
                    }
                }
            }
        }

        item(key = "glass-buttons-preview") {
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

        item(key = "toolbar-actions-preview") {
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
        headerEntry.scroll = compactScroll
        headerEntry.actions = actions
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

        CompositionLocalProvider(
            LocalGlassAppearance provides LocalGlassAppearance.current.copy(adaptiveColorScheme = true),
            LocalGlassAdaptiveLuminanceRange provides (0.2f..0.5f),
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
                shape = ContinuousRoundedRectangle(30.dp),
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
) {
    val listState = rememberLazyListState()
    val headerEntry = LocalForkAlloyHeaderEntry.current

    val collapseProgress = rememberGlasmioHeaderCollapseState(listState)
    val edgeProgress = rememberGlasmioHeaderScrollEdge(listState)
    val headerScroll = remember(collapseProgress) {
        GlasmioHeaderScrollState({ collapseProgress.value })
    }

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
        headerEntry.scroll = headerScroll
        headerEntry.actions = headerActions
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
        topBarBlurProgress = edgeProgress,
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
        )
    }
}

@Composable
private fun ModuleSettingsPage(
    layout: ForkAlloyPageLayout,
    uiPrefs: ForkAlloyUiPreferences,
    onUpdatePrefs: (ForkAlloyUiPreferences) -> Unit,
    buildStamp: String,
    isIconHidden: Boolean,
    onHideIconChange: (Boolean) -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenMaterials: () -> Unit,
) {
    val context = LocalContext.current
    val shaderSupported = isRuntimeShaderSupported()
    val groupedAlpha = when (uiPrefs.surfaceStyle) {
        ForkAlloySurfaceStyle.Clean -> 1f
        ForkAlloySurfaceStyle.Regular -> 0.84f
        ForkAlloySurfaceStyle.Clear -> 0.72f
    }

    CompositionLocalProvider(LocalGroupedListBackgroundAlpha provides groupedAlpha) {
        ForkAlloyList(
            layout = layout,
            subtitle = "Liquid Glass appearance & module options",
        ) {
            item(key = "section-appearance") {
                Column {
                    GlasmioSectionTitle("Appearance")
                    GlasmioGroupedList {
                        GlasmioListRow(
                            title = "Theme",
                            systemName = "moon",
                            showTopSeparator = false,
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
                            title = "Surface Material",
                            systemName = "square.stack.3d.up",
                            trailing = {
                                GlasmioPopUpButton(
                                    selected = uiPrefs.surfaceStyle,
                                    items = ForkAlloySurfaceStyle.entries,
                                    onSelected = { onUpdatePrefs(uiPrefs.copy(surfaceStyle = it)) },
                                    label = { it.label },
                                )
                            },
                        )
                        GlasmioListRow(
                            title = "Materials Studio",
                            subtitle = uiPrefs.surfaceStyle.summary,
                            systemName = "sparkles",
                            onClick = onOpenMaterials,
                        )
                    }
                }
            }

            item(key = "section-liquid-glass") {
                Column {
                    GlasmioSectionTitle("Liquid Glass")
                    GlasmioGroupedList {
                        GlasmioSwitchPreference(
                            title = { Text("Adaptive Glass") },
                            description = "Automatically adapts glass contrast to bright or dark areas behind it.",
                            checked = uiPrefs.adaptiveGlass,
                            onCheckedChange = { onUpdatePrefs(uiPrefs.copy(adaptiveGlass = it)) },
                            showTopSeparator = false,
                        )
                        GlasmioSwitchPreference(
                            title = { Text("Separate Search Button") },
                            description = "Detaches the Search button into its own floating Liquid Glass orb.",
                            checked = uiPrefs.separateSearchItem,
                            onCheckedChange = { onUpdatePrefs(uiPrefs.copy(separateSearchItem = it)) },
                            showTopSeparator = true,
                        )
                        GlasmioSwitchPreference(
                            title = { Text("HDR Effects") },
                            description = "Enables extended dynamic range specular highlights on supported displays.",
                            checked = shaderSupported && uiPrefs.hdrEffects,
                            onCheckedChange = { onUpdatePrefs(uiPrefs.copy(hdrEffects = it)) },
                            isEnabled = shaderSupported && !uiPrefs.reduceTransparency,
                            showTopSeparator = true,
                        )
                        GlasmioSwitchPreference(
                            title = { Text("Reduce Transparency") },
                            description = "Replaces live glass blur and refraction with flat opaque surfaces.",
                            checked = uiPrefs.reduceTransparency,
                            onCheckedChange = { onUpdatePrefs(uiPrefs.copy(reduceTransparency = it)) },
                            showTopSeparator = true,
                        )
                    }
                }
            }

            item(key = "section-module") {
                Column {
                    GlasmioSectionTitle("Module")
                    GlasmioGroupedList {
                        GlasmioSwitchPreference(
                            title = { Text(context.getString(R.string.hide_icon_title)) },
                            description = context.getString(R.string.hide_icon_summary),
                            checked = isIconHidden,
                            onCheckedChange = onHideIconChange,
                            showTopSeparator = false,
                        )
                        GlasmioListRow(
                            title = "Check for Updates",
                            subtitle = buildStamp,
                            systemName = "arrow.down.circle",
                            onClick = onCheckUpdate,
                        )
                    }
                    GlasmioGroupedTableFooter(context.getString(R.string.force_stop_to_apply_summary))
                }
            }
        }
    }
}

@Composable
private fun AboutPage(
    layout: ForkAlloyPageLayout,
    service: XposedService?,
    versionLabel: String,
    buildStamp: String,
    surfaceStyle: ForkAlloySurfaceStyle,
    onOpenUrl: (String) -> Unit,
) {
    val context = LocalContext.current
    val groupedAlpha = when (surfaceStyle) {
        ForkAlloySurfaceStyle.Clean -> 1f
        ForkAlloySurfaceStyle.Regular -> 0.84f
        ForkAlloySurfaceStyle.Clear -> 0.72f
    }

    CompositionLocalProvider(LocalGroupedListBackgroundAlpha provides groupedAlpha) {
        ForkAlloyList(
            layout = layout,
            subtitle = versionLabel,
        ) {
            item(key = "about-hero") {
                val heroContent: @Composable () -> Unit = {
                    val colors = LocalGlassColors.current
                    GlassSurface(
                        modifier = Modifier
                            .padding(if (surfaceStyle.usesWallpaper) 0.dp else 16.dp)
                            .fillMaxWidth(),
                        material = if (surfaceStyle == ForkAlloySurfaceStyle.Clear) {
                            NavigationGlassMaterial.Clear
                        } else {
                            NavigationGlassMaterial.RegularMedium
                        },
                        shape = ContinuousRoundedRectangle(24.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("ForkAlloy", style = IosTypography.title2, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Version $versionLabel \u00b7 $buildStamp",
                                style = IosTypography.subheadline,
                                color = colors.secondaryContent,
                            )
                            Text(
                                text = if (service != null) "LSPosed Service Connected" else "LSPosed Service Not Connected",
                                style = IosTypography.caption1,
                                color = if (service != null) colors.accent else colors.tertiaryContent,
                            )
                        }
                    }
                }
                if (surfaceStyle.usesWallpaper) {
                    heroContent()
                } else {
                    GlasmioBackdropHost(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp)
                            .clip(ContinuousRoundedRectangle(28.dp)),
                        sampledContent = { ForkAlloyWallpaper(contentScale = ContentScale.Crop) },
                        overlayContent = {
                            Box(Modifier.align(Alignment.Center).fillMaxWidth()) { heroContent() }
                        },
                    )
                }
            }

            item(key = "about-links") {
                GlasmioGroupedList {
                    GlasmioListRow(
                        title = context.getString(R.string.faq_title),
                        subtitle = "github.com/HiwaYoshihiro/ForkAlloy",
                        systemName = "questionmark.circle",
                        showTopSeparator = false,
                        onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy#readme") },
                    )
                    GlasmioListRow(
                        title = "Morphe",
                        subtitle = "Upstream patches and extension code",
                        systemName = "sparkles",
                        onClick = { onOpenUrl("https://morphe.software") },
                    )
                    GlasmioListRow(
                        title = context.getString(R.string.open_source_license),
                        subtitle = "GPL-3.0 and third-party notices",
                        systemName = "book",
                        onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy#credits") },
                    )
                }
            }

            item(key = "credits-group") {
                Column {
                    GlasmioSectionTitle("Built On")
                    GlasmioGroupedList {
                        GlasmioListRow(
                            title = "Glasmio",
                            subtitle = "NEORUAA \u2014 iOS 27 Liquid Glass UI for Compose",
                            systemName = "sparkles",
                            showTopSeparator = false,
                            onClick = { onOpenUrl("https://github.com/NEORUAA/Glasmio") },
                        )
                        GlasmioListRow(
                            title = "NexAlloy / ChsBuffer",
                            subtitle = "Module architecture and original patch set",
                            systemName = "square.stack.3d.up",
                            onClick = { onOpenUrl("https://github.com/NexAlloy/NexAlloy") },
                        )
                        GlasmioListRow(
                            title = "gnadgnaoh",
                            subtitle = "SexAlloy and Zalo patches",
                            systemName = "folder",
                            onClick = { onOpenUrl("https://github.com/gnadgnaoh/SexAlloy") },
                        )
                        GlasmioListRow(
                            title = "ReVanced & Morphe",
                            subtitle = "Upstream patch concepts and extensions",
                            systemName = "slider.horizontal.3",
                            onClick = { onOpenUrl("https://github.com/ReVanced") },
                        )
                        GlasmioListRow(
                            title = "LSPosed / libxposed",
                            subtitle = "The Android hooking framework",
                            systemName = "lock",
                            onClick = { onOpenUrl("https://github.com/LSPosed/LSPosed") },
                        )
                    }
                    GlasmioGroupedTableFooter(context.getString(R.string.slogan_summary))
                }
            }
        }
    }
}

@Composable
private fun SearchLandingPage(
    layout: ForkAlloyPageLayout,
    installedVersions: Map<String, String?>,
    onOpenApp: (String) -> Unit,
) {
    val context = LocalContext.current
    ForkAlloyList(layout = layout) {
        item(key = "search-landing-apps") {
            GlasmioGroupedList {
                appPatchConfigurations.forEachIndexed { index, info ->
                    val icon = remember(info.packageName) { loadAppIcon(context, info.packageName) }
                    val count = remember(info.packageName) { visiblePatches(info).size }
                    GlasmioListRow(
                        title = info.appName,
                        subtitle = if (count == 1) "1 patch" else "$count patches",
                        detail = if (installedVersions[info.packageName] != null) "Installed" else null,
                        leading = { AppIconBadge(info.appName, icon, size = 30.dp) },
                        showTopSeparator = index > 0,
                        onClick = { onOpenApp(info.appName) },
                    )
                }
            }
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
    installedVersions: Map<String, String?>,
    onOpenApp: (appName: String, patchName: String?) -> Unit,
    onOpenMaterials: () -> Unit,
) {
    val context = LocalContext.current
    val term = query.trim()

    val appMatches = remember(term) {
        if (term.isEmpty()) appPatchConfigurations
        else appPatchConfigurations.filter {
            it.appName.contains(term, ignoreCase = true) || it.packageName.contains(term, ignoreCase = true)
        }
    }

    val patchMatches = remember(term) {
        if (term.length < 2) emptyList()
        else appPatchConfigurations.flatMap { app ->
            visiblePatches(app).mapNotNull { patch ->
                if (patch.name.contains(term, ignoreCase = true) ||
                    patch.description.contains(term, ignoreCase = true)
                ) {
                    PatchSearchMatch(app, patch.name, patch.description)
                } else null
            }
        }.take(40)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .glasmioHorizontalEdgeToEdge()
            .consumeWindowInsets(padding),
        contentPadding = glasmioHorizontalContentPadding(padding),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        if (term.isNotEmpty() && appMatches.isEmpty() && patchMatches.isEmpty()) {
            item(key = "no-results") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 56.dp, horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SfIcon(SfSymbol.Search, null, size = 32.dp, tint = LocalGlassColors.current.tertiaryContent)
                    Text("No Results", style = IosTypography.title2, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Try YouTube, Zalo, Ad, SponsorBlock, or Hide.",
                        style = IosTypography.subheadline,
                        color = LocalGlassColors.current.secondaryContent,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            if (term.isEmpty()) {
                item(key = "quick-materials") {
                    GlasmioGroupedList {
                        GlasmioListRow(
                            title = "Materials & Glass Studio",
                            subtitle = "Customize Regular, Clear, and Adaptive Glass",
                            systemName = "sparkles",
                            showTopSeparator = false,
                            onClick = onOpenMaterials,
                        )
                    }
                }
            }

            if (appMatches.isNotEmpty()) {
                item(key = "matched-apps") {
                    Column {
                        GlasmioSectionTitle("Apps")
                        GlasmioGroupedList {
                            appMatches.forEachIndexed { index, info ->
                                val icon = remember(info.packageName) { loadAppIcon(context, info.packageName) }
                                val count = remember(info.packageName) { visiblePatches(info).size }
                                GlasmioListRow(
                                    title = info.appName,
                                    subtitle = "${info.packageName} \u00b7 ${if (count == 1) "1 patch" else "$count patches"}",
                                    detail = if (installedVersions[info.packageName] != null) "Installed" else null,
                                    leading = { AppIconBadge(info.appName, icon, size = 30.dp) },
                                    showTopSeparator = index > 0,
                                    onClick = { onOpenApp(info.appName, null) },
                                )
                            }
                        }
                    }
                }
            }

            if (patchMatches.isNotEmpty()) {
                item(key = "matched-patches") {
                    Column {
                        GlasmioSectionTitle("Patches (${patchMatches.size})")
                        GlasmioGroupedList {
                            patchMatches.forEachIndexed { index, match ->
                                GlasmioListRow(
                                    title = match.patchName,
                                    subtitle = if (match.description.isNotBlank()) {
                                        "${match.app.appName} \u2014 ${match.description}"
                                    } else match.app.appName,
                                    systemName = "slider.horizontal.3",
                                    showTopSeparator = index > 0,
                                    onClick = { onOpenApp(match.app.appName, match.patchName) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
