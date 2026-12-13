package io.github.nexalloy.activity

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.BatteryManager
import android.os.Build
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.res.stringResource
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
import top.yukonga.miuix.kmp.basic.Slider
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
import java.text.SimpleDateFormat
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

internal data class ForkAlloyAccentPreset(val label: String, val argb: Long, @StringRes val labelRes: Int)

internal val ForkAlloyAccentPresets: List<ForkAlloyAccentPreset> = listOf(
    ForkAlloyAccentPreset("System Dynamic", 0L, R.string.fa_accent_system),
    ForkAlloyAccentPreset("Ocean Blue", 0xFF0A84FFL, R.string.fa_accent_ocean),
    ForkAlloyAccentPreset("Emerald", 0xFF28A745L, R.string.fa_accent_emerald),
    ForkAlloyAccentPreset("Violet", 0xFF7C4DFFL, R.string.fa_accent_violet),
    ForkAlloyAccentPreset("Amber", 0xFFFF9500L, R.string.fa_accent_amber),
    ForkAlloyAccentPreset("Rose", 0xFFFF375FL, R.string.fa_accent_rose),
    ForkAlloyAccentPreset("Teal", 0xFF00A8B5L, R.string.fa_accent_teal),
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

private val SubRouteSaver = Saver<MiuixSubRoute, String>(
    save = { route ->
        when (route) {
            MiuixSubRoute.Main -> "main"
            MiuixSubRoute.About -> "about"
            is MiuixSubRoute.AppDetail -> "detail:${route.info.packageName}\n${route.highlightPatch.orEmpty()}"
        }
    },
    restore = { raw ->
        when {
            raw == "about" -> MiuixSubRoute.About
            raw.startsWith("detail:") -> {
                val payload = raw.removePrefix("detail:")
                val sep = payload.indexOf('\n')
                val pkg = if (sep >= 0) payload.substring(0, sep) else payload
                val patch = if (sep >= 0 && sep + 1 < payload.length) payload.substring(sep + 1) else null
                val info = appPatchConfigurations.find { it.packageName == pkg }
                if (info != null) MiuixSubRoute.AppDetail(info, patch) else MiuixSubRoute.Main
            }
            else -> MiuixSubRoute.Main
        }
    },
)

private val ModifiedPackagesSaver = Saver<Set<String>, ArrayList<String>>(
    save = { ArrayList(it) },
    restore = { it.toSet() },
)

@Composable
internal fun ForkAlloyMiuixRoot(
    service: XposedService?,
    serviceInfo: ForkAlloyServiceInfo? = null,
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
    onRefreshServiceInfo: () -> Unit = {},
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

    var modifiedPackages by rememberSaveable(stateSaver = ModifiedPackagesSaver) { mutableStateOf(emptySet()) }
    var restartBannerDismissed by rememberSaveable { mutableStateOf(false) }
    val catalogSort = uiPrefs.effectiveCatalogSort()
    var appsFilterIndex by rememberSaveable { mutableIntStateOf(0) }
    var railExpanded by rememberSaveable { mutableStateOf(true) }
    var subRoute by rememberSaveable(stateSaver = SubRouteSaver) { mutableStateOf<MiuixSubRoute>(MiuixSubRoute.Main) }
    var showWallpaperSheet by rememberSaveable { mutableStateOf(false) }
    var showDiagnosticsSheet by rememberSaveable { mutableStateOf(false) }
    var pendingWallpaperSlot by rememberSaveable { mutableStateOf(ForkAlloyWallpaperSlot.Light) }
    var importingWallpaper by remember { mutableStateOf(false) }

    val latestUiPrefs by rememberUpdatedState(uiPrefs)
    val latestOnUpdatePrefs by rememberUpdatedState(onUpdatePrefs)
    val wallpaperImportFailedMsg = stringResource(R.string.fa_wallpaper_import_failed)
    val wallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val targetSlot = pendingWallpaperSlot
            importingWallpaper = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    ForkAlloyCustomWallpaperStore.importFromUri(context, uri, targetSlot)
                }
                importingWallpaper = false
                result.onSuccess { rev ->
                    latestOnUpdatePrefs(
                        latestUiPrefs.withSlotRevision(targetSlot, rev, resetCrop = true),
                    )
                }.onFailure {
                    Toast.makeText(context, wallpaperImportFailedMsg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val launchWallpaperPicker: (ForkAlloyWallpaperSlot) -> Unit = { slot ->
        pendingWallpaperSlot = slot
        runCatching {
            wallpaperPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        }.onFailure {
            Toast.makeText(context, wallpaperImportFailedMsg, Toast.LENGTH_SHORT).show()
        }
    }
    val removeWallpaperSlot: (ForkAlloyWallpaperSlot) -> Unit = { slot ->
        scope.launch {
            withContext(Dispatchers.IO) {
                ForkAlloyCustomWallpaperStore.deleteSlot(context, slot)
            }
            val current = latestUiPrefs
            val next = when (slot) {
                ForkAlloyWallpaperSlot.Light -> {
                    val hasDark = current.customDarkWallpaperRev > 0L
                    current.copy(
                        customLightWallpaperRev = 0L,
                        lightWallpaperCrop = ForkAlloyWallpaperCrop.Default,
                        separateDarkWallpaper = if (hasDark) current.separateDarkWallpaper else false,
                    )
                }
                ForkAlloyWallpaperSlot.Dark -> current.copy(
                    customDarkWallpaperRev = 0L,
                    darkWallpaperCrop = ForkAlloyWallpaperCrop.Default,
                    separateDarkWallpaper = false,
                )
            }
            latestOnUpdatePrefs(next)
        }
    }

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
                        serviceInfo = serviceInfo,
                        isModifiedInSession = currentRoute.info.packageName in modifiedPackages,
                        onPackageModified = { pkg ->
                            modifiedPackages = modifiedPackages + pkg
                            restartBannerDismissed = false
                        },
                        onRefreshServiceInfo = onRefreshServiceInfo,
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
                                customSlot = uiPrefs.activeCustomSlot(isDark),
                                customRevision = uiPrefs.activeWallpaperRevision(isDark),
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
                                                    onOpenWallpaper = { showWallpaperSheet = true },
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
                                                restartBannerDismissed = restartBannerDismissed,
                                                versionLabel = versionLabel,
                                                buildStamp = buildStamp,
                                                uiPrefs = uiPrefs,
                                                liteActive = liteActive,
                                                isDark = isDark,
                                                bottomPadding = mainPadding.calculateBottomPadding(),
                                                onToggleDark = toggleQuickDark,
                                                onRefreshInstalled = refreshInstalled,
                                                onDismissRestartBanner = { restartBannerDismissed = true },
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
                                        restartBannerDismissed = restartBannerDismissed,
                                        serviceInfo = serviceInfo,
                                        gridLayout = uiPrefs.gridLayout,
                                        sortMode = catalogSort,
                                        filterIndex = appsFilterIndex,
                                        bottomPadding = mainPadding.calculateBottomPadding(),
                                        onFilterIndexChange = { appsFilterIndex = it },
                                        onSortModeChange = { nextSort ->
                                            onUpdatePrefs(uiPrefs.withCatalogSort(nextSort))
                                        },
                                        onToggleLayout = {
                                            onUpdatePrefs(uiPrefs.copy(gridLayout = !uiPrefs.gridLayout))
                                        },
                                        onRefreshInstalled = refreshInstalled,
                                        onClearModified = { restartBannerDismissed = true },
                                        onOpenApp = { info, patchName ->
                                            subRoute = MiuixSubRoute.AppDetail(info, patchName)
                                        },
                                    )

                                    else -> MiuixSettingsTab(
                                        service = service,
                                        serviceInfo = serviceInfo,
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
                                        onOpenWallpaper = { showWallpaperSheet = true },
                                        onOpenDiagnostics = { showDiagnosticsSheet = true },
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

        MiuixPanoramaWallpaperSheet(
            show = showWallpaperSheet,
            uiPrefs = uiPrefs,
            isDark = isDark,
            liteActive = liteActive,
            importing = importingWallpaper,
            onDismissRequest = { showWallpaperSheet = false },
            onChooseImage = launchWallpaperPicker,
            onResetSlot = removeWallpaperSlot,
            onSeparateDarkChange = { enabled ->
                onUpdatePrefs(uiPrefs.copy(separateDarkWallpaper = enabled))
            },
            onCropChange = { slot, crop ->
                onUpdatePrefs(uiPrefs.withSlotCrop(slot, crop))
            },
        )

        MiuixDiagnosticsSheet(
            show = showDiagnosticsSheet,
            serviceInfo = serviceInfo,
            installedPackages = nonNullInstalled.keys,
            onRefreshServiceInfo = onRefreshServiceInfo,
            onDismissRequest = { showDiagnosticsSheet = false },
        )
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
            label = stringResource(R.string.fa_nav_home),
            selected = selectedTab == 0,
            onClick = { onSelectTab(0) },
        )
        NavigationBarItem(
            modifier = Modifier.weight(1f),
            icon = MiuixIcons.GridView,
            label = stringResource(R.string.fa_nav_apps),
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
            label = stringResource(R.string.fa_nav_settings),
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
    customSlot: ForkAlloyWallpaperSlot? = null,
    customRevision: Long = 0L,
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
            ForkAlloyBlurredWallpaper(
                isDark = isDark,
                customSlot = customSlot,
                customRevision = customRevision,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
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
                        label = stringResource(R.string.fa_nav_home),
                        showLabel = showLabels,
                        compact = compact,
                        onClick = { onSelectTab(0) },
                    )
                    MiuixRailNavItem(
                        selected = selectedTab == 1,
                        icon = MiuixIcons.GridView,
                        label = if (installedCount > 0) {
                            stringResource(R.string.fa_nav_apps_count, installedCount)
                        } else {
                            stringResource(R.string.fa_nav_apps)
                        },
                        showLabel = showLabels,
                        compact = compact,
                        onClick = { onSelectTab(1) },
                    )
                    MiuixRailNavItem(
                        selected = selectedTab == 2,
                        icon = MiuixIcons.Settings,
                        label = stringResource(R.string.fa_nav_settings),
                        showLabel = showLabels,
                        compact = compact,
                        onClick = { onSelectTab(2) },
                    )
                    Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
                    MiuixRailNavItem(
                        selected = false,
                        icon = MiuixIcons.Theme,
                        label = stringResource(if (isDark) R.string.fa_theme_light else R.string.fa_theme_dark),
                        showLabel = showLabels,
                        compact = compact,
                        onClick = onToggleDark,
                    )
                    MiuixRailNavItem(
                        selected = false,
                        icon = MiuixIcons.Info,
                        label = stringResource(R.string.fa_nav_about),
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

@StringRes
internal fun timeGreetingResForHour(hour: Int): Int = when (hour) {
    in 5..11 -> R.string.fa_greeting_morning
    in 12..17 -> R.string.fa_greeting_afternoon
    in 18..22 -> R.string.fa_greeting_evening
    else -> R.string.fa_greeting_night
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
    onOpenWallpaper: () -> Unit,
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
                        uiPrefs = uiPrefs,
                        liteActive = liteActive,
                        isDark = isDark,
                        railExpanded = railExpanded,
                        scrollState = scrollState,
                        scrollsWithPage = false,
                        shape = RoundedCornerShape(24.dp),
                        onToggleRail = onToggleRail,
                        onOpenWallpaper = onOpenWallpaper,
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
                        uiPrefs = uiPrefs,
                        liteActive = liteActive,
                        isDark = isDark,
                        railExpanded = railExpanded,
                        scrollState = scrollState,
                        scrollsWithPage = true,
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        onToggleRail = onToggleRail,
                        onOpenWallpaper = onOpenWallpaper,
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
        title = stringResource(R.string.fa_quick_actions),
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
                    title = stringResource(R.string.fa_action_refresh_installed),
                    summary = stringResource(R.string.fa_action_refresh_installed_summary),
                    startAction = { MiuixPrefIcon(MiuixIcons.Refresh) },
                    onClick = { showQuickActions = false; onRefreshInstalled() },
                )
                ArrowPreference(
                    title = stringResource(R.string.fa_action_check_updates),
                    summary = stringResource(R.string.fa_action_current_build, BuildConfig.VERSION_NAME),
                    startAction = { MiuixPrefIcon(MiuixIcons.Update) },
                    onClick = { showQuickActions = false; onCheckUpdate() },
                )
                ArrowPreference(
                    title = stringResource(R.string.fa_wallpaper_title),
                    summary = wallpaperSummaryLabel(uiPrefs),
                    startAction = { MiuixPrefIcon(MiuixIcons.Photos) },
                    onClick = { showQuickActions = false; onOpenWallpaper() },
                )
                ArrowPreference(
                    title = stringResource(if (isDark) R.string.fa_action_switch_light else R.string.fa_action_switch_dark),
                    startAction = { MiuixPrefIcon(MiuixIcons.Theme) },
                    onClick = { showQuickActions = false; onToggleDark() },
                )
                ArrowPreference(
                    title = stringResource(R.string.fa_action_switch_classic),
                    summary = stringResource(R.string.fa_action_switch_classic_summary),
                    startAction = { MiuixPrefIcon(MiuixIcons.HorizontalSplit) },
                    onClick = { showQuickActions = false; onSwitchToClassic() },
                )
                ArrowPreference(
                    title = stringResource(R.string.fa_nav_settings),
                    startAction = { MiuixPrefIcon(MiuixIcons.Settings) },
                    onClick = { showQuickActions = false; onOpenSettings() },
                )
                ArrowPreference(
                    title = stringResource(R.string.fa_link_about_forkalloy),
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
    uiPrefs: ForkAlloyUiPreferences,
    liteActive: Boolean,
    isDark: Boolean,
    railExpanded: Boolean,
    scrollState: ScrollState,
    scrollsWithPage: Boolean,
    shape: Shape,
    onToggleRail: () -> Unit,
    onOpenWallpaper: () -> Unit,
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
                customSlot = uiPrefs.activeCustomSlot(isDark),
                customRevision = uiPrefs.activeWallpaperRevision(isDark),
                crop = uiPrefs.activeWallpaperCrop(isDark),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.28f
                        scaleY = 1.28f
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

        // Top-right wallpaper picker & rail collapse/expand pill buttons (Aster signature affordances).
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!liteActive) {
                IconButton(
                    onClick = onOpenWallpaper,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.24f)),
                ) {
                    Icon(
                        imageVector = MiuixIcons.Photos,
                        contentDescription = stringResource(R.string.fa_cd_wallpaper),
                        modifier = Modifier.size(19.dp),
                        tint = Color.White,
                    )
                }
            }
            IconButton(
                onClick = onToggleRail,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.24f)),
            ) {
                Icon(
                    imageVector = MiuixIcons.Sidebar,
                    contentDescription = stringResource(if (railExpanded) R.string.fa_cd_collapse_rail else R.string.fa_cd_expand_rail),
                    modifier = Modifier.size(20.dp),
                    tint = Color.White,
                )
            }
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
                        text = stringResource(if (active) R.string.fa_status_active else R.string.fa_status_preview),
                        style = MiuixTheme.textStyles.title4,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(if (active) R.string.fa_status_lsposed_connected else R.string.fa_status_activate_prompt),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onOpenTools, modifier = Modifier.size(42.dp)) {
                    Icon(
                        imageVector = MiuixIcons.More,
                        contentDescription = stringResource(R.string.fa_quick_actions),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiuixSceneStatusColumn(
                    title = stringResource(R.string.fa_label_module),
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
                    title = stringResource(R.string.fa_label_lsposed),
                    value = when {
                        serviceApiVersion != null -> "API v$serviceApiVersion"
                        active -> stringResource(R.string.fa_state_connected)
                        else -> stringResource(R.string.fa_state_inactive)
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
    val greetingHour = remember { LocalTime.now().hour }
    val greeting = stringResource(timeGreetingResForHour(greetingHour))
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
            text = stringResource(R.string.fa_subtitle_patch_manager),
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
                    text = if (modifiedPackages.size == 1) {
                        stringResource(R.string.fa_cta_force_stop_one)
                    } else {
                        stringResource(R.string.fa_cta_force_stop_many, modifiedPackages.size)
                    },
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
                    text = if (installedCount > 0) {
                        stringResource(R.string.fa_cta_manage_installed, installedCount)
                    } else {
                        stringResource(R.string.fa_cta_browse_supported)
                    },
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
                label = stringResource(R.string.fa_stat_installed_apps),
                count = installedCount,
                subtitle = stringResource(R.string.fa_stat_of_supported, appPatchConfigurations.size),
                onClick = onOpenInstalledApps,
                modifier = Modifier.weight(1f),
            )
            MiuixStatCountCard(
                label = stringResource(R.string.fa_stat_total_patches),
                count = totalPatches,
                subtitle = stringResource(R.string.fa_stat_runtime_hooks),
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
                title = stringResource(R.string.fa_link_docs_title),
                summary = "github.com/HiwaYoshihiro/ForkAlloy",
                startAction = { MiuixPrefIcon(MiuixIcons.Help) },
                onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy#readme") },
            )
            ArrowPreference(
                title = stringResource(R.string.fa_link_about_credits),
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
    val layoutLabel = stringResource(uiPrefs.homeLayout.labelRes)
    val fontLabel = stringResource(uiPrefs.fontStyle.labelRes)
    val modeLabel = stringResource(if (liteActive) R.string.fa_render_mode_lite_short else R.string.fa_render_mode_standard_short)
    val renderSummary = "Miuix ($layoutLabel) · $fontLabel · $modeLabel"

    Card(Modifier.fillMaxWidth()) {
        BasicComponent(
            title = stringResource(R.string.fa_info_module_version),
            summary = "v$versionLabel · $buildStamp",
            startAction = { MiuixPrefIcon(MiuixIcons.Layers) },
        )
        BasicComponent(
            title = stringResource(R.string.fa_info_device_model),
            summary = device,
            startAction = { MiuixPrefIcon(MiuixIcons.Phone) },
        )
        BasicComponent(
            title = stringResource(R.string.fa_info_system_env),
            summary = androidLabel,
            startAction = { MiuixPrefIcon(MiuixIcons.All) },
        )
        BasicComponent(
            title = stringResource(R.string.fa_info_interface_engine),
            summary = if (serviceActive) {
                "$renderSummary · ${stringResource(R.string.fa_engine_lsposed_ok)}"
            } else {
                renderSummary
            },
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
    restartBannerDismissed: Boolean = false,
    versionLabel: String,
    buildStamp: String,
    uiPrefs: ForkAlloyUiPreferences,
    liteActive: Boolean,
    isDark: Boolean,
    bottomPadding: Dp,
    onToggleDark: () -> Unit,
    onRefreshInstalled: () -> Unit,
    onDismissRestartBanner: () -> Unit = {},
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
                        Icon(MiuixIcons.Refresh, contentDescription = stringResource(R.string.fa_cd_refresh), tint = MiuixTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = onToggleDark) {
                        Icon(MiuixIcons.Theme, contentDescription = stringResource(R.string.fa_cd_toggle_theme), tint = MiuixTheme.colorScheme.onSurface)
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
                                text = stringResource(if (active) R.string.fa_status_working else R.string.fa_status_preview),
                                style = MiuixTheme.textStyles.title2,
                                fontWeight = FontWeight.Bold,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = when {
                                    serviceApiVersion != null -> stringResource(
                                        R.string.fa_status_lsposed_api_version,
                                        serviceApiVersion,
                                        BuildConfig.VERSION_NAME,
                                    )
                                    active -> stringResource(R.string.fa_status_lsposed_active_version, BuildConfig.VERSION_NAME)
                                    else -> stringResource(R.string.fa_status_activate_prompt)
                                },
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(if (liteActive) R.string.fa_status_lsposed_lite else R.string.fa_status_lsposed_module),
                                style = MiuixTheme.textStyles.footnote1,
                                fontWeight = FontWeight.Medium,
                                color = statusAccent,
                            )
                        }
                    }
                }
            }

            if (modifiedPackages.isNotEmpty() && !restartBannerDismissed) {
                item(key = "ksu-modified-banner", contentType = "banner") {
                    val firstPkg = modifiedPackages.first()
                    MiuixPendingRestartCard(
                        title = if (modifiedPackages.size == 1) {
                            stringResource(R.string.fa_pending_restart_one)
                        } else {
                            stringResource(R.string.fa_pending_restart_many, modifiedPackages.size)
                        },
                        subtitle = stringResource(R.string.fa_pending_restart_subtitle),
                        actionLabel = stringResource(R.string.fa_action_app_info),
                        onAction = { openAndroidAppInfo(context, firstPkg) },
                        onDismiss = onDismissRestartBanner,
                    )
                }
            }

            item(key = "ksu-stats", contentType = "stats-row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MiuixStatCountCard(
                        label = stringResource(R.string.fa_stat_installed_apps),
                        count = installedCount,
                        subtitle = stringResource(R.string.fa_stat_of_supported, appPatchConfigurations.size),
                        onClick = onOpenInstalledApps,
                        modifier = Modifier.weight(1f),
                    )
                    MiuixStatCountCard(
                        label = stringResource(R.string.fa_stat_total_patches),
                        count = totalPatches,
                        subtitle = stringResource(R.string.fa_stat_runtime_hooks),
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
                        title = stringResource(R.string.fa_link_docs_title),
                        summary = "github.com/HiwaYoshihiro/ForkAlloy",
                        startAction = { MiuixPrefIcon(MiuixIcons.Help) },
                        onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy#readme") },
                    )
                    ArrowPreference(
                        title = stringResource(R.string.fa_link_about_forkalloy),
                        summary = stringResource(R.string.fa_link_about_summary),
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
    restartBannerDismissed: Boolean = false,
    serviceInfo: ForkAlloyServiceInfo? = null,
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
    val availCount = (appPatchConfigurations.size - nonNullInstalled.size).coerceAtLeast(0)
    val filterCounts = listOf(
        0 to stringResource(R.string.fa_filter_all_count, appPatchConfigurations.size),
        1 to stringResource(R.string.fa_filter_installed_count, nonNullInstalled.size),
        2 to stringResource(R.string.fa_filter_available_count, availCount),
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = stringResource(R.string.fa_nav_apps),
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = onToggleLayout) {
                        Icon(
                            imageVector = if (gridLayout) MiuixIcons.ListView else MiuixIcons.GridView,
                            contentDescription = stringResource(if (gridLayout) R.string.fa_cd_list_view else R.string.fa_cd_grid_view),
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = { showSortSheet = true }) {
                        Icon(MiuixIcons.Sort, contentDescription = stringResource(R.string.fa_cd_sort_apps), tint = MiuixTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = onRefreshInstalled) {
                        Icon(MiuixIcons.Refresh, contentDescription = stringResource(R.string.fa_cd_refresh), tint = MiuixTheme.colorScheme.onSurface)
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .imePadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(top = 8.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextField(
                    state = searchState,
                    label = stringResource(R.string.fa_search_apps_hint),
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
                                    contentDescription = stringResource(R.string.fa_cd_clear),
                                    modifier = Modifier.size(18.dp),
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )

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

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .scrollEndHaptic()
                    .overScrollVertical()
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .padding(horizontal = 12.dp),
                contentPadding = PaddingValues(
                    top = 4.dp,
                    bottom = bottomPadding + 20.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (modifiedPackages.isNotEmpty() && !restartBannerDismissed) {
                    item(key = "apps-modified", contentType = "banner") {
                        val firstPkg = modifiedPackages.first()
                        val firstName = remember(firstPkg) {
                            appPatchConfigurations.find { it.packageName == firstPkg }?.appName ?: firstPkg
                        }
                        MiuixPendingRestartCard(
                            title = if (modifiedPackages.size == 1) {
                                stringResource(R.string.fa_pending_restart_named, firstName)
                            } else {
                                stringResource(R.string.fa_pending_restart_many, modifiedPackages.size)
                            },
                            subtitle = stringResource(R.string.fa_pending_restart_subtitle),
                            actionLabel = stringResource(R.string.fa_action_app_info),
                            onAction = { openAndroidAppInfo(context, firstPkg) },
                            onDismiss = onClearModified,
                        )
                    }
                }

                if (displayedApps.isEmpty() && patchMatches.isEmpty()) {
                    item(key = "apps-empty", contentType = "empty") {
                        Card(Modifier.fillMaxWidth()) {
                            BasicComponent(
                                title = stringResource(R.string.fa_empty_no_apps_title),
                                summary = if (query.isNotEmpty()) {
                                    stringResource(R.string.fa_empty_no_apps_query)
                                } else {
                                    stringResource(R.string.fa_empty_no_apps_filter, appPatchConfigurations.size)
                                },
                                onClick = {
                                    searchState.clearText()
                                    onFilterIndexChange(0)
                                },
                            )
                        }
                    }
                } else if (gridLayout && displayedApps.isNotEmpty()) {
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
                                    unscoped = serviceInfo != null && info.packageName !in serviceInfo.scope,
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
                            unscoped = serviceInfo != null && info.packageName !in serviceInfo.scope,
                            onClick = { onOpenApp(info, null) },
                        )
                    }
                }

                if (patchMatches.isNotEmpty()) {
                    item(key = "patch-matches-header", contentType = "header") {
                        Text(
                            text = stringResource(R.string.fa_matching_patches_header, patchMatches.size),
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
    }

    OverlayBottomSheet(
        show = showSortSheet,
        title = stringResource(R.string.fa_sort_apps_title),
        onDismissRequest = { showSortSheet = false },
    ) {
        Card(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            ForkAlloyCatalogSort.entries.forEach { mode ->
                BasicComponent(
                    title = stringResource(mode.labelRes),
                    endActions = {
                        if (mode == sortMode) {
                            Icon(
                                MiuixIcons.Ok,
                                contentDescription = stringResource(R.string.fa_cd_selected),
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
    unscoped: Boolean = false,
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
                    modifiedInSession -> MiuixTagPill(stringResource(R.string.fa_pill_edited), Color(0xFFD97706), maxWidth = 104.dp)
                    unscoped && isInstalled -> MiuixTagPill(stringResource(R.string.fa_scope_pill_off), Color(0xFFD97706), maxWidth = 104.dp)
                    installedVersion != null -> MiuixTagPill("v${shortVersion(installedVersion)}", MiuixTheme.colorScheme.primary, maxWidth = 104.dp)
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
    unscoped: Boolean = false,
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
                    modifiedInSession -> MiuixTagPill(stringResource(R.string.fa_pill_edited), Color(0xFFD97706))
                    unscoped && isInstalled -> MiuixTagPill(stringResource(R.string.fa_scope_pill_off), Color(0xFFD97706))
                    isInstalled -> MiuixTagPill(stringResource(R.string.fa_pill_on), MiuixTheme.colorScheme.primary)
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
                text = when {
                    installedVersion != null -> "v${shortVersion(installedVersion)} · $count"
                    count == 1 -> stringResource(R.string.fa_patch_count_one)
                    else -> stringResource(R.string.fa_patch_count_many, count)
                },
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
    serviceInfo: ForkAlloyServiceInfo? = null,
    isModifiedInSession: Boolean = false,
    onPackageModified: ((String) -> Unit)? = null,
    onRefreshServiceInfo: () -> Unit = {},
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
    val canEdit = service != null && remotePrefs != null
    val readOnlyMsg = stringResource(R.string.fa_detail_preview_readonly)
    val scopeApprovedTemplate = stringResource(R.string.fa_scope_request_approved)
    val scopeFailedMsg = stringResource(R.string.fa_scope_request_failed)
    var scopeBusy by remember(info.packageName) { mutableStateOf(false) }

    val markModified = remember(info.packageName) {
        {
            localModified = true
            currentOnModified?.invoke(info.packageName)
            Unit
        }
    }
    val setPatch: (String, Boolean) -> Unit = remember(info.packageName, states, appContext, canEdit) {
        { name, enabled ->
            val prefs = currentRemotePrefs
            if (prefs == null) {
                Toast.makeText(context, readOnlyMsg, Toast.LENGTH_SHORT).show()
            } else {
                states[name] = enabled
                prefs.edit().putBoolean(name, enabled).apply()
                markModified()
                vibrateTick(appContext)
            }
        }
    }
    fun setAll(enabled: Boolean) {
        val prefs = currentRemotePrefs
        if (prefs == null) {
            Toast.makeText(context, readOnlyMsg, Toast.LENGTH_SHORT).show()
            return
        }
        val editor = prefs.edit()
        patches.forEach { p ->
            states[p.name] = enabled
            editor.putBoolean(p.name, enabled)
        }
        editor.apply()
        markModified()
        vibrateTick(appContext)
    }
    fun restoreDefaults() {
        val prefs = currentRemotePrefs
        if (prefs == null) {
            Toast.makeText(context, readOnlyMsg, Toast.LENGTH_SHORT).show()
            return
        }
        val editor = prefs.edit()
        patches.forEach { p ->
            states[p.name] = p.use
            editor.putBoolean(p.name, p.use)
        }
        editor.apply()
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

    val showPending = canEdit && (localModified || isModifiedInSession)
    LaunchedEffect(highlightPatch, patches) {
        if (!highlightPatch.isNullOrBlank()) {
            val idx = patches.indexOfFirst { it.name.equals(highlightPatch, ignoreCase = true) }
            if (idx >= 0) {
                filterIndex = 0
                searchState.clearText()
                val headerCount = 1 + (if (!canEdit) 1 else 0) + (if (showPending) 1 else 0) + (if (patches.size >= 6) 1 else 0) + (if (patches.size >= 4) 1 else 0)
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
                        Icon(MiuixIcons.Back, contentDescription = stringResource(R.string.fa_cd_back), tint = MiuixTheme.colorScheme.onSurface)
                    }
                },
                actions = {
                    IconButton(onClick = { showDetailsSheet = true }) {
                        Icon(MiuixIcons.Info, contentDescription = stringResource(R.string.fa_action_app_info), tint = MiuixTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = { showBulkSheet = true }) {
                        Icon(MiuixIcons.More, contentDescription = stringResource(R.string.fa_cd_actions), tint = MiuixTheme.colorScheme.onSurface)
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
                                        text = stringResource(R.string.fa_detail_enabled_ratio, enabledCount, patches.size),
                                        style = MiuixTheme.textStyles.headline1,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                    if (service == null) MiuixTagPill(stringResource(R.string.fa_state_preview_pill), Color(0xFFD97706))
                                }
                                Text(
                                    text = if (isInstalled) {
                                        "v$installedVersion · ${stringResource(info.dexSource.displayLabelRes())}"
                                    } else {
                                        stringResource(R.string.fa_detail_not_installed_pkg, info.packageName)
                                    },
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (isInstalled || serviceInfo != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (isInstalled) {
                                    TextButton(
                                        text = stringResource(R.string.fa_action_launch_app),
                                        onClick = { openLaunchableApp(context, info.packageName) },
                                    )
                                    TextButton(
                                        text = stringResource(R.string.fa_action_app_info),
                                        onClick = { openAndroidAppInfo(context, info.packageName) },
                                    )
                                }
                                if (serviceInfo != null) {
                                    val inScope = info.packageName in serviceInfo.scope
                                    TextButton(
                                        text = stringResource(if (inScope) R.string.fa_scope_remove else R.string.fa_scope_request),
                                        enabled = !scopeBusy,
                                        onClick = {
                                            scopeBusy = true
                                            if (inScope) {
                                                SettingApplication.removeScopeFor(info.packageName)
                                                scopeBusy = false
                                                onRefreshServiceInfo()
                                            } else {
                                                SettingApplication.requestScopeFor(info.packageName) { approved, err ->
                                                    scopeBusy = false
                                                    onRefreshServiceInfo()
                                                    Toast.makeText(
                                                        context,
                                                        if (approved) String.format(scopeApprovedTemplate, info.appName)
                                                        else (err ?: scopeFailedMsg),
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            }
                                        },
                                    )
                                }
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

            if (!canEdit) {
                item(key = "detail-preview-banner", contentType = "banner") {
                    val amber = Color(0xFFD97706)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.defaultColors(color = amber.copy(alpha = 0.12f)),
                    ) {
                        BasicComponent(
                            title = stringResource(R.string.fa_status_preview),
                            summary = readOnlyMsg,
                            startAction = { MiuixPrefIcon(MiuixIcons.Lock, tint = amber) },
                        )
                    }
                }
            }

            if (showPending) {
                item(key = "detail-pending", contentType = "banner") {
                    MiuixPendingRestartCard(
                        title = stringResource(R.string.fa_detail_force_stop_title),
                        subtitle = if (isInstalled) {
                            stringResource(R.string.fa_detail_changes_saved_installed, info.appName)
                        } else {
                            stringResource(R.string.fa_detail_changes_saved_uninstalled, info.appName)
                        },
                        actionLabel = stringResource(if (isInstalled) R.string.fa_action_app_info else R.string.fa_action_ok),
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
                        label = stringResource(R.string.fa_detail_filter_hint, patches.size),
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
                                    Icon(MiuixIcons.Clear, contentDescription = stringResource(R.string.fa_cd_clear), modifier = Modifier.size(18.dp))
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
                        MiuixFilterChip(stringResource(R.string.fa_filter_all_count, patches.size), filterIndex == 0) { filterIndex = 0 }
                        MiuixFilterChip(stringResource(R.string.fa_detail_chip_on, enabledCount), filterIndex == 1) { filterIndex = 1 }
                        MiuixFilterChip(stringResource(R.string.fa_detail_chip_off, patches.size - enabledCount), filterIndex == 2) { filterIndex = 2 }
                    }
                }
            }

            if (filteredPatches.isEmpty()) {
                item(key = "detail-empty", contentType = "empty") {
                    Card(Modifier.fillMaxWidth()) {
                        BasicComponent(
                            title = stringResource(R.string.fa_detail_empty_title),
                            summary = stringResource(R.string.fa_detail_empty_summary),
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
                        enabled = canEdit,
                        checkedProvider = { states[patch.name] ?: patch.use },
                        onToggle = setPatch,
                        onInspect = { inspectedPatch = it },
                    )
                }
            }

            item(key = "detail-footer", contentType = "footer") {
                Text(
                    text = if (service == null) {
                        stringResource(R.string.fa_detail_preview_footer, info.appName)
                    } else {
                        stringResource(R.string.force_stop_to_apply_summary)
                    },
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }

        OverlayBottomSheet(
            show = showBulkSheet,
            title = stringResource(R.string.fa_detail_actions_title),
            onDismissRequest = { showBulkSheet = false },
        ) {
            Card(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
                ArrowPreference(
                    title = stringResource(R.string.fa_detail_enable_all),
                    enabled = canEdit,
                    startAction = { MiuixPrefIcon(MiuixIcons.Ok) },
                    onClick = { showBulkSheet = false; setAll(true) },
                )
                ArrowPreference(
                    title = stringResource(R.string.fa_detail_restore_defaults),
                    enabled = canEdit,
                    startAction = { MiuixPrefIcon(MiuixIcons.Reset) },
                    onClick = { showBulkSheet = false; confirmBulkAction = "reset" },
                )
                if (isInstalled) {
                    ArrowPreference(
                        title = stringResource(R.string.fa_action_launch_app),
                        startAction = { MiuixPrefIcon(MiuixIcons.All) },
                        onClick = { showBulkSheet = false; openLaunchableApp(context, info.packageName) },
                    )
                    ArrowPreference(
                        title = stringResource(R.string.fa_detail_open_app_info),
                        startAction = { MiuixPrefIcon(MiuixIcons.Info) },
                        onClick = { showBulkSheet = false; openAndroidAppInfo(context, info.packageName) },
                    )
                }
                ArrowPreference(
                    title = stringResource(R.string.fa_detail_disable_all),
                    enabled = canEdit,
                    startAction = { MiuixPrefIcon(MiuixIcons.Close) },
                    onClick = { showBulkSheet = false; confirmBulkAction = "disable" },
                )
            }
        }

        OverlayDialog(
            show = confirmBulkAction != null,
            title = stringResource(if (confirmBulkAction == "disable") R.string.fa_dialog_disable_all_title else R.string.fa_dialog_restore_title),
            summary = if (confirmBulkAction == "disable") {
                stringResource(R.string.fa_dialog_disable_all_summary, patches.size, info.appName)
            } else {
                stringResource(R.string.fa_dialog_restore_summary, info.appName)
            },
            onDismissRequest = { confirmBulkAction = null },
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(
                    text = stringResource(R.string.fa_action_cancel),
                    onClick = { confirmBulkAction = null },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = stringResource(if (confirmBulkAction == "disable") R.string.fa_detail_disable_all else R.string.fa_action_restore),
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
            title = detail?.name ?: stringResource(R.string.fa_sheet_patch_details),
            onDismissRequest = { inspectedPatch = null },
        ) {
            if (detail != null) {
                val active = states[detail.name] ?: detail.use
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Card(Modifier.fillMaxWidth()) {
                        SwitchPreference(
                            title = stringResource(R.string.fa_sheet_enabled_for, info.appName),
                            checked = active,
                            enabled = canEdit,
                            onCheckedChange = { setPatch(detail.name, it) },
                        )
                        BasicComponent(
                            title = stringResource(R.string.fa_sheet_default_state),
                            summary = stringResource(if (detail.use) R.string.fa_sheet_default_on else R.string.fa_sheet_default_off),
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
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Card(Modifier.fillMaxWidth()) {
                    BasicComponent(title = stringResource(R.string.fa_sheet_package), summary = info.packageName)
                    BasicComponent(
                        title = stringResource(R.string.fa_sheet_status),
                        summary = if (isInstalled) {
                            stringResource(R.string.fa_sheet_status_installed, installedVersion.orEmpty())
                        } else {
                            stringResource(R.string.fa_sheet_status_not_installed)
                        },
                    )
                    BasicComponent(title = stringResource(R.string.fa_sheet_enabled_patches), summary = "$enabledCount / ${patches.size}")
                    BasicComponent(title = stringResource(R.string.fa_sheet_dex_loader), summary = stringResource(info.dexSource.displayLabelRes()))
                    BasicComponent(
                        title = stringResource(R.string.fa_sheet_lsposed_service),
                        summary = stringResource(if (service != null) R.string.fa_state_connected else R.string.fa_sheet_lsposed_preview),
                    )
                    if (serviceInfo != null) {
                        val inScope = info.packageName in serviceInfo.scope
                        BasicComponent(
                            title = stringResource(R.string.fa_scope_title),
                            summary = stringResource(if (inScope) R.string.fa_scope_active else R.string.fa_scope_missing),
                        )
                    }
                }
                if (isInstalled) {
                    RootAppReportInlineCard(packageName = info.packageName)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TextButton(
                            text = stringResource(R.string.fa_action_launch_app),
                            onClick = {
                                showDetailsSheet = false
                                openLaunchableApp(context, info.packageName)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = {
                                showDetailsSheet = false
                                openAndroidAppInfo(context, info.packageName)
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) {
                            Text(stringResource(R.string.fa_detail_open_app_info), color = MiuixTheme.colorScheme.onPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiuixSettingsTab(
    service: XposedService?,
    serviceInfo: ForkAlloyServiceInfo? = null,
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
    onOpenWallpaper: () -> Unit,
    onOpenDiagnostics: () -> Unit = {},
    onOpenAbout: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestUiPrefs by rememberUpdatedState(uiPrefs)
    val latestService by rememberUpdatedState(service)
    val latestOnUpdatePrefs by rememberUpdatedState(onUpdatePrefs)
    val exportedTemplate = stringResource(R.string.fa_backup_exported)
    val exportFailedMsg = stringResource(R.string.fa_backup_export_failed)
    val importedTemplate = stringResource(R.string.fa_backup_imported)
    val importFailedMsg = stringResource(R.string.fa_backup_import_failed)

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val exported = ForkAlloyConfigBackup.exportWithSummary(
                            store = XposedPreferenceStoreAdapter(latestService),
                            uiPrefs = latestUiPrefs,
                        )
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(exported.json.toByteArray(Charsets.UTF_8))
                        } ?: error("Cannot open output stream")
                        exported.appCount
                    }
                }
                result.onSuccess { count ->
                    Toast.makeText(context, String.format(exportedTemplate, count), Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, exportFailedMsg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                            it.readText()
                        } ?: error("Cannot read backup")
                        ForkAlloyConfigBackup.importJson(
                            json = text,
                            store = XposedPreferenceStoreAdapter(latestService),
                            baseUiPrefs = latestUiPrefs,
                        )
                    }
                }
                result.onSuccess { res ->
                    res.restoredUiPrefs?.let { latestOnUpdatePrefs(it) }
                    Toast.makeText(
                        context,
                        String.format(importedTemplate, res.restoredPackages.size, res.restoredEntryCount),
                        Toast.LENGTH_SHORT,
                    ).show()
                }.onFailure {
                    Toast.makeText(context, importFailedMsg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val scrollBehavior = MiuixScrollBehavior()

    val homeLayoutLabels = ForkAlloyHomeLayout.entries.map { stringResource(it.labelRes) }
    val fontLabels = ForkAlloyFontStyle.entries.map { stringResource(it.labelRes) }
    val themeLabels = ForkAlloyThemeMode.entries.map { stringResource(it.labelRes) }
    val accentLabels = ForkAlloyAccentPresets.map { stringResource(it.labelRes) }
    val perfLabels = ForkAlloyPerformanceMode.entries.map { stringResource(it.labelRes) }
    val catalogLayoutLabels = listOf(
        stringResource(R.string.fa_catalog_list),
        stringResource(R.string.fa_catalog_grid),
    )

    val selectedAccentIndex = remember(uiPrefs.accentArgb) {
        ForkAlloyAccentPresets.indexOfFirst { it.argb == uiPrefs.accentArgb }.takeIf { it >= 0 } ?: 0
    }
    val performanceSummary = stringResource(
        when (uiPrefs.performanceMode) {
            ForkAlloyPerformanceMode.Auto -> when {
                powerSaveMode -> R.string.fa_perf_summary_auto_battery
                deviceLowEnd -> R.string.fa_perf_summary_auto_lowend
                else -> R.string.fa_perf_summary_auto_std
            }
            ForkAlloyPerformanceMode.Lite -> R.string.fa_perf_summary_lite
            ForkAlloyPerformanceMode.Quality -> R.string.fa_perf_summary_quality
        },
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = stringResource(R.string.fa_nav_settings),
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
                        title = stringResource(R.string.fa_sheet_lsposed_service),
                        summary = stringResource(
                            if (service != null) R.string.fa_settings_lsposed_active_summary
                            else R.string.module_not_activated_summary,
                        ),
                        startAction = { MiuixPrefIcon(if (service != null) MiuixIcons.Ok else MiuixIcons.Lock) },
                        endActions = {
                            MiuixTagPill(
                                text = when {
                                    serviceApiVersion != null -> "API v$serviceApiVersion"
                                    service != null -> stringResource(R.string.fa_state_active_pill)
                                    else -> stringResource(R.string.fa_state_preview_pill)
                                },
                                color = if (service != null) MiuixTheme.colorScheme.primary else Color(0xFFD97706),
                            )
                        },
                    )
                    SwitchPreference(
                        title = stringResource(R.string.hide_icon_title),
                        summary = stringResource(R.string.hide_icon_summary),
                        startAction = { MiuixPrefIcon(MiuixIcons.Hide) },
                        checked = isIconHidden,
                        onCheckedChange = onHideIconChange,
                    )
                    SwitchPreference(
                        title = stringResource(R.string.disable_auto_check_update_title),
                        summary = stringResource(R.string.fa_settings_disable_auto_update_summary),
                        startAction = { MiuixPrefIcon(MiuixIcons.Update) },
                        checked = uiPrefs.disableAutoCheckUpdate,
                        onCheckedChange = { onUpdatePrefs(uiPrefs.copy(disableAutoCheckUpdate = it)) },
                    )
                    ArrowPreference(
                        title = stringResource(R.string.fa_action_check_updates),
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
                        title = stringResource(R.string.fa_settings_home_layout),
                        summary = stringResource(uiPrefs.homeLayout.summaryRes),
                        items = homeLayoutLabels,
                        selectedIndex = ForkAlloyHomeLayout.entries.indexOf(uiPrefs.homeLayout),
                        startAction = { MiuixPrefIcon(MiuixIcons.Sidebar) },
                        onSelectedIndexChange = { idx ->
                            val picked = ForkAlloyHomeLayout.entries.getOrElse(idx) { ForkAlloyHomeLayout.Panorama }
                            onUpdatePrefs(uiPrefs.copy(homeLayout = picked))
                        },
                    )
                    if (uiPrefs.homeLayout == ForkAlloyHomeLayout.Panorama) {
                        ArrowPreference(
                            title = stringResource(R.string.fa_wallpaper_title),
                            summary = wallpaperSummaryLabel(uiPrefs),
                            startAction = { MiuixPrefIcon(MiuixIcons.Photos) },
                            onClick = onOpenWallpaper,
                        )
                    }
                    OverlayDropdownPreference(
                        title = stringResource(R.string.fa_settings_typography),
                        summary = stringResource(R.string.fa_settings_typography_summary),
                        items = fontLabels,
                        selectedIndex = ForkAlloyFontStyle.entries.indexOf(uiPrefs.fontStyle),
                        startAction = { MiuixPrefIcon(MiuixIcons.Translate) },
                        onSelectedIndexChange = { idx ->
                            val picked = ForkAlloyFontStyle.entries.getOrElse(idx) { ForkAlloyFontStyle.HarmonyOs }
                            onUpdatePrefs(uiPrefs.copy(fontStyle = picked))
                        },
                    )
                    OverlayDropdownPreference(
                        title = stringResource(R.string.fa_settings_theme),
                        summary = stringResource(R.string.fa_settings_theme_summary),
                        items = themeLabels,
                        selectedIndex = ForkAlloyThemeMode.entries.indexOf(uiPrefs.themeMode),
                        startAction = { MiuixPrefIcon(MiuixIcons.Theme) },
                        onSelectedIndexChange = { idx ->
                            val picked = ForkAlloyThemeMode.entries.getOrElse(idx) { ForkAlloyThemeMode.System }
                            onUpdatePrefs(uiPrefs.copy(themeMode = picked))
                        },
                    )
                    OverlayDropdownPreference(
                        title = stringResource(R.string.fa_settings_accent),
                        summary = stringResource(R.string.fa_settings_accent_summary),
                        items = accentLabels,
                        selectedIndex = selectedAccentIndex,
                        startAction = { MiuixPrefIcon(MiuixIcons.Photos) },
                        onSelectedIndexChange = { idx ->
                            val argb = ForkAlloyAccentPresets.getOrElse(idx) { ForkAlloyAccentPresets.first() }.argb
                            onUpdatePrefs(uiPrefs.copy(accentArgb = argb))
                        },
                    )
                    OverlayDropdownPreference(
                        title = stringResource(R.string.fa_settings_rendering),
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
                        title = stringResource(R.string.fa_settings_catalog_layout),
                        summary = stringResource(R.string.fa_settings_catalog_layout_summary),
                        items = catalogLayoutLabels,
                        selectedIndex = if (uiPrefs.gridLayout) 1 else 0,
                        startAction = { MiuixPrefIcon(if (uiPrefs.gridLayout) MiuixIcons.GridView else MiuixIcons.ListView) },
                        onSelectedIndexChange = { idx ->
                            onUpdatePrefs(uiPrefs.copy(gridLayout = idx == 1))
                        },
                    )
                    SwitchPreference(
                        title = stringResource(R.string.fa_settings_installed_first),
                        summary = stringResource(R.string.fa_settings_installed_first_summary),
                        startAction = { MiuixPrefIcon(MiuixIcons.Sort) },
                        checked = uiPrefs.installedFirst,
                        onCheckedChange = { onUpdatePrefs(uiPrefs.withInstalledFirst(it)) },
                    )
                    ArrowPreference(
                        title = stringResource(R.string.fa_settings_scan_packages),
                        summary = stringResource(R.string.fa_settings_scan_summary, installedCount, appPatchConfigurations.size),
                        startAction = { MiuixPrefIcon(MiuixIcons.Refresh) },
                        onClick = onRefreshInstalled,
                    )
                }
            }

            // Card 4: Backup & Diagnostics
            item(key = "miuix-settings-backup-diag", contentType = "settings-card") {
                Card(Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = stringResource(R.string.fa_backup_export),
                        summary = stringResource(R.string.fa_backup_export_summary),
                        startAction = { MiuixPrefIcon(MiuixIcons.Download) },
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                            exportBackupLauncher.launch("forkalloy-backup-$stamp.json")
                        },
                    )
                    ArrowPreference(
                        title = stringResource(R.string.fa_backup_import),
                        summary = stringResource(R.string.fa_backup_import_summary),
                        startAction = { MiuixPrefIcon(MiuixIcons.Reset) },
                        onClick = {
                            importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                    )
                    ArrowPreference(
                        title = stringResource(R.string.fa_diag_title),
                        summary = if (serviceInfo != null) {
                            stringResource(
                                R.string.fa_diag_connected_summary,
                                serviceInfo.frameworkName,
                                serviceInfo.scope.size,
                                serviceInfo.runningTargets.size,
                            )
                        } else {
                            stringResource(R.string.fa_diag_summary)
                        },
                        startAction = { MiuixPrefIcon(MiuixIcons.Layers) },
                        onClick = onOpenDiagnostics,
                    )
                }
            }

            // Card 4: About (KernelSU bottom-row style)
            item(key = "miuix-settings-about", contentType = "settings-card") {
                Card(Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = stringResource(R.string.fa_nav_about),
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
                title = stringResource(R.string.fa_nav_about),
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(MiuixIcons.Back, contentDescription = stringResource(R.string.fa_cd_back), tint = MiuixTheme.colorScheme.onSurface)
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
                            MiuixTagPill(stringResource(R.string.fa_about_apps_pill, appPatchConfigurations.size), MiuixTheme.colorScheme.primary)
                            MiuixTagPill(stringResource(R.string.fa_about_patches_pill, totalPatches), MiuixTheme.colorScheme.primary)
                            MiuixTagPill(
                                if (service != null) "LSPOSED" else stringResource(R.string.fa_state_preview_pill),
                                if (service != null) Color(0xFF28A745) else Color(0xFFD97706),
                            )
                        }
                    }
                }
            }

            item(key = "miuix-about-resources", contentType = "about-card") {
                Card(Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = stringResource(R.string.fa_about_repo_title),
                        summary = "github.com/HiwaYoshihiro/ForkAlloy",
                        startAction = { MiuixPrefIcon(MiuixIcons.Link) },
                        onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy#readme") },
                    )
                    ArrowPreference(
                        title = "Morphe Patches",
                        summary = stringResource(R.string.fa_about_morphe_summary),
                        startAction = { MiuixPrefIcon(MiuixIcons.Download) },
                        onClick = { onOpenUrl("https://morphe.software") },
                    )
                    ArrowPreference(
                        title = stringResource(R.string.fa_about_licenses_title),
                        summary = stringResource(R.string.fa_about_licenses_summary),
                        startAction = { MiuixPrefIcon(MiuixIcons.Info) },
                        onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy#credits") },
                    )
                }
            }

            item(key = "miuix-about-credits", contentType = "about-card") {
                Card(Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = "Miuix",
                        summary = stringResource(R.string.fa_about_miuix_summary),
                        startAction = { MiuixPrefIcon(MiuixIcons.Layers) },
                        onClick = { onOpenUrl("https://github.com/compose-miuix-ui/miuix") },
                    )
                    ArrowPreference(
                        title = "Aster & KernelSU",
                        summary = stringResource(R.string.fa_about_aster_summary),
                        startAction = { MiuixPrefIcon(MiuixIcons.Sidebar) },
                        onClick = { onOpenUrl("https://github.com/LyraVoid/Aster") },
                    )
                    ArrowPreference(
                        title = "NexAlloy / ChsBuffer & gnadgnaoh",
                        summary = stringResource(R.string.fa_about_nexalloy_summary),
                        startAction = { MiuixPrefIcon(MiuixIcons.All) },
                        onClick = { onOpenUrl("https://github.com/NexAlloy/NexAlloy") },
                    )
                    ArrowPreference(
                        title = "LSPosed / libxposed",
                        summary = stringResource(R.string.fa_about_lsposed_summary),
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
internal fun MiuixPrefIcon(
    icon: ImageVector,
    tint: Color = MiuixTheme.colorScheme.onSurface,
) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.padding(end = 6.dp).size(22.dp),
        tint = tint,
    )
}

/**
 * `18.6.3.1002251336-release-arm64-v8a` is a build stamp, not a version to read: keep the version
 * part and cap it, so the pill stays a pill and the app name keeps its room in the row.
 */
private fun shortVersion(version: String): String {
    val core = version.substringBefore('-').ifEmpty { version }
    return if (core.length > 14) core.take(14) + "…" else core
}

@Composable
internal fun MiuixTagPill(text: String, color: Color, maxWidth: Dp = Dp.Unspecified) {
    // A version like `18.6.3.1002251336-release-arm64-v8a` used to measure at its full intrinsic
    // width, which left the app name column at almost zero and clipped the row to "…". Cap the pill
    // and let the version ellipsize instead of the name.
    Box(
        modifier = Modifier
            .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier)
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
            overflow = TextOverflow.Ellipsis,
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
    enabled: Boolean = true,
    checkedProvider: () -> Boolean,
    onToggle: (String, Boolean) -> Unit,
    onInspect: (Patch) -> Unit,
) {
    val checked = checkedProvider()
    Card(
        modifier = Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.72f),
        onClick = {
            if (enabled) onToggle(patch.name, !checked) else onInspect(patch)
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                    modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
                ) {
                    Icon(
                        MiuixIcons.Info,
                        contentDescription = stringResource(R.string.fa_cd_details),
                        modifier = Modifier.size(18.dp),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            Switch(
                checked = checked,
                enabled = enabled,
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
                IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                    Icon(MiuixIcons.Close, contentDescription = stringResource(R.string.fa_cd_dismiss), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun wallpaperSummaryLabel(uiPrefs: ForkAlloyUiPreferences): String = when {
    uiPrefs.separateDarkWallpaper && uiPrefs.customLightWallpaperRev > 0L && uiPrefs.customDarkWallpaperRev > 0L ->
        stringResource(R.string.fa_wallpaper_summary_custom_dual)
    uiPrefs.hasCustomWallpaper -> stringResource(R.string.fa_wallpaper_summary_custom)
    else -> stringResource(R.string.fa_wallpaper_summary_default)
}

@Composable
private fun MiuixPanoramaWallpaperSheet(
    show: Boolean,
    uiPrefs: ForkAlloyUiPreferences,
    isDark: Boolean,
    liteActive: Boolean,
    importing: Boolean,
    onDismissRequest: () -> Unit,
    onChooseImage: (ForkAlloyWallpaperSlot) -> Unit,
    onResetSlot: (ForkAlloyWallpaperSlot) -> Unit,
    onSeparateDarkChange: (Boolean) -> Unit,
    onCropChange: (ForkAlloyWallpaperSlot, ForkAlloyWallpaperCrop) -> Unit,
) {
    var editingSlot by rememberSaveable { mutableStateOf(ForkAlloyWallpaperSlot.Light) }
    LaunchedEffect(show) {
        if (show) {
            editingSlot = if (isDark && uiPrefs.separateDarkWallpaper) {
                ForkAlloyWallpaperSlot.Dark
            } else {
                ForkAlloyWallpaperSlot.Light
            }
        }
    }
    LaunchedEffect(uiPrefs.separateDarkWallpaper) {
        if (!uiPrefs.separateDarkWallpaper) {
            editingSlot = ForkAlloyWallpaperSlot.Light
        }
    }

    val storedCrop = uiPrefs.cropFor(editingSlot)
    val slotRevision = uiPrefs.revisionFor(editingSlot)
    var zoom by remember(editingSlot, slotRevision, storedCrop.zoom) { mutableFloatStateOf(storedCrop.zoom) }
    var biasX by remember(editingSlot, slotRevision, storedCrop.biasX) { mutableFloatStateOf(storedCrop.biasX) }
    var biasY by remember(editingSlot, slotRevision, storedCrop.biasY) { mutableFloatStateOf(storedCrop.biasY) }
    val draftCrop = ForkAlloyWallpaperCrop(zoom = zoom, biasX = biasX, biasY = biasY).normalized()

    val slotHasImage = uiPrefs.hasCustomSlot(editingSlot)
    val previewIsDark = if (uiPrefs.separateDarkWallpaper) editingSlot == ForkAlloyWallpaperSlot.Dark else isDark
    val previewCustomSlot = when {
        slotHasImage -> editingSlot
        editingSlot == ForkAlloyWallpaperSlot.Dark && uiPrefs.hasCustomSlot(ForkAlloyWallpaperSlot.Light) -> ForkAlloyWallpaperSlot.Light
        else -> null
    }
    val previewRevision = previewCustomSlot?.let(uiPrefs::revisionFor) ?: 0L
    val previewCrop = if (slotHasImage) draftCrop else previewCustomSlot?.let(uiPrefs::cropFor) ?: ForkAlloyWallpaperCrop.Default

    OverlayBottomSheet(
        show = show,
        title = stringResource(R.string.fa_wallpaper_title),
        onDismissRequest = onDismissRequest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (liteActive) {
                Text(
                    text = stringResource(R.string.fa_wallpaper_lite_hint),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }

            Card(Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .clipToBounds(),
                ) {
                    ForkAlloyWallpaper(
                        isDark = previewIsDark,
                        customSlot = previewCustomSlot,
                        customRevision = previewRevision,
                        crop = previewCrop,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.64f to Color.Transparent,
                                    1f to MiuixTheme.colorScheme.background.copy(alpha = 0.92f),
                                ),
                            ),
                    )
                }
            }

            Card(Modifier.fillMaxWidth()) {
                SwitchPreference(
                    title = stringResource(R.string.fa_wallpaper_separate_dark),
                    summary = stringResource(R.string.fa_wallpaper_separate_dark_summary),
                    checked = uiPrefs.separateDarkWallpaper,
                    enabled = !importing,
                    onCheckedChange = { enabled ->
                        onSeparateDarkChange(enabled)
                        if (enabled && isDark) editingSlot = ForkAlloyWallpaperSlot.Dark
                    },
                )
            }

            if (uiPrefs.separateDarkWallpaper) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MiuixWallpaperSlotButton(
                        label = stringResource(R.string.fa_wallpaper_slot_light),
                        selected = editingSlot == ForkAlloyWallpaperSlot.Light,
                        onClick = { editingSlot = ForkAlloyWallpaperSlot.Light },
                        modifier = Modifier.weight(1f),
                    )
                    MiuixWallpaperSlotButton(
                        label = stringResource(R.string.fa_wallpaper_slot_dark),
                        selected = editingSlot == ForkAlloyWallpaperSlot.Dark,
                        onClick = { editingSlot = ForkAlloyWallpaperSlot.Dark },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            when {
                importing -> {
                    Text(
                        text = stringResource(R.string.fa_wallpaper_importing),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                slotHasImage -> {
                    Card(Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MiuixWallpaperSlider(
                                label = stringResource(R.string.fa_wallpaper_zoom),
                                valueLabel = String.format(Locale.ROOT, "%.2fx", zoom),
                                value = zoom,
                                valueRange = ForkAlloyWallpaperCrop.MIN_ZOOM..ForkAlloyWallpaperCrop.MAX_ZOOM,
                                enabled = !importing,
                                onValueChange = { zoom = it },
                                onValueChangeFinished = { onCropChange(editingSlot, draftCrop) },
                            )
                            MiuixWallpaperSlider(
                                label = stringResource(R.string.fa_wallpaper_horizontal),
                                valueLabel = "${(biasX * 100f).roundToInt()}%",
                                value = biasX,
                                valueRange = -1f..1f,
                                enabled = !importing,
                                onValueChange = { biasX = it },
                                onValueChangeFinished = { onCropChange(editingSlot, draftCrop) },
                            )
                            MiuixWallpaperSlider(
                                label = stringResource(R.string.fa_wallpaper_vertical),
                                valueLabel = "${(biasY * 100f).roundToInt()}%",
                                value = biasY,
                                valueRange = -1f..1f,
                                enabled = !importing,
                                onValueChange = { biasY = it },
                                onValueChangeFinished = { onCropChange(editingSlot, draftCrop) },
                            )
                        }
                    }
                }
                else -> {
                    Text(
                        text = stringResource(
                            if (editingSlot == ForkAlloyWallpaperSlot.Dark && uiPrefs.hasCustomSlot(ForkAlloyWallpaperSlot.Light)) {
                                R.string.fa_wallpaper_dark_empty
                            } else {
                                R.string.fa_wallpaper_using_default
                            },
                        ),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = { onChooseImage(editingSlot) },
                    enabled = !importing,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(if (slotHasImage) R.string.fa_wallpaper_change else R.string.fa_wallpaper_choose),
                        color = MiuixTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (slotHasImage) {
                    TextButton(
                        text = stringResource(R.string.fa_wallpaper_reset),
                        onClick = { onResetSlot(editingSlot) },
                        enabled = !importing,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MiuixWallpaperSlotButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = if (selected) {
            ButtonDefaults.buttonColorsPrimary()
        } else {
            ButtonDefaults.buttonColors()
        },
    ) {
        Text(
            text = label,
            color = if (selected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MiuixWallpaperSlider(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Text(
                text = valueLabel,
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            enabled = enabled,
        )
    }
}
