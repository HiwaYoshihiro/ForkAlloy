package io.github.nexalloy.activity

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.BatteryManager
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.libxposed.service.XposedService
import io.github.nexalloy.AppPatchInfo
import io.github.nexalloy.BuildConfig
import io.github.nexalloy.DexSource
import io.github.nexalloy.Patch
import io.github.nexalloy.R
import io.github.nexalloy.appPatchConfigurations
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.icon.extended.All
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Clear
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.GridView
import top.yukonga.miuix.kmp.icon.extended.Help
import top.yukonga.miuix.kmp.icon.extended.Hide
import top.yukonga.miuix.kmp.icon.extended.Home
import top.yukonga.miuix.kmp.icon.extended.HorizontalSplit
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Layers
import top.yukonga.miuix.kmp.icon.extended.Link
import top.yukonga.miuix.kmp.icon.extended.ListView
import top.yukonga.miuix.kmp.icon.extended.Lock
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Phone
import top.yukonga.miuix.kmp.icon.extended.Photos
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Reset
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Sidebar
import top.yukonga.miuix.kmp.icon.extended.Sort
import top.yukonga.miuix.kmp.icon.extended.Theme
import top.yukonga.miuix.kmp.icon.extended.Translate
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.icon.extended.Update
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

internal data class ForkAlloyAccentPreset(val label: String, val argb: Long)

internal val ForkAlloyAccentPresets: List<ForkAlloyAccentPreset> = listOf(
    ForkAlloyAccentPreset("System Dynamic", 0L),
    ForkAlloyAccentPreset("Ocean Blue", 0xFF0A84FFL),
    ForkAlloyAccentPreset("Emerald", 0xFF28A745L),
    ForkAlloyAccentPreset("Violet", 0xFF7C4DFFL),
    ForkAlloyAccentPreset("Amber", 0xFFFF9500L),
    ForkAlloyAccentPreset("Rose", 0xFFFF375FL),
    ForkAlloyAccentPreset("Teal", 0xFF00A8B5L),
)

private val SceneRailWidth = 76.dp
private val PanoramaSheetShape = RoundedCornerShape(topStart = 26.dp, bottomStart = 26.dp)
private val SceneOnWallpaper = Color.White
private val SceneTextShadow = Shadow(color = Color.Black.copy(alpha = 0.45f), offset = Offset(0f, 1.5f), blurRadius = 6f)
private val Hour24Formatter = DateTimeFormatter.ofPattern("HH")
private val Hour12Formatter = DateTimeFormatter.ofPattern("h")
private val MinuteFormatter = DateTimeFormatter.ofPattern("mm")

private sealed interface MiuixSubRoute {
    data object Main : MiuixSubRoute
    data class AppDetail(val info: AppPatchInfo, val highlightPatch: String? = null) : MiuixSubRoute
    data object About : MiuixSubRoute
}

@Composable
internal fun ForkAlloyMiuixRoot(
    service: XposedService?,
    uiPrefs: ForkAlloyUiPreferences,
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
    val scope = rememberCoroutineScope()
    val serviceApiVersion = remember(service) { runCatching { service?.apiVersion }.getOrNull() }
    val totalPatches = remember { appPatchConfigurations.sumOf { visiblePatches(it).size } }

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

    var modifiedPackages by remember { mutableStateOf(emptySet<String>()) }
    var catalogSort by rememberSaveable(uiPrefs.installedFirst) {
        mutableStateOf(
            if (uiPrefs.installedFirst) ForkAlloyCatalogSort.InstalledFirst
            else ForkAlloyCatalogSort.Alphabetical,
        )
    }
    var appsFilterIndex by rememberSaveable { mutableIntStateOf(0) }
    var railExpanded by rememberSaveable { mutableStateOf(true) }
    var subRoute by remember { mutableStateOf<MiuixSubRoute>(MiuixSubRoute.Main) }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    val selectedTab = pagerState.currentPage
    val isPanoramaHome = uiPrefs.homeLayout == ForkAlloyHomeLayout.Panorama
    val showPanoramaRail = subRoute == MiuixSubRoute.Main && isPanoramaHome && selectedTab == 0

    val navigateToTab: (Int) -> Unit = { target ->
        subRoute = MiuixSubRoute.Main
        if (pagerState.currentPage != target) {
            scope.launch { pagerState.animateScrollToPage(target) }
        }
    }

    val toggleQuickDark: () -> Unit = {
        val nextTheme = if (isDark) ForkAlloyThemeMode.Light else ForkAlloyThemeMode.Dark
        onUpdatePrefs(uiPrefs.copy(themeMode = nextTheme))
    }

    BackHandler(enabled = true) {
        when {
            subRoute != MiuixSubRoute.Main -> subRoute = MiuixSubRoute.Main
            selectedTab != 0 -> scope.launch { pagerState.animateScrollToPage(0) }
            else -> onExitRoot()
        }
    }

    // Root Miuix Scaffold owns the overlay host so dropdowns, bottom sheets, and dialogs layer cleanly.
    Scaffold(
        containerColor = MiuixTheme.colorScheme.background,
    ) { _ ->
        AnimatedContent(
            targetState = subRoute,
            transitionSpec = {
                val enteringSub = targetState != MiuixSubRoute.Main
                if (enteringSub) {
                    (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(240)) { -it / 6 } + fadeOut(tween(180)))
                } else {
                    (slideInHorizontally(tween(240)) { -it / 5 } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(240)) { it / 3 } + fadeOut(tween(180)))
                }
            },
            label = "miuix_root_route",
        ) { currentRoute ->
            when (currentRoute) {
                is MiuixSubRoute.AppDetail -> {
                    MiuixPatchDetailScreen(
                        info = currentRoute.info,
                        highlightPatch = currentRoute.highlightPatch,
                        service = service,
                        isModifiedInSession = currentRoute.info.packageName in modifiedPackages,
                        onPackageModified = { pkg -> modifiedPackages = modifiedPackages + pkg },
                        onNavigateBack = { subRoute = MiuixSubRoute.Main },
                    )
                }

                MiuixSubRoute.About -> {
                    MiuixAboutScreen(
                        service = service,
                        totalPatches = totalPatches,
                        versionLabel = versionLabel,
                        buildStamp = buildStamp,
                        onOpenUrl = onOpenUrl,
                        onNavigateBack = { subRoute = MiuixSubRoute.Main },
                    )
                }

                MiuixSubRoute.Main -> {
                    val railProgressState = animateFloatAsState(
                        targetValue = if (showPanoramaRail && railExpanded) 1f else 0f,
                        animationSpec = tween(240),
                        label = "aster_rail_progress",
                    )
                    val showSceneBackdrop by remember {
                        derivedStateOf { railProgressState.value > 0.01f }
                    }
                    val showBottomBar = !showPanoramaRail || !railExpanded

                    Box(Modifier.fillMaxSize()) {
                        if (isPanoramaHome && showSceneBackdrop) {
                            MiuixSceneBackdrop(
                                isDark = isDark,
                                liteActive = liteActive,
                                railWidth = SceneRailWidth,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = railProgressState.value },
                            )
                        }

                        Scaffold(
                            containerColor = if (showPanoramaRail && showSceneBackdrop) {
                                Color.Transparent
                            } else {
                                MiuixTheme.colorScheme.background
                            },
                            bottomBar = {
                                if (showBottomBar) {
                                    MiuixBottomNavigationBar(
                                        selectedTab = selectedTab,
                                        installedCount = nonNullInstalled.size,
                                        onSelectTab = navigateToTab,
                                    )
                                }
                            },
                        ) { mainPadding ->
                            HorizontalPager(
                                state = pagerState,
                                beyondViewportPageCount = 1,
                                userScrollEnabled = true,
                                modifier = Modifier.fillMaxSize(),
                            ) { page ->
                                when (page) {
                                    0 -> {
                                        if (isPanoramaHome) {
                                            Box(
                                                Modifier
                                                    .fillMaxSize()
                                                    .layout { measurable, constraints ->
                                                        val railPx = (SceneRailWidth.toPx() * railProgressState.value)
                                                            .roundToInt()
                                                            .coerceAtLeast(0)
                                                        val contentMaxW = (constraints.maxWidth - railPx).coerceAtLeast(0)
                                                        val contentMinW = (constraints.minWidth - railPx).coerceIn(0, contentMaxW)
                                                        val placeable = measurable.measure(
                                                            constraints.copy(minWidth = contentMinW, maxWidth = contentMaxW),
                                                        )
                                                        layout(constraints.maxWidth, placeable.height) {
                                                            placeable.placeRelative(railPx, 0)
                                                        }
                                                    },
                                            ) {
                                                MiuixAsterHomePanel(
                                                    service = service,
                                                    serviceApiVersion = serviceApiVersion,
                                                    installedCount = nonNullInstalled.size,
                                                    totalPatches = totalPatches,
                                                    modifiedPackages = modifiedPackages,
                                                    versionLabel = versionLabel,
                                                    buildStamp = buildStamp,
                                                    uiPrefs = uiPrefs,
                                                    liteActive = liteActive,
                                                    isDark = isDark,
                                                    railExpanded = railExpanded,
                                                    showSheetCorners = showSceneBackdrop,
                                                    extraBottomPadding = if (showBottomBar) mainPadding.calculateBottomPadding() else 0.dp,
                                                    onToggleRail = { railExpanded = !railExpanded },
                                                    onToggleDark = toggleQuickDark,
                                                    onOpenInstalledApps = {
                                                        appsFilterIndex = if (nonNullInstalled.isNotEmpty()) 1 else 0
                                                        navigateToTab(1)
                                                    },
                                                    onOpenAllApps = {
                                                        appsFilterIndex = 0
                                                        navigateToTab(1)
                                                    },
                                                    onOpenSettings = { navigateToTab(2) },
                                                    onOpenAbout = { subRoute = MiuixSubRoute.About },
                                                    onRefreshInstalled = refreshInstalled,
                                                    onCheckUpdate = onCheckUpdate,
                                                    onOpenUrl = onOpenUrl,
                                                    onSwitchToClassic = {
                                                        onUpdatePrefs(uiPrefs.copy(homeLayout = ForkAlloyHomeLayout.Classic))
                                                    },
                                                )
                                            }
                                        } else {
                                            MiuixClassicHomeTab(
                                                service = service,
                                                serviceApiVersion = serviceApiVersion,
                                                installedCount = nonNullInstalled.size,
                                                totalPatches = totalPatches,
                                                modifiedPackages = modifiedPackages,
                                                versionLabel = versionLabel,
                                                buildStamp = buildStamp,
                                                uiPrefs = uiPrefs,
                                                liteActive = liteActive,
                                                isDark = isDark,
                                                bottomPadding = mainPadding.calculateBottomPadding(),
                                                onToggleDark = toggleQuickDark,
                                                onRefreshInstalled = refreshInstalled,
                                                onOpenInstalledApps = {
                                                    appsFilterIndex = if (nonNullInstalled.isNotEmpty()) 1 else 0
                                                    navigateToTab(1)
                                                },
                                                onOpenAllApps = {
                                                    appsFilterIndex = 0
                                                    navigateToTab(1)
                                                },
                                                onOpenAbout = { subRoute = MiuixSubRoute.About },
                                                onOpenUrl = onOpenUrl,
                                            )
                                        }
                                    }

                                    1 -> MiuixAppsTab(
                                        nonNullInstalled = nonNullInstalled,
                                        modifiedPackages = modifiedPackages,
                                        gridLayout = uiPrefs.gridLayout,
                                        sortMode = catalogSort,
                                        filterIndex = appsFilterIndex,
                                        bottomPadding = mainPadding.calculateBottomPadding(),
                                        onFilterIndexChange = { appsFilterIndex = it },
                                        onSortModeChange = { nextSort ->
                                            catalogSort = nextSort
                                            val nextPref = nextSort == ForkAlloyCatalogSort.InstalledFirst
                                            if (nextPref != uiPrefs.installedFirst) {
                                                onUpdatePrefs(uiPrefs.copy(installedFirst = nextPref))
                                            }
                                        },
                                        onToggleLayout = {
                                            onUpdatePrefs(uiPrefs.copy(gridLayout = !uiPrefs.gridLayout))
                                        },
                                        onRefreshInstalled = refreshInstalled,
                                        onClearModified = { modifiedPackages = emptySet() },
                                        onOpenApp = { info, patchName ->
                                            subRoute = MiuixSubRoute.AppDetail(info, patchName)
                                        },
                                    )

                                    else -> MiuixSettingsTab(
                                        service = service,
                                        serviceApiVersion = serviceApiVersion,
                                        uiPrefs = uiPrefs,
                                        liteActive = liteActive,
                                        deviceLowEnd = deviceLowEnd,
                                        powerSaveMode = powerSaveMode,
                                        installedCount = nonNullInstalled.size,
                                        buildStamp = buildStamp,
                                        isIconHidden = isIconHidden,
                                        bottomPadding = mainPadding.calculateBottomPadding(),
                                        onUpdatePrefs = onUpdatePrefs,
                                        onHideIconChange = onHideIconChange,
                                        onCheckUpdate = onCheckUpdate,
                                        onRefreshInstalled = refreshInstalled,
                                        onOpenAbout = { subRoute = MiuixSubRoute.About },
                                    )
                                }
                            }
                        }

                        if (isPanoramaHome && showSceneBackdrop) {
                            MiuixAsterSceneRail(
                                selectedTab = selectedTab,
                                installedCount = nonNullInstalled.size,
                                isDark = isDark,
                                onSelectTab = navigateToTab,
                                onToggleDark = toggleQuickDark,
                                onOpenAbout = { subRoute = MiuixSubRoute.About },
                                modifier = Modifier
                                    .width(SceneRailWidth)
                                    .fillMaxHeight()
                                    .graphicsLayer {
                                        val progress = railProgressState.value
                                        alpha = progress
                                        translationX = -(1f - progress) * 28.dp.toPx()
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiuixBottomNavigationBar(
    selectedTab: Int,
    installedCount: Int,
    onSelectTab: (Int) -> Unit,
) {
    NavigationBar(
        color = MiuixTheme.colorScheme.surface,
    ) {
        NavigationBarItem(
            modifier = Modifier.weight(1f),
            icon = MiuixIcons.Home,
            label = "Home",
            selected = selectedTab == 0,
            onClick = { onSelectTab(0) },
        )
        NavigationBarItem(
            modifier = Modifier.weight(1f),
            icon = MiuixIcons.GridView,
            label = "Apps",
            selected = selectedTab == 1,
            onClick = { onSelectTab(1) },
            badge = if (installedCount > 0) {
                {
                    Badge(
                        containerColor = MiuixTheme.colorScheme.primary,
                        contentColor = MiuixTheme.colorScheme.onPrimary,
                    ) {
                        Text(installedCount.toString())
                    }
                }
            } else null,
        )
        NavigationBarItem(
            modifier = Modifier.weight(1f),
            icon = MiuixIcons.Settings,
            label = "Settings",
            selected = selectedTab == 2,
            onClick = { onSelectTab(2) },
        )
    }
}

@Composable
private fun MiuixSceneBackdrop(
    isDark: Boolean,
    liteActive: Boolean,
    railWidth: Dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier.clipToBounds()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MiuixTheme.colorScheme.primaryContainer,
                            MiuixTheme.colorScheme.secondaryContainer,
                            MiuixTheme.colorScheme.background,
                        ),
                    ),
                ),
        )
        if (!liteActive) {
            ForkAlloyWallpaper(
                isDark = isDark,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(28.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle),
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (isDark) 0.24f else 0.06f)))
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = if (isDark) {
                                listOf(Color(0xFF1A2233), Color(0xFF101520), Color(0xFF0A0D14))
                            } else {
                                listOf(Color(0xFFE7EDF6), Color(0xFFD5DFEE), Color(0xFFC3D0E4))
                            },
                        ),
                    ),
            )
        }
        Box(
            Modifier
                .fillMaxHeight()
                .width(railWidth + 20.dp)
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0f to Color.Black.copy(alpha = if (isDark) 0.44f else 0.38f),
                            0.74f to Color.Black.copy(alpha = if (isDark) 0.30f else 0.24f),
                            1f to Color.Transparent,
                        ),
                    ),
                ),
        )
    }
}

@Composable
private fun MiuixAsterSceneRail(
    selectedTab: Int,
    installedCount: Int,
    isDark: Boolean,
    onSelectTab: (Int) -> Unit,
    onToggleDark: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val compact = maxHeight < 560.dp
        val showLabels = maxHeight >= 340.dp
        val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val contentMinHeight = (maxHeight - topInset - bottomInset).coerceAtLeast(0.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = topInset, bottom = bottomInset),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = contentMinHeight),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(if (compact) 10.dp else 26.dp))
                    if (!compact) {
                        MiuixSceneClock()
                        Spacer(Modifier.height(20.dp))
                        MiuixSceneBattery()
                    }
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = 12.dp, bottom = if (compact) 12.dp else 20.dp),
                ) {
                    MiuixRailNavItem(
                        selected = selectedTab == 0,
                        icon = MiuixIcons.Home,
                        label = "Home",
                        showLabel = showLabels,
                        compact = compact,
                        onClick = { onSelectTab(0) },
                    )
                    MiuixRailNavItem(
                        selected = selectedTab == 1,
                        icon = MiuixIcons.GridView,
                        label = if (installedCount > 0) "Apps ($installedCount)" else "Apps",
                        showLabel = showLabels,
                        compact = compact,
                        onClick = { onSelectTab(1) },
                    )
                    MiuixRailNavItem(
                        selected = selectedTab == 2,
                        icon = MiuixIcons.Settings,
                        label = "Settings",
                        showLabel = showLabels,
                        compact = compact,
                        onClick = { onSelectTab(2) },
                    )
                    Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
                    MiuixRailNavItem(
                        selected = false,
                        icon = MiuixIcons.Theme,
                        label = if (isDark) "Light" else "Dark",
                        showLabel = showLabels,
                        compact = compact,
                        onClick = onToggleDark,
                    )
                    MiuixRailNavItem(
                        selected = false,
                        icon = MiuixIcons.Info,
                        label = "About",
                        showLabel = showLabels,
                        compact = compact,
                        onClick = onOpenAbout,
                    )
                }
            }
        }
    }
}

@Composable
private fun MiuixRailNavItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    showLabel: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
) {
    val alpha = if (selected) 1f else 0.76f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (compact) 6.dp else 8.dp, vertical = if (compact) 2.dp else 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = if (compact) 4.dp else 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 32.dp else 38.dp)
                .clip(CircleShape)
                .background(if (selected) SceneOnWallpaper.copy(alpha = 0.22f) else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = if (showLabel) null else label,
                modifier = Modifier.size(if (compact) 20.dp else 22.dp),
                tint = SceneOnWallpaper.copy(alpha = alpha),
            )
        }
        if (showLabel) {
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = MiuixTheme.textStyles.main.fontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = SceneOnWallpaper.copy(alpha = alpha * 0.9f),
                    shadow = SceneTextShadow,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun MiuixSceneClock() {
    val context = LocalContext.current
    val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }
    val now by produceState(initialValue = LocalTime.now()) {
        while (true) {
            val current = LocalTime.now()
            value = current
            val msToNextMinute = ((60 - current.second) * 1000L - current.nano / 1_000_000L)
                .coerceIn(500L, 60_500L)
            delay(msToNextMinute)
        }
    }
    val hourText = remember(now.hour, is24Hour) {
        now.format(if (is24Hour) Hour24Formatter else Hour12Formatter)
    }
    val minuteText = remember(now.minute) { now.format(MinuteFormatter) }

    val clockFont = MiuixTheme.textStyles.main.fontFamily
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = hourText,
            style = TextStyle(
                fontFamily = clockFont,
                fontSize = 30.sp,
                fontWeight = FontWeight.Light,
                color = SceneOnWallpaper.copy(alpha = 0.96f),
                shadow = SceneTextShadow,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
        )
        Box(
            Modifier
                .padding(vertical = 6.dp)
                .width(16.dp)
                .height(1.dp)
                .background(SceneOnWallpaper.copy(alpha = 0.42f)),
        )
        Text(
            text = minuteText,
            style = TextStyle(
                fontFamily = clockFont,
                fontSize = 30.sp,
                fontWeight = FontWeight.Light,
                color = SceneOnWallpaper.copy(alpha = 0.96f),
                shadow = SceneTextShadow,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun MiuixSceneBattery() {
    val context = LocalContext.current
    val levelState = rememberBatteryPercentage(context)
    val level = levelState.value
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            Modifier
                .size(width = 26.dp, height = 13.dp)
                .drawWithCache {
                    val strokePx = 1.4.dp.toPx()
                    val capWidth = 2.dp.toPx()
                    val capGap = 1.5.dp.toPx()
                    val bodyWidth = size.width - capWidth - capGap
                    val bodyTopLeft = Offset(strokePx / 2f, strokePx / 2f)
                    val bodySize = Size(bodyWidth - strokePx, size.height - strokePx)
                    val bodyCorner = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    val bodyStroke = Stroke(width = strokePx)
                    val innerPad = 2.6.dp.toPx()
                    val maxFillWidth = (bodyWidth - innerPad * 2f).coerceAtLeast(0f)
                    val fillHeight = (size.height - innerPad * 2f).coerceAtLeast(0f)
                    val fillTopLeft = Offset(innerPad, innerPad)
                    val fillCorner = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                    val capHeight = size.height * 0.42f
                    val capTopLeft = Offset(bodyWidth + capGap, (size.height - capHeight) / 2f)
                    val capSize = Size(capWidth, capHeight)
                    val capCorner = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                    val outlineColor = SceneOnWallpaper.copy(alpha = 0.85f)
                    val capColor = SceneOnWallpaper.copy(alpha = 0.72f)
                    val normalFillColor = SceneOnWallpaper.copy(alpha = 0.92f)
                    val lowFillColor = Color(0xFFFF6B6B)

                    onDrawBehind {
                        val currentLevel = levelState.value
                        drawRoundRect(
                            color = outlineColor,
                            topLeft = bodyTopLeft,
                            size = bodySize,
                            cornerRadius = bodyCorner,
                            style = bodyStroke,
                        )
                        val fillFraction = currentLevel.coerceIn(0, 100) / 100f
                        if (fillFraction > 0f) {
                            drawRoundRect(
                                color = if (currentLevel <= 15) lowFillColor else normalFillColor,
                                topLeft = fillTopLeft,
                                size = Size(maxFillWidth * fillFraction, fillHeight),
                                cornerRadius = fillCorner,
                            )
                        }
                        drawRoundRect(
                            color = capColor,
                            topLeft = capTopLeft,
                            size = capSize,
                            cornerRadius = capCorner,
                        )
                    }
                },
        )
        Text(
            text = "$level%",
            style = TextStyle(
                fontFamily = MiuixTheme.textStyles.main.fontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = SceneOnWallpaper.copy(alpha = 0.88f),
                shadow = SceneTextShadow,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun rememberBatteryPercentage(context: Context): State<Int> {
    val appCtx = remember(context) { context.applicationContext ?: context }
    return produceState(initialValue = readBatteryPercent(appCtx), appCtx) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent != null) {
                    val lvl = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                    if (lvl >= 0 && scale > 0) value = (lvl * 100 / scale).coerceIn(0, 100)
                }
            }
        }
        runCatching { appCtx.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
        awaitDispose { runCatching { appCtx.unregisterReceiver(receiver) } }
    }
}

private fun readBatteryPercent(context: Context): Int = runCatching {
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 } ?: 100
}.getOrDefault(100)

internal fun timeGreetingForHour(hour: Int): String = when (hour) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    in 18..22 -> "Good evening"
    else -> "Good night"
}

private fun deviceDisplayName(): String {
    val brand = Build.BRAND.orEmpty().trim()
    val model = Build.MODEL.orEmpty().trim()
    return when {
        model.isEmpty() -> brand.ifEmpty { "Android" }
        brand.isEmpty() || model.startsWith(brand, ignoreCase = true) -> model
        else -> "${brand.replaceFirstChar { it.uppercase(Locale.ROOT) }} $model"
    }
}

@Composable
private fun MiuixAsterHomePanel(
    service: XposedService?,
    serviceApiVersion: Int?,
    installedCount: Int,
    totalPatches: Int,
    modifiedPackages: Set<String>,
    versionLabel: String,
    buildStamp: String,
    uiPrefs: ForkAlloyUiPreferences,
    liteActive: Boolean,
    isDark: Boolean,
    railExpanded: Boolean,
    showSheetCorners: Boolean,
    extraBottomPadding: Dp = 0.dp,
    onToggleRail: () -> Unit,
    onToggleDark: () -> Unit,
    onOpenInstalledApps: () -> Unit,
    onOpenAllApps: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onRefreshInstalled: () -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onSwitchToClassic: () -> Unit,
) {
    val context = LocalContext.current
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = maxOf(
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
        extraBottomPadding,
    )
    var showQuickActions by remember { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val across = maxWidth > maxHeight
        val availableHeight = (maxHeight - topInset - bottomInset).coerceAtLeast(0.dp)
        val heroHeight = (availableHeight * if (availableHeight < 480.dp) 0.46f else 0.54f).coerceIn(270.dp, 420.dp)
        val scrollState = rememberScrollState()
        val sheetShape = if (showSheetCorners) PanoramaSheetShape else RectangleShape

        Box(
            Modifier
                .fillMaxSize()
                .padding(top = topInset)
                .clip(sheetShape)
                .background(MiuixTheme.colorScheme.background),
        ) {
            if (across) {
                Row(Modifier.fillMaxSize()) {
                    MiuixAsterHeroCard(
                        service = service,
                        serviceApiVersion = serviceApiVersion,
                        liteActive = liteActive,
                        isDark = isDark,
                        railExpanded = railExpanded,
                        scrollState = scrollState,
                        scrollsWithPage = false,
                        shape = RoundedCornerShape(24.dp),
                        onToggleRail = onToggleRail,
                        onOpenTools = { showQuickActions = true },
                        modifier = Modifier
                            .weight(0.46f)
                            .fillMaxHeight()
                            .padding(start = 14.dp, end = 7.dp, top = 12.dp, bottom = bottomInset + 12.dp),
                    )
                    Column(
                        Modifier
                            .weight(0.54f)
                            .fillMaxHeight()
                            .overScrollVertical()
                            .verticalScroll(scrollState)
                            .padding(start = 7.dp, end = 14.dp, top = 16.dp, bottom = bottomInset + 24.dp),
                    ) {
                        MiuixAsterGreeting()
                        MiuixAsterInfoColumn(
                            context = context,
                            service = service,
                            installedCount = installedCount,
                            totalPatches = totalPatches,
                            modifiedPackages = modifiedPackages,
                            versionLabel = versionLabel,
                            buildStamp = buildStamp,
                            uiPrefs = uiPrefs,
                            liteActive = liteActive,
                            onOpenInstalledApps = onOpenInstalledApps,
                            onOpenAllApps = onOpenAllApps,
                            onOpenAbout = onOpenAbout,
                            onOpenUrl = onOpenUrl,
                        )
                    }
                }
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .overScrollVertical()
                        .verticalScroll(scrollState),
                ) {
                    Spacer(Modifier.height(12.dp))
                    MiuixAsterHeroCard(
                        service = service,
                        serviceApiVersion = serviceApiVersion,
                        liteActive = liteActive,
                        isDark = isDark,
                        railExpanded = railExpanded,
                        scrollState = scrollState,
                        scrollsWithPage = true,
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        onToggleRail = onToggleRail,
                        onOpenTools = { showQuickActions = true },
                        modifier = Modifier
                            .padding(horizontal = 14.dp)
                            .fillMaxWidth()
                            .height(heroHeight),
                    )
                    MiuixAsterGreeting(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 16.dp),
                    )
                    MiuixAsterInfoColumn(
                        context = context,
                        service = service,
                        installedCount = installedCount,
                        totalPatches = totalPatches,
                        modifiedPackages = modifiedPackages,
                        versionLabel = versionLabel,
                        buildStamp = buildStamp,
                        uiPrefs = uiPrefs,
                        liteActive = liteActive,
                        onOpenInstalledApps = onOpenInstalledApps,
                        onOpenAllApps = onOpenAllApps,
                        onOpenAbout = onOpenAbout,
                        onOpenUrl = onOpenUrl,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .padding(top = 14.dp, bottom = bottomInset + 24.dp),
                    )
                }
            }
        }
    }

    OverlayBottomSheet(
        show = showQuickActions,
        title = "Quick Actions",
        onDismissRequest = { showQuickActions = false },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Card(Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = "Refresh Installed Apps",
                    summary = "Re-scan packages detected on this device",
                    startAction = { MiuixPrefIcon(MiuixIcons.Refresh) },
                    onClick = { showQuickActions = false; onRefreshInstalled() },
                )
                ArrowPreference(
                    title = "Check for Updates",
                    summary = "Current build v${BuildConfig.VERSION_NAME}",
                    startAction = { MiuixPrefIcon(MiuixIcons.Update) },
                    onClick = { showQuickActions = false; onCheckUpdate() },
                )
                ArrowPreference(
                    title = if (isDark) "Switch to Light Theme" else "Switch to Dark Theme",
                    startAction = { MiuixPrefIcon(MiuixIcons.Theme) },
                    onClick = { showQuickActions = false; onToggleDark() },
                )
                ArrowPreference(
                    title = "Switch to KernelSU Classic Home",
                    summary = "Use classic status dashboard & bottom bar",
                    startAction = { MiuixPrefIcon(MiuixIcons.HorizontalSplit) },
                    onClick = { showQuickActions = false; onSwitchToClassic() },
                )
                ArrowPreference(
                    title = "Settings",
                    startAction = { MiuixPrefIcon(MiuixIcons.Settings) },
                    onClick = { showQuickActions = false; onOpenSettings() },
                )
                ArrowPreference(
                    title = "About ForkAlloy",
                    startAction = { MiuixPrefIcon(MiuixIcons.Info) },
                    onClick = { showQuickActions = false; onOpenAbout() },
                )
            }
        }
    }
}

@Composable
private fun MiuixAsterHeroCard(
    service: XposedService?,
    serviceApiVersion: Int?,
    liteActive: Boolean,
    isDark: Boolean,
    railExpanded: Boolean,
    scrollState: ScrollState,
    scrollsWithPage: Boolean,
    shape: Shape,
    onToggleRail: () -> Unit,
    onOpenTools: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor = MiuixTheme.colorScheme.background
    val active = service != null
    val statusColor = if (active) MiuixTheme.colorScheme.primary else Color(0xFFE68A00)

    Box(
        modifier
            .pointerInput(railExpanded) {
                detectTapGestures(onDoubleTap = { onToggleRail() })
            }
            .clip(shape),
    ) {
        if (!liteActive) {
            ForkAlloyWallpaper(
                isDark = isDark,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(1.28f)
                    .graphicsLayer {
                        if (scrollsWithPage) {
                            translationY = (scrollState.value * 0.30f).coerceAtMost(size.height * 0.24f)
                        }
                    },
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MiuixTheme.colorScheme.primaryContainer,
                                MiuixTheme.colorScheme.secondaryContainer,
                                bgColor,
                            ),
                        ),
                    ),
            )
        }

        // Smooth bottom dissolve into panel background so status & metrics read crisply on any wallpaper.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.40f to Color.Transparent,
                        0.74f to bgColor.copy(alpha = 0.88f),
                        0.88f to bgColor,
                        1f to bgColor,
                    ),
                ),
        )

        // Top-right rail collapse/expand pill button (Aster signature affordance).
        IconButton(
            onClick = onToggleRail,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.24f)),
        ) {
            Icon(
                imageVector = MiuixIcons.Sidebar,
                contentDescription = if (railExpanded) "Collapse rail" else "Expand rail",
                modifier = Modifier.size(20.dp),
                tint = Color.White,
            )
        }

        // Status header + 2-column version strip anchored cleanly at the hero foot.
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(statusColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (active) MiuixIcons.Ok else MiuixIcons.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = statusColor,
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (active) "ForkAlloy Active" else "Preview Mode",
                        style = MiuixTheme.textStyles.title4,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (active) "LSPosed remote hooks connected" else "Enable ForkAlloy in LSPosed Manager",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onOpenTools, modifier = Modifier.size(42.dp)) {
                    Icon(
                        imageVector = MiuixIcons.More,
                        contentDescription = "Quick Actions",
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiuixSceneStatusColumn(
                    title = "Module",
                    value = "v${BuildConfig.VERSION_NAME}",
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .padding(horizontal = 14.dp)
                        .width(1.dp)
                        .height(28.dp)
                        .background(MiuixTheme.colorScheme.dividerLine),
                )
                MiuixSceneStatusColumn(
                    title = "LSPosed",
                    value = when {
                        serviceApiVersion != null -> "API v$serviceApiVersion"
                        active -> "Connected"
                        else -> "Inactive"
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun MiuixSceneStatusColumn(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            text = title,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MiuixTheme.textStyles.body1,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MiuixAsterGreeting(modifier: Modifier = Modifier) {
    val greeting = remember { timeGreetingForHour(LocalTime.now().hour) }
    val device = remember { deviceDisplayName() }
    Column(modifier) {
        Text(
            text = "$greeting · $device",
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "ForkAlloy Patch Manager",
            style = MiuixTheme.textStyles.title3,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun MiuixAsterInfoColumn(
    context: Context,
    service: XposedService?,
    installedCount: Int,
    totalPatches: Int,
    modifiedPackages: Set<String>,
    versionLabel: String,
    buildStamp: String,
    uiPrefs: ForkAlloyUiPreferences,
    liteActive: Boolean,
    onOpenInstalledApps: () -> Unit,
    onOpenAllApps: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (modifiedPackages.isNotEmpty()) {
            val firstPkg = modifiedPackages.first()
            Button(
                onClick = { openAndroidAppInfo(context, firstPkg) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(
                    text = if (modifiedPackages.size == 1) "Force Stop Modified App" else "Force Stop ${modifiedPackages.size} Modified Apps",
                    color = MiuixTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Medium,
                )
            }
        } else {
            Button(
                onClick = onOpenInstalledApps,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(
                    text = if (installedCount > 0) "Manage Installed Apps ($installedCount)" else "Browse Supported Apps",
                    color = MiuixTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MiuixStatCountCard(
                label = "Installed Apps",
                count = installedCount,
                subtitle = "of ${appPatchConfigurations.size} supported",
                onClick = onOpenInstalledApps,
                modifier = Modifier.weight(1f),
            )
            MiuixStatCountCard(
                label = "Total Patches",
                count = totalPatches,
                subtitle = "runtime hooks",
                onClick = onOpenAllApps,
                modifier = Modifier.weight(1f),
            )
        }

        MiuixDeviceInfoCard(
            versionLabel = versionLabel,
            buildStamp = buildStamp,
            uiPrefs = uiPrefs,
            liteActive = liteActive,
            serviceActive = service != null,
        )

        Card(Modifier.fillMaxWidth()) {
            ArrowPreference(
                title = "Documentation & FAQ",
                summary = "github.com/HiwaYoshihiro/ForkAlloy",
                startAction = { MiuixPrefIcon(MiuixIcons.Help) },
                onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy#readme") },
            )
            ArrowPreference(
                title = "About & Credits",
                summary = "ForkAlloy · Morphe · Miuix · Aster",
                startAction = { MiuixPrefIcon(MiuixIcons.Info) },
                onClick = onOpenAbout,
            )
        }
    }
}

@Composable
private fun MiuixStatCountCard(
    label: String,
    count: Int,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        pressFeedbackType = PressFeedbackType.Sink,
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = count.toString(),
                style = MiuixTheme.textStyles.title1,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MiuixDeviceInfoCard(
    versionLabel: String,
    buildStamp: String,
    uiPrefs: ForkAlloyUiPreferences,
    liteActive: Boolean,
    serviceActive: Boolean,
) {
    val device = remember { deviceDisplayName() }
    val androidLabel = remember {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · $abi"
    }
    val renderSummary = remember(uiPrefs.homeLayout, uiPrefs.fontStyle, liteActive) {
        val mode = if (liteActive) "Lite" else "Standard"
        "Miuix (${uiPrefs.homeLayout.label}) · ${uiPrefs.fontStyle.label} · $mode"
    }

    Card(Modifier.fillMaxWidth()) {
        BasicComponent(
            title = "Module Version",
            summary = "v$versionLabel · $buildStamp",
            startAction = { MiuixPrefIcon(MiuixIcons.Layers) },
        )
        BasicComponent(
            title = "Device Model",
            summary = device,
            startAction = { MiuixPrefIcon(MiuixIcons.Phone) },
        )
        BasicComponent(
            title = "System Environment",
            summary = androidLabel,
            startAction = { MiuixPrefIcon(MiuixIcons.All) },
        )
        BasicComponent(
            title = "Interface Engine",
            summary = if (serviceActive) "$renderSummary · LSPosed OK" else renderSummary,
            startAction = { MiuixPrefIcon(MiuixIcons.Tune) },
        )
    }
}

/**
 * KernelSU-style Classic Home Dashboard: green/amber Working status hero card with subtle watermark
 * icon, 2-column stat cards, system info card, and quick links.
 */
@Composable
private fun MiuixClassicHomeTab(
    service: XposedService?,
    serviceApiVersion: Int?,
    installedCount: Int,
    totalPatches: Int,
    modifiedPackages: Set<String>,
    versionLabel: String,
    buildStamp: String,
    uiPrefs: ForkAlloyUiPreferences,
    liteActive: Boolean,
    isDark: Boolean,
    bottomPadding: Dp,
    onToggleDark: () -> Unit,
    onRefreshInstalled: () -> Unit,
    onOpenInstalledApps: () -> Unit,
    onOpenAllApps: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val context = LocalContext.current
    val scrollBehavior = MiuixScrollBehavior()
    val active = service != null
    val statusContainer = when {
        active && isDark -> Color(0xFF1C3524)
        active -> Color(0xFFE3F4E8)
        isDark -> Color(0xFF3A2D18)
        else -> Color(0xFFFFF2DB)
    }
    val statusAccent = when {
        active && isDark -> Color(0xFF4ADE80)
        active -> Color(0xFF1E8E3E)
        isDark -> Color(0xFFFFB74D)
        else -> Color(0xFFD97706)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = "ForkAlloy",
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = onRefreshInstalled) {
                        Icon(MiuixIcons.Refresh, contentDescription = "Refresh", tint = MiuixTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = onToggleDark) {
                        Icon(MiuixIcons.Theme, contentDescription = "Toggle theme", tint = MiuixTheme.colorScheme.onSurface)
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .padding(horizontal = 12.dp),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 12.dp,
                bottom = bottomPadding + 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "ksu-status-hero", contentType = "status-hero") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.defaultColors(color = statusContainer),
                    pressFeedbackType = PressFeedbackType.Sink,
                    onClick = onOpenInstalledApps,
                ) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp)) {
                        Icon(
                            imageVector = if (active) MiuixIcons.Ok else MiuixIcons.Lock,
                            contentDescription = null,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(76.dp)
                                .alpha(0.24f),
                            tint = statusAccent,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (active) "Working" else "Preview Mode",
                                style = MiuixTheme.textStyles.title2,
                                fontWeight = FontWeight.Bold,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (serviceApiVersion != null) {
                                    "LSPosed API v$serviceApiVersion · v${BuildConfig.VERSION_NAME}"
                                } else if (active) {
                                    "LSPosed Active · v${BuildConfig.VERSION_NAME}"
                                } else {
                                    "Activate ForkAlloy in LSPosed Manager"
                                },
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (liteActive) "LSPosed · Lite Mode" else "LSPosed Module",
                                style = MiuixTheme.textStyles.footnote1,
                                fontWeight = FontWeight.Medium,
                                color = statusAccent,
                            )
                        }
                    }
                }
            }

            if (modifiedPackages.isNotEmpty()) {
                item(key = "ksu-modified-banner", contentType = "banner") {
                    val firstPkg = modifiedPackages.first()
                    MiuixPendingRestartCard(
                        title = if (modifiedPackages.size == 1) "Restart modified app" else "${modifiedPackages.size} apps modified",
                        subtitle = "Force stop target app(s) so updated patches take effect.",
                        actionLabel = "App Info",
                        onAction = { openAndroidAppInfo(context, firstPkg) },
                    )
                }
            }

            item(key = "ksu-stats", contentType = "stats-row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MiuixStatCountCard(
                        label = "Installed Apps",
                        count = installedCount,
                        subtitle = "of ${appPatchConfigurations.size} supported",
                        onClick = onOpenInstalledApps,
                        modifier = Modifier.weight(1f),
                    )
                    MiuixStatCountCard(
                        label = "Total Patches",
                        count = totalPatches,
                        subtitle = "runtime hooks",
                        onClick = onOpenAllApps,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            item(key = "ksu-device-info", contentType = "device-info") {
                MiuixDeviceInfoCard(
                    versionLabel = versionLabel,
                    buildStamp = buildStamp,
                    uiPrefs = uiPrefs,
                    liteActive = liteActive,
                    serviceActive = active,
                )
            }

            item(key = "ksu-links", contentType = "links-card") {
                Card(Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = "Documentation & FAQ",
                        summary = "github.com/HiwaYoshihiro/ForkAlloy",
                        startAction = { MiuixPrefIcon(MiuixIcons.Help) },
                        onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy#readme") },
                    )
                    ArrowPreference(
                        title = "About ForkAlloy",
                        summary = "Credits, Morphe patches & open-source licenses",
                        startAction = { MiuixPrefIcon(MiuixIcons.Info) },
                        onClick = onOpenAbout,
                    )
                }
            }
        }
    }
}

@Composable
private fun MiuixAppsTab(
    nonNullInstalled: Map<String, String>,
    modifiedPackages: Set<String>,
    gridLayout: Boolean,
    sortMode: ForkAlloyCatalogSort,
    filterIndex: Int,
    bottomPadding: Dp,
    onFilterIndexChange: (Int) -> Unit,
    onSortModeChange: (ForkAlloyCatalogSort) -> Unit,
    onToggleLayout: () -> Unit,
    onRefreshInstalled: () -> Unit,
    onClearModified: () -> Unit,
    onOpenApp: (AppPatchInfo, String?) -> Unit,
) {
    val context = LocalContext.current
    val scrollBehavior = MiuixScrollBehavior()
    val searchState = rememberTextFieldState()
    val query = searchState.text.toString().trim()
    var showSortSheet by remember { mutableStateOf(false) }

    val selectedFilter = ForkAlloyCatalogFilter.entries[filterIndex.coerceIn(0, ForkAlloyCatalogFilter.entries.lastIndex)]
    val displayedApps = remember(nonNullInstalled, sortMode, selectedFilter, query) {
        val base = sortAndFilterApps(
            apps = appPatchConfigurations,
            installedVersions = nonNullInstalled,
            sort = sortMode,
            filter = selectedFilter,
        )
        if (query.isEmpty()) base
        else base.filter {
            it.appName.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
    }
    val patchMatches = remember(query) {
        if (query.length < 2) emptyList()
        else buildList {
            for (app in appPatchConfigurations) {
                for (patch in visiblePatches(app)) {
                    if (patch.name.contains(query, ignoreCase = true) ||
                        patch.description.contains(query, ignoreCase = true)
                    ) {
                        add(app to patch)
                        if (size >= 30) return@buildList
                    }
                }
            }
        }
    }
    val gridRows = remember(displayedApps) { displayedApps.chunked(2) }
    val filterCounts = remember(nonNullInstalled.size) {
        val avail = (appPatchConfigurations.size - nonNullInstalled.size).coerceAtLeast(0)
        listOf(
            0 to "All (${appPatchConfigurations.size})",
            1 to "Installed (${nonNullInstalled.size})",
            2 to "Available ($avail)",
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = "Apps",
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = onToggleLayout) {
                        Icon(
                            imageVector = if (gridLayout) MiuixIcons.ListView else MiuixIcons.GridView,
                            contentDescription = if (gridLayout) "List view" else "Grid view",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = { showSortSheet = true }) {
                        Icon(MiuixIcons.Sort, contentDescription = "Sort apps", tint = MiuixTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = onRefreshInstalled) {
                        Icon(MiuixIcons.Refresh, contentDescription = "Refresh", tint = MiuixTheme.colorScheme.onSurface)
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .padding(horizontal = 12.dp),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = bottomPadding + 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "apps-search", contentType = "search") {
                TextField(
                    state = searchState,
                    label = "Search apps or patches…",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    leadingIcon = {
                        Icon(
                            MiuixIcons.Search,
                            contentDescription = null,
                            modifier = Modifier.padding(start = 12.dp, end = 6.dp).size(18.dp),
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    },
                    trailingIcon = if (searchState.text.isNotEmpty()) {
                        {
                            IconButton(onClick = { searchState.clearText() }) {
                                Icon(
                                    MiuixIcons.Clear,
                                    contentDescription = "Clear",
                                    modifier = Modifier.size(18.dp),
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (modifiedPackages.isNotEmpty()) {
                item(key = "apps-modified", contentType = "banner") {
                    val firstPkg = modifiedPackages.first()
                    val firstName = remember(firstPkg) {
                        appPatchConfigurations.find { it.packageName == firstPkg }?.appName ?: firstPkg
                    }
                    MiuixPendingRestartCard(
                        title = if (modifiedPackages.size == 1) "Restart $firstName" else "${modifiedPackages.size} apps modified",
                        subtitle = "Force stop target app(s) so updated patches reload.",
                        actionLabel = "App Info",
                        onAction = { openAndroidAppInfo(context, firstPkg) },
                        onDismiss = onClearModified,
                    )
                }
            }

            item(key = "apps-filter-chips", contentType = "chips") {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    filterCounts.forEach { (idx, label) ->
                        MiuixFilterChip(
                            text = label,
                            selected = filterIndex == idx,
                            onClick = { onFilterIndexChange(idx) },
                        )
                    }
                }
            }

            if (displayedApps.isEmpty() && patchMatches.isEmpty()) {
                item(key = "apps-empty", contentType = "empty") {
                    Card(Modifier.fillMaxWidth()) {
                        BasicComponent(
                            title = "No matching apps",
                            summary = if (query.isNotEmpty()) "Try another keyword or clear search." else "Switch filter above to view all ${appPatchConfigurations.size} apps.",
                            onClick = {
                                searchState.clearText()
                                onFilterIndexChange(0)
                            },
                        )
                    }
                }
            } else if (gridLayout && query.isEmpty()) {
                items(items = gridRows, key = { "grid-${it.first().packageName}" }, contentType = { "app-grid-row" }) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        row.forEach { info ->
                            MiuixAppGridCard(
                                info = info,
                                context = context,
                                installedVersion = nonNullInstalled[info.packageName],
                                modifiedInSession = info.packageName in modifiedPackages,
                                onClick = { onOpenApp(info, null) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                items(items = displayedApps, key = { it.packageName }, contentType = { "app-row" }) { info ->
                    MiuixAppListCard(
                        info = info,
                        context = context,
                        installedVersion = nonNullInstalled[info.packageName],
                        modifiedInSession = info.packageName in modifiedPackages,
                        onClick = { onOpenApp(info, null) },
                    )
                }
            }

            if (patchMatches.isNotEmpty()) {
                item(key = "patch-matches-header", contentType = "header") {
                    Text(
                        text = "Matching Patches (${patchMatches.size})",
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(start = 6.dp, top = 6.dp),
                    )
                }
                items(
                    items = patchMatches,
                    key = { (app, p) -> "match:${app.packageName}:${p.name}" },
                    contentType = { "patch-match" },
                ) { (app, patch) ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        pressFeedbackType = PressFeedbackType.Sink,
                        onClick = { onOpenApp(app, patch.name) },
                    ) {
                        BasicComponent(
                            title = patch.name,
                            summary = if (patch.description.isNotBlank()) "${app.appName} — ${patch.description}" else app.appName,
                            endActions = {
                                Icon(
                                    imageVector = MiuixIcons.Basic.ArrowRight,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    OverlayBottomSheet(
        show = showSortSheet,
        title = "Sort Apps",
        onDismissRequest = { showSortSheet = false },
    ) {
        Card(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            ForkAlloyCatalogSort.entries.forEach { mode ->
                BasicComponent(
                    title = mode.label,
                    endActions = {
                        if (mode == sortMode) {
                            Icon(
                                MiuixIcons.Ok,
                                contentDescription = "Selected",
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                    onClick = {
                        onSortModeChange(mode)
                        showSortSheet = false
                    },
                )
            }
        }
    }
}

@Composable
private fun MiuixAppListCard(
    info: AppPatchInfo,
    context: Context,
    installedVersion: String?,
    modifiedInSession: Boolean,
    onClick: () -> Unit,
) {
    val icon = rememberAppIcon(context, info.packageName)
    val count = remember(info.packageName) { visiblePatches(info).size }
    val isInstalled = installedVersion != null

    Card(
        modifier = Modifier.fillMaxWidth(),
        pressFeedbackType = PressFeedbackType.Sink,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.alpha(if (isInstalled) 1f else 0.68f)) {
                AppIconBadge(info.appName, icon, size = 40.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = info.appName,
                    style = MiuixTheme.textStyles.headline1,
                    color = if (isInstalled) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = info.packageName,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                when {
                    modifiedInSession -> MiuixTagPill("EDITED", Color(0xFFD97706))
                    installedVersion != null -> MiuixTagPill("v$installedVersion", MiuixTheme.colorScheme.primary)
                    else -> MiuixTagPill("$count", MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
                Icon(
                    imageVector = MiuixIcons.Basic.ArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
            }
        }
    }
}

@Composable
private fun MiuixAppGridCard(
    info: AppPatchInfo,
    context: Context,
    installedVersion: String?,
    modifiedInSession: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val icon = rememberAppIcon(context, info.packageName)
    val count = remember(info.packageName) { visiblePatches(info).size }
    val isInstalled = installedVersion != null

    Card(
        modifier = modifier.heightIn(min = 118.dp),
        pressFeedbackType = PressFeedbackType.Sink,
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Box(Modifier.alpha(if (isInstalled) 1f else 0.68f)) {
                    AppIconBadge(info.appName, icon, size = 38.dp)
                }
                when {
                    modifiedInSession -> MiuixTagPill("EDITED", Color(0xFFD97706))
                    isInstalled -> MiuixTagPill("ON", MiuixTheme.colorScheme.primary)
                }
            }
            Text(
                text = info.appName,
                style = MiuixTheme.textStyles.headline1,
                color = if (isInstalled) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.80f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (installedVersion != null) "v$installedVersion · $count" else if (count == 1) "1 patch" else "$count patches",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun MiuixPatchDetailScreen(
    info: AppPatchInfo,
    highlightPatch: String?,
    service: XposedService?,
    isModifiedInSession: Boolean = false,
    onPackageModified: ((String) -> Unit)? = null,
    onNavigateBack: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext ?: context }
    val scrollBehavior = MiuixScrollBehavior()
    val listState: LazyListState = rememberLazyListState()
    val patches = remember(info.packageName) { visiblePatches(info) }
    val appIcon = rememberAppIcon(context, info.packageName)
    val installedVersion by produceState<String?>(initialValue = null, info.packageName) {
        value = withContext(Dispatchers.IO) { installedVersionName(appContext, info.packageName) }
    }
    val isInstalled = installedVersion != null

    var remotePrefs by remember(info.packageName) { mutableStateOf<SharedPreferences?>(null) }
    val states = remember(info.packageName) { mutableStateMapOf<String, Boolean>() }
    var filterIndex by rememberSaveable(info.packageName) { mutableIntStateOf(0) }
    val searchState = rememberTextFieldState()
    val query = searchState.text.toString().trim()
    var localModified by rememberSaveable(info.packageName) { mutableStateOf(false) }
    var showDetailsSheet by remember { mutableStateOf(false) }
    var showBulkSheet by remember { mutableStateOf(false) }
    var confirmBulkAction by remember { mutableStateOf<String?>(null) }
    var inspectedPatch by remember { mutableStateOf<Patch?>(null) }

    LaunchedEffect(service, info.packageName) {
        val loaded = withContext(Dispatchers.IO) {
            val prefs = if (service != null) {
                runCatching {
                    service.apiVersion
                    service.getRemotePreferences(info.packageName)
                }.getOrNull()
            } else null
            val initial = buildMap(patches.size) {
                patches.forEach { p -> put(p.name, prefs?.getBoolean(p.name, p.use) ?: p.use) }
            }
            prefs to initial
        }
        remotePrefs = loaded.first
        states.clear()
        states.putAll(loaded.second)
    }

    val currentRemotePrefs by rememberUpdatedState(remotePrefs)
    val currentOnModified by rememberUpdatedState(onPackageModified)
    val markModified = remember(info.packageName) {
        {
            localModified = true
            currentOnModified?.invoke(info.packageName)
            Unit
        }
    }
    val setPatch: (String, Boolean) -> Unit = remember(info.packageName, states, appContext) {
        { name, enabled ->
            states[name] = enabled
            currentRemotePrefs?.edit()?.putBoolean(name, enabled)?.apply()
            markModified()
            vibrateTick(appContext)
        }
    }
    fun setAll(enabled: Boolean) {
        val editor = currentRemotePrefs?.edit()
        patches.forEach { p ->
            states[p.name] = enabled
            editor?.putBoolean(p.name, enabled)
        }
        editor?.apply()
        markModified()
        vibrateTick(appContext)
    }
    fun restoreDefaults() {
        val editor = currentRemotePrefs?.edit()
        patches.forEach { p ->
            states[p.name] = p.use
            editor?.putBoolean(p.name, p.use)
        }
        editor?.apply()
        markModified()
        vibrateTick(appContext)
    }

    val enabledCount by remember(patches, states) {
        derivedStateOf { patches.count { states[it.name] ?: it.use } }
    }
    val filteredPatches by remember(patches, states, filterIndex, query) {
        derivedStateOf {
            patches.filter { p ->
                val active = states[p.name] ?: p.use
                val passFilter = when (filterIndex) {
                    1 -> active
                    2 -> !active
                    else -> true
                }
                passFilter && (query.isEmpty() ||
                    p.name.contains(query, ignoreCase = true) ||
                    p.description.contains(query, ignoreCase = true))
            }
        }
    }

    val showPending = localModified || isModifiedInSession
    LaunchedEffect(highlightPatch, patches) {
        if (!highlightPatch.isNullOrBlank()) {
            val idx = patches.indexOfFirst { it.name.equals(highlightPatch, ignoreCase = true) }
            if (idx >= 0) {
                filterIndex = 0
                searchState.clearText()
                val headerCount = 1 + (if (showPending) 1 else 0) + (if (patches.size >= 6) 1 else 0) + (if (patches.size >= 4) 1 else 0)
                listState.animateScrollToItem(headerCount + idx)
            }
        }
    }

    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val progress = if (patches.isNotEmpty()) (enabledCount.toFloat() / patches.size.toFloat()).coerceIn(0f, 1f) else 0f

    Scaffold(
        topBar = {
            TopAppBar(
                title = info.appName,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(MiuixIcons.Back, contentDescription = "Back", tint = MiuixTheme.colorScheme.onSurface)
                    }
                },
                actions = {
                    IconButton(onClick = { showDetailsSheet = true }) {
                        Icon(MiuixIcons.Info, contentDescription = "App Info", tint = MiuixTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = { showBulkSheet = true }) {
                        Icon(MiuixIcons.More, contentDescription = "Actions", tint = MiuixTheme.colorScheme.onSurface)
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .padding(horizontal = 12.dp),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = bottomInset + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "detail-summary", contentType = "summary") {
                Card(Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AppIconBadge(info.appName, appIcon, size = 44.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "$enabledCount / ${patches.size} enabled",
                                        style = MiuixTheme.textStyles.headline1,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                    if (service == null) MiuixTagPill("PREVIEW", Color(0xFFD97706))
                                }
                                Text(
                                    text = if (isInstalled) {
                                        "v$installedVersion · ${info.dexSource.displayLabel()}"
                                    } else {
                                        "Not installed · ${info.packageName}"
                                    },
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (isInstalled) {
                                TextButton(
                                    text = "App Info",
                                    onClick = { openAndroidAppInfo(context, info.packageName) },
                                )
                            }
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.secondaryContainer),
                        ) {
                            if (progress > 0f) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(progress)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(MiuixTheme.colorScheme.primary),
                                )
                            }
                        }
                    }
                }
            }

            if (showPending) {
                item(key = "detail-pending", contentType = "banner") {
                    MiuixPendingRestartCard(
                        title = "Force Stop to Apply",
                        subtitle = if (isInstalled) "Changes saved — restart ${info.appName} so hooks reload." else "Changes saved for ${info.appName}.",
                        actionLabel = if (isInstalled) "App Info" else "OK",
                        onAction = {
                            if (isInstalled) openAndroidAppInfo(context, info.packageName)
                            else localModified = false
                        },
                        onDismiss = { localModified = false },
                    )
                }
            }

            if (patches.size >= 6) {
                item(key = "detail-search", contentType = "search") {
                    TextField(
                        state = searchState,
                        label = "Filter ${patches.size} patches…",
                        useLabelAsPlaceholder = true,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        leadingIcon = {
                            Icon(
                                MiuixIcons.Search,
                                contentDescription = null,
                                modifier = Modifier.padding(start = 12.dp, end = 6.dp).size(18.dp),
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        },
                        trailingIcon = if (searchState.text.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchState.clearText() }) {
                                    Icon(MiuixIcons.Clear, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                                }
                            }
                        } else null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (patches.size >= 4) {
                item(key = "detail-filters", contentType = "chips") {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MiuixFilterChip("All (${patches.size})", filterIndex == 0) { filterIndex = 0 }
                        MiuixFilterChip("On ($enabledCount)", filterIndex == 1) { filterIndex = 1 }
                        MiuixFilterChip("Off (${patches.size - enabledCount})", filterIndex == 2) { filterIndex = 2 }
                    }
                }
            }

            if (filteredPatches.isEmpty()) {
                item(key = "detail-empty", contentType = "empty") {
                    Card(Modifier.fillMaxWidth()) {
                        BasicComponent(
                            title = "No matching patches",
                            summary = "Clear search or switch filter above.",
                            onClick = {
                                searchState.clearText()
                                filterIndex = 0
                            },
                        )
                    }
                }
            } else {
                items(items = filteredPatches, key = { it.name }, contentType = { "miuix-patch-card" }) { patch ->
                    MiuixPatchRowCard(
                        patch = patch,
                        checkedProvider = { states[patch.name] ?: patch.use },
                        onToggle = setPatch,
                        onInspect = { inspectedPatch = it },
                    )
                }
            }

            item(key = "detail-footer", contentType = "footer") {
                Text(
                    text = if (service == null) {
                        "Preview Mode changes are temporary. Activate ForkAlloy in LSPosed Manager and force stop ${info.appName}."
                    } else {
                        context.getString(R.string.force_stop_to_apply_summary)
                    },
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }

        OverlayBottomSheet(
            show = showBulkSheet,
            title = "Patch Actions",
            onDismissRequest = { showBulkSheet = false },
        ) {
            Card(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                ArrowPreference(
                    title = "Enable All",
                    startAction = { MiuixPrefIcon(MiuixIcons.Ok) },
                    onClick = { showBulkSheet = false; setAll(true) },
                )
                ArrowPreference(
                    title = "Restore Defaults",
                    startAction = { MiuixPrefIcon(MiuixIcons.Reset) },
                    onClick = { showBulkSheet = false; confirmBulkAction = "reset" },
                )
                if (isInstalled) {
                    ArrowPreference(
                        title = "Open Android App Info",
                        startAction = { MiuixPrefIcon(MiuixIcons.Info) },
                        onClick = { showBulkSheet = false; openAndroidAppInfo(context, info.packageName) },
                    )
                }
                ArrowPreference(
                    title = "Disable All",
                    startAction = { MiuixPrefIcon(MiuixIcons.Close) },
                    onClick = { showBulkSheet = false; confirmBulkAction = "disable" },
                )
            }
        }

        OverlayDialog(
            show = confirmBulkAction != null,
            title = if (confirmBulkAction == "disable") "Disable All Patches?" else "Restore Defaults?",
            summary = if (confirmBulkAction == "disable") {
                "All ${patches.size} patches for ${info.appName} will be turned off."
            } else {
                "Every patch for ${info.appName} will revert to its default state."
            },
            onDismissRequest = { confirmBulkAction = null },
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(
                    text = "Cancel",
                    onClick = { confirmBulkAction = null },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = if (confirmBulkAction == "disable") "Disable All" else "Restore",
                    onClick = {
                        if (confirmBulkAction == "disable") setAll(false) else restoreDefaults()
                        confirmBulkAction = null
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }

        val detail = inspectedPatch
        OverlayBottomSheet(
            show = detail != null,
            title = detail?.name ?: "Patch Details",
            onDismissRequest = { inspectedPatch = null },
        ) {
            if (detail != null) {
                val active = states[detail.name] ?: detail.use
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Card(Modifier.fillMaxWidth()) {
                        SwitchPreference(
                            title = "Enabled for ${info.appName}",
                            checked = active,
                            onCheckedChange = { setPatch(detail.name, it) },
                        )
                        BasicComponent(
                            title = "Default State",
                            summary = if (detail.use) "Enabled by default" else "Off by default",
                        )
                    }
                    if (detail.description.isNotBlank()) {
                        Card(Modifier.fillMaxWidth()) {
                            Text(
                                text = detail.description,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            }
        }

        OverlayBottomSheet(
            show = showDetailsSheet,
            title = info.appName,
            onDismissRequest = { showDetailsSheet = false },
        ) {
            Column(
                Modifier.fillMaxWidth().padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Card(Modifier.fillMaxWidth()) {
                    BasicComponent(title = "Package", summary = info.packageName)
                    BasicComponent(title = "Status", summary = if (isInstalled) "Installed (v$installedVersion)" else "Not installed")
                    BasicComponent(title = "Enabled Patches", summary = "$enabledCount / ${patches.size}")
                    BasicComponent(title = "Dex Loader", summary = info.dexSource.displayLabel())
                    BasicComponent(title = "LSPosed Service", summary = if (service != null) "Connected" else "Preview")
                }
                if (isInstalled) {
                    Button(
                        onClick = {
                            showDetailsSheet = false
                            openAndroidAppInfo(context, info.packageName)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text("Open Android App Info", color = MiuixTheme.colorScheme.onPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiuixSettingsTab(
    service: XposedService?,
    serviceApiVersion: Int?,
    uiPrefs: ForkAlloyUiPreferences,
    liteActive: Boolean,
    deviceLowEnd: Boolean,
    powerSaveMode: Boolean,
    installedCount: Int,
    buildStamp: String,
    isIconHidden: Boolean,
    bottomPadding: Dp,
    onUpdatePrefs: (ForkAlloyUiPreferences) -> Unit,
    onHideIconChange: (Boolean) -> Unit,
    onCheckUpdate: () -> Unit,
    onRefreshInstalled: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val context = LocalContext.current
    val scrollBehavior = MiuixScrollBehavior()

    val homeLayoutLabels = remember { ForkAlloyHomeLayout.entries.map { it.label } }
    val fontLabels = remember { ForkAlloyFontStyle.entries.map { it.label } }
    val themeLabels = remember { ForkAlloyThemeMode.entries.map { it.label } }
    val accentLabels = remember { ForkAlloyAccentPresets.map { it.label } }
    val perfLabels = remember { ForkAlloyPerformanceMode.entries.map { it.label } }
    val catalogLayoutLabels = remember { listOf("List", "Grid") }

    val selectedAccentIndex = remember(uiPrefs.accentArgb) {
        ForkAlloyAccentPresets.indexOfFirst { it.argb == uiPrefs.accentArgb }.takeIf { it >= 0 } ?: 0
    }
    val performanceSummary = when (uiPrefs.performanceMode) {
        ForkAlloyPerformanceMode.Auto -> when {
            powerSaveMode -> "Auto · Lite active (Battery Saver)"
            deviceLowEnd -> "Auto · Lite active (low-end device)"
            else -> "Auto · Standard quality active"
        }
        ForkAlloyPerformanceMode.Lite -> "Lite · Disables blur & wallpaper for max speed"
        ForkAlloyPerformanceMode.Quality -> "Full Quality · Always enables visual effects"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = "Settings",
                scrollBehavior = scrollBehavior,
            )
        },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .padding(horizontal = 12.dp),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 10.dp,
                bottom = bottomPadding + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Card 1: Module & Updates (KernelSU top-card style)
            item(key = "miuix-settings-module", contentType = "settings-card") {
                Card(Modifier.fillMaxWidth()) {
                    BasicComponent(
                        title = "LSPosed Service",
                        summary = if (service != null) {
                            "Remote Xposed Preferences active"
                        } else {
                            context.getString(R.string.module_not_activated_summary)
                        },
                        startAction = { MiuixPrefIcon(if (service != null) MiuixIcons.Ok else MiuixIcons.Lock) },
                        endActions = {
                            MiuixTagPill(
                                text = when {
                                    serviceApiVersion != null -> "API v$serviceApiVersion"
                                    service != null -> "ACTIVE"
                                    else -> "PREVIEW"
                                },
                                color = if (service != null) MiuixTheme.colorScheme.primary else Color(0xFFD97706),
                            )
                        },
                    )
                    SwitchPreference(
                        title = context.getString(R.string.hide_icon_title),
                        summary = context.getString(R.string.hide_icon_summary),
                        startAction = { MiuixPrefIcon(MiuixIcons.Hide) },
                        checked = isIconHidden,
                        onCheckedChange = onHideIconChange,
                    )
                    ArrowPreference(
                        title = "Check for Updates",
                        summary = buildStamp,
                        startAction = { MiuixPrefIcon(MiuixIcons.Update) },
                        endActions = {
                            MiuixTagPill("v${BuildConfig.VERSION_NAME}", MiuixTheme.colorScheme.primary)
                        },
                        onClick = onCheckUpdate,
                    )
                }
            }

            // Card 2: Layout, Font, Theme, Accent & Low-End Performance
            item(key = "miuix-settings-ui", contentType = "settings-card") {
                Card(Modifier.fillMaxWidth()) {
                    OverlayDropdownPreference(
                        title = "Home Layout",
                        summary = uiPrefs.homeLayout.summary,
                        items = homeLayoutLabels,
                        selectedIndex = ForkAlloyHomeLayout.entries.indexOf(uiPrefs.homeLayout),
                        startAction = { MiuixPrefIcon(MiuixIcons.Sidebar) },
                        onSelectedIndexChange = { idx ->
                            val picked = ForkAlloyHomeLayout.entries.getOrElse(idx) { ForkAlloyHomeLayout.Panorama }
                            onUpdatePrefs(uiPrefs.copy(homeLayout = picked))
                        },
                    )
                    OverlayDropdownPreference(
                        title = "Typography",
                        summary = "Bundled Huawei HarmonyOS Sans (VN/Latin) or system font",
                        items = fontLabels,
                        selectedIndex = ForkAlloyFontStyle.entries.indexOf(uiPrefs.fontStyle),
                        startAction = { MiuixPrefIcon(MiuixIcons.Translate) },
                        onSelectedIndexChange = { idx ->
                            val picked = ForkAlloyFontStyle.entries.getOrElse(idx) { ForkAlloyFontStyle.HarmonyOs }
                            onUpdatePrefs(uiPrefs.copy(fontStyle = picked))
                        },
                    )
                    OverlayDropdownPreference(
                        title = "Theme",
                        summary = "Follow system or force Light / Dark mode",
                        items = themeLabels,
                        selectedIndex = ForkAlloyThemeMode.entries.indexOf(uiPrefs.themeMode),
                        startAction = { MiuixPrefIcon(MiuixIcons.Theme) },
                        onSelectedIndexChange = { idx ->
                            val picked = ForkAlloyThemeMode.entries.getOrElse(idx) { ForkAlloyThemeMode.System }
                            onUpdatePrefs(uiPrefs.copy(themeMode = picked))
                        },
                    )
                    OverlayDropdownPreference(
                        title = "Accent Color",
                        summary = "Monet dynamic palette or preset seed color",
                        items = accentLabels,
                        selectedIndex = selectedAccentIndex,
                        startAction = { MiuixPrefIcon(MiuixIcons.Photos) },
                        onSelectedIndexChange = { idx ->
                            val argb = ForkAlloyAccentPresets.getOrElse(idx) { ForkAlloyAccentPresets.first() }.argb
                            onUpdatePrefs(uiPrefs.copy(accentArgb = argb))
                        },
                    )
                    OverlayDropdownPreference(
                        title = "Rendering Mode",
                        summary = performanceSummary,
                        items = perfLabels,
                        selectedIndex = ForkAlloyPerformanceMode.entries.indexOf(uiPrefs.performanceMode),
                        startAction = { MiuixPrefIcon(MiuixIcons.Tune) },
                        onSelectedIndexChange = { idx ->
                            val picked = ForkAlloyPerformanceMode.entries.getOrElse(idx) { ForkAlloyPerformanceMode.Auto }
                            onUpdatePrefs(uiPrefs.copy(performanceMode = picked))
                        },
                    )
                }
            }

            // Card 3: Apps Catalog
            item(key = "miuix-settings-catalog", contentType = "settings-card") {
                Card(Modifier.fillMaxWidth()) {
                    OverlayDropdownPreference(
                        title = "Catalog Layout",
                        summary = "Display apps as KernelSU-style cards or compact 2-column grid",
                        items = catalogLayoutLabels,
                        selectedIndex = if (uiPrefs.gridLayout) 1 else 0,
                        startAction = { MiuixPrefIcon(if (uiPrefs.gridLayout) MiuixIcons.GridView else MiuixIcons.ListView) },
                        onSelectedIndexChange = { idx ->
                            onUpdatePrefs(uiPrefs.copy(gridLayout = idx == 1))
                        },
                    )
                    SwitchPreference(
                        title = "Installed Apps First",
                        summary = "Pin detected device packages above uninstalled catalog entries",
                        startAction = { MiuixPrefIcon(MiuixIcons.Sort) },
                        checked = uiPrefs.installedFirst,
                        onCheckedChange = { onUpdatePrefs(uiPrefs.copy(installedFirst = it)) },
                    )
                    ArrowPreference(
                        title = "Scan Installed Packages",
                        summary = "$installedCount of ${appPatchConfigurations.size} detected",
                        startAction = { MiuixPrefIcon(MiuixIcons.Refresh) },
                        onClick = onRefreshInstalled,
                    )
                }
            }

            // Card 4: About (KernelSU bottom-row style)
            item(key = "miuix-settings-about", contentType = "settings-card") {
                Card(Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = "About",
                        summary = "ForkAlloy v${BuildConfig.VERSION_NAME}",
                        startAction = { MiuixPrefIcon(MiuixIcons.Info) },
                        onClick = onOpenAbout,
                    )
                }
            }
        }
    }
}

@Composable
private fun MiuixAboutScreen(
    service: XposedService?,
    totalPatches: Int,
    versionLabel: String,
    buildStamp: String,
    onOpenUrl: (String) -> Unit,
    onNavigateBack: () -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        topBar = {
            TopAppBar(
                title = "About",
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(MiuixIcons.Back, contentDescription = "Back", tint = MiuixTheme.colorScheme.onSurface)
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .padding(horizontal = 12.dp),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 12.dp,
                bottom = bottomInset + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "miuix-about-hero", contentType = "about-hero") {
                Card(Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MiuixAppCrest(size = 74.dp)
                        Text(
                            text = "ForkAlloy",
                            style = MiuixTheme.textStyles.title2,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "v$versionLabel · $buildStamp",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MiuixTagPill("${appPatchConfigurations.size} APPS", MiuixTheme.colorScheme.primary)
                            MiuixTagPill("$totalPatches PATCHES", MiuixTheme.colorScheme.primary)
                            MiuixTagPill(
                                if (service != null) "LSPOSED" else "PREVIEW",
                                if (service != null) Color(0xFF28A745) else Color(0xFFD97706),
                            )
                        }
                    }
                }
            }

            item(key = "miuix-about-resources", contentType = "about-card") {
                Card(Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = "ForkAlloy Repository & FAQ",
                        summary = "github.com/HiwaYoshihiro/ForkAlloy",
                        startAction = { MiuixPrefIcon(MiuixIcons.Link) },
                        onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy#readme") },
                    )
                    ArrowPreference(
                        title = "Morphe Patches",
                        summary = "Upstream patch suite & extension code",
                        startAction = { MiuixPrefIcon(MiuixIcons.Download) },
                        onClick = { onOpenUrl("https://morphe.software") },
                    )
                    ArrowPreference(
                        title = "Open Source Licenses",
                        summary = "GPL-3.0 and third-party notices",
                        startAction = { MiuixPrefIcon(MiuixIcons.Info) },
                        onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy#credits") },
                    )
                }
            }

            item(key = "miuix-about-credits", contentType = "about-card") {
                Card(Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = "Miuix",
                        summary = "compose-miuix-ui — HyperOS UI toolkit for Compose",
                        startAction = { MiuixPrefIcon(MiuixIcons.Layers) },
                        onClick = { onOpenUrl("https://github.com/compose-miuix-ui/miuix") },
                    )
                    ArrowPreference(
                        title = "Aster & KernelSU",
                        summary = "Panorama Home & manager UX inspiration",
                        startAction = { MiuixPrefIcon(MiuixIcons.Sidebar) },
                        onClick = { onOpenUrl("https://github.com/LyraVoid/Aster") },
                    )
                    ArrowPreference(
                        title = "NexAlloy / ChsBuffer & gnadgnaoh",
                        summary = "Original Xposed module & Zalo patches",
                        startAction = { MiuixPrefIcon(MiuixIcons.All) },
                        onClick = { onOpenUrl("https://github.com/NexAlloy/NexAlloy") },
                    )
                    ArrowPreference(
                        title = "LSPosed / libxposed",
                        summary = "Modern Android Xposed hooking framework",
                        startAction = { MiuixPrefIcon(MiuixIcons.Lock) },
                        onClick = { onOpenUrl("https://github.com/LSPosed/LSPosed") },
                    )
                }
            }
        }
    }
}

@Composable
private fun MiuixAppCrest(size: Dp) {
    val icon = rememberSelfAppIcon()
    val shape = remember(size) { RoundedCornerShape((size.value * 0.26f).dp) }
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        MiuixTheme.colorScheme.primaryContainer,
                        MiuixTheme.colorScheme.secondaryContainer,
                    ),
                ),
            )
            .border(0.8.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.2f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = "ForkAlloy Logo",
                modifier = Modifier.size(size),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(
                imageVector = MiuixIcons.Layers,
                contentDescription = "ForkAlloy Logo",
                modifier = Modifier.size(size * 0.48f),
                tint = MiuixTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun MiuixPrefIcon(icon: ImageVector) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.padding(end = 6.dp).size(22.dp),
        tint = MiuixTheme.colorScheme.onSurface,
    )
}

@Composable
private fun MiuixTagPill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = TextStyle(
                fontFamily = MiuixTheme.textStyles.main.fontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = color,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun MiuixFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.surface
    val fg = if (selected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface
    val borderColor = if (selected) Color.Transparent else MiuixTheme.colorScheme.outline.copy(alpha = 0.25f)
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .border(0.8.dp, borderColor, CircleShape)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun MiuixPatchRowCard(
    patch: Patch,
    checkedProvider: () -> Boolean,
    onToggle: (String, Boolean) -> Unit,
    onInspect: (Patch) -> Unit,
) {
    val checked = checkedProvider()
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = { onToggle(patch.name, !checked) },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = patch.name,
                    style = MiuixTheme.textStyles.headline1,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (patch.description.isNotBlank()) {
                    Text(
                        text = patch.description,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (patch.description.length > 52) {
                IconButton(
                    onClick = { onInspect(patch) },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        MiuixIcons.Info,
                        contentDescription = "Details",
                        modifier = Modifier.size(18.dp),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = { onToggle(patch.name, it) },
            )
        }
    }
}

@Composable
private fun MiuixPendingRestartCard(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit,
    onDismiss: (() -> Unit)? = null,
) {
    val amber = Color(0xFFD97706)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(color = amber.copy(alpha = 0.14f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(MiuixIcons.Refresh, contentDescription = null, tint = amber, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MiuixTheme.textStyles.body1,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(text = actionLabel, onClick = onAction)
            if (onDismiss != null) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(MiuixIcons.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
